/*
** rift_touch.cpp
**
** RiftDeck touchscreen overlay for UZDoom on Android. See rift_touch.h.
**
**---------------------------------------------------------------------------
**
** Copyright 2026 RiftDeck Contributors
**
** SPDX-License-Identifier: GPL-3.0-or-later
**
**---------------------------------------------------------------------------
**
** Independent reimplementation of the touch-control behaviour reviewed in
** the local Wolf3D Revive reference. Wolf3D Revive's control files are
** GPL-2.0-only and are NOT linked or copied here; this file is original
** RiftDeck code licensed GPL-3.0-or-later.
**
** Architecture (adapted from Wolf3D Revive to UZDoom + SDL2):
**
**   * Presentation layer only. No gameplay rule, renderer context, game
**     framebuffer, binding table or original artwork is modified.
**   * Touch is translated into UZDoom's own event_t stream: synthetic
**     EV_KeyDown/EV_KeyUp on the existing KEY_PAD_* keys plus analogue
**     values merged into I_GetAxes (AXIS_CODE_PAD_LTHUMB_*). Everything
**     downstream - key bindings, +actions, menu navigation, mod-specific
**     actions - behaves exactly as it does for a physical controller.
**   * Swipe aiming uses the engine's relative-mouse path (PostMouseMove),
**     which applies the user's m_sensitivity / invertmouse settings.
**   * Rendering uses UZDoom's renderer-agnostic F2DDrawer 2D layer at the
**     twod->End() boundary. No SDL_Renderer is layered over UZDoom's
**     OpenGL / OpenGL ES / Vulkan context. Works on GLES and Vulkan.
**   * SDL2 (not SDL3): SDL_FingerID (Sint64), SDL_FINGERDOWN/UP/MOTION
**     (no SDL_FINGERCANCELED), SDL_CONTROLLER* (not SDL_EVENT_GAMEPAD_*),
**     SDL_TOUCH_MOUSEID synthetic-mouse filtering, no SDL_GetWindowSafeArea,
**     SDL_GetTicks() milliseconds (not SDL_GetTicksNS). SDL2 has no API to
**     inject a virtual controller; physical controllers are observed, not
**     re-read, because UZDoom's own i_joystick.cpp already consumes them.
**
** Coordinates: everything is computed in UZDoom screen pixels (the F2DDrawer
** space). Finger coords (normalized window) -> screen px via
** screen->ScaleCoordsFromWindow, which also removes letterboxing, so the
** overlay scales correctly across resolutions and aspect ratios. Buttons are
** sized as a fraction of the shortest safe-area side, clamped inside the
** safe area, and validated against overlap.
*/

#include "rift_touch.h"
#include "rift_touch_logic.h"
#include "overlay/overlay.h"
#include "rift_input_ownership.h"
#include "physical_mapping.h"

#include <math.h>
#include <string.h>
#include <stdarg.h>
#include <stdio.h>
#ifdef __ANDROID__
#include <android/log.h>
#include <SDL2/SDL_system.h>
#include <jni.h>
#endif

#include "c_buttons.h"
#include "printf.h"
#include "c_cvars.h"
#include "c_dispatch.h"
#include "d_buttons.h"
#include "d_eventbase.h"
#include "i_time.h"
#include "keydef.h"
#include "palentry.h"
#include "v_2ddrawer.h"
#include "v_draw.h"
#include "v_video.h"
#include "texturemanager.h"

EXTERN_CVAR(Bool, cl_run);
EXTERN_CVAR(Bool, cl_analog_run);
extern int forwardmove[2];

