//
// Frame generation: shows pictures between two frames of the game.
//
// The game no longer draws into the window but into surfaces in memory, and goes on at once. A thread
// of its own has the window. It wakes up whenever the screen shows a new picture, and presents what is
// to be seen at that moment: something in between the last two frames, or the latest one. So it works
// with every version of the game and without a mod, as long as the renderer draws through EGL.
//
// Light blends both frames. Smooth looks where each part of the picture has moved to, and moves both
// frames towards each other before it blends them.
//
// The price is time: a frame can only be shown after those between it and the last one.
//

#include "frame_gen.h"

#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <android/choreographer.h>
#include <android/log.h>
#include <android/looper.h>
#include <dlfcn.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdlib.h>
#include <string.h>
#include <sys/resource.h>
#include <time.h>
#include <unistd.h>

#include <environ/environ.h>

#define TAG "FrameGen"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

#define MS 1000000LL
// Loading screens and pauses: two such frames have nothing to do with each other
#ifndef MAX_GAP
#define MAX_GAP (150 * MS)
#endif

// Pictures for 100 frames at most, if the screen is to be filled up. Each of them costs the graphics chip something
#define MOST_FACTOR 400

enum { MODE_OFF, MODE_LIGHT, MODE_SMOOTH };
enum { STATE_UNSUPPORTED = -1, STATE_OFF, STATE_RUNNING };

// ---- the library that really draws, below all wrappers ----

#define EGL_FUNCTIONS(X) \
    X(EGLContext, eglGetCurrentContext, (void)) \
    X(EGLContext, eglCreateContext, (EGLDisplay, EGLConfig, EGLContext, const EGLint *)) \
    X(EGLBoolean, eglDestroyContext, (EGLDisplay, EGLContext)) \
    X(EGLBoolean, eglMakeCurrent, (EGLDisplay, EGLSurface, EGLSurface, EGLContext)) \
    X(EGLSurface, eglCreatePbufferSurface, (EGLDisplay, EGLConfig, const EGLint *)) \
    X(EGLBoolean, eglDestroySurface, (EGLDisplay, EGLSurface)) \
    X(EGLBoolean, eglSwapBuffers, (EGLDisplay, EGLSurface)) \
    X(EGLBoolean, eglSwapInterval, (EGLDisplay, EGLint)) \
    X(EGLBoolean, eglBindAPI, (EGLenum)) \
    X(EGLint, eglGetError, (void))

#define GL_FUNCTIONS(X) \
    X(glGetError) X(glGetString) X(glCreateShader) X(glShaderSource) X(glCompileShader) X(glGetShaderiv) \
    X(glGetShaderInfoLog) X(glDeleteShader) X(glCreateProgram) X(glAttachShader) X(glLinkProgram) \
    X(glGetProgramiv) X(glUseProgram) X(glGetUniformLocation) X(glUniform1i) X(glUniform1f) X(glUniform2f) \
    X(glGenTextures) X(glBindTexture) X(glTexStorage2D) X(glTexParameteri) X(glActiveTexture) \
    X(glGenerateMipmap) X(glDeleteTextures) X(glGenFramebuffers) X(glBindFramebuffer) \
    X(glFramebufferTexture2D) X(glCheckFramebufferStatus) X(glDeleteFramebuffers) X(glBlitFramebuffer) \
    X(glGenVertexArrays) X(glBindVertexArray) X(glDrawArrays) X(glViewport) X(glDisable) X(glFlush) X(glFinish) \
    X(glClearColor) X(glClear) X(glReadPixels)

static struct {
#define X(ret, name, args) ret (*name) args;
    EGL_FUNCTIONS(X)
#undef X
#define X(name) __typeof__(name) *name;
    GL_FUNCTIONS(X)
#undef X
    PFNEGLCREATESYNCKHRPROC eglCreateSync;
    PFNEGLDESTROYSYNCKHRPROC eglDestroySync;
    PFNEGLCLIENTWAITSYNCKHRPROC eglClientWaitSync;
    PFNEGLWAITSYNCKHRPROC eglWaitSync;
} h;

typedef void *(*get_proc_t)(const char *name);

