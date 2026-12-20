#ifndef UNBOUND_AIM_H
#define UNBOUND_AIM_H
/* A single gate for pitch from every local input source. Mode 0 is classic. */
static inline int unbound_aim_pitch(int mode, int value) { return mode == 0 ? 0 : value; }
static inline int unbound_aim_centre(int previous, int mode) { return mode == 0 && previous != 0; }
#endif
