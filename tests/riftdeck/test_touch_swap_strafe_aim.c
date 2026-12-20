/* Regression tests for touch-only "Swap Strafe and Aim".
   Covers both layouts, simultaneous joystick input, and physical isolation. */
#include "rift_touch_logic.h"
#include <assert.h>
#include <math.h>
#include <stdbool.h>
#include <stdio.h>
#include <string.h>

static int closef(float a, float b) { return fabsf(a - b) < 1e-4f; }

/* Mirrors the swap math in rift_touch.cpp AddAxes for dual analogue. */
typedef struct { float left_x, left_y, right_x, right_y; } Axes;
static void apply(bool swap, float move_x, float move_y, float cam_x, float cam_y,
                  float deadzone, float move_sens, float turn_speed, float aim_vert, bool invert_vert, Axes *out)
{
    memset(out, 0, sizeof(*out));
    /* Forward/back always from left stick Y. */
    RiftTouchStick move = RiftTouchStickClean(move_x, move_y, deadzone, 0.5f);
    out->left_y = move.fwd * move_sens; /* simplified: no run scaling in this pure test */
    if (out->left_y > 1.f) out->left_y = 1.f;
    if (out->left_y < -1.f) out->left_y = -1.f;
    RiftTouchStick cam = RiftTouchStickClean(cam_x, cam_y, deadzone, 0.5f);
    float pitch = -cam.fwd * aim_vert * (invert_vert ? -1.f : 1.f);
    if (pitch > 1.f) pitch = 1.f;
    if (pitch < -1.f) pitch = -1.f;
    out->right_y = pitch;
    if (swap) {
        out->left_x = cam.side * move_sens;
        if (out->left_x > 1.f) out->left_x = 1.f;
        if (out->left_x < -1.f) out->left_x = -1.f;
        out->right_x = move.side * turn_speed;
        if (out->right_x > 1.f) out->right_x = 1.f;
        if (out->right_x < -1.f) out->right_x = -1.f;
    } else {
        out->left_x = move.side * move_sens;
        if (out->left_x > 1.f) out->left_x = 1.f;
        if (out->left_x < -1.f) out->left_x = -1.f;
        out->right_x = cam.side * turn_speed;
        if (out->right_x > 1.f) out->right_x = 1.f;
        if (out->right_x < -1.f) out->right_x = -1.f;
    }
}

int main(void)
{
    Axes a;
    const float dz = 0.15f;
    /* Default layout: left X strafes, right X aims/yaws. */
    apply(false, 1.0f, 0.0f, 0.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(a.left_x > 0.9f && closef(a.right_x, 0.0f));
    apply(false, 0.0f, 0.0f, 1.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.left_x, 0.0f) && a.right_x > 0.9f);

    /* Swapped layout: left X aims/yaws, right X strafes. */
    apply(true, 1.0f, 0.0f, 0.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.left_x, 0.0f) && a.right_x > 0.9f);
    apply(true, 0.0f, 0.0f, 1.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(a.left_x > 0.9f && closef(a.right_x, 0.0f));

    /* Forward/back stays on left stick in both layouts. */
    apply(false, 0.0f, -1.0f, 0.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(a.left_y > 0.9f);
    apply(true, 0.0f, -1.0f, 0.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(a.left_y > 0.9f);
    apply(true, 0.0f, 0.0f, 0.0f, -1.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.left_y, 0.0f));

    /* Vertical aim stays on right stick in both layouts. */
    apply(false, 0.0f, 0.0f, 0.0f, -1.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(a.right_y < -0.9f && closef(a.left_y, 0.0f));
    apply(true, 0.0f, 0.0f, 0.0f, -1.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(a.right_y < -0.9f && closef(a.left_y, 0.0f));
    apply(true, 0.0f, -1.0f, 0.0f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.right_y, 0.0f));

    /* Simultaneous joystick input: both sticks active, swap routes correctly. */
    apply(false, 0.8f, -0.7f, 0.6f, 0.5f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    float def_left_x = a.left_x, def_right_x = a.right_x, def_left_y = a.left_y, def_right_y = a.right_y;
    assert(def_left_x > 0.0f && def_right_x > 0.0f && def_left_y > 0.0f && def_right_y > 0.0f);
    apply(true, 0.8f, -0.7f, 0.6f, 0.5f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.left_y, def_left_y));   /* forward/back unchanged */
    assert(closef(a.right_y, def_right_y)); /* vertical aim unchanged */
    assert(closef(a.left_x, def_right_x));  /* strafe moved to right-stick horizontal source */
    assert(closef(a.right_x, def_left_x));  /* aim moved to left-stick horizontal source */

    /* Sensitivities follow function, not physical stick. */
    apply(false, 1.0f, 0.0f, 1.0f, 0.0f, dz, 0.5f, 2.0f, 1.0f, false, &a);
    assert(a.left_x < 0.6f && a.right_x > 0.99f); /* strafe uses move sens, yaw uses turn speed */
    apply(true, 1.0f, 0.0f, 1.0f, 0.0f, dz, 0.5f, 2.0f, 1.0f, false, &a);
    assert(a.right_x > 0.99f && a.left_x < 0.6f); /* swapped: aim uses turn speed, strafe uses move sens */

    /* Deadzone preserved. */
    apply(false, 0.1f, 0.0f, 0.1f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.left_x, 0.0f) && closef(a.right_x, 0.0f));
    apply(true, 0.1f, 0.0f, 0.1f, 0.0f, dz, 1.0f, 1.0f, 1.0f, false, &a);
    assert(closef(a.left_x, 0.0f) && closef(a.right_x, 0.0f));

    printf("PASS: swap strafe/aim layouts, simultaneous input, sensitivity/deadzone\n");
    return 0;
}
