#include "unbound_aim.h"
#include <assert.h>
#include <stdio.h>
int main(void) {
    assert(unbound_aim_pitch(0, 900) == 0);
    assert(unbound_aim_pitch(0, -900) == 0);
    assert(unbound_aim_pitch(1, 900) == 900);
    assert(unbound_aim_pitch(1, -900) == -900);
    assert(unbound_aim_centre(-1, 0, 0));
    assert(unbound_aim_centre(1, 0, 0));
    assert(!unbound_aim_centre(0, 0, 0));
    assert(!unbound_aim_centre(0, 1, 0));
    assert(unbound_aim_centre(0, 0, 1));
    assert(!unbound_aim_centre(0, 1, 1));
    assert(unbound_aim_freelook_flags(1, 0, 0, 5, 1, 2) == 6);
    assert(unbound_aim_freelook_flags(0, 0, 0, 5, 1, 2) == 5);
    assert(unbound_aim_freelook_flags(1, 1, 0, 5, 1, 2) == 5);
    assert(unbound_aim_freelook_flags(1, 0, 1, 5, 1, 2) == 5);
    assert(unbound_aim_autoaim_flags(0, 0, 5, 1) == 4);
    assert(unbound_aim_autoaim_flags(1, 0, 5, 1) == 5);
    assert(unbound_aim_autoaim_flags(0, 1, 5, 1) == 5);
    puts("PASS: aiming pitch suppression and centre transitions");
    return 0;
}
