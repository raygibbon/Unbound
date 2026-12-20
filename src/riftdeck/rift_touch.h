/*
** rift_touch.h
**
** RiftDeck touchscreen overlay for UZDoom on Android.
**
**---------------------------------------------------------------------------
**
** Copyright 2026 RiftDeck Contributors
**
** SPDX-License-Identifier: GPL-3.0-or-later
**
**---------------------------------------------------------------------------
**
** Independently implemented. The behavioural model (transparent on-screen
** controls, virtual movement joystick, swipe aiming, multitouch, controller
** detection with automatic overlay hiding, input release on focus loss) was
** reviewed against the local Wolf3D Revive reference; no source code was
** copied. Wolf3D Revive's control files are GPL-2.0-only, which cannot be
** incorporated into this GPL-3.0-or-later engine; this module is an
** independent reimplementation.
**
** Nothing here modifies gameplay. Touch is translated into the same
** event_t stream and analogue axis values a physical controller produces,
** so UZDoom's normal key bindings (+forward, +attack, +altattack, +use,
** +jump, +crouch, slotN, weapnext/weapprev, pause, +user1..4, +reload,
** +zoom, mod-added +actions, ...) apply unchanged.
*/

#pragma once

#include <stdint.h>
#include "overlay/overlay.h"

class F2DDrawer;

namespace RiftDeckTouch
{

// Opaque stable id for one physical finger. SDL2 SDL_FingerID is a Sint64;
// SDL3 uses uint64. Keep the interface version-agnostic.
typedef int64_t FingerID;

// Window size in pixels for coordinate scaling. Finger positions are
// normalized 0..1 in window space, exactly as SDL delivers them.
void SetWindowSize(int width, int height);

// Safe area inside the window in pixels. SDL2 has no safe-area query
// (SDL_GetWindowSafeArea is SDL3-only); callers pass the full window.
// Kept explicit so an Android notch/inset source can be wired later.
void SetSafeArea(int x, int y, int width, int height);

// SDL2 physical controller tracking for automatic overlay hiding.
// `count` is the number of connected game controllers.
void SetControllerCount(unsigned count);
unsigned ControllerCount();
// Adjust physical axes before touch axes are merged.
void TransformPhysicalAxes(float *axes);
int PhysicalTrigger(float value,int held,int original);
// Aggregate physical and touch ownership before emitting shared key edges.
void ControllerKey(int instance, int key, bool down);
void ReleaseController(int instance);
void ReleaseControllers();

// SDL2 has no SDL_FINGERCANCELED (SDL3-only); a cancelled flag is accepted
// for symmetry and treated as release. Finger coordinates are normalized.
void FingerDown(FingerID id, float nx, float ny);
void TraceSDLEvent(const char *kind, int64_t device, FingerID id, float nx, float ny);
void FingerMotion(FingerID id, float nx, float ny);
void FingerUp(FingerID id, bool cancelled);
bool FingerHeld(FingerID id);

// Physical touch liveness, independent of control ownership. SDL2 can
// synthesise mouse events from touches (SDL_TOUCH_MOUSEID); the platform
// layer uses this to suppress synthetic mouse input.
bool TouchSuppressed();

// Release every held virtual input and clear transient state. Called on
// focus loss, app background, controller changes, menu transitions, etc.
void ClearAll();

// Once per frame, after the SDL event pump: publish virtual analogue axes
// and digital edges to the engine. Keep SDL2/3 differences out of here.
void Pump();

// Feed touch analogue movement into UZDoom's I_GetAxes (NUM_AXIS_CODES).
// `axes` is the engine's float array; touch adds to it without overwriting
// physical controller values.
void AddAxes(float *axes);
bool Running();
// Persist an explicit gameplay aiming change to the active Android profile.
void SaveAimSettings(int mode, float autoaim, bool modeChanged, bool autoaimChanged, bool notify);

// Whether the overlay should currently be drawn.
bool Visible();

// Renderer-agnostic drawing. Adds transparent 2D commands to UZDoom's
// F2DDrawer; works identically on OpenGL, OpenGL ES and Vulkan because it
// never touches SDL_Renderer or a backend-specific context. Called at the
// 2D flush boundary, before twod->End().
void Draw(F2DDrawer *drawer);

// Menu mode (menu open / GUI capture): joystick drives menu navigation,
// no gameplay leakage, fire=confirm, use=back, menu=pause...
void SetMenuMode(bool menu);
void SetContext(RDOverlayContext context);
bool MenuMode();

} // namespace RiftDeckTouch
