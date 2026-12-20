#include "unbound_aim.h"
#include <assert.h>
#include <stdio.h>
int main(void) {
    assert(unbound_aim_pitch(0, 900) == 0);
    assert(unbound_aim_pitch(0, -900) == 0);
    assert(unbound_aim_pitch(1, 900) == 900);
    assert(unbound_aim_pitch(1, -900) == -900);
    assert(unbound_aim_centre(-1, 0));
    assert(unbound_aim_centre(1, 0));
    assert(!unbound_aim_centre(0, 0));
    assert(!unbound_aim_centre(0, 1));
    puts("PASS: aiming pitch suppression and centre transitions");
    return 0;
}
