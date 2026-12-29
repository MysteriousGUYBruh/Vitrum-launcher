#ifndef ZL_FRAME_GEN_H
#define ZL_FRAME_GEN_H

#include <EGL/egl.h>
#include <stdbool.h>
#include <stdint.h>

typedef struct {
    EGLDisplay display;
    EGLConfig config;
    EGLSurface window;
    EGLContext game;
    // Of the renderer, so that a wrapper around EGL knows what is current and can finish its frame
    EGLBoolean (*makeCurrent)(EGLDisplay dpy, EGLSurface draw, EGLSurface read, EGLContext ctx);
    EGLBoolean (*swapBuffers)(EGLDisplay dpy, EGLSurface draw);
    EGLBoolean (*querySurface)(EGLDisplay dpy, EGLSurface surface, EGLint attribute, EGLint *value);
} frame_gen_target_t;

// While it runs: takes the frame that the game has just drawn. False if it cannot go on like that, because
// the window or the settings have changed. Then it has to be stopped, and this one frame is lost
bool frameGenSwap(const frame_gen_target_t *target);

// Takes over the window if the player wants it. To be called after a frame was presented the usual way
void frameGenStart(const frame_gen_target_t *target);

bool frameGenIsRunning(void);

// Gives the window back to the thread that draws. To be called by that thread
void frameGenStop(void);

// Pictures for 100 frames if the game is as fast as it is allowed to be
int frameGenLeastFactor(void);

// When the screen shows its next pictures, for the frame limiter. False while nothing is generated
bool frameGenPhase(int64_t *tick, int64_t *period);

#endif
