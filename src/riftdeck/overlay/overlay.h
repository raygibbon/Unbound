/* Engine-independent touchscreen movement state. GPL-3.0-or-later. */
#ifndef RIFT_OVERLAY_H
#define RIFT_OVERLAY_H
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif
enum { RD_OVERLAY_MOVE = 1u, RD_OVERLAY_TURN = 2u, RD_OVERLAY_STRAFE = 4u, RD_OVERLAY_RUN = 8u };
enum { RD_SURFACE_NONE = 0, RD_SURFACE_STICK = 1, RD_SURFACE_AIM = 2 };
enum { RD_MENU_NONE = 0, RD_MENU_DPAD = 1, RD_MENU_CONFIRM = 2, RD_MENU_BACK = 3 };
enum { RD_MENU_NEUTRAL = 0, RD_MENU_UP = 1, RD_MENU_DOWN = 2, RD_MENU_LEFT = 3, RD_MENU_RIGHT = 4 };
typedef enum { RD_CONTEXT_GAMEPLAY, RD_CONTEXT_MENU, RD_CONTEXT_AUTOMAP, RD_CONTEXT_INVENTORY,
    RD_CONTEXT_DIALOGUE, RD_CONTEXT_INTERMISSION, RD_CONTEXT_TEXT, RD_CONTEXT_CONSOLE,
    RD_CONTEXT_EDITOR, RD_CONTEXT_SUSPENDED, RD_CONTEXT_CONTROLLER, RD_CONTEXT_INTRO } RDOverlayContext;
typedef enum { RD_STAGE_LOADING, RD_STAGE_INTRO, RD_STAGE_LEVEL, RD_STAGE_INTERMISSION } RDOverlayStage;
RDOverlayContext rd_overlay_context(RDOverlayStage stage, int menu, int automap, int demo);
typedef struct { float deadzone, move_sensitivity, turn_sensitivity, run_on, run_off; int modern; uint32_t capabilities; } RDOverlayConfig;
typedef struct { float forward, turn, strafe; int running; } RDOverlayMovement;
typedef struct { int running; } RDOverlayState;
typedef struct { unsigned controllers; int active; } RDOverlayControllerState;
typedef struct { int active; int64_t finger; int control; } RDOverlayOwner;
typedef struct { float x, y, radius, scale; } RDOverlayLayout;
typedef struct { float x, y, radius; } RDOverlayCircle;
RDOverlayCircle rd_overlay_centre(RDOverlayLayout layout, float x, float y, float width, float height, float unit);
int rd_overlay_layout_valid(const RDOverlayCircle *circles, int count);
float rd_overlay_fit_unit(const RDOverlayLayout *layouts, int count, float x, float y, float width, float height, float requested);
int rd_overlay_claim(RDOverlayOwner *owner, int64_t finger, int control);
int rd_overlay_is_owner(const RDOverlayOwner *owner, int64_t finger);
int rd_overlay_release(RDOverlayOwner *owner, int64_t finger);
void rd_overlay_reset(RDOverlayState *state);
RDOverlayMovement rd_overlay_move(RDOverlayState *state, const RDOverlayConfig *config, float x, float screen_y, int strafe_modifier);
float rd_overlay_walk_scale(int analog_always_run, int running, float walk_speed, float run_speed);
int rd_overlay_surface(float x, float y, int floating, int stick_held, float aim_start);
int rd_overlay_gameplay_allowed(RDOverlayContext context, int enabled, int visibility, int controllers);
int rd_overlay_controls_visible(RDOverlayContext context, int enabled, int visibility, int controllers);
void rd_overlay_controller_count(RDOverlayControllerState *state, unsigned controllers);
void rd_overlay_controller_activity(RDOverlayControllerState *state);
void rd_overlay_touch_activity(RDOverlayControllerState *state);
int rd_overlay_active_controllers(const RDOverlayControllerState *state);
float rd_overlay_strafe(float x, float centre, float half_width, float deadzone);
int rd_overlay_bar_contains(float x, float y, float centre_x, float centre_y, float radius);
RDOverlayCircle rd_overlay_menu_circle(int control, float width, float height, float x, float y, float scale);
int rd_overlay_menu_hit_layout(float x, float y, const RDOverlayCircle circles[3], const int enabled[3]);
int rd_overlay_menu_direction_circle(float x, float y, RDOverlayCircle circle);
int rd_overlay_menu_hit(float x, float y, float width, float height);
int rd_overlay_menu_direction(float x, float y, float width, float height);
#ifdef __cplusplus
}
#endif
#endif
