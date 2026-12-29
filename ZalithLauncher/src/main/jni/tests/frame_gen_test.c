/*
 * Runs frame_gen.c on a device: a small game draws 4 frames a second into a queue of pictures.
 * Checks that there are more pictures than frames, that the last one is the latest frame, and that
 * the window comes back afterwards. With a library as argument, the game draws through that wrapper.
 *
 *   cd ZalithLauncher/src/main/jni
 *   clang --target=x86_64-linux-android29 "-DMAX_GAP=(900*MS)" -I. tests/frame_gen_test.c -o frame_gen_test \
 *       -lEGL -lGLESv3 -landroid -lmediandk -llog -ldl
 *   adb push frame_gen_test /data/local/tmp && adb shell /data/local/tmp/frame_gen_test [libmobileglues.so]
 */
#include "../frame_gen.c"

#include <media/NdkImageReader.h>
#include <stdio.h>

static struct pojav_environ_s environment;
struct pojav_environ_s *pojav_environ = &environment;

static int failures;
static _Atomic uint32_t lastPixel;

#define CHECK(condition, name) do { \
        bool passed = (condition); \
        failures += !passed; \
        printf("%s %s\n", passed ? "PASS" : "FAIL", name); \
    } while (0)

static void onImage(__attribute__((unused)) void *context, AImageReader *reader) {
    AImage *image = NULL;
    uint8_t *pixels;
    int length;
    if (AImageReader_acquireLatestImage(reader, &image) != AMEDIA_OK || image == NULL) return;
    if (AImage_getPlaneData(image, 0, &pixels, &length) == AMEDIA_OK) lastPixel = *(uint32_t *) pixels;
    AImage_delete(image);
}

int main(int argc, char **argv) {
    void *library = dlopen(argc > 1 ? argv[1] : "libEGL.so", RTLD_NOW);
    if (library == NULL) return puts(dlerror()), 1;
    get_proc_t getProc = (get_proc_t) dlsym(library, "eglGetProcAddress");
    void *symbol;
#define GAME(name) __typeof__(name) *game_##name = (symbol = dlsym(library, #name)) ? symbol : getProc(#name);
    GAME(eglGetDisplay) GAME(eglInitialize) GAME(eglChooseConfig) GAME(eglCreateContext) GAME(eglCreateWindowSurface)
    GAME(eglMakeCurrent) GAME(eglSwapInterval) GAME(eglSwapBuffers) GAME(eglQuerySurface) GAME(eglGetCurrentSurface)
    GAME(glBindFramebuffer) GAME(glClearColor) GAME(glClear)

    AImageReader *reader;
    ANativeWindow *window;
    AImageReader_new(320, 192, AIMAGE_FORMAT_RGBA_8888, 3, &reader);
    AImageReader_ImageListener listener = {NULL, onImage};
    AImageReader_setImageListener(reader, &listener);
    AImageReader_getWindow(reader, &window);

    EGLDisplay display = game_eglGetDisplay(EGL_DEFAULT_DISPLAY);
    game_eglInitialize(display, NULL, NULL);
    const EGLint wanted[] = {EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_DEPTH_SIZE, 24,
                             EGL_SURFACE_TYPE, EGL_WINDOW_BIT | EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_NONE};
    const EGLint version[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    EGLConfig config;
    EGLint count;
    game_eglChooseConfig(display, wanted, &config, 1, &count);
    EGLContext context = game_eglCreateContext(display, config, EGL_NO_CONTEXT, version);
    EGLSurface surface = game_eglCreateWindowSurface(display, config, window, NULL);
    game_eglMakeCurrent(display, surface, surface, context);
    game_eglSwapInterval(display, 0);
    frame_gen_target_t target = {display, config, surface, context, game_eglMakeCurrent, game_eglSwapBuffers, game_eglQuerySurface};

    for (int mode = MODE_OFF; mode <= MODE_SMOOTH; mode++) {
        environment.frameGenMode = mode;
        uint32_t shown = environment.shownFrames;
        const int frames = 40;
        for (int i = 0; i < frames; i++) {
            game_glBindFramebuffer(GL_FRAMEBUFFER, 0);
            // Green only in the last frame
            game_glClearColor(0, i == frames - 1 ? 1 : 0, i % 2 ? 1 : 0.5f, 1);
            game_glClear(GL_COLOR_BUFFER_BIT);
            usleep(250000);
            if (!frameGenIsRunning()) {
                game_eglSwapBuffers(display, surface);
                frameGenStart(&target);
            } else if (!frameGenSwap(&target)) {
                frameGenStop();
            }
        }
        sleep(3);
        printf("mode %d: %d frames, %u generated and shown\n", mode, frames, environment.shownFrames - shown);
        CHECK(lastPixel == 0xffffff00, "the last picture is the latest frame");
        if (mode != MODE_OFF) CHECK(environment.shownFrames - shown > (uint32_t) frames * 2, "more pictures than frames");
    }

    frameGenStop();
    CHECK(game_eglGetCurrentSurface(EGL_DRAW) == surface, "the window is back");
    CHECK(game_eglSwapBuffers(display, surface), "and the game presents by itself");
    printf("%d failed\n", failures);
    return failures;
}
