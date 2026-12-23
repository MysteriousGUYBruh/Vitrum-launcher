//
// Frame limiter for every renderer and game version.
//
// Runs right before a frame is presented and sleeps until its slot, so the CPU and GPU idle
// instead of drawing frames nobody asked for. Also keeps the times of the latest frames, which tell
// more about stutter than the number of frames in a second.
//

#include <jni.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <time.h>

#include "environ/environ.h"

static int64_t sNext = 0;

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

    int64_t frame = atomic_load_explicit(&pojav_environ->frameLimitNs, memory_order_relaxed);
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
    ts.tv_sec = sNext / 1000000000LL;
    ts.tv_nsec = sNext % 1000000000LL;
    while (clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &ts, NULL) != 0);
}

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_bridge_ZLBridge_setFrameLimit(__attribute__((unused)) JNIEnv *env, __attribute__((unused)) jclass clazz, jint fps) {
    int64_t frame = fps > 0 ? 1000000000LL / fps : 0;
    atomic_store_explicit(&pojav_environ->frameLimitNs, frame, memory_order_relaxed);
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