static bool loadHost(const char *library, int flags, const frame_gen_target_t *target) {
    void *handle = dlopen(library, RTLD_NOW | flags);
    get_proc_t getProc = handle ? (get_proc_t) dlsym(handle, "eglGetProcAddress") : NULL;
    if (getProc == NULL) return false;
    void *symbol;
#define FIND(name) ((symbol = dlsym(handle, name)) != NULL || (symbol = getProc(name)) != NULL)
#define X(ret, name, args) if (!FIND(#name)) return false; h.name = symbol;
    EGL_FUNCTIONS(X)
#undef X
    // A library that knows nothing about the context of the game is not the one below the wrapper
    if (h.eglGetCurrentContext() != target->game) return false;
#define X(name) if ((symbol = getProc(#name)) == NULL) return false; h.name = symbol;
    GL_FUNCTIONS(X)
#undef X
    h.eglCreateSync = (void *) getProc("eglCreateSyncKHR");
    h.eglDestroySync = (void *) getProc("eglDestroySyncKHR");
    h.eglClientWaitSync = (void *) getProc("eglClientWaitSyncKHR");
    h.eglWaitSync = (void *) getProc("eglWaitSyncKHR");
    if (!h.eglDestroySync || !h.eglClientWaitSync || !h.eglWaitSync) h.eglCreateSync = NULL;
    LOGI("Drawing with %s, %s", library, h.eglCreateSync ? "fences" : "no fences");
    return true;
}

static bool findHost(const frame_gen_target_t *target) {
    static bool found = false, tried = false;
    if (tried) return found;
    tried = true;
    const char *own = getenv("POJAVEXEC_EGL"), *gles = getenv("LIBGL_GLES");
    found = loadHost("libEGL.so", 0, target) ||
            // Only if the renderer has loaded it, otherwise it is not in use
            loadHost("libEGL_angle.so", RTLD_NOLOAD, target) ||
            (own != NULL && strstr(own, "mesa") != NULL && loadHost(own, RTLD_NOLOAD, target)) ||
            (gles != NULL && loadHost(gles, RTLD_NOLOAD, target));
    if (!found) LOGE("The library below the renderer was not found");
    return found;
}

// ---- pictures ----

static const char *VERTEX =
    "#version 300 es\n"
    "void main() { gl_Position = vec4(vec2(gl_VertexID & 1, gl_VertexID >> 1) * 4.0 - 1.0, 0.0, 1.0); }\n";

#define FRAGMENT \
    "#version 300 es\n" \
    "precision highp float;\n" \
    "precision highp int;\n" \
    "uniform sampler2D a, b, flow;\n" \
    "uniform vec2 size;\n" \
    "uniform float at;\n" \
    "out vec4 color;\n" \
    "vec2 flowAt(vec2 p, float cell) { return p / cell / vec2(textureSize(flow, 0)); }\n" /* p in pixels */ \
    "const float REACH = 0.16;\n" /* of the width, the furthest that something can move in one frame */

static const char *COPY = FRAGMENT
    "void main() { color = vec4(texelFetch(b, ivec2(gl_FragCoord.xy), 0).rgb, 1.0); }\n";

static const char *BLEND = FRAGMENT
    "void main() { ivec2 p = ivec2(gl_FragCoord.xy);\n"
    "  color = vec4(mix(texelFetch(a, p, 0).rgb, texelFetch(b, p, 0).rgb, at), 1.0); }\n";

