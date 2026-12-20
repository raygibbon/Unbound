/* Shared button ownership for independent touch and controller sources. */
#ifndef RIFTDECK_INPUT_OWNERSHIP_H
#define RIFTDECK_INPUT_OWNERSHIP_H
#include <stdint.h>
#define RIFT_INPUT_CAPACITY 512

typedef struct { int64_t source; int key; } RiftInputOwner;
typedef struct { RiftInputOwner owners[RIFT_INPUT_CAPACITY]; int count; } RiftInputOwnership;
/* Returns 1 for an effective press, -1 for an effective release, 0 otherwise.
   Overflow rejects a new press rather than emitting an untracked held key. */
static int RiftInputUpdate(RiftInputOwnership *state, int64_t source, int key, int down)
{
    int i, found = -1, other = 0;
    for (i = 0; i < state->count; ++i) {
        if (state->owners[i].key == key) {
            if (state->owners[i].source == source) found = i;
            else other = 1;
        }
    }
    if (down) {
        if (found >= 0 || state->count >= RIFT_INPUT_CAPACITY) return 0;
        state->owners[state->count].source = source;
        state->owners[state->count].key = key;
        ++state->count;
        return other ? 0 : 1;
    }
    if (found < 0) return 0;
    state->owners[found] = state->owners[--state->count];
    return other ? 0 : -1;
}
#endif
