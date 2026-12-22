//
// CPU performance hints (ADPF) for the game's render thread.
//
// The render thread reports how much CPU time each frame really took. The system raises its clocks
// or moves it to a faster core only when that exceeds the frame budget, so a GPU-bound game does
// not waste power on CPU boosts.
//
// The NDK API exists since Android 13 and is resolved at runtime. Without it, or without
// PERF_HINT_TARGET_NS in the environment, perfHintFrame() costs one branch.
//

#include <dlfcn.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>

typedef struct APerformanceHintManager APerformanceHintManager;
typedef struct APerformanceHintSession APerformanceHintSession;

typedef APerformanceHintManager *(*getManager_t)(void);
typedef APerformanceHintSession *(*createSession_t)(APerformanceHintManager *, const int32_t *, size_t, int64_t);
typedef int (*reportActual_t)(APerformanceHintSession *, int64_t);
typedef void (*closeSession_t)(APerformanceHintSession *);

// Everything above this is a loading screen or a stall, not a frame worth boosting for
#define MAX_FRAME_NS 500000000LL

static bool sResolved = false;
static int64_t sTargetNs = 0;
static APerformanceHintManager *sManager = NULL;
static createSession_t sCreateSession = NULL;
static reportActual_t sReportActual = NULL;
static closeSession_t sCloseSession = NULL;

static APerformanceHintSession *sSession = NULL;
static int32_t sThread = 0;
static int64_t sLastCpuNs = 0;

static void resolve(void) {
    sResolved = true;
    const char *target = getenv("PERF_HINT_TARGET_NS");
    if (target == NULL) return;
    int64_t targetNs = strtoll(target, NULL, 10);
    if (targetNs <= 0) return;

    void *android = dlopen("libandroid.so", RTLD_NOW);
    if (android == NULL) return;
    getManager_t getManager = (getManager_t) dlsym(android, "APerformanceHint_getManager");
    sCreateSession = (createSession_t) dlsym(android, "APerformanceHint_createSession");
    sReportActual = (reportActual_t) dlsym(android, "APerformanceHint_reportActualWorkDuration");
    sCloseSession = (closeSession_t) dlsym(android, "APerformanceHint_closeSession");
    if (!getManager || !sCreateSession || !sReportActual || !sCloseSession) {
        printf("PerfHint: not supported by this Android version\n");
        return;
    }
    sManager = getManager();
    if (sManager != NULL) sTargetNs = targetNs;
    else printf("PerfHint: no hint manager on this device\n");
}

// Called by the thread that presents frames, once per frame
void perfHintFrame(void) {
    if (!sResolved) resolve();
    if (sTargetNs == 0) return;

    struct timespec ts;
    if (clock_gettime(CLOCK_THREAD_CPUTIME_ID, &ts) != 0) return;
    int64_t now = ts.tv_sec * 1000000000LL + ts.tv_nsec;

    int32_t thread = gettid();
    if (thread != sThread) {
        // The game moved rendering to another thread
        if (sSession != NULL) sCloseSession(sSession);
        sSession = sCreateSession(sManager, &thread, 1, sTargetNs);
        sThread = thread;
        sLastCpuNs = now;
        printf("PerfHint: session for thread %d %s\n", thread, sSession ? "created" : "refused by the device");
        if (sSession == NULL) sTargetNs = 0;
        return;
    }

    int64_t used = now - sLastCpuNs;
    sLastCpuNs = now;
    if (used > 0 && used < MAX_FRAME_NS) sReportActual(sSession, used);
}