// How far each part of the picture in the middle moves from frame to frame. From coarse to fine, each
// step looks around what the one before has found. Both ends move, so nothing is left uncovered
static const char *SEARCH = FRAGMENT
    "uniform float level;\n"
    "uniform int range;\n"
    "const vec2 AROUND[5] = vec2[5](vec2(0.0), vec2(1.0, 0.0), vec2(-1.0, 0.0), vec2(0.0, 1.0), vec2(0.0, -1.0));\n"
    "vec2 unpack(vec2 v) { return (v * 2.0 - 1.0) * REACH * vec2(1.0, size.x / size.y); }\n"
    "vec2 pack(vec2 v) { return clamp(v / (REACH * vec2(1.0, size.x / size.y)), -1.0, 1.0) * 0.5 + 0.5; }\n"
    "float cost(vec2 p, vec2 v, vec2 texel) {\n"
    "  float sum = 0.0;\n"
    "  for (int i = 0; i < 5; i++) {\n"
    "    vec2 o = p + AROUND[i] * texel;\n"
    "    vec3 d = abs(textureLod(a, o - v * 0.5, level).rgb - textureLod(b, o + v * 0.5, level).rgb);\n"
    "    sum += d.r + d.g + d.b;\n"
    "  }\n"
    "  return sum;\n"
    "}\n"
    "void main() {\n"
    "  float cell = exp2(level);\n"
    "  vec2 p = gl_FragCoord.xy * cell / size, texel = cell / size, best = vec2(0.0);\n"
    //standing still wins if nothing is clearly better
    "  float least = cost(p, best, texel) * 0.9;\n"
    "  if (range == 1) {\n"
    "    for (int i = 0; i < 5; i++) {\n"
    "      vec2 v = unpack(textureLod(flow, flowAt((gl_FragCoord.xy + AROUND[i] * 2.0) * cell, cell * 2.0), 0.0).rg);\n"
    "      float c = cost(p, v, texel);\n"
    "      if (c < least) { least = c; best = v; }\n"
    "    }\n"
    "  }\n"
    "  vec2 from = best;\n"
    "  for (int y = -range; y <= range; y++) for (int x = -range; x <= range; x++) {\n"
    "    if (x == 0 && y == 0) continue;\n"
    "    vec2 v = from + vec2(x, y) * texel;\n"
    "    float c = cost(p, v, texel);\n"
    "    if (c < least) { least = c; best = v; }\n"
    "  }\n"
    //between two texels, at the lowest point of a curve through the neighbours
    "  if (range == 1) {\n"
    "    float m = cost(p, best, texel), l = cost(p, best - vec2(texel.x, 0.0), texel), r = cost(p, best + vec2(texel.x, 0.0), texel);\n"
    "    float d = cost(p, best - vec2(0.0, texel.y), texel), u = cost(p, best + vec2(0.0, texel.y), texel);\n"
    "    best += texel * clamp(vec2(l - r, d - u) / max(2.0 * vec2(l + r, d + u) - 4.0 * m, vec2(0.001)), -0.5, 0.5);\n"
    "  }\n"
    "  color = vec4(pack(best), 0.0, 1.0);\n"
    "}\n";

static const char *MOVE = FRAGMENT
    "void main() {\n"
    "  vec2 p = gl_FragCoord.xy / size;\n"
    "  vec2 v = (textureLod(flow, flowAt(gl_FragCoord.xy, 8.0), 0.0).rg * 2.0 - 1.0) * REACH * vec2(1.0, size.x / size.y);\n"
    "  vec3 a0 = textureLod(a, p, 0.0).rgb, b0 = textureLod(b, p, 0.0).rgb;\n"
    "  vec3 a1 = textureLod(a, p - v * at, 0.0).rgb, b1 = textureLod(b, p + v * (1.0 - at), 0.0).rgb;\n"
    //whatever does not move at all, like the hotbar, stays sharp
    "  vec3 still = abs(a0 - b0), moved = abs(a1 - b1);\n"
    "  float s = still.r + still.g + still.b, m = moved.r + moved.g + moved.b;\n"
    "  color = vec4(s <= m ? mix(a0, b0, at) : mix(a1, b1, at), 1.0);\n"
    "}\n";

typedef struct {
    GLuint program;
    GLint size, at, level, range;
} pass_t;

#define SEARCHES 3
static const int LEVELS[SEARCHES] = {5, 4, 3};

static struct {
    int width, height;
    bool smooth;
    pass_t copy, blend, search, move;
    GLuint frames[2], frameBuffers[2];
    int latest; // Index of the latest of both frames
    bool latestValid, previousValid;
    GLuint flows[SEARCHES], flowBuffers[SEARCHES];
    int flowWidth[SEARCHES], flowHeight[SEARCHES];
    GLuint empty; // Vertex array
} pic;

