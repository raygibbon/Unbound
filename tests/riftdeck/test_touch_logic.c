/* Unit tests for the pure RiftDeck touch overlay math. No engine needed. */
#include "rift_touch_logic.h"

#include <assert.h>
#include <math.h>
#include <stdio.h>

static int closef(float a, float b) { return fabsf(a - b) < 1e-4f; }

int main(void)
{
    assert(closef(RiftTouchVerticalScale(0), 0));
    assert(closef(RiftTouchVerticalScale(-1), 0));
    assert(closef(RiftTouchVerticalScale(1), 1));
    assert(closef(RiftTouchVerticalScale(5), 4));
    /* Fine movements in either direction accumulate without directional bias. */
    float remainder = 0.0f;
    int total = 0;
    for (int i = 0; i < 8; ++i) total += RiftTouchAimDelta(0.25f, &remainder);
    assert(total == 2 && closef(remainder, 0));
    for (int i = 0; i < 8; ++i) total += RiftTouchAimDelta(-0.25f, &remainder);
    assert(total == 0 && closef(remainder, 0));
    assert(RiftTouchAimDelta(0.4f, &remainder) == 0);
    assert(RiftTouchAimDelta(-0.4f, &remainder) == 0 && closef(remainder, 0));
    /* A second finger cannot steal a menu press or release the first. */
    RiftTouchMenuOwner owner = {0, 0};
    assert(RiftTouchMenuBegin(&owner, 10));
    assert(!RiftTouchMenuBegin(&owner, 11));
    assert(!RiftTouchMenuEnd(&owner, 11));
    assert(RiftTouchMenuEnd(&owner, 10));
    assert(!RiftTouchMenuEnd(&owner, 10));
    assert(RiftTouchMenuBegin(&owner, 11));
    assert(RiftTouchMenuCancel(&owner));
    assert(!RiftTouchMenuCancel(&owner));

    /* clamp */
    assert(closef(RiftTouchClampf(5, 0, 1), 1));
    assert(closef(RiftTouchClampf(-5, 0, 1), 0));
    assert(closef(RiftTouchClampf(0.3f, 0, 1), 0.3f));

    /* stick: neutral */
    RiftTouchStick s = RiftTouchStickClean(0, 0, 0.15f, 0.5f);
    assert(closef(s.fwd, 0) && closef(s.side, 0) && !s.digital);

    /* inside deadzone -> zero */
    s = RiftTouchStickClean(0.1f, 0.0f, 0.15f, 0.5f);
    assert(closef(s.side, 0) && closef(s.fwd, 0));

    /* forward: screen-Y-down negative = forward-positive */
    s = RiftTouchStickClean(0, -1.0f, 0.15f, 0.5f);
    assert(closef(s.fwd, 1.0f) && closef(s.side, 0) && s.digital);

    /* backward */
    s = RiftTouchStickClean(0, 1.0f, 0.15f, 0.5f);
    assert(closef(s.fwd, -1.0f) && s.digital);

    /* strafe right */
    s = RiftTouchStickClean(1.0f, 0, 0.15f, 0.5f);
    assert(closef(s.side, 1.0f) && s.digital);

    /* diagonal clamped to unit length */
    s = RiftTouchStickClean(1.0f, -1.0f, 0.0f, 0.5f);
    assert(s.mag <= 1.0001f && s.mag > 0.9f);

    /* live-range rescale: just past deadzone is near zero, not a jump */
    s = RiftTouchStickClean(0.16f, 0.0f, 0.15f, 0.5f);
    assert(s.side > 0.0f && s.side < 0.1f && !s.digital);

    /* full deflection reaches 1 */
    s = RiftTouchStickClean(1.0f, 0.0f, 0.15f, 0.5f);
    assert(closef(s.side, 1.0f));

    /* geometry: centre fraction + clamp inside safe rect */
    RiftTouchLayout L = {0.5f, 0.5f, 0.1f, 1.0f};
    RiftTouchCircle c = RiftTouchCentre(L, 0, 0, 800, 600, 600);
    assert(closef(c.x, 400) && closef(c.y, 300));
    assert(closef(c.r, 60)); /* shortest side * radius */

    /* off-screen fraction clamped inside */
    L.fx = 2.0f; L.fy = -1.0f;
    c = RiftTouchCentre(L, 0, 0, 800, 600, 600);
    assert(c.x >= c.r - 1e-3f && c.x <= 800 - c.r + 1e-3f);
    assert(c.y >= c.r - 1e-3f && c.y <= 600 - c.r + 1e-3f);

    /* safe area offset respected */
    L.fx = 0.5f; L.fy = 0.5f; L.radius = 0.1f; L.scale = 1.0f;
    c = RiftTouchCentre(L, 100, 50, 400, 300, 300);
    assert(c.x >= 100 + c.r - 1e-3f && c.x <= 100 + 400 - c.r + 1e-3f);
    assert(c.y >= 50 + c.r - 1e-3f && c.y <= 50 + 300 - c.r + 1e-3f);

    /* radius never exceeds half shortest side */
    L.radius = 99.0f;
    c = RiftTouchCentre(L, 0, 0, 800, 600, 600);
    assert(c.r <= 300.0001f);

    /* overlap contract */
    RiftTouchCircle two[2];
    two[0] = (RiftTouchCircle){100, 100, 50};
    two[1] = (RiftTouchCircle){101, 100, 50};
    assert(!RiftTouchLayoutValid(two, 2)); /* heavily overlapping */
    two[1] = (RiftTouchCircle){400, 100, 50};
    assert(RiftTouchLayoutValid(two, 2));  /* separated */

    /* Framebuffer changes after initialization update the default area. */
    int safeX = 0, safeY = 0, safeW = 640, safeH = 480;
    RiftTouchSyncSafe(&safeX, &safeY, &safeW, &safeH, 0, 1340, 800);
    assert(safeW == 1340 && safeH == 800);
    safeX = 20; safeY = 10; safeW = 1200; safeH = 700;
    RiftTouchSyncSafe(&safeX, &safeY, &safeW, &safeH, 1, 1340, 800);
    assert(safeX == 20 && safeY == 10 && safeW == 1200 && safeH == 700);

    /* Oversized controls fit without changing the geometry used for hit tests. */
    RiftTouchLayout pair[2] = {{0.4f, 0.5f, 0.2f, 1.0f}, {0.6f, 0.5f, 0.2f, 1.0f}};
    float fitted = RiftTouchFitUnit(pair, 2, 0, 0, 800, 600, 1200);
    assert(fitted > 0 && fitted < 1200);
    two[0] = RiftTouchCentre(pair[0], 0, 0, 800, 600, fitted);
    two[1] = RiftTouchCentre(pair[1], 0, 0, 800, 600, fitted);
    assert(RiftTouchLayoutValid(two, 2));
    assert(closef(RiftTouchFitUnit(pair, 2, 0, 0, 800, 600, 100), 100));

    printf("test_touch_logic: OK\n");
    return 0;
}
