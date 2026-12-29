//
// Frame limiter for every renderer and game version.
//
// Runs right before a frame is presented and sleeps until its slot, so the CPU and GPU idle
// instead of drawing frames nobody asked for. Also keeps the times of the latest frames, which tell
// more about stutter than the number of frames in a second.
//
// The CPU time of the thread that draws tells what a frame waits for: a thread that is busy all the
// time is what holds the game back, one that sleeps waits for the graphics chip.
//

#include <jni.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <time.h>
#include <unistd.h>

#include "environ/environ.h"
#include "frame_gen.h"

static int64_t sNext = 0;
static int64_t sSlept = 0; // By the limiter, since the last frame

static int64_t clockNs(clockid_t clock) {
    struct timespec ts;
    clock_gettime(clock, &ts);
    return ts.tv_sec * 1000000000LL + ts.tv_nsec;
}

static void recordLoad(int64_t now) {
    static int64_t sLast = 0, sLastCpu = 0;
    static float sLoad = -1;
    int64_t cpu = clockNs(CLOCK_THREAD_CPUTIME_ID);
    int32_t thread = gettid();
    if (atomic_load_explicit(&pojav_environ->renderThread, memory_order_relaxed) != thread) {
        atomic_store_explicit(&pojav_environ->renderThread, thread, memory_order_relaxed);
        sLoad = -1;
    } else {
        int64_t frame = now - sLast - sSlept;
        // Loading screens and pauses say nothing about the frames
        if (frame > 0 && frame < 500000000LL) {
            float load = (float) (cpu - sLastCpu) * 100 / (float) frame;
            if (load > 100) load = 100;
            sLoad = sLoad < 0 ? load : sLoad + (load - sLoad) / 64;
        }
    }
    atomic_store_explicit(&pojav_environ->renderLoad, (int32_t) sLoad, memory_order_relaxed);
    sLast = now;
    sLastCpu = cpu;
    sSlept = 0;
}

static void recordFrame(int64_t now) {
    static int64_t sLast = 0;
    int64_t us = (now - sLast) / 1000;
    // The first frame, and pauses that are none of the game's doing
    bool counts = sLast != 0 && us < 5000000;
    sLast = now;
    if (!counts) return;
    uint32_t index = atomic_load_explicit(&pojav_environ->frameTimeCount, memory_order_relaxed);
    atomic_store_explicit(&pojav_environ->frameTimesUs[index % FRAME_TIMES], (uint32_t) us, memory_order_relaxed);
    atomic_store_explicit(&pojav_environ->frameTimeCount, index + 1, memory_order_release);
}

void frameLimitWait(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    int64_t now = ts.tv_sec * 1000000000LL + ts.tv_nsec;
    recordFrame(now);
    recordLoad(now);

    int64_t frame = atomic_load_explicit(&pojav_environ->frameLimitNs, memory_order_relaxed);
    int64_t tick, period;
    bool generating = frameGenPhase(&tick, &period);
    // The rest is generated, so the game does not have to draw more
    int factor = frameGenLeastFactor();
    if (generating && frame < period * factor / 100) frame = period * factor / 100;
    if (frame <= 0) {
        sNext = 0;
        return;
    }

    sNext += frame;
    if (sNext <= now || sNext > now + 2 * frame) {
        // First frame, or the game is slower than the limit: start over instead of catching up
        sNext = now;
        return;
    }
    if (generating) {
        // Slowly towards the middle between two refreshes, where a little jitter does not move a frame to another one.
        // Every second frame is half a refresh away from that at 1.5, so there it is a quarter for all of them
        int64_t grid = factor % 100 == 0 ? period : period / 2, off = (sNext - tick) % grid, most = frame / 50;
        off = (off < 0 ? off + grid : off) - grid / 2;
        sNext -= off > most ? most : off < -most ? -most : off;
    }
    ts.tv_sec = sNext / 1000000000LL;
    ts.tv_nsec = sNext % 1000000000LL;
    while (clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &ts, NULL) != 0);
    sSlept = clockNs(CLOCK_MONOTONIC) - now;
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setFrameLimit(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, jint fps) {
    int64_t frame = fps > 0 ? 1000000000LL / fps : 0;
    atomic_store_explicit(&pojav_environ->frameLimitNs, frame, memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setFrameGen(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, jint mode, jint factor) {
    atomic_store_explicit(&pojav_environ->frameGenFactor, factor, memory_order_relaxed);
    atomic_store_explicit(&pojav_environ->frameGenMode, mode, memory_order_relaxed);
}

JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getFrameGenRate(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz) {
    int64_t tick, period;
    if (frameGenPhase(&tick, &period)) return (jint) ((1000000000LL + period / 2) / period);
    return atomic_load_explicit(&pojav_environ->frameGenState, memory_order_relaxed) < 0 ? -1 : 0;
}

JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getShownFrames(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz) {
    return (jint) atomic_load_explicit(&pojav_environ->shownFrames, memory_order_relaxed);
}

// Copies the times of the latest frames in microseconds, in no particular order. Returns how many
JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getFrameTimes(JNIEnv *env, __attribute__((unused)) jclass clazz, jintArray out) {
    uint32_t recorded = atomic_load_explicit(&pojav_environ->frameTimeCount, memory_order_acquire);
    jint count = (*env)->GetArrayLength(env, out);
    if (count > FRAME_TIMES) count = FRAME_TIMES;
    if (recorded < (uint32_t) count) count = (jint) recorded;
    jint times[FRAME_TIMES];
    for (jint i = 0; i < count; i++) {
        times[i] = (jint) atomic_load_explicit(&pojav_environ->frameTimesUs[(recorded - 1 - i) % FRAME_TIMES], memory_order_relaxed);
    }
    (*env)->SetIntArrayRegion(env, out, 0, count, times);
    return count;
}

JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getRenderThread(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz) {
    return atomic_load_explicit(&pojav_environ->renderThread, memory_order_relaxed);
}

JNIEXPORT jint JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_getRenderLoad(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz) {
    return atomic_load_explicit(&pojav_environ->renderLoad, memory_order_relaxed);
}