static GLuint compile(GLenum type, const char *source) {
    GLuint shader = h.glCreateShader(type);
    h.glShaderSource(shader, 1, &source, NULL);
    h.glCompileShader(shader);
    GLint ok = 0;
    h.glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[512] = "";
        h.glGetShaderInfoLog(shader, sizeof(log), NULL, log);
        LOGE("Shader: %s", log);
        return 0;
    }
    return shader;
}

static bool createPass(pass_t *pass, const char *source) {
    GLuint vertex = compile(GL_VERTEX_SHADER, VERTEX), fragment = compile(GL_FRAGMENT_SHADER, source);
    if (vertex == 0 || fragment == 0) return false;
    pass->program = h.glCreateProgram();
    h.glAttachShader(pass->program, vertex);
    h.glAttachShader(pass->program, fragment);
    h.glLinkProgram(pass->program);
    h.glDeleteShader(vertex);
    h.glDeleteShader(fragment);
    GLint ok = 0;
    h.glGetProgramiv(pass->program, GL_LINK_STATUS, &ok);
    if (!ok) return false;
    h.glUseProgram(pass->program);
    h.glUniform1i(h.glGetUniformLocation(pass->program, "a"), 0);
    h.glUniform1i(h.glGetUniformLocation(pass->program, "b"), 1);
    h.glUniform1i(h.glGetUniformLocation(pass->program, "flow"), 2);
    pass->size = h.glGetUniformLocation(pass->program, "size");
    pass->at = h.glGetUniformLocation(pass->program, "at");
    pass->level = h.glGetUniformLocation(pass->program, "level");
    pass->range = h.glGetUniformLocation(pass->program, "range");
    return true;
}

static bool createTarget(GLuint *texture, GLuint *buffer, int levels, GLenum format, int width, int height) {
    h.glGenTextures(1, texture);
    h.glBindTexture(GL_TEXTURE_2D, *texture);
    h.glTexStorage2D(GL_TEXTURE_2D, levels, format, width, height);
    h.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, levels > 1 ? GL_LINEAR_MIPMAP_NEAREST : GL_LINEAR);
    h.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    h.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    h.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    h.glGenFramebuffers(1, buffer);
    h.glBindFramebuffer(GL_FRAMEBUFFER, *buffer);
    h.glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, *texture, 0);
    return h.glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
}

static bool createPictures(int width, int height, bool smooth) {
    memset(&pic, 0, sizeof(pic));
    pic.width = width;
    pic.height = height;
    pic.smooth = smooth;
    h.glDisable(GL_DITHER);
    h.glGenVertexArrays(1, &pic.empty);
    h.glBindVertexArray(pic.empty);
    if (!createPass(&pic.copy, COPY)) return false;
    if (smooth ? !createPass(&pic.search, SEARCH) || !createPass(&pic.move, MOVE) : !createPass(&pic.blend, BLEND)) return false;
    int levels = 1;
    if (smooth) while (levels <= LEVELS[0] && (width | height) >> levels) levels++;
    for (int i = 0; i < 2; i++) {
        if (!createTarget(&pic.frames[i], &pic.frameBuffers[i], levels, GL_RGBA8, width, height)) return false;
    }
    for (int i = 0; smooth && i < SEARCHES; i++) {
        int cell = 1 << LEVELS[i];
        pic.flowWidth[i] = (width + cell - 1) / cell;
        pic.flowHeight[i] = (height + cell - 1) / cell;
        if (!createTarget(&pic.flows[i], &pic.flowBuffers[i], 1, GL_RGB10_A2, pic.flowWidth[i], pic.flowHeight[i])) return false;
    }
    return h.glGetError() == GL_NO_ERROR;
}

static void bind(int unit, GLuint texture) {
    h.glActiveTexture(GL_TEXTURE0 + unit);
    h.glBindTexture(GL_TEXTURE_2D, texture);
}

static void use(const pass_t *pass, float at) {
    h.glUseProgram(pass->program);
    h.glUniform2f(pass->size, (float) pic.width, (float) pic.height);
    h.glUniform1f(pass->at, at);
}