namespace
{

// ----------------------------------------------------------------------
// Tunables (UZDoom CVARs, persisted in the normal config; no new gameplay).
// ----------------------------------------------------------------------

CVAR(Bool, touch_enabled, true, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, touch_debug, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
// 0 = automatic, 1 = always, 2 = disable gameplay touch (legacy hidden), 3 = aim only
CVAR(Int, touch_visibility, 0, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Int, touch_skin, 1, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_opacity, 0.35f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_scale, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)       // global size multiplier
CVAR(Float, touch_size, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)        // per-button size multiplier
CVAR(Float, touch_sensitivity, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) // swipe aim sensitivity
CVAR(Float, touch_deadzone, 0.15f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)   // stick radial deadzone 0..0.85
CVAR(Int, touch_move_mode, 0, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) // 0 classic turn, 1 modern strafe
CVAR(Float, touch_turn_speed, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_move_sensitivity, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_run_on, 0.80f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_run_off, 0.72f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, touch_floating, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_aim_vertical, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, touch_aim_invert_vertical, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, touch_aim_start, 0.45f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
// 0 dual analogue, 1 legacy swipe. Launcher migrates existing profiles.
CVAR(Int, touch_aim_scheme, 0, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, touch_swap_strafe_aim, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
// Normalized control centers, persisted by UZDoom and editable in the launcher.
#define TOUCH_POSITION(name, x, y) \
    CVAR(Float, touch_##name##_x, x, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Float, touch_##name##_y, y, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
TOUCH_POSITION(move, .150f, .600f)
TOUCH_POSITION(fire, .880f, .680f)
TOUCH_POSITION(altfire, .960f, .500f)
TOUCH_POSITION(use, .700f, .680f)
TOUCH_POSITION(jump, .880f, .360f)
TOUCH_POSITION(crouch, .780f, .500f)
TOUCH_POSITION(next, .810f, .180f)
TOUCH_POSITION(pause, .960f, .100f)
TOUCH_POSITION(menu, .960f, .230f)
TOUCH_POSITION(strafe, .150f, .370f)
TOUCH_POSITION(camera, .600f, .850f)
TOUCH_POSITION(visibility, .500f, .100f)
#undef TOUCH_POSITION
#define TOUCH_STYLE(name) \
    CVAR(Float, touch_##name##_scale, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Float, touch_##name##_opacity, 1.0f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Bool, touch_##name##_enabled, true, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
TOUCH_STYLE(move) TOUCH_STYLE(fire) TOUCH_STYLE(altfire) TOUCH_STYLE(use)
TOUCH_STYLE(jump) TOUCH_STYLE(crouch) TOUCH_STYLE(next)
TOUCH_STYLE(pause) TOUCH_STYLE(menu) TOUCH_STYLE(strafe)
TOUCH_STYLE(camera) TOUCH_STYLE(visibility)
#undef TOUCH_STYLE


// Menu layouts are independent of the gameplay controls and profile-backed.
CVAR(Float, touch_menu_controls_opacity, .35f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
#define MENU_STYLE(name) \
    CVAR(Float, touch_menuctrl_##name##_x, -1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Float, touch_menuctrl_##name##_y, -1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Float, touch_menuctrl_##name##_scale, 1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Float, touch_menuctrl_##name##_opacity, 1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG) \
    CVAR(Bool, touch_menuctrl_##name##_enabled, true, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
MENU_STYLE(dpad) MENU_STYLE(confirm) MENU_STYLE(back)
#undef MENU_STYLE

// Physical profiles translate source keys into engine-bound gamepad actions.
// Touch continues to emit its own keys, independent of this mapping.
#define PHYSICAL_BIND(context,name,key) CVAR(Int, physical_##context##_##name, key, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
PHYSICAL_BIND(game,fire,KEY_PAD_RTRIGGER) PHYSICAL_BIND(game,altfire,KEY_PAD_LTRIGGER)
PHYSICAL_BIND(game,use,KEY_PAD_A) PHYSICAL_BIND(game,jump,KEY_PAD_Y)
PHYSICAL_BIND(game,crouch,KEY_PAD_B) PHYSICAL_BIND(game,reload,KEY_PAD_X)
PHYSICAL_BIND(game,weapon_prev,KEY_PAD_LSHOULDER) PHYSICAL_BIND(game,weapon_next,KEY_PAD_RSHOULDER)
PHYSICAL_BIND(game,inventory_prev,KEY_PAD_DPAD_LEFT) PHYSICAL_BIND(game,inventory_next,KEY_PAD_DPAD_RIGHT)
PHYSICAL_BIND(game,inventory_use,KEY_PAD_DPAD_DOWN) PHYSICAL_BIND(game,automap,KEY_PAD_BACK)
PHYSICAL_BIND(game,pause,KEY_PAD_GUIDE) PHYSICAL_BIND(game,menu,KEY_PAD_START)
PHYSICAL_BIND(menu,up,KEY_PAD_DPAD_UP) PHYSICAL_BIND(menu,down,KEY_PAD_DPAD_DOWN)
PHYSICAL_BIND(menu,left,KEY_PAD_DPAD_LEFT) PHYSICAL_BIND(menu,right,KEY_PAD_DPAD_RIGHT)
PHYSICAL_BIND(menu,confirm,KEY_PAD_A) PHYSICAL_BIND(menu,back,KEY_PAD_B) PHYSICAL_BIND(menu,pause,KEY_PAD_START)
#undef PHYSICAL_BIND
CVAR(Float, physical_left_deadzone, 0.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, physical_right_deadzone, 0.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, physical_move_sensitivity, 1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, physical_turn_sensitivity, 1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, physical_look_sensitivity, 1.f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, physical_invert_x, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, physical_invert_y, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, physical_swap_sticks, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Bool, physical_custom_trigger, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, physical_trigger_press, .25f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)
CVAR(Float, physical_trigger_release, .18f, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)

// ----------------------------------------------------------------------
// Controls. Stable ids shared by drawing, hit-testing and emission.
// ----------------------------------------------------------------------

enum TouchRole
{
	ROLE_NONE = 0,
	ROLE_MOVE,        // analogue joystick: forward/back + strafe
	ROLE_FIRE,        // +attack
	ROLE_ALTFIRE,     // +altattack
	ROLE_USE,         // +use
	ROLE_JUMP,        // +jump
	ROLE_CROUCH,      // +crouch / toggle
	ROLE_WEAPON_NEXT, // weapnext
	ROLE_PAUSE,       // pause
	ROLE_MENU,        // menu_main
	ROLE_STRAFE,      // independent horizontal analogue strafe bar
	ROLE_CAMERA,      // independent right analogue stick
	ROLE_VISIBILITY,  // show or hide gameplay controls
	ROLE_SWIPE,       // implicit swipe-to-aim surface (never drawn)
	ROLE_MENU_DPAD,
	ROLE_MENU_CONFIRM,
	ROLE_MENU_BACK,
	NUM_ROLES
};

// KEY_PAD_* emitted per control. Every key already has a UZDoom default
// binding (wadsrc/static/engine/commonbinds.txt) and is user/mod re-bindable.
// We inject input; we never hardcode a gameplay action. Unknown/unbound keys
// simply do nothing; mod-specific +actions stay reachable via rebinding.
static const int RoleKey[NUM_ROLES] = {
	0,                  // NONE
	0,                  // MOVE (analogue + digital lstick handled separately)
	KEY_PAD_RTRIGGER,   // FIRE       -> +attack
	KEY_PAD_LTRIGGER,   // ALTFIRE    -> +altattack
	KEY_PAD_A,          // USE        -> +use   (menu: confirm)
	KEY_PAD_Y,          // JUMP       -> +jump
	KEY_PAD_B,          // CROUCH     -> crouch (menu: back)
	0,                  // WEAPON_NEXT invokes weapnext once per touch
	KEY_PAD_GUIDE,      // PAUSE      -> pause
	KEY_PAD_START,      // MENU       -> menu_main
	0,                  // STRAFE analogue
	0,                  // CAMERA analogue
	0,                  // VISIBILITY
	0,                  // SWIPE
	0,                  // menu direction handled separately
	KEY_PAD_A,
	KEY_PAD_B,
};

// Visible controls, in draw order. Geometry is data-driven (screen-relative,
// clamped, non-overlapping) - reproduces Wolf3D Revive's model independently.
struct ControlLayout
{
	float fx, fy;   // centre as a fraction of the safe area, 0..1
	float radius;   // radius factor vs. shortest safe side
	float scale;    // per-control size multiplier
};

// Default landscape arrangement; fractions of the safe area (resolution free).
static const ControlLayout g_layout[NUM_ROLES] = {
	{0,0,0,1},                              // NONE
	{0.150f, 0.600f, 0.125f, 1.0f},         // MOVE
	{0.880f, 0.680f, 0.085f, 1.0f},         // FIRE
	{0.960f, 0.500f, 0.070f, 1.0f},         // ALTFIRE
	{0.700f, 0.680f, 0.070f, 1.0f},         // USE
	{0.880f, 0.360f, 0.062f, 1.0f},         // JUMP
	{0.780f, 0.500f, 0.062f, 1.0f},         // CROUCH
	{0.810f, 0.180f, 0.050f, 1.0f},         // WEAPON_NEXT
	{0.960f, 0.100f, 0.050f, 1.0f},         // PAUSE
	{0.960f, 0.230f, 0.050f, 1.0f},         // MENU
	{0.150f, 0.370f, 0.090f, 1.0f},         // STRAFE
	{0.600f, 0.850f, 0.125f, 1.0f},         // CAMERA
	{0.500f, 0.100f, 0.050f, 1.0f},         // VISIBILITY
	{0,0,0,1},                              // SWIPE
	{0,0,0,1}, {0,0,0,1}, {0,0,0,1},       // dedicated menu controller
};

static ControlLayout ControlForRole(int role)
{
	ControlLayout result = g_layout[role];
	float x = result.fx, y = result.fy, scale = 1.0f;
#define TOUCH_ROLE_POSITION(id, name) case id: x = touch_##name##_x; y = touch_##name##_y; scale = touch_##name##_scale; break;
	switch (role)
	{
		TOUCH_ROLE_POSITION(ROLE_MOVE, move)
		TOUCH_ROLE_POSITION(ROLE_FIRE, fire)
		TOUCH_ROLE_POSITION(ROLE_ALTFIRE, altfire)
		TOUCH_ROLE_POSITION(ROLE_USE, use)
		TOUCH_ROLE_POSITION(ROLE_JUMP, jump)
		TOUCH_ROLE_POSITION(ROLE_CROUCH, crouch)
		TOUCH_ROLE_POSITION(ROLE_WEAPON_NEXT, next)
		TOUCH_ROLE_POSITION(ROLE_PAUSE, pause)
		TOUCH_ROLE_POSITION(ROLE_MENU, menu)
		TOUCH_ROLE_POSITION(ROLE_STRAFE, strafe)
		TOUCH_ROLE_POSITION(ROLE_CAMERA, camera)
		TOUCH_ROLE_POSITION(ROLE_VISIBILITY, visibility)
		default: break;
	}
#undef TOUCH_ROLE_POSITION
	if (isfinite(x)) result.fx = x < 0 ? 0 : x > 1 ? 1 : x;
	if (isfinite(y)) result.fy = y < 0 ? 0 : y > 1 ? 1 : y;
	if (isfinite(scale)) result.scale = scale < 0.5f ? 0.5f : scale > 2.0f ? 2.0f : scale;
	return result;
}

static float ControlOpacity(int role)
{
	float opacity = 1.0f;
#define TOUCH_ROLE_OPACITY(id, name) case id: opacity = touch_##name##_opacity; break;
	switch (role) {
		TOUCH_ROLE_OPACITY(ROLE_MOVE, move) TOUCH_ROLE_OPACITY(ROLE_FIRE, fire)
		TOUCH_ROLE_OPACITY(ROLE_ALTFIRE, altfire) TOUCH_ROLE_OPACITY(ROLE_USE, use)
		TOUCH_ROLE_OPACITY(ROLE_JUMP, jump) TOUCH_ROLE_OPACITY(ROLE_CROUCH, crouch)
		TOUCH_ROLE_OPACITY(ROLE_WEAPON_NEXT, next)
		TOUCH_ROLE_OPACITY(ROLE_PAUSE, pause) TOUCH_ROLE_OPACITY(ROLE_MENU, menu)
		TOUCH_ROLE_OPACITY(ROLE_STRAFE, strafe)
		TOUCH_ROLE_OPACITY(ROLE_CAMERA, camera)
		TOUCH_ROLE_OPACITY(ROLE_VISIBILITY, visibility)
		default: break;
	}
#undef TOUCH_ROLE_OPACITY
	return isfinite(opacity) ? (opacity < 0.05f ? 0.05f : opacity > 1.0f ? 1.0f : opacity) : 1.0f;
}

static bool ControlEnabled(int role)
{
#define TOUCH_ROLE_ENABLED(id, name) case id: return touch_##name##_enabled;
	switch (role) {
		TOUCH_ROLE_ENABLED(ROLE_MOVE, move) TOUCH_ROLE_ENABLED(ROLE_FIRE, fire)
		TOUCH_ROLE_ENABLED(ROLE_ALTFIRE, altfire) TOUCH_ROLE_ENABLED(ROLE_USE, use)
		TOUCH_ROLE_ENABLED(ROLE_JUMP, jump) TOUCH_ROLE_ENABLED(ROLE_CROUCH, crouch)
		TOUCH_ROLE_ENABLED(ROLE_WEAPON_NEXT, next)
		TOUCH_ROLE_ENABLED(ROLE_PAUSE, pause) TOUCH_ROLE_ENABLED(ROLE_MENU, menu)
		TOUCH_ROLE_ENABLED(ROLE_STRAFE, strafe)
		case ROLE_CAMERA: return touch_aim_scheme == 0 && touch_camera_enabled;
		TOUCH_ROLE_ENABLED(ROLE_VISIBILITY, visibility)
		default: return true;
	}
#undef TOUCH_ROLE_ENABLED
}

// ----------------------------------------------------------------------
// Multitouch finger tracking (bounded; Wolf3D Revive ownership semantics).
// ----------------------------------------------------------------------

enum { MAX_FINGERS = 12 };

struct Finger
{
	RDOverlayOwner owner;
	float lastX, lastY;     // screen-space pixels
	float lastNX, lastNY;   // last normalized window coords (swipe deltas)
	float aimRemainderX, aimRemainderY;
	float originX, originY;
};

// menu-mode plain tap (not on a control): forwarded as GUI click
static RiftTouchMenuOwner g_menuTap = {};
static float g_menuTapX = 0.0f, g_menuTapY = 0.0f;

static Finger g_fingers[MAX_FINGERS];

// Physical touch liveness independent of overlay ownership (touch_tracker).
enum { MAX_TRACKED_TOUCH = 16 };
static const uint64_t TOUCH_SETTLE_MS = RIFT_TOUCH_SETTLE_MS; // settle window after last touch
static RiftDeckTouch::FingerID g_tracked[MAX_TRACKED_TOUCH];
static int g_trackedCount = 0;
static uint64_t g_lastTouchMs = 0;

// ----------------------------------------------------------------------
// Window / safe-area geometry (screen-space output). SDL2 has no safe-area
// query; the platform layer passes explicit insets (currently full window).
// ----------------------------------------------------------------------

static int g_winW = 960, g_winH = 540;     // window pixels (SDL)
static int g_safeX = 0, g_safeY = 0;       // safe area in screen pixels
static int g_safeW = 960, g_safeH = 540;
static bool g_hasExplicitSafeArea = false;

static float Clampf(float v, float lo, float hi) { return RiftTouchClampf(v, lo, hi); }

// normalized window coords -> screen pixels (removes letterbox, high-dpi).
static void WindowToScreen(float nx, float ny, float &sx, float &sy)
{
	float px = Clampf(nx, 0.0f, 1.0f) * (float)g_winW;
	float py = Clampf(ny, 0.0f, 1.0f) * (float)g_winH;
	if (screen)
	{
		int16_t ix = (int16_t)px, iy = (int16_t)py;
		screen->ScaleCoordsFromWindow(ix, iy);
		sx = (float)ix; sy = (float)iy;
	}
	else { sx = px; sy = py; }
}

static int ScreenW() { return screen ? screen->GetWidth() : g_winW; }
static int ScreenH() { return screen ? screen->GetHeight() : g_winH; }

// convert a window-pixel rect to screen-pixel rect for safe-area use
static void WindowRectToScreen(int wx, int wy, int ww, int wh, int &sx, int &sy, int &sw, int &sh)
{
	if (screen)
	{
		int16_t x1 = (int16_t)wx, y1 = (int16_t)wy;
		int16_t x2 = (int16_t)(wx + ww), y2 = (int16_t)(wy + wh);
		screen->ScaleCoordsFromWindow(x1, y1);
		screen->ScaleCoordsFromWindow(x2, y2);
		sx = x1; sy = y1; sw = x2 - x1; sh = y2 - y1;
	}
	else { sx = wx; sy = wy; sw = ww; sh = wh; }
}

// ----------------------------------------------------------------------
// Geometry in screen-pixel space. One pure function drives drawing,
// hit-testing and clamping (Wolf3D Revive Unit/Centre model).
// ----------------------------------------------------------------------

// Fall back to the full screen when no explicit safe area was provided,
// so controls are correctly placed from the first frame (not only after
// a resize or first touch).
static void SyncSafeFromScreen()
{
	RiftTouchSyncSafe(&g_safeX, &g_safeY, &g_safeW, &g_safeH,
		g_hasExplicitSafeArea, ScreenW(), ScreenH());
}

static float SafeX() { return (float)g_safeX; }
static float SafeY() { return (float)g_safeY; }
static float SafeW() { SyncSafeFromScreen(); return (float)(g_safeW > 0 ? g_safeW : 1); }
static float SafeH() { SyncSafeFromScreen(); return (float)(g_safeH > 0 ? g_safeH : 1); }

static float Unit()
{
	float w = SafeW(), h = SafeH(), x = SafeX(), y = SafeY();
	float shortest = w < h ? w : h;
	float requested = shortest * Clampf(touch_scale, 0.5f, 2.0f) * Clampf(touch_size, 0.5f, 2.0f);
	static float oldX = -1, oldY = -1, oldW = -1, oldH = -1, oldRequested = -1, fitted = 0;
    static int oldCount = -1;
	static RDOverlayLayout previous[NUM_ROLES] = {};
	RDOverlayLayout layouts[NUM_ROLES]; int n = 0; bool changed = false;
	for (int i = 1; i <= ROLE_CAMERA; ++i)
	{
        if (i == ROLE_CAMERA && touch_aim_scheme != 0) continue;
		ControlLayout L = ControlForRole(i);
		layouts[n] = {L.fx, L.fy, L.radius, L.scale};
		if (layouts[n].x != previous[n].x || layouts[n].y != previous[n].y ||
			layouts[n].radius != previous[n].radius || layouts[n].scale != previous[n].scale) changed = true;
		++n;
	}
	if (changed || n != oldCount || x != oldX || y != oldY || w != oldW || h != oldH || requested != oldRequested)
	{
		fitted = rd_overlay_fit_unit(layouts, n, x, y, w, h, requested);
		for (int i = 0; i < n; ++i) previous[i] = layouts[i];
		oldX = x; oldY = y; oldW = w; oldH = h; oldRequested = requested; oldCount=n;
	}
	return fitted;
}

static void Centre(TouchRole role, float &x, float &y, float &radius)
{
	ControlLayout L = ControlForRole(role);
	RDOverlayLayout layout = { L.fx, L.fy, L.radius, L.scale };
	RDOverlayCircle c = rd_overlay_centre(layout, SafeX(), SafeY(), SafeW(), SafeH(), Unit());
	x = c.x; y = c.y; radius = c.radius;
}

static bool Inside(TouchRole role, float px, float py)
{
	float x, y, r; Centre(role, x, y, r);
	if (role == ROLE_STRAFE) return rd_overlay_bar_contains(px, py, x, y, r) != 0;
	float dx = px - x, dy = py - y;
	return dx * dx + dy * dy <= r * r;
}

// Wolf3D Revive TOUCH_TURN_SEPARATION non-overlap contract (0.5625 of the
// summed radii). Validates shipped defaults; ready for layout editing.
bool LayoutValid()
{
	RDOverlayCircle circles[NUM_ROLES];
	int n = 0;
	for (int i = 1; i <= ROLE_CAMERA; ++i) {
        if(i==ROLE_CAMERA && touch_aim_scheme!=0) continue;
        Centre((TouchRole)i, circles[n].x, circles[n].y, circles[n].radius); ++n;
    }
	return rd_overlay_layout_valid(circles, n) != 0;
}

// ----------------------------------------------------------------------
// Virtual input state -> engine event stream.
// ----------------------------------------------------------------------

static bool g_menuMode = false;
static RDOverlayContext g_context = RD_CONTEXT_SUSPENDED;
static unsigned g_controllerCount = 0;

static float g_cameraX = 0.0f, g_cameraY = 0.0f;
static float g_moveX = 0.0f, g_moveY = 0.0f; // raw stick, screen-Y down
static float g_strafe = 0.0f;
static float g_analogX = 0.0f, g_analogY = 0.0f; // cleaned, forward=+Y
static RDOverlayState g_overlayState = {};
static int g_menuDirectionKey = 0;
static unsigned long long g_traceSequence = 0;
static void TracePrint(const char *format, ...)
{
	va_list args; va_start(args, format);
#ifdef __ANDROID__
	__android_log_vprint(ANDROID_LOG_INFO, "RiftTouch", format, args);
#else
	vfprintf(stderr, format, args);
#endif
	va_end(args);
}
static void Trace(const char *event, int64_t finger, int role, float x, float y)
{
	if (touch_debug) TracePrint("seq=%llu ms=%llu event=%s source=touch finger=%lld context=%d role=%d x=%.4f y=%.4f",
		++g_traceSequence, (unsigned long long)I_msTime(), event, (long long)finger, (int)g_context, role, x, y);
}

// held virtual keys (balanced up/down; release everything on ClearAll)
enum { MAX_HELD = 32 };
static int g_heldKeys[MAX_HELD];
static int g_heldCount = 0;

static bool IsHeld(int key)
{
	for (int i = 0; i < g_heldCount; ++i) if (g_heldKeys[i] == key) return true;
	return false;
}

static RiftInputOwnership g_inputOwners = {};
static RDOverlayControllerState g_controllerActivity = {};
static int ActiveControllers() { return rd_overlay_active_controllers(&g_controllerActivity); }
static void EmitOwnedKey(int64_t source, int key, bool down)
{
	if (key == 0) return;
	int change = RiftInputUpdate(&g_inputOwners, source, key, down);
	if (!change) return;
	event_t ev{};
	ev.type = change > 0 ? EV_KeyDown : EV_KeyUp;
	ev.data1 = (int16_t)key;
	D_PostEvent(&ev);
}
static RiftPhysicalState g_physicalHeld = {};
static int PhysicalTarget(int key)
{
    const int gameSource[]={physical_game_fire,physical_game_altfire,physical_game_use,physical_game_jump,
        physical_game_crouch,physical_game_reload,physical_game_weapon_prev,physical_game_weapon_next,
        physical_game_inventory_prev,physical_game_inventory_next,physical_game_inventory_use,
        physical_game_automap,physical_game_pause,physical_game_menu};
    const int gameTarget[]={KEY_PAD_RTRIGGER,KEY_PAD_LTRIGGER,KEY_PAD_A,KEY_PAD_Y,KEY_PAD_B,KEY_PAD_X,
        KEY_PAD_LSHOULDER,KEY_PAD_RSHOULDER,KEY_PAD_DPAD_LEFT,KEY_PAD_DPAD_RIGHT,KEY_PAD_DPAD_DOWN,
        KEY_PAD_BACK,KEY_PAD_GUIDE,KEY_PAD_START};
    const int menuSource[]={physical_menu_up,physical_menu_down,physical_menu_left,physical_menu_right,
        physical_menu_confirm,physical_menu_back,physical_menu_pause};
    const int menuTarget[]={KEY_PAD_DPAD_UP,KEY_PAD_DPAD_DOWN,KEY_PAD_DPAD_LEFT,KEY_PAD_DPAD_RIGHT,
        KEY_PAD_A,KEY_PAD_B,KEY_PAD_START};
    const int *source,*target;unsigned count;
    if(g_context==RD_CONTEXT_GAMEPLAY) { source=gameSource;target=gameTarget;count=sizeof(gameTarget)/sizeof(gameTarget[0]); }
    else if(g_context==RD_CONTEXT_MENU || g_context==RD_CONTEXT_INTERMISSION) { source=menuSource;target=menuTarget;count=sizeof(menuTarget)/sizeof(menuTarget[0]); }
    else return key;
    return RiftPhysicalMap(key,source,target,count);
}
static void ReleasePhysicalForContext()
{
    for(int i=0;i<g_physicalHeld.count;i++) {
        RiftPhysicalHeld &held=g_physicalHeld.held[i];
        if(held.target) EmitOwnedKey((int64_t)(uint32_t)held.instance+1,held.target,false);
        held.target=0; // A held source must be released before the next context can use it.
    }
}
static void EmitKey(int key, bool down) { EmitOwnedKey(-1, key, down); }

static void SetKey(int key, bool down)
{
	if (key == 0) return;
	if (IsHeld(key) == down) return;
	if (down)
	{
		if (g_heldCount >= MAX_HELD) return;
		g_heldKeys[g_heldCount++] = key;
	}
	else
	{
		for (int i = 0; i < g_heldCount; ++i)
			if (g_heldKeys[i] == key) { g_heldKeys[i] = g_heldKeys[--g_heldCount]; break; }
	}
	EmitKey(key, down);
	if (touch_debug) TracePrint("seq=%llu ms=%llu event=key source=touch key=%d state=%s context=%d", ++g_traceSequence,
		(unsigned long long)I_msTime(), key, down ? "down" : "up", (int)g_context);
}

static const float STICK_DIGITAL = 0.5f; // digital threshold, like a physical pad

static bool RoleHeld(TouchRole role)
{
	for (int i = 0; i < MAX_FINGERS; ++i)
		if (g_fingers[i].owner.active && g_fingers[i].owner.control == role) return true;
	return false;
}

static void ApplyStick(); // fwd

// Recompute analogue movement from all fingers owning ROLE_MOVE; use the
// finger with the largest displacement so lifting another cannot strand
// movement (Wolf3D Revive Recompute).
static void RecomputeMove()
{
	g_moveX = g_moveY = 0.0f;
	Finger *best = nullptr; float bestLen = -1.0f; float bx = 0, by = 0, br = 1;
	for (int i = 0; i < MAX_FINGERS; ++i)
	{
		Finger &f = g_fingers[i];
		if (!f.owner.active || f.owner.control != ROLE_MOVE) continue;
		float cx, cy, r; Centre(ROLE_MOVE, cx, cy, r);
		if (touch_floating && !g_menuMode) { cx = f.originX; cy = f.originY; }
		float dx = (f.lastX - cx) / (r > 1.0f ? r : 1.0f);
		float dy = (f.lastY - cy) / (r > 1.0f ? r : 1.0f);
		float len = sqrtf(dx * dx + dy * dy);
		if (len > bestLen) { bestLen = len; best = &f; bx = cx; by = cy; br = r; }
	}
	if (best)
	{
		float dx = (best->lastX - bx) / (br > 1.0f ? br : 1.0f);
		float dy = (best->lastY - by) / (br > 1.0f ? br : 1.0f);
		float len = sqrtf(dx * dx + dy * dy);
		if (len > 1.0f) { dx /= len; dy /= len; }
		g_moveX = dx; g_moveY = dy;
	}
	ApplyStick();
}

static void RecomputeCamera()
{
    g_cameraX = g_cameraY = 0.0f;
    for (int i = 0; i < MAX_FINGERS; ++i) {
        Finger &f = g_fingers[i];
        if (!f.owner.active || f.owner.control != ROLE_CAMERA) continue;
        float cx,cy,r; Centre(ROLE_CAMERA,cx,cy,r);
        float x=(f.lastX-cx)/(r>1.f?r:1.f),y=(f.lastY-cy)/(r>1.f?r:1.f);
        float length=sqrtf(x*x+y*y);
        if(length>1.f) { x/=length;y/=length; }
        g_cameraX=x;g_cameraY=y;break;
    }
}

static void RecomputeStrafe()
{
	g_strafe = 0.0f;
	float cx, cy, r; Centre(ROLE_STRAFE, cx, cy, r);
	for (int i = 0; i < MAX_FINGERS; ++i)
		if (g_fingers[i].owner.active && g_fingers[i].owner.control == ROLE_STRAFE)
		{
			float value = rd_overlay_strafe(g_fingers[i].lastX, cx, r, touch_deadzone);
			if (fabsf(value) > fabsf(g_strafe)) g_strafe = value;
		}
}

static RDOverlayCircle MenuCircle(int index)
{
    float x[] = {touch_menuctrl_dpad_x,touch_menuctrl_confirm_x,touch_menuctrl_back_x};
    float y[] = {touch_menuctrl_dpad_y,touch_menuctrl_confirm_y,touch_menuctrl_back_y};
    float size[] = {touch_menuctrl_dpad_scale,touch_menuctrl_confirm_scale,touch_menuctrl_back_scale};
    return rd_overlay_menu_circle(index,ScreenW(),ScreenH(),x[index],y[index],size[index]);
}
static bool MenuEnabled(int index)
{
    bool enabled[] = {touch_menuctrl_dpad_enabled,touch_menuctrl_confirm_enabled,touch_menuctrl_back_enabled};
    return enabled[index];
}
static bool MenuRecoveryNeeded() { return !MenuEnabled(0) || !MenuEnabled(1) || !MenuEnabled(2); }
static float MenuOpacity(int index)
{
    float alpha[] = {touch_menuctrl_dpad_opacity,touch_menuctrl_confirm_opacity,touch_menuctrl_back_opacity};
    return Clampf(touch_menu_controls_opacity,.05f,1.f)*Clampf(alpha[index],.05f,1.f);
}
static void RecomputeMenuDirection()
{
	int direction = RD_MENU_NEUTRAL;
	for (int i = 0; i < MAX_FINGERS; ++i)
		if (g_fingers[i].owner.active && g_fingers[i].owner.control == ROLE_MENU_DPAD)
		{
			direction = rd_overlay_menu_direction_circle(g_fingers[i].lastX, g_fingers[i].lastY, MenuCircle(0));
			break;
		}
	int key = direction == RD_MENU_UP ? KEY_PAD_DPAD_UP : direction == RD_MENU_DOWN ? KEY_PAD_DPAD_DOWN :
		direction == RD_MENU_LEFT ? KEY_PAD_DPAD_LEFT : direction == RD_MENU_RIGHT ? KEY_PAD_DPAD_RIGHT : 0;
	if (key == g_menuDirectionKey) return;
	if (g_menuDirectionKey) SetKey(g_menuDirectionKey, false);
	g_menuDirectionKey = key;
	if (g_menuDirectionKey) SetKey(g_menuDirectionKey, true);
}

// Emit lstick digital + remember analogue for AddAxes. Screen-Y grows
// downward; forward is up -> forward-positive +Y. In menu mode emit DPad
// only (UZDoom menus accept DPad + LStick; avoid double navigation).
static void ApplyStick()
{
	if (g_menuMode)
	{
		bool up = g_moveY <= -STICK_DIGITAL, down = g_moveY >= STICK_DIGITAL;
		bool left = g_moveX <= -STICK_DIGITAL, right = g_moveX >= STICK_DIGITAL;
		SetKey(KEY_PAD_DPAD_UP, up && !down);
		SetKey(KEY_PAD_DPAD_DOWN, down && !up);
		SetKey(KEY_PAD_DPAD_LEFT, left && !right);
		SetKey(KEY_PAD_DPAD_RIGHT, right && !left);
		SetKey(KEY_PAD_LTHUMB_UP, false);   SetKey(KEY_PAD_LTHUMB_DOWN, false);
		SetKey(KEY_PAD_LTHUMB_LEFT, false); SetKey(KEY_PAD_LTHUMB_RIGHT, false);
		g_analogX = g_analogY = 0.0f;
		return;
	}

	// radial deadzone + live-range rescale (Wolf3D Revive StickTurnRate model).
	RiftTouchStick stick = RiftTouchStickClean(g_moveX, g_moveY,
		Clampf(touch_deadzone, 0.0f, 0.85f), STICK_DIGITAL);
	float fwd = stick.fwd, side = stick.side;

	g_analogX = side; g_analogY = fwd;

	// Gameplay movement is analog only. Digital edges are for menu navigation;
	// emitting them here as well can duplicate movement or stick when modes change.
	SetKey(KEY_PAD_LTHUMB_UP, false); SetKey(KEY_PAD_LTHUMB_DOWN, false);
	SetKey(KEY_PAD_LTHUMB_LEFT, false); SetKey(KEY_PAD_LTHUMB_RIGHT, false);
}

// ----------------------------------------------------------------------
// Finger routing. Ownership fixed at press time; crossing another control
// cannot retarget (Wolf3D Revive Pick/Find).
// ----------------------------------------------------------------------

static TouchRole Pick(float px, float py)
{
	static const TouchRole order[] = {
		ROLE_FIRE, ROLE_ALTFIRE, ROLE_USE, ROLE_JUMP, ROLE_CROUCH,
		ROLE_WEAPON_NEXT, ROLE_PAUSE, ROLE_MENU, ROLE_STRAFE, ROLE_CAMERA, ROLE_MOVE
	};
	for (unsigned i = 0; i < sizeof(order) / sizeof(order[0]); ++i)
		if (ControlEnabled(order[i]) && Inside(order[i], px, py)) return order[i];
	return ROLE_NONE;
}

static Finger *FindFinger(RiftDeckTouch::FingerID id)
{
	for (int i = 0; i < MAX_FINGERS; ++i)
		if (rd_overlay_is_owner(&g_fingers[i].owner, id)) return &g_fingers[i];
	return nullptr;
}

static int FindTracked(RiftDeckTouch::FingerID id)
{
	for (int i = 0; i < g_trackedCount; ++i) if (g_tracked[i] == id) return i;
	return -1;
}

// ----------------------------------------------------------------------
// Swipe-to-aim. Normalized finger deltas -> engine relative mouse movement;
// resolution independent. Horizontal + vertical. Engine applies m_sensitivity
// + invertmouse. Disabled in menus (Wolf3D Revive clears turn in menu mode).
// ----------------------------------------------------------------------

static const float AIM_REFERENCE = RIFT_TOUCH_AIM_REFERENCE; // Wolf3D Revive TOUCH_REFERENCE_WIDTH

static void SwipeAim(Finger &finger, float dnx, float dny)
{
	if (g_menuMode) return;
	float sens = Clampf(touch_sensitivity, 0.05f, 8.0f);
	float dx = dnx * AIM_REFERENCE * sens;
	float dy = dny * AIM_REFERENCE * sens * RiftTouchVerticalScale(touch_aim_vertical) * (touch_aim_invert_vertical ? -1.0f : 1.0f);
	int ix = RiftTouchAimDelta(dx, &finger.aimRemainderX);
	int iy = RiftTouchAimDelta(dy, &finger.aimRemainderY);
	if (ix || iy) PostMouseMove(ix, iy);
}

} // namespace

// ======================================================================
// Public API
// ======================================================================

namespace RiftDeckTouch
{

void TraceSDLEvent(const char *kind, int64_t device, FingerID id, float nx, float ny)
{
	if (touch_debug) TracePrint("seq=%llu ms=%llu source=SDL2 event=%s device=%lld finger=%lld context=%d nx=%.4f ny=%.4f window_x=%.1f window_y=%.1f",
		++g_traceSequence, (unsigned long long)I_msTime(), kind, (long long)device, (long long)id, (int)g_context, nx, ny, nx*g_winW, ny*g_winH);
}

void SetWindowSize(int width, int height)
{
	// A resize invalidates window-relative insets; a repeated finger-down with
	// unchanged dimensions must not discard a platform-provided safe area.
	if ((width > 0 && width != g_winW) || (height > 0 && height != g_winH))
		g_hasExplicitSafeArea = false;
	if (width > 0) g_winW = width;
	if (height > 0) g_winH = height;
	SyncSafeFromScreen();
}

void SetSafeArea(int x, int y, int width, int height)
{
	// input is window pixels; store in screen pixels
	int sx, sy, sw, sh;
	WindowRectToScreen(x, y, width, height, sx, sy, sw, sh);
	if (sw > 0 && sh > 0)
	{
		g_safeX = sx; g_safeY = sy; g_safeW = sw; g_safeH = sh;
		g_hasExplicitSafeArea = true;
	}
}

void SetControllerCount(unsigned count)
{
	if (g_controllerCount == count) return;
	bool was = Visible();
	bool lostLastController = g_controllerCount > 0 && count == 0;
	g_controllerCount = count;
	rd_overlay_controller_count(&g_controllerActivity, count);
	if (lostLastController && touch_visibility == 2 && !ControlEnabled(ROLE_VISIBILITY))
		touch_visibility = 1; // Restore access if the hidden toggle cannot be used.
	if (was != Visible()) ClearAll(); // automatic hide / restore
}

unsigned ControllerCount() { return g_controllerCount; }
int PhysicalTrigger(float value,int held,int original)
{
    return physical_custom_trigger ? RiftPhysicalTrigger(value,held,physical_trigger_press,physical_trigger_release) : original;
}

void TransformPhysicalAxes(float axes[NUM_AXIS_CODES])
{
    if(!physical_swap_sticks && !physical_invert_x && !physical_invert_y &&
       physical_left_deadzone==0.f && physical_right_deadzone==0.f &&
       physical_move_sensitivity==1.f && physical_turn_sensitivity==1.f && physical_look_sensitivity==1.f) return;
    const int pos[]={AXIS_CODE_PAD_LTHUMB_RIGHT,AXIS_CODE_PAD_LTHUMB_DOWN,AXIS_CODE_PAD_RTHUMB_RIGHT,AXIS_CODE_PAD_RTHUMB_DOWN};
    const int neg[]={AXIS_CODE_PAD_LTHUMB_LEFT,AXIS_CODE_PAD_LTHUMB_UP,AXIS_CODE_PAD_RTHUMB_LEFT,AXIS_CODE_PAD_RTHUMB_UP};
    float v[4]; for(int i=0;i<4;i++) v[i]=axes[pos[i]]-axes[neg[i]];
    if(physical_swap_sticks) { float x=v[0],y=v[1];v[0]=v[2];v[1]=v[3];v[2]=x;v[3]=y; }
    v[0]=RiftPhysicalAxis(v[0],physical_left_deadzone,physical_move_sensitivity,0);
    v[1]=RiftPhysicalAxis(v[1],physical_left_deadzone,physical_move_sensitivity,0);
    v[2]=RiftPhysicalAxis(v[2],physical_right_deadzone,physical_turn_sensitivity,physical_invert_x);
    v[3]=RiftPhysicalAxis(v[3],physical_right_deadzone,physical_look_sensitivity,physical_invert_y);
    for(int i=0;i<4;i++) { axes[pos[i]]=v[i]>0?v[i]:0;axes[neg[i]]=v[i]<0?-v[i]:0; }
}


void ControllerKey(int instance, int key, bool down)
{
	if (down && g_context == RD_CONTEXT_GAMEPLAY)
	{
		bool was = Visible();
		rd_overlay_controller_activity(&g_controllerActivity);
		if (was != Visible()) ClearAll();
	}
	if (touch_debug) TracePrint("seq=%llu ms=%llu event=key source=controller instance=%d key=%d state=%s context=%d", ++g_traceSequence,
		(unsigned long long)I_msTime(), instance, key, down ? "down" : "up", (int)g_context);
    int target=down ? RiftPhysicalPress(&g_physicalHeld,instance,key,PhysicalTarget(key))
                    : RiftPhysicalRelease(&g_physicalHeld,instance,key);
    if(target) EmitOwnedKey((int64_t)(uint32_t)instance+1,target,down);

}

void ReleaseController(int instance)
{
    RiftPhysicalForget(&g_physicalHeld,instance);
	int64_t source = (int64_t)(uint32_t)instance + 1;
	for (int i = g_inputOwners.count - 1; i >= 0; --i)
		if (g_inputOwners.owners[i].source == source)
			EmitOwnedKey(source, g_inputOwners.owners[i].key, false);
}

void ReleaseControllers()
{
    g_physicalHeld.count=0;
	for (int i = g_inputOwners.count - 1; i >= 0; --i)
		if (g_inputOwners.owners[i].source != -1)
			EmitOwnedKey(g_inputOwners.owners[i].source, g_inputOwners.owners[i].key, false);
}

void FingerDown(FingerID id, float nx, float ny)
{
	Trace("down", id, 0, nx, ny);
	if (g_context == RD_CONTEXT_INTRO && nx >= 0 && nx <= 1 && ny >= 0 && ny <= 1)
	{
		// A balanced confirmation tap skips intro/title screens without leaving
		// a held fire or movement key when the engine changes state.
		SetKey(KEY_ENTER, true); SetKey(KEY_ENTER, false);
		return;
	}
	bool menu = g_context == RD_CONTEXT_MENU || g_context == RD_CONTEXT_INTERMISSION;
	if (!menu && g_context == RD_CONTEXT_GAMEPLAY && touch_enabled && ControlEnabled(ROLE_VISIBILITY) &&
		nx >= 0 && nx <= 1 && ny >= 0 && ny <= 1)
	{
		float px, py; WindowToScreen(nx, ny, px, py);
		if (Inside(ROLE_VISIBILITY, px, py))
		{
			touch_visibility = Visible() ? 2 : 1;
			ClearAll();
			return;
		}
	}
	if (!menu && g_context == RD_CONTEXT_GAMEPLAY && nx >= 0 && nx <= 1 && ny >= 0 && ny <= 1)
		rd_overlay_touch_activity(&g_controllerActivity);
	if (!menu && !rd_overlay_gameplay_allowed(g_context, touch_enabled, touch_visibility, ActiveControllers())) return;
	// physical liveness for synthetic-mouse suppression (touch_tracker)
	if (FindTracked(id) < 0 && g_trackedCount < MAX_TRACKED_TOUCH) g_tracked[g_trackedCount++] = id;
	g_lastTouchMs = I_msTime();

	if (nx < 0.0f || nx > 1.0f || ny < 0.0f || ny > 1.0f) return;
	if (FindFinger(id) || (g_menuTap.active && g_menuTap.id == id)) { Trace("duplicate-down", id, 0, nx, ny); return; }

	float px, py; WindowToScreen(nx, ny, px, py);
	if (menu)
	{
        if (MenuRecoveryNeeded()) {
            float r=(ScreenW()<ScreenH()?ScreenW():ScreenH())*.04f;
            float dx=px-r*1.3f,dy=py-r*1.3f;
            if(dx*dx+dy*dy<=r*r) {
                touch_menuctrl_dpad_enabled=true; touch_menuctrl_confirm_enabled=true; touch_menuctrl_back_enabled=true;
                return;
            }
        }
		RDOverlayCircle circles[3] = {MenuCircle(0),MenuCircle(1),MenuCircle(2)};
		int enabled[3] = {MenuEnabled(0),MenuEnabled(1),MenuEnabled(2)};
		int hit = rd_overlay_menu_hit_layout(px, py, circles, enabled);
		TouchRole menuRole = hit == RD_MENU_DPAD ? ROLE_MENU_DPAD : hit == RD_MENU_CONFIRM ? ROLE_MENU_CONFIRM : hit == RD_MENU_BACK ? ROLE_MENU_BACK : ROLE_NONE;
		if (menuRole != ROLE_NONE)
		{
			if (menuRole == ROLE_MENU_DPAD && RoleHeld(ROLE_MENU_DPAD)) return;
			for (int i = 0; i < MAX_FINGERS; ++i)
				if (rd_overlay_claim(&g_fingers[i].owner, id, menuRole))
				{
					g_fingers[i].lastX = px; g_fingers[i].lastY = py;
					Trace("claim", id, menuRole, nx, ny);
					if (menuRole == ROLE_MENU_DPAD) RecomputeMenuDirection();
					else SetKey(RoleKey[menuRole], true);
					return;
				}
			return;
		}
		if (!RiftTouchMenuBegin(&g_menuTap, id)) return;
		Trace("claim-direct-menu", id, 0, nx, ny);
		g_menuTapX = px; g_menuTapY = py;
		event_t ev{}; ev.type = EV_GUI_Event; ev.subtype = EV_GUI_LButtonDown;
		ev.data1 = (int16_t)px; ev.data2 = (int16_t)py;
		D_PostEvent(&ev);
		return;
	}
	TouchRole role = Visible() ? Pick(px, py) : ROLE_NONE;
	int surface = !g_menuMode && role == ROLE_NONE ? rd_overlay_surface(nx, ny, touch_floating && ControlEnabled(ROLE_MOVE), RoleHeld(ROLE_MOVE), touch_aim_start) : RD_SURFACE_NONE;
	if (surface == RD_SURFACE_STICK) role = ROLE_MOVE;
	if ((role == ROLE_MOVE || role == ROLE_CAMERA) && RoleHeld(role)) return;
	if (role == ROLE_NONE)
	{
		if (surface != RD_SURFACE_AIM || touch_aim_scheme == 0) return;
		role = ROLE_SWIPE; // unoccupied right-side aim surface
	}

	for (int i = 0; i < MAX_FINGERS; ++i)
		if (rd_overlay_claim(&g_fingers[i].owner, id, role))
		{
			Trace("claim", id, role, nx, ny);
			g_fingers[i].lastX = px; g_fingers[i].lastY = py;
			g_fingers[i].originX = px; g_fingers[i].originY = py;
			g_fingers[i].lastNX = nx; g_fingers[i].lastNY = ny;
			g_fingers[i].aimRemainderX = g_fingers[i].aimRemainderY = 0.0f;

			int key = RoleKey[role];
			if (role == ROLE_WEAPON_NEXT) AddCommandString("weapnext");
			if (key) SetKey(key, true);
			if (role == ROLE_MOVE) RecomputeMove();
			if (role == ROLE_CAMERA) RecomputeCamera();
			if (role == ROLE_STRAFE) RecomputeStrafe();
			return;
		}
}

void FingerMotion(FingerID id, float nx, float ny)
{
	Trace("move", id, 0, nx, ny);
	if (FindTracked(id) >= 0) g_lastTouchMs = I_msTime();

	if (nx < 0.0f || nx > 1.0f || ny < 0.0f || ny > 1.0f) return;
	if (g_menuTap.active && g_menuTap.id == id)
	{
		float px, py; WindowToScreen(nx, ny, px, py);
		g_menuTapX = px; g_menuTapY = py;
		event_t ev{}; ev.type = EV_GUI_Event; ev.subtype = EV_GUI_MouseMove;
		ev.data1 = (int16_t)px; ev.data2 = (int16_t)py;
		D_PostEvent(&ev); return;
	}

	Finger *f = FindFinger(id);
	if (!f) return;

	float px, py; WindowToScreen(nx, ny, px, py);

	if (f->owner.control == ROLE_SWIPE)
	{
		float dnx = nx - f->lastNX;
		float dny = ny - f->lastNY;
		SwipeAim(*f, dnx, dny);
	}

	f->lastX = px; f->lastY = py;
	f->lastNX = nx; f->lastNY = ny;
	if (f->owner.control == ROLE_MOVE) RecomputeMove();
	if (f->owner.control == ROLE_CAMERA) RecomputeCamera();
	if (f->owner.control == ROLE_STRAFE) RecomputeStrafe();
	if (f->owner.control == ROLE_MENU_DPAD) RecomputeMenuDirection();
}

void FingerUp(FingerID id, bool cancelled)
{
	Trace(cancelled ? "cancel" : "up", id, 0, 0, 0);
	int t = FindTracked(id);
	if (t >= 0)
	{
		g_tracked[t] = g_tracked[--g_trackedCount];
		if (g_trackedCount <= 0) { g_trackedCount = 0; g_lastTouchMs = I_msTime(); }
	}

	(void)cancelled; // SDL2 has no FINGER_CANCELED; any release releases

	// finish a pending menu tap
	if (RiftTouchMenuEnd(&g_menuTap, id))
	{
		event_t ev{}; ev.type = EV_GUI_Event; ev.subtype = EV_GUI_LButtonUp;
		ev.data1 = (int16_t)g_menuTapX; ev.data2 = (int16_t)g_menuTapY;
		D_PostEvent(&ev);
	}

	Finger *f = FindFinger(id);
	if (!f) return;
	TouchRole role = (TouchRole)f->owner.control;
	rd_overlay_release(&f->owner, id);

	if (RoleKey[role] && !RoleHeld(role)) SetKey(RoleKey[role], false);
	if (role == ROLE_MOVE) RecomputeMove();
	if (role == ROLE_CAMERA) RecomputeCamera();
	if (role == ROLE_STRAFE) RecomputeStrafe();
	if (role == ROLE_MENU_DPAD) RecomputeMenuDirection();
}

bool FingerHeld(FingerID id) { return FindFinger(id) != nullptr; }

bool TouchSuppressed()
{
	if (g_trackedCount > 0) return true;
	return g_lastTouchMs != 0 && (I_msTime() - g_lastTouchMs) < TOUCH_SETTLE_MS;
}

void ClearAll()
{
	Trace("clear-all", 0, 0, 0, 0);
	// Release every held virtual key so nothing is stuck after pause/resume,
	// focus loss, controller changes, or lifecycle transitions.
	for (int i = g_heldCount - 1; i >= 0; --i) EmitKey(g_heldKeys[i], false);
	g_heldCount = 0;
	memset(g_fingers, 0, sizeof(g_fingers));
	g_trackedCount = 0; g_lastTouchMs = 0;
	if (RiftTouchMenuCancel(&g_menuTap))
	{
		event_t ev{}; ev.type = EV_GUI_Event; ev.subtype = EV_GUI_LButtonUp;
		// A cancellation must not activate the menu item under the old finger.
		ev.data1 = -1; ev.data2 = -1;
		D_PostEvent(&ev);
	}
	g_cameraX = g_cameraY = 0.0f; g_moveX = g_moveY = g_strafe = 0.0f; g_analogX = g_analogY = 0.0f; g_menuDirectionKey = 0;
	rd_overlay_reset(&g_overlayState);
#ifndef __ANDROID__
	buttonMap.ResetButtonStates();
#endif
}

void Pump()
{
	static bool previousControls = false, previousGameplay = false;
    static int previousScheme = -1;
    static int previousSwap = -1;
    if (previousScheme != -1 && previousScheme != (int)touch_aim_scheme) ClearAll();
    if (previousSwap != -1 && previousSwap != (int)touch_swap_strafe_aim) ClearAll();
    previousScheme = touch_aim_scheme;
    previousSwap = touch_swap_strafe_aim;
	bool controls = Visible();
	bool gameplay = rd_overlay_gameplay_allowed(g_context, touch_enabled, touch_visibility, ActiveControllers()) != 0;
	if (g_context == RD_CONTEXT_GAMEPLAY && ((previousControls && !controls) || (previousGameplay && !gameplay))) ClearAll();
	previousControls = controls; previousGameplay = gameplay;
	for (int i = 0; i < MAX_FINGERS; ++i)
		if (g_fingers[i].owner.active && !ControlEnabled(g_fingers[i].owner.control))
			FingerUp(g_fingers[i].owner.finger, true);
	if (!touch_enabled || !Visible())
	{
		g_analogX = g_analogY = 0.0f;
		rd_overlay_reset(&g_overlayState);
		SetKey(KEY_PAD_LTHUMB_UP, false);   SetKey(KEY_PAD_LTHUMB_DOWN, false);
		SetKey(KEY_PAD_LTHUMB_LEFT, false); SetKey(KEY_PAD_LTHUMB_RIGHT, false);
	}
	// movement is recomputed on finger change; nothing per-frame otherwise
}

void AddAxes(float *axes)
{
	if (!axes || !rd_overlay_gameplay_allowed(g_context, touch_enabled, touch_visibility, ActiveControllers())) return;
	// Classic uses the normal right-stick yaw bindings; modern uses the left
	// stick strafe bindings. Polling every tic keeps a stationary hold active.
	RDOverlayConfig config = {Clampf(touch_deadzone, 0.0f, 0.85f), Clampf(touch_move_sensitivity, 0.05f, 4.0f),
		Clampf(touch_turn_speed, 0.05f, 4.0f), touch_run_on, touch_run_off, touch_aim_scheme == 0 || touch_move_mode == 1,
		RD_OVERLAY_MOVE | RD_OVERLAY_TURN | RD_OVERLAY_STRAFE | RD_OVERLAY_RUN};
	RDOverlayMovement movement = rd_overlay_move(&g_overlayState, &config, g_moveX, g_moveY, 0);
	bool running = (buttonMap.ButtonDown(Button_Speed) ^ (int)cl_run) || movement.running;
	movement.forward *= rd_overlay_walk_scale(cl_analog_run, running, (float)forwardmove[0], (float)forwardmove[1]);
	bool strafe = touch_aim_scheme == 0 || touch_move_mode == 1;
	bool swap = touch_swap_strafe_aim && touch_aim_scheme == 0;
	float horizontal = strafe ? movement.strafe : movement.turn;
	if (swap) {
		/* Swap only horizontal functions between the two touch joysticks.
		   Forward/back stays on left stick; vertical aim stays on right stick.
		   Left stick horizontal becomes aim/yaw; right stick horizontal becomes
		   strafe. Sensitivities follow the function, not the physical stick. */
		RiftTouchStick moveStick = RiftTouchStickClean(g_moveX, g_moveY, Clampf(touch_deadzone, 0.0f, 0.85f), STICK_DIGITAL);
		float yaw = Clampf(moveStick.side * Clampf(touch_turn_speed, 0.05f, 4.f), -1.f, 1.f);
		RiftTouchStick camera = RiftTouchStickClean(g_cameraX, g_cameraY, Clampf(touch_deadzone, 0.0f, 0.85f), STICK_DIGITAL);
		float strafeAxis = Clampf(camera.side * Clampf(touch_move_sensitivity, 0.05f, 4.0f), -1.0f, 1.0f);
		axes[AXIS_CODE_PAD_LTHUMB_RIGHT] += strafeAxis > 0.0f ? strafeAxis : 0.0f;
		axes[AXIS_CODE_PAD_LTHUMB_LEFT] += strafeAxis < 0.0f ? -strafeAxis : 0.0f;
		axes[AXIS_CODE_PAD_RTHUMB_RIGHT] += yaw > 0.f ? yaw : 0.f;
		axes[AXIS_CODE_PAD_RTHUMB_LEFT] += yaw < 0.f ? -yaw : 0.f;
		float pitch = Clampf(-camera.fwd * RiftTouchVerticalScale(touch_aim_vertical) * (touch_aim_invert_vertical ? -1.f : 1.f), -1.f, 1.f);
		axes[AXIS_CODE_PAD_RTHUMB_DOWN] += pitch > 0.f ? pitch : 0.f;
		axes[AXIS_CODE_PAD_RTHUMB_UP] += pitch < 0.f ? -pitch : 0.f;
	} else {
		int right = strafe ? AXIS_CODE_PAD_LTHUMB_RIGHT : AXIS_CODE_PAD_RTHUMB_RIGHT;
		int left = strafe ? AXIS_CODE_PAD_LTHUMB_LEFT : AXIS_CODE_PAD_RTHUMB_LEFT;
		axes[right] += horizontal > 0.0f ? horizontal : 0.0f;
		axes[left] += horizontal < 0.0f ? -horizontal : 0.0f;
		if (touch_aim_scheme == 0) {
			RiftTouchStick camera = RiftTouchStickClean(g_cameraX, g_cameraY, Clampf(touch_deadzone, 0.0f, 0.85f), STICK_DIGITAL);
			float yaw = Clampf(camera.side * Clampf(touch_turn_speed, 0.05f, 4.f), -1.f, 1.f);
			float pitch = Clampf(-camera.fwd * RiftTouchVerticalScale(touch_aim_vertical) * (touch_aim_invert_vertical ? -1.f : 1.f), -1.f, 1.f);
			axes[AXIS_CODE_PAD_RTHUMB_RIGHT] += yaw > 0.f ? yaw : 0.f;
			axes[AXIS_CODE_PAD_RTHUMB_LEFT] += yaw < 0.f ? -yaw : 0.f;
			axes[AXIS_CODE_PAD_RTHUMB_DOWN] += pitch > 0.f ? pitch : 0.f;
			axes[AXIS_CODE_PAD_RTHUMB_UP] += pitch < 0.f ? -pitch : 0.f;
		}
	}
	axes[AXIS_CODE_PAD_LTHUMB_RIGHT] += g_strafe > 0.0f ? g_strafe : 0.0f;
	axes[AXIS_CODE_PAD_LTHUMB_LEFT] += g_strafe < 0.0f ? -g_strafe : 0.0f;
	axes[AXIS_CODE_PAD_LTHUMB_DOWN]  += movement.forward < 0.0f ? -movement.forward : 0.0f;
	axes[AXIS_CODE_PAD_LTHUMB_UP]    += movement.forward > 0.0f ? movement.forward : 0.0f;
}

bool Running() { return touch_enabled && Visible() && !g_menuMode && g_overlayState.running; }

bool Visible()
{
	return rd_overlay_controls_visible(g_context, touch_enabled, touch_visibility, ActiveControllers()) != 0;
}

void SetMenuMode(bool menu)
{
	SetContext(menu ? RD_CONTEXT_MENU : RD_CONTEXT_GAMEPLAY);
}

void SetContext(RDOverlayContext context)
{
	if (g_context == context) return;
    ReleasePhysicalForContext();
	ClearAll();
	g_context = context;
	g_menuMode = context != RD_CONTEXT_GAMEPLAY;
}

bool MenuMode() { return g_menuMode; }

// ----------------------------------------------------------------------
// Rendering: transparent 2D primitives into UZDoom's F2DDrawer.
// Renderer-agnostic (OpenGL / OpenGL ES / Vulkan / software); no SDL_Renderer.
// ----------------------------------------------------------------------

static PalEntry OverlayColor(float press, bool faint, int rgb, uint8_t &alphaOut, float base)
{
	uint8_t a = (uint8_t)(Clampf(base, 0.0f, 1.0f) * 255.0f + 0.5f);
	a = (uint8_t)(a + (255 - a) * (2.0f / 3.0f) * Clampf(press, 0.0f, 1.0f));
	if (faint) a = (uint8_t)(a * 3 / 4);
	alphaOut = a;
	return PalEntry(((uint32_t)a << 24) | (uint32_t)rgb);
}

static void AddCircleOutline(F2DDrawer *d, float cx, float cy, float r, uint32_t color, uint8_t alpha)
{
	if (r <= 1.0f) return;
	const int SEG = 64;
	DVector2 prev;
	for (int i = 0; i <= SEG; ++i)
	{
		float ang = 6.28318530718f * (float)i / (float)SEG;
		DVector2 cur(cx + cosf(ang) * r, cy + sinf(ang) * r);
		if (i > 0) d->AddThickLine(prev, cur, 1.5, color, alpha);
		prev = cur;
	}
}

static void AddFilledCircle(F2DDrawer *d, float cx, float cy, float r, uint32_t color, uint8_t alpha)
{
	if (r <= 1.0f) return;
	const int STRIPS = 32;
	for (int i = 0; i < STRIPS; ++i)
	{
		float y0 = -r + 2.0f * r * (float)i / (float)STRIPS;
		float y1 = -r + 2.0f * r * (float)(i + 1) / (float)STRIPS;
		float mid = (y0 + y1) * 0.5f;
		float half = sqrtf(r * r - mid * mid);
		if (half <= 0.0f) continue;
		int w = (int)(half * 2.0f + 0.5f); if (w < 1) w = 1;
		int h = (int)(y1 - y0 + 0.5f); if (h < 1) h = 1;
		d->AddColorOnlyQuad((int)(cx - half), (int)(cy + y0), w, h,
			PalEntry(((uint32_t)alpha << 24) | (color & 0xffffffu)), nullptr);
	}
}

static void AddLineC(F2DDrawer *d, float x1, float y1, float x2, float y2, uint32_t color, uint8_t alpha)
{
	d->AddThickLine(DVector2(x1, y1), DVector2(x2, y2), 1.7, color, alpha);
}

static const int FG_RGB = 0xE1EBF0;   // light stroke
static const int FILL_RGB = 0x181E24;  // translucent charcoal

static void DrawControl(F2DDrawer *d, TouchRole role, float opacity, float press, float dt)
{
	float cx, cy, r; Centre(role, cx, cy, r);
	if (role == ROLE_MOVE && touch_floating && !g_menuMode)
		for (int i = 0; i < MAX_FINGERS; ++i) if (g_fingers[i].owner.active && g_fingers[i].owner.control == ROLE_MOVE)
		{ cx = g_fingers[i].originX; cy = g_fingers[i].originY; break; }

	uint8_t aStroke, aFill;
	int accent = (role == ROLE_MOVE || role == ROLE_CAMERA) ? 0xA5D3EF : role == ROLE_FIRE ? 0xEAA4A4 :
		(role == ROLE_WEAPON_NEXT) ? 0xE8CC9C : FG_RGB;
	if (touch_skin == 1) accent = FG_RGB;
	PalEntry stroke = OverlayColor(press, false, accent, aStroke, opacity);
	PalEntry fill = OverlayColor(press, true, FILL_RGB, aFill, opacity);
	uint32_t sc = stroke; uint8_t sa = aStroke;

	if (role == ROLE_STRAFE)
	{
		float h = r * .32f, end = r - h;
		AddFilledCircle(d, cx - end, cy, h, fill, aFill);
		AddFilledCircle(d, cx + end, cy, h, fill, aFill);
		d->AddColorOnlyQuad((int)(cx - end), (int)(cy - h), (int)(2 * end), (int)(2 * h), fill, nullptr);
		AddLineC(d, cx - end, cy - h, cx + end, cy - h, sc, sa);
		AddLineC(d, cx - end, cy + h, cx + end, cy + h, sc, sa);
		for (int i = 0; i < 16; ++i)
		{
			float a = -1.5707963f + i * 3.1415926f / 16, b = -1.5707963f + (i + 1) * 3.1415926f / 16;
			AddLineC(d, cx + end + cosf(a)*h, cy + sinf(a)*h, cx + end + cosf(b)*h, cy + sinf(b)*h, sc, sa);
			AddLineC(d, cx - end - cosf(a)*h, cy + sinf(a)*h, cx - end - cosf(b)*h, cy + sinf(b)*h, sc, sa);
		}
		AddLineC(d, cx - .72f*r, cy, cx - .52f*r, cy - .16f*r, sc, sa);
		AddLineC(d, cx - .72f*r, cy, cx - .52f*r, cy + .16f*r, sc, sa);
		AddLineC(d, cx + .72f*r, cy, cx + .52f*r, cy - .16f*r, sc, sa);
		AddLineC(d, cx + .72f*r, cy, cx + .52f*r, cy + .16f*r, sc, sa);
		AddLineC(d, cx - .4f*r, cy, cx + .4f*r, cy, sc, sa);
		AddFilledCircle(d, cx + g_strafe*.4f*r, cy, h*.22f, sc, sa);
		return;
	}
	if ((touch_skin != 1 && role != ROLE_VISIBILITY) || role == ROLE_MOVE || role == ROLE_CAMERA) AddFilledCircle(d, cx, cy, r, fill, aFill);
	AddCircleOutline(d, cx, cy, r, sc, sa);
	if ((touch_skin == 1 && role != ROLE_MOVE && role != ROLE_CAMERA) || role == ROLE_VISIBILITY || role == ROLE_WEAPON_NEXT)
	{
		int icon = role == ROLE_FIRE ? 0 : role == ROLE_ALTFIRE ? 1 : role == ROLE_USE ? 2 :
			role == ROLE_JUMP ? 4 : role == ROLE_CROUCH ? 5 : role == ROLE_WEAPON_NEXT ? 20 : role == ROLE_PAUSE ? 11 : role == ROLE_MENU ? 12 :
			role == ROLE_VISIBILITY ? (Visible() ? 18 : 17) : -1;
		FGameTexture *atlas = TexMan.GetGameTextureByName("rdtabler");
		if (icon >= 0 && atlas)
		{
			float size = r * 1.1f;
			DrawTexture(d, atlas, cx - size * .5f, cy - size * .5f,
				DTA_DestWidthF, (double)size, DTA_DestHeightF, (double)size,
				DTA_SrcX, (double)((icon % 5) * 96), DTA_SrcY, (double)((icon / 5) * 96),
				DTA_SrcWidth, 96.0, DTA_SrcHeight, 96.0, DTA_Alpha, (double)sa / 255.0,
				DTA_BilinearFilter, true, TAG_DONE);
			return;
		}
	}

	switch (role)
	{
	case ROLE_CAMERA:
	{
        AddFilledCircle(d,cx+g_cameraX*r*.55f,cy+g_cameraY*r*.55f,r*.24f,fill,aFill);
        AddCircleOutline(d,cx+g_cameraX*r*.55f,cy+g_cameraY*r*.55f,r*.24f,sc,sa);
        break;
    }
	case ROLE_MOVE:
	{
		static float visualX = 0, visualY = 0;
		float blend = 1.0f - expf(-18.0f * dt);
		visualX += (g_moveX - visualX) * blend;
		visualY += (g_moveY - visualY) * blend;
		float tx = cx + visualX * r * 0.55f;
		float ty = cy + visualY * r * 0.55f;
		AddFilledCircle(d, tx, ty, r * 0.24f, fill, aFill);
		AddCircleOutline(d, tx, ty, r * 0.24f, sc, sa);
		break;
	}
	case ROLE_FIRE:
		AddLineC(d, cx - 0.52f*r, cy, cx - 0.20f*r, cy, sc, sa);
		AddLineC(d, cx + 0.20f*r, cy, cx + 0.52f*r, cy, sc, sa);
		AddLineC(d, cx, cy - 0.52f*r, cx, cy - 0.20f*r, sc, sa);
		AddLineC(d, cx, cy + 0.20f*r, cx, cy + 0.52f*r, sc, sa);
		AddCircleOutline(d, cx, cy, r * 0.14f, sc, sa);
		break;
	case ROLE_ALTFIRE:
		AddLineC(d, cx, cy - 0.34f*r, cx + 0.34f*r, cy, sc, sa);
		AddLineC(d, cx + 0.34f*r, cy, cx, cy + 0.34f*r, sc, sa);
		AddLineC(d, cx, cy + 0.34f*r, cx - 0.34f*r, cy, sc, sa);
		AddLineC(d, cx - 0.34f*r, cy, cx, cy - 0.34f*r, sc, sa);
		break;
	case ROLE_USE:
		AddLineC(d, cx - 0.42f*r, cy - 0.52f*r, cx + 0.42f*r, cy - 0.52f*r, sc, sa);
		AddLineC(d, cx + 0.42f*r, cy - 0.52f*r, cx + 0.42f*r, cy + 0.52f*r, sc, sa);
		AddLineC(d, cx + 0.42f*r, cy + 0.52f*r, cx - 0.42f*r, cy + 0.52f*r, sc, sa);
		AddLineC(d, cx - 0.42f*r, cy + 0.52f*r, cx - 0.42f*r, cy - 0.52f*r, sc, sa);
		AddLineC(d, cx + 0.45f*0.42f*r, cy, cx + 0.75f*0.42f*r, cy, sc, sa);
		break;
	case ROLE_JUMP:
		AddLineC(d, cx - 0.34f*r, cy + 0.20f*r, cx, cy - 0.24f*r, sc, sa);
		AddLineC(d, cx, cy - 0.24f*r, cx + 0.34f*r, cy + 0.20f*r, sc, sa);
		break;
	case ROLE_CROUCH:
		AddLineC(d, cx - 0.34f*r, cy - 0.20f*r, cx, cy + 0.24f*r, sc, sa);
		AddLineC(d, cx, cy + 0.24f*r, cx + 0.34f*r, cy - 0.20f*r, sc, sa);
		break;
	case ROLE_WEAPON_NEXT:
		for (int i = -1; i <= 1; ++i)
		{
			float x = cx + i * .32f * r;
			AddLineC(d, x - .12f*r, cy + .35f*r, x - .12f*r, cy - .20f*r, sc, sa);
			AddLineC(d, x - .12f*r, cy - .20f*r, x, cy - .40f*r, sc, sa);
			AddLineC(d, x, cy - .40f*r, x + .12f*r, cy - .20f*r, sc, sa);
			AddLineC(d, x + .12f*r, cy - .20f*r, x + .12f*r, cy + .35f*r, sc, sa);
			AddLineC(d, x - .12f*r, cy + .35f*r, x + .12f*r, cy + .35f*r, sc, sa);
		}
		break;
	case ROLE_PAUSE:
		AddLineC(d, cx - 0.14f*r, cy - 0.40f*r, cx - 0.14f*r, cy + 0.40f*r, sc, sa);
		AddLineC(d, cx + 0.14f*r, cy - 0.40f*r, cx + 0.14f*r, cy + 0.40f*r, sc, sa);
		break;
	case ROLE_MENU:
		AddLineC(d, cx - 0.35f*r, cy - 0.26f*r, cx + 0.35f*r, cy - 0.26f*r, sc, sa);
		AddLineC(d, cx - 0.35f*r, cy, cx + 0.35f*r, cy, sc, sa);
		AddLineC(d, cx - 0.35f*r, cy + 0.26f*r, cx + 0.35f*r, cy + 0.26f*r, sc, sa);
		break;
	case ROLE_STRAFE:
		AddLineC(d, cx - 0.45f*r, cy, cx + 0.45f*r, cy, sc, sa);
		AddLineC(d, cx - 0.45f*r, cy, cx - 0.20f*r, cy - 0.25f*r, sc, sa);
		AddLineC(d, cx - 0.45f*r, cy, cx - 0.20f*r, cy + 0.25f*r, sc, sa);
		AddLineC(d, cx + 0.45f*r, cy, cx + 0.20f*r, cy - 0.25f*r, sc, sa);
		AddLineC(d, cx + 0.45f*r, cy, cx + 0.20f*r, cy + 0.25f*r, sc, sa);
		break;
	default: break;
	}
}

void Draw(F2DDrawer *drawer)
{
	if (!drawer) return;
	if (g_context == RD_CONTEXT_MENU || g_context == RD_CONTEXT_INTERMISSION)
	{
        if (MenuRecoveryNeeded()) {
            float r=(ScreenW()<ScreenH()?ScreenW():ScreenH())*.04f,x=r*1.3f,y=r*1.3f;
            uint8_t a=180; PalEntry fill=PalEntry(((uint32_t)(a*3/4)<<24)|FILL_RGB);
            AddFilledCircle(drawer,x,y,r,fill,a*3/4); AddCircleOutline(drawer,x,y,r,FG_RGB,a);
            AddLineC(drawer,x-r*.5f,y,x+r*.5f,y,FG_RGB,a); AddLineC(drawer,x,y-r*.5f,x,y+r*.5f,FG_RGB,a);
        }
        for (int i=0;i<3;i++) {
            if (!MenuEnabled(i)) continue;
            RDOverlayCircle c=MenuCircle(i); float x=c.x,y=c.y,r=c.radius;
            uint8_t alpha=(uint8_t)(MenuOpacity(i)*255.f);
            PalEntry fill=PalEntry(((uint32_t)(alpha*3/4)<<24)|FILL_RGB);
            AddFilledCircle(drawer,x,y,r,fill,alpha*3/4);
            AddCircleOutline(drawer,x,y,r,i==1?0xA8DBB0:FG_RGB,alpha);
            if(i==0) {
                AddLineC(drawer,x,y-r*.68f,x-r*.2f,y-r*.43f,FG_RGB,alpha); AddLineC(drawer,x,y-r*.68f,x+r*.2f,y-r*.43f,FG_RGB,alpha);
                AddLineC(drawer,x,y+r*.68f,x-r*.2f,y+r*.43f,FG_RGB,alpha); AddLineC(drawer,x,y+r*.68f,x+r*.2f,y+r*.43f,FG_RGB,alpha);
                AddLineC(drawer,x-r*.68f,y,x-r*.43f,y-r*.2f,FG_RGB,alpha); AddLineC(drawer,x-r*.68f,y,x-r*.43f,y+r*.2f,FG_RGB,alpha);
                AddLineC(drawer,x+r*.68f,y,x+r*.43f,y-r*.2f,FG_RGB,alpha); AddLineC(drawer,x+r*.68f,y,x+r*.43f,y+r*.2f,FG_RGB,alpha);
            } else if(i==1) {
                AddLineC(drawer,x-r*.32f/.7f,y,x-r*.08f/.7f,y+r*.22f/.7f,FG_RGB,alpha);
                AddLineC(drawer,x-r*.08f/.7f,y+r*.22f/.7f,x+r*.34f/.7f,y-r*.25f/.7f,FG_RGB,alpha);
            } else {
                AddLineC(drawer,x-r*.25f/.6f,y,x+r*.25f/.6f,y,FG_RGB,alpha);
                AddLineC(drawer,x-r*.25f/.6f,y,x,y-r*.22f/.6f,FG_RGB,alpha);
                AddLineC(drawer,x-r*.25f/.6f,y,x,y+r*.22f/.6f,FG_RGB,alpha);
            }
        }
		return;
	}
	if (!touch_enabled || g_context != RD_CONTEXT_GAMEPLAY) return;
	bool visible = Visible();

	float opacity = Clampf(touch_opacity, 0.0f, 1.0f);
	static float press[NUM_ROLES] = {};
	static uint64_t previous = 0;
	uint64_t now = I_msTime();
	float dt = previous && now >= previous ? Clampf((float)(now - previous) / 1000.0f, 0.0f, 0.1f) : 0.016f;
	previous = now;
	float blend = 1.0f - expf(-12.0f * dt);
	for (int role = 1; role <= ROLE_VISIBILITY; ++role)
	{
		if (!visible && role != ROLE_VISIBILITY) { press[role] = 0.0f; continue; }
		if (!ControlEnabled(role)) { press[role] = 0.0f; continue; }
		float target = RoleHeld((TouchRole)role) ? 1.0f : 0.0f;
		press[role] += (target - press[role]) * blend;
		DrawControl(drawer, (TouchRole)role, opacity * ControlOpacity(role), press[role], dt);
	}
}

} // namespace RiftDeckTouch

// Optional controller or keyboard binding: bind <key> rift_toggle_overlay.
// No controller button is reserved by default.
EXTERN_CVAR(Int, unbound_aim_mode)
EXTERN_CVAR(Float, unbound_freelook_autoaim)
void RiftDeckTouch::SaveAimSettings(int mode, float autoaim, bool modeChanged, bool autoaimChanged, bool notify)
{
#ifdef __ANDROID__
    JNIEnv *env = static_cast<JNIEnv *>(SDL_AndroidGetJNIEnv());
    jobject activity = env ? static_cast<jobject>(SDL_AndroidGetActivity()) : nullptr;
    if (!activity) return;
    jclass cls = env->GetObjectClass(activity);
    jmethodID method = cls ? env->GetMethodID(cls, "saveQuickAimSettings", "(IFZZZ)V") : nullptr;
    if (method) env->CallVoidMethod(activity, method, mode, autoaim, modeChanged ? JNI_TRUE : JNI_FALSE, autoaimChanged ? JNI_TRUE : JNI_FALSE, notify ? JNI_TRUE : JNI_FALSE);
    if (env->ExceptionCheck()) { env->ExceptionDescribe(); env->ExceptionClear(); }
    if (cls) env->DeleteLocalRef(cls);
    env->DeleteLocalRef(activity);
#else
    (void)mode; (void)autoaim; (void)modeChanged; (void)autoaimChanged; (void)notify;
#endif
}
CCMD(unbound_quick_save_aim)
{
    RiftDeckTouch::SaveAimSettings(int(unbound_aim_mode), float(unbound_freelook_autoaim), true, true, true);
}

CCMD(unbound_quick_save_touch)
{
#ifdef __ANDROID__
	JNIEnv *env = static_cast<JNIEnv *>(SDL_AndroidGetJNIEnv());
	jobject activity = env ? static_cast<jobject>(SDL_AndroidGetActivity()) : nullptr;
	if (!activity) return;
	jclass cls = env->GetObjectClass(activity);
	jmethodID method = cls ? env->GetMethodID(cls, "saveQuickTouchSettings", "(FFF)V") : nullptr;
	if (method) env->CallVoidMethod(activity, method, float(touch_opacity), float(touch_size), float(touch_sensitivity));
	if (env->ExceptionCheck()) { env->ExceptionDescribe(); env->ExceptionClear(); }
	if (cls) env->DeleteLocalRef(cls);
	env->DeleteLocalRef(activity);
#else
	Printf("Touch settings are saved from the Android launcher.\n");
#endif
}

CCMD(rift_toggle_overlay)
{
	touch_visibility = RiftDeckTouch::Visible() ? 2 : 1;
	RiftDeckTouch::ClearAll();
}
