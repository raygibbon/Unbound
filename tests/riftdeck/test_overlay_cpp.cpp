#include "overlay.h"
int main() { RDOverlayState state{}; rd_overlay_reset(&state); return state.running; }