// Copies what the current surface shows, and looks for movement
static void takePicture(bool follows) {
    pic.latest ^= 1;
    pic.previousValid = pic.latestValid && follows;
    pic.latestValid = true;
    h.glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
    h.glBindFramebuffer(GL_DRAW_FRAMEBUFFER, pic.frameBuffers[pic.latest]);
    h.glBlitFramebuffer(0, 0, pic.width, pic.height, 0, 0, pic.width, pic.height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
    bind(0, pic.frames[pic.latest ^ 1]);
    bind(1, pic.frames[pic.latest]);
    if (!pic.smooth) return;
    h.glGenerateMipmap(GL_TEXTURE_2D);
    if (!pic.previousValid) return;
    use(&pic.search, 0.5f);
    for (int i = 0; i < SEARCHES; i++) {
        bind(2, i > 0 ? pic.flows[i - 1] : 0);
        h.glBindFramebuffer(GL_FRAMEBUFFER, pic.flowBuffers[i]);
        h.glViewport(0, 0, pic.flowWidth[i], pic.flowHeight[i]);
        h.glUniform1f(pic.search.level, (float) LEVELS[i]);
        h.glUniform1i(pic.search.range, i == 0 ? 5 : 1);
        h.glDrawArrays(GL_TRIANGLES, 0, 3);
    }
    bind(2, pic.flows[SEARCHES - 1]);
}

// Draws into the window what is to be seen between the previous frame (0) and the latest one (1)
static void drawPicture(float at) {
    h.glBindFramebuffer(GL_FRAMEBUFFER, 0);
    h.glViewport(0, 0, pic.width, pic.height);
    use(at >= 1 || !pic.previousValid ? &pic.copy : pic.smooth ? &pic.move : &pic.blend, at);
    h.glDrawArrays(GL_TRIANGLES, 0, 3);
}

// ---- surfaces that the game draws into, and the thread that has the window ----

#define SLOTS 3

// The game draws into one, up to two wait to be shown, and each of them can be taken back if the game
// needs it before that
enum { SLOT_FREE, SLOT_DRAWING, SLOT_WAITING, SLOT_COPYING };

typedef struct {
    EGLSurface surface;
    int state;
    EGLSyncKHR drawn;  // Belongs to the game's thread
    EGLSyncKHR copied; // Set while copying, read once the slot is free
    int64_t time;
} slot_t;

static struct {
    bool running, unsupported;
    atomic_bool quit, broken;
    frame_gen_target_t target;
    int width, height, mode;
    pthread_t thread;
    EGLContext context; // Of that thread
    pthread_mutex_t lock; // For the states of the slots
    slot_t slots[SLOTS];
    int drawing;
    // When the screen was refreshed last, and how often it is
    _Atomic int64_t tick, period;
} gen = {.lock = PTHREAD_MUTEX_INITIALIZER};

// Only the thread that has the window
static struct {
    AChoreographer *choreographer;
    int64_t from, to; // Times of the previous frame and the latest one
    int64_t at, shown; // The moment in between that is to be seen now, and the one in the window
    float due; // Pictures that the factor allows
    int shorter, longer; // How often refreshes were not on time lately
} show;

static int64_t nowNs(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * 1000000000LL + ts.tv_nsec;
}

static bool isDone(EGLSyncKHR sync, int64_t timeout) {
    return sync == EGL_NO_SYNC_KHR || h.eglClientWaitSync(gen.target.display, sync, 0, timeout) != EGL_TIMEOUT_EXPIRED_KHR;
}

// Tells when all that was drawn so far is done. Without such a thing it waits for it
static EGLSyncKHR finishDrawing(void) {
    EGLSyncKHR sync = h.eglCreateSync ? h.eglCreateSync(gen.target.display, EGL_SYNC_FENCE_KHR, NULL) : EGL_NO_SYNC_KHR;
    if (sync == EGL_NO_SYNC_KHR) h.glFinish();
    else h.glFlush();
    return sync;
}

static void forget(EGLSyncKHR *sync) {
    if (*sync != EGL_NO_SYNC_KHR) h.eglDestroySync(gen.target.display, *sync);
    *sync = EGL_NO_SYNC_KHR;
}

static bool worksOn(EGLSurface surface) {
    return h.eglMakeCurrent(gen.target.display, surface, surface, gen.context);
}

// The latest frame that the graphics chip has finished, so that nothing has to wait for it
static slot_t *takeSlot(void) {
    slot_t *latest = NULL;
    pthread_mutex_lock(&gen.lock);
    for (int i = 0; i < SLOTS; i++) {
        slot_t *slot = &gen.slots[i];
        if (slot->state == SLOT_WAITING && (latest == NULL || slot->time > latest->time) && isDone(slot->drawn, 0)) latest = slot;
    }
    if (latest != NULL) {
        for (int i = 0; i < SLOTS; i++) {
            if (gen.slots[i].state == SLOT_WAITING && gen.slots[i].time < latest->time) gen.slots[i].state = SLOT_FREE;
        }
        latest->state = SLOT_COPYING;
    }
    pthread_mutex_unlock(&gen.lock);
    return latest;
}

static bool copySlot(slot_t *slot, bool follows) {
    if (!worksOn(slot->surface)) return false;
    takePicture(follows);
    slot->copied = finishDrawing();
    // The game cannot draw into a surface that is still current here
    bool ok = worksOn(gen.target.window);
    pthread_mutex_lock(&gen.lock);
    slot->state = SLOT_FREE;
    pthread_mutex_unlock(&gen.lock);
    return ok;
}

// One that comes late makes the time to it longer and the time after it shorter. Neither says anything
// about the screen unless it keeps happening
static int64_t refreshPeriod(int64_t period, int64_t since) {
    if (since < 2 * MS || since > 60 * MS) return period;
    if (period == 0) return since;
    bool shorter = since < period * 4 / 5, longer = since > period * 7 / 5;
    show.shorter = shorter ? show.shorter + 2 : show.shorter > 0 ? show.shorter - 1 : 0;
    show.longer = longer ? show.longer + 1 : 0;
    if (show.shorter < 8 && show.longer < 30) return shorter || longer ? period : period + (since - period) / 16;
    show.shorter = show.longer = 0;
    return since;
}

static void onRefresh(__attribute__((unused)) long time, __attribute__((unused)) void *data) {
    if (gen.quit || gen.broken) return;
    AChoreographer_postFrameCallback(show.choreographer, onRefresh, NULL);

    int64_t now = nowNs(), since = now - gen.tick, period = gen.tick == 0 ? 0 : refreshPeriod(gen.period, since);
    gen.tick = now;
    gen.period = period;
    if (period == 0) return;

    slot_t *slot = takeSlot();
    if (slot != NULL) {
        show.from = show.to;
        show.to = slot->time;
        if (!copySlot(slot, show.to - show.from < MAX_GAP)) {
            gen.broken = true;
            return;
        }
    }
    int64_t passed = (since + period / 2) / period * period, gap = show.to - show.from;
    // A little faster than the clock, up to where the next frame has to be waited for. Otherwise the
    // controls would lag for good after a single late frame
    show.at += passed + passed / 25;
    if (show.at < show.from) show.at = show.from;
    if (show.at > show.to || !pic.previousValid) show.at = show.to;

    int factor = atomic_load_explicit(&pojav_environ->frameGenFactor, memory_order_relaxed);
    float pictures = (float) (factor > 0 ? factor : MOST_FACTOR) / 100 * (float) passed / (float) gap;
    // Leaving out one now and then is more trouble than one too many
    show.due += pictures > 0.9f || !pic.previousValid ? 1 : pictures;
    if (show.due > 1.99f) show.due = 1.99f;
    if (show.at == show.shown || show.due < 1) return;
    show.due -= 1;
    show.shown = show.at;
    drawPicture(show.at == show.to ? 1 : (float) (show.at - show.from) / (float) gap);
    if (!h.eglSwapBuffers(gen.target.display, gen.target.window)) {
        LOGE("The window is gone: %04x", h.eglGetError());
        gen.broken = true;
        return;
    }
    atomic_fetch_add_explicit(&pojav_environ->shownFrames, 1, memory_order_relaxed);
}

static EGLContext createContext(void) {
    // First with priority, so that a picture does not have to wait until the game's next frame is drawn
    const EGLint first[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_CONTEXT_PRIORITY_LEVEL_IMG, EGL_CONTEXT_PRIORITY_HIGH_IMG, EGL_NONE};
    const EGLint usual[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    EGLContext context = h.eglCreateContext(gen.target.display, gen.target.config, EGL_NO_CONTEXT, first);
    return context != EGL_NO_CONTEXT ? context : h.eglCreateContext(gen.target.display, gen.target.config, EGL_NO_CONTEXT, usual);
}

// Not every driver lets one context see what another one has drawn into a surface. The game would look frozen
static bool seesOtherContexts(EGLSurface spare) {
    EGLContext other = createContext();
    if (other == EGL_NO_CONTEXT) return false;
    GLubyte seen[4] = {0};
    if (h.eglMakeCurrent(gen.target.display, spare, spare, other)) {
        h.glClearColor(0.2f, 0.4f, 0.6f, 1);
        h.glClear(GL_COLOR_BUFFER_BIT);
        h.glFinish();
        if (worksOn(spare)) h.glReadPixels(gen.width / 2, gen.height / 2, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, seen);
    }
    h.eglDestroyContext(gen.target.display, other);
    return abs(seen[0] - 51) < 9 && abs(seen[1] - 102) < 9 && abs(seen[2] - 153) < 9;
}

static bool prepareWindow(void) {
    h.eglBindAPI(EGL_OPENGL_ES_API);
    gen.context = createContext();
    // The game draws into the first surface already
    if (gen.context == EGL_NO_CONTEXT || !seesOtherContexts(gen.slots[1].surface) || !worksOn(gen.target.window)) {
        LOGE("No use for this driver: %04x", h.eglGetError());
        return false;
    }
    if (!createPictures(gen.width, gen.height, gen.mode == MODE_SMOOTH)) {
        LOGE("Cannot draw: %04x", h.glGetError());
        return false;
    }
    LOGI("%dx%d, %s on %s", gen.width, gen.height, pic.smooth ? "smooth" : "light", (const char *) h.glGetString(GL_RENDERER));
    return true;
}

static void *showFrames(__attribute__((unused)) void *arg) {
    pthread_setname_np(pthread_self(), "FrameGen");
    setpriority(PRIO_PROCESS, gettid(), -8);
    memset(&show, 0, sizeof(show));
    if (prepareWindow()) {
        ALooper_prepare(0);
        show.choreographer = AChoreographer_getInstance();
        AChoreographer_postFrameCallback(show.choreographer, onRefresh, NULL);
        while (!gen.quit && !gen.broken) ALooper_pollOnce(50, NULL, NULL, NULL);
    } else {
        gen.unsupported = true;
        gen.broken = true;
    }
    h.eglMakeCurrent(gen.target.display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (gen.context != EGL_NO_CONTEXT) h.eglDestroyContext(gen.target.display, gen.context);
    return NULL;
}

static void setState(int state) {
    atomic_store_explicit(&pojav_environ->frameGenState, state, memory_order_relaxed);
}

static void destroySlots(void) {
    for (int i = 0; i < SLOTS; i++) {
        slot_t *slot = &gen.slots[i];
        forget(&slot->drawn);
        forget(&slot->copied);
        if (slot->surface != EGL_NO_SURFACE) h.eglDestroySurface(gen.target.display, slot->surface);
        slot->surface = EGL_NO_SURFACE;
    }
}

static bool drawsInto(EGLSurface surface) {
    return gen.target.makeCurrent(gen.target.display, surface, surface, gen.target.game);
}

void frameGenStart(const frame_gen_target_t *target) {
    int mode = atomic_load_explicit(&pojav_environ->frameGenMode, memory_order_relaxed);
    if (gen.running || gen.unsupported || mode == MODE_OFF) return;
    EGLint width = 0, height = 0;
    target->querySurface(target->display, target->window, EGL_WIDTH, &width);
    target->querySurface(target->display, target->window, EGL_HEIGHT, &height);
    // Something that only stands in for a window
    if (width < 64 || height < 64) return;

    if (!findHost(target)) {
        gen.unsupported = true;
        setState(STATE_UNSUPPORTED);
        return;
    }
    gen.target = *target;
    gen.width = width;
    gen.height = height;
    gen.mode = mode;
    gen.quit = gen.broken = false;
    gen.tick = gen.period = 0;
    gen.context = EGL_NO_CONTEXT;
    const EGLint size[] = {EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE};
    bool ok = true;
    for (int i = 0; i < SLOTS; i++) {
        gen.slots[i] = (slot_t) {.surface = h.eglCreatePbufferSurface(target->display, target->config, size)};
        ok = ok && gen.slots[i].surface != EGL_NO_SURFACE;
    }
    gen.drawing = 0;
    gen.slots[0].state = SLOT_DRAWING;
    ok = ok && drawsInto(gen.slots[0].surface);
    if (!ok || pthread_create(&gen.thread, NULL, showFrames, NULL) != 0) {
        LOGE("Cannot start: %04x", h.eglGetError());
        drawsInto(target->window);
        destroySlots();
        gen.unsupported = true;
        setState(STATE_UNSUPPORTED);
        return;
    }
    gen.running = true;
    setState(STATE_RUNNING);
}

bool frameGenIsRunning(void) {
    return gen.running;
}

void frameGenStop(void) {
    if (!gen.running) return;
    gen.quit = true;
    pthread_join(gen.thread, NULL);
    drawsInto(gen.target.window);
    destroySlots();
    gen.running = false;
    setState(gen.unsupported ? STATE_UNSUPPORTED : STATE_OFF);
}

bool frameGenSwap(const frame_gen_target_t *target) {
    EGLint width = gen.width, height = gen.height;
    target->querySurface(target->display, target->window, EGL_WIDTH, &width);
    target->querySurface(target->display, target->window, EGL_HEIGHT, &height);
    if (gen.broken || gen.mode != atomic_load_explicit(&pojav_environ->frameGenMode, memory_order_relaxed) ||
        gen.target.window != target->window || gen.target.game != target->game || width != gen.width || height != gen.height) {
        return false;
    }

    slot_t *done = &gen.slots[gen.drawing];
    // Nothing happens to a surface in memory, but wrappers finish their frame here
    target->swapBuffers(target->display, done->surface);
    done->drawn = finishDrawing();

    pthread_mutex_lock(&gen.lock);
    done->state = SLOT_WAITING;
    done->time = nowNs();
    int next = -1, before = -1;
    for (int i = 0; i < SLOTS; i++) {
        slot_t *slot = &gen.slots[i];
        if (slot == done || slot->state == SLOT_COPYING) continue;
        if (before < 0 || slot->time > gen.slots[before].time) before = i;
        bool better = next < 0 || (slot->state == SLOT_FREE) > (gen.slots[next].state == SLOT_FREE) ||
                      (slot->state == gen.slots[next].state && slot->time < gen.slots[next].time);
        if (better) next = i;
    }
    gen.slots[next].state = SLOT_DRAWING;
    pthread_mutex_unlock(&gen.lock);

    // One frame ahead of the graphics chip is enough, more would only make the controls lag
    isDone(gen.slots[before].drawn, 200 * MS);
    slot_t *slot = &gen.slots[next];
    forget(&slot->drawn);
    if (slot->copied != EGL_NO_SYNC_KHR) h.eglWaitSync(target->display, slot->copied, 0);
    forget(&slot->copied);
    gen.drawing = next;
    return drawsInto(slot->surface);
}

int frameGenLeastFactor(void) {
    int factor = atomic_load_explicit(&pojav_environ->frameGenFactor, memory_order_relaxed);
    return factor > 0 ? factor : 200;
}

bool frameGenPhase(int64_t *tick, int64_t *period) {
    *tick = gen.tick;
    *period = gen.period;
    return atomic_load_explicit(&pojav_environ->frameGenState, memory_order_relaxed) == STATE_RUNNING && *period > 0;
}
