#include "overlay.h"
#include <assert.h>
#include <math.h>
#include <stdio.h>
int main(void) {
    assert(rd_overlay_context(RD_STAGE_LOADING, 1, 0, 0) == RD_CONTEXT_SUSPENDED);
    assert(rd_overlay_context(RD_STAGE_INTRO, 0, 0, 0) == RD_CONTEXT_INTRO);
    assert(rd_overlay_context(RD_STAGE_INTRO, 1, 0, 0) == RD_CONTEXT_MENU);
    assert(rd_overlay_context(RD_STAGE_LEVEL, 0, 0, 1) == RD_CONTEXT_INTRO);
    assert(rd_overlay_context(RD_STAGE_LEVEL, 0, 0, 0) == RD_CONTEXT_GAMEPLAY);
    assert(rd_overlay_context(RD_STAGE_LEVEL, 1, 0, 0) == RD_CONTEXT_MENU);
    assert(rd_overlay_context(RD_STAGE_LEVEL, 0, 1, 0) == RD_CONTEXT_AUTOMAP);
    assert(rd_overlay_context(RD_STAGE_INTERMISSION, 0, 0, 0) == RD_CONTEXT_INTERMISSION);
    RDOverlayOwner owner = {0};
    assert(rd_overlay_claim(&owner, 10, 3));
    assert(!rd_overlay_claim(&owner, 11, 4));
    assert(!rd_overlay_release(&owner, 11));
    assert(rd_overlay_is_owner(&owner, 10));
    assert(rd_overlay_release(&owner, 10));
    assert(!rd_overlay_is_owner(&owner, 10));
    assert(rd_overlay_surface(0.2f, 0.7f, 1, 0, 0.45f) == RD_SURFACE_STICK);
    assert(rd_overlay_surface(0.2f, 0.7f, 1, 1, 0.45f) == RD_SURFACE_NONE);
    assert(rd_overlay_surface(0.7f, 0.7f, 1, 1, 0.45f) == RD_SURFACE_AIM);
    assert(rd_overlay_surface(0.2f, 0.7f, 0, 0, 0.45f) == RD_SURFACE_NONE);
    assert(rd_overlay_gameplay_allowed(RD_CONTEXT_GAMEPLAY, 1, 1, 0));
    assert(!rd_overlay_gameplay_allowed(RD_CONTEXT_MENU, 1, 1, 0));
    assert(!rd_overlay_gameplay_allowed(RD_CONTEXT_AUTOMAP, 1, 1, 0));
    assert(!rd_overlay_gameplay_allowed(RD_CONTEXT_EDITOR, 1, 1, 0));
    assert(!rd_overlay_gameplay_allowed(RD_CONTEXT_SUSPENDED, 1, 1, 0));
    assert(!rd_overlay_gameplay_allowed(RD_CONTEXT_GAMEPLAY, 1, 0, 1));
    assert(!rd_overlay_gameplay_allowed(RD_CONTEXT_GAMEPLAY, 1, 2, 0));
    assert(rd_overlay_gameplay_allowed(RD_CONTEXT_GAMEPLAY, 1, 3, 0));
    assert(!rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 3, 0));
    RDOverlayControllerState controllers = {0};
    rd_overlay_controller_count(&controllers, 2);
    assert(!rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 0, rd_overlay_active_controllers(&controllers)));
    rd_overlay_controller_activity(&controllers);
    assert(!rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 0, rd_overlay_active_controllers(&controllers)));
    assert(rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 1, rd_overlay_active_controllers(&controllers)));
    rd_overlay_controller_count(&controllers, 1);
    assert(!rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 0, rd_overlay_active_controllers(&controllers)));
    rd_overlay_touch_activity(&controllers);
    assert(!rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 0, rd_overlay_active_controllers(&controllers)));
    rd_overlay_controller_activity(&controllers);
    rd_overlay_controller_count(&controllers, 0);
    assert(rd_overlay_controls_visible(RD_CONTEXT_GAMEPLAY, 1, 0, rd_overlay_active_controllers(&controllers)));
    assert(rd_overlay_strafe(0, 100, 100, .15f) == -1.0f);
    assert(rd_overlay_strafe(200, 100, 100, .15f) == 1.0f);
    assert(rd_overlay_strafe(100, 100, 100, .15f) == 0.0f);
    assert(rd_overlay_strafe(110, 100, 100, .15f) == 0.0f);
    assert(rd_overlay_bar_contains(100, 100, 100, 100, 40));
    assert(rd_overlay_bar_contains(65, 100, 100, 100, 40));
    assert(!rd_overlay_bar_contains(100, 120, 100, 100, 40));
    assert(rd_overlay_menu_hit(77.76f, 402.24f, 800, 480) == RD_MENU_DPAD);
    assert(rd_overlay_menu_direction(77.76f, 372.24f, 800, 480) == RD_MENU_UP);
    assert(rd_overlay_menu_direction(107.76f, 402.24f, 800, 480) == RD_MENU_RIGHT);
    assert(rd_overlay_menu_direction(77.76f, 402.24f, 800, 480) == RD_MENU_NEUTRAL);
    assert(rd_overlay_menu_hit(730.88f, 408.0f, 800, 480) == RD_MENU_CONFIRM);
    assert(rd_overlay_menu_hit(638.72f, 408.0f, 800, 480) == RD_MENU_BACK);
    assert(rd_overlay_menu_hit(400, 200, 800, 480) == RD_MENU_NONE);
    /* Menu geometry and enabled state are profile driven without changing defaults. */
    RDOverlayCircle menu[3]={rd_overlay_menu_circle(0,800,480,.30f,.45f,1.5f),
        rd_overlay_menu_circle(1,800,480,.80f,.60f,.5f),rd_overlay_menu_circle(2,800,480,-1,-1,1)};
    int menu_enabled[3]={1,0,1};
    assert(fabsf(menu[0].x-240)<.001f && fabsf(menu[0].y-216)<.001f);
    assert(fabsf(menu[0].radius-86.4f)<.001f);
    assert(rd_overlay_menu_hit_layout(240,216,menu,menu_enabled)==RD_MENU_DPAD);
    assert(rd_overlay_menu_direction_circle(240,180,menu[0])==RD_MENU_UP);
    assert(rd_overlay_menu_hit_layout(640,288,menu,menu_enabled)==RD_MENU_NONE);
    menu_enabled[1]=1;assert(rd_overlay_menu_hit_layout(640,288,menu,menu_enabled)==RD_MENU_CONFIRM);
    menu_enabled[0]=0;assert(rd_overlay_menu_hit_layout(240,216,menu,menu_enabled)==RD_MENU_NONE);
    /* Replay duplicate downs, foreign releases, reuse, and cancellation. */
    RDOverlayOwner fingers[8] = {{0}};
    for (int pass = 0; pass < 256; ++pass) {
        for (int i = 0; i < 8; ++i) {
            assert(rd_overlay_claim(&fingers[i], i, RD_MENU_DPAD));
            assert(!rd_overlay_claim(&fingers[i], i, RD_MENU_CONFIRM));
            assert(!rd_overlay_release(&fingers[i], i + 99));
        }
        for (int i = 7; i >= 0; --i) {
            assert(rd_overlay_release(&fingers[i], i));
            assert(!rd_overlay_is_owner(&fingers[i], i));
        }
    }
    RDOverlayState state = {0};
    RDOverlayConfig c = {0.15f, 1, 1, 0.8f, 0.72f, 0, RD_OVERLAY_MOVE|RD_OVERLAY_TURN|RD_OVERLAY_STRAFE|RD_OVERLAY_RUN};
    RDOverlayMovement m = rd_overlay_move(&state, &c, -1, 0, 0);
    assert(m.turn < -0.9f && m.forward == 0 && m.strafe == 0 && !m.running);
    m = rd_overlay_move(&state, &c, 1, 0, 0);
    assert(m.turn > 0.9f && m.forward == 0 && m.strafe == 0 && !m.running);
    m = rd_overlay_move(&state, &c, -0.6f, -0.8f, 0);
    assert(m.turn < 0 && m.forward > 0 && m.running && m.strafe == 0);
    m = rd_overlay_move(&state, &c, 0.6f, -0.75f, 0);
    assert(m.turn > 0 && m.forward > 0 && m.running);
    m = rd_overlay_move(&state, &c, 0, -0.70f, 0);
    assert(!m.running && m.forward > 0);
    m = rd_overlay_move(&state, &c, 0.6f, 0.7f, 0);
    assert(m.turn > 0 && m.forward < 0 && !m.running);
    c.modern = 1; m = rd_overlay_move(&state, &c, 1, 0, 0);
    assert(m.strafe > 0.9f && m.turn == 0);
    c.modern = 0; m = rd_overlay_move(&state, &c, 1, 0, 1);
    assert(m.strafe > 0.9f && m.turn == 0);
    assert(fabsf(rd_overlay_walk_scale(1, 0, 25, 50) - 0.5f) < 0.0001f);
    assert(rd_overlay_walk_scale(1, 1, 25, 50) == 1.0f);
    assert(rd_overlay_walk_scale(0, 0, 25, 50) == 1.0f);
    c.capabilities = RD_OVERLAY_MOVE; m = rd_overlay_move(&state, &c, 1, -1, 0);
    assert(m.turn == 0 && m.strafe == 0 && !m.running && m.forward > 0);
    rd_overlay_reset(&state); m = rd_overlay_move(&state, &c, 0, 0, 0);
    assert(m.forward == 0 && m.turn == 0 && !m.running);
    puts("PASS: portable overlay movement, capability filtering and run hysteresis");
    return 0;
}
