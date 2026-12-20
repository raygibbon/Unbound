# MC03: Deterministic reusable input router

Status: OPEN.

## Scope

Deterministic reusable input router. Preserve original game presentation and existing layouts.

## Acceptance

Implement and verify the scoped behavior; record exact evidence and unresolved defects.

## Evidence

NOT RUN unless recorded below or in the implementation ledger.

## Current evidence

Menu controls use the existing per-finger ownership table; portable C supplies menu hit testing and directional mapping. Deterministic repeated claim/release and finger reuse are host tested. Full routing and source-neutral replay remain incomplete.

## Future adapters

The portable header `src/riftdeck/overlay/overlay.h` is C-compatible and has no UZDoom or SDL types. A future game adapter can compile `overlay.c`, supply its own window coordinates and contexts, use the owner and menu geometry functions, and map generic movement/menu results to its own input system. RiftDeck's key dispatch, menu event queue and renderer remain in `rift_touch.cpp`. The current API is a foundation rather than a complete reusable router: per-device finger identities, action aggregation, event replay, repeat timing, serialization and rendering abstractions still need to move into the core before claiming drop-in reuse.
