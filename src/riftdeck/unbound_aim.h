#ifndef UNBOUND_AIM_H
#define UNBOUND_AIM_H
/* A single gate for pitch from every local input source. Mode 0 is classic. */
static inline int unbound_aim_pitch(int mode, int value) { return mode == 0 ? 0 : value; }
static inline int unbound_aim_centre(int previous, int mode, int off_level) { return mode == 0 && (previous != 0 || off_level); }
static inline int unbound_aim_freelook_flags(int mode, int networked, int demo, int flags, int no_look, int yes_look) {
    return !networked && !demo && mode != 0 ? (flags & ~no_look) | yes_look : flags;
}
static inline int unbound_aim_autoaim_flags(int networked, int demo, int flags, int no_autoaim) {
    return !networked && !demo ? flags & ~no_autoaim : flags;
}
#endif
