# T01 REUSABLE OVERLAY ARCHITECTURE

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Isolate portable input core and engine adapters. Preserve the game presentation and existing user settings.

## Dependencies

T00 audit and the relevant earlier overlay milestones; see the campaign ledger.

## Implementation tasks

- Implement the scope using the shared core and the RiftDeck adapter where applicable.
- Review compatibility with existing layouts, controls and physical controllers.

## Acceptance criteria

- The scoped behavior works without changing the original game HUD or default classic turning.
- Existing settings and input ownership remain safe.

## Automated tests

- Add focused regression tests for the implemented behavior and run the host suite.

## Manual validation

- Verify relevant behavior on an Android device, including lifecycle and multitouch where applicable.

## Evidence

NOT RUN unless recorded in the implementation ledger.

## Current evidence

The C17 component in `src/riftdeck/overlay/` now supplies movement and running,
finger ownership, surface selection and circle fitting. RiftDeck still owns the
SDL event loop, action bindings, rendering, controller policy and persistence;
the complete cross-engine interface is not implemented. The host suite compiles
the component as C and links it from C++, exercises ownership and movement, and
checks the JNI geometry bridge. Android device validation remains open.

## Context and strafe continuation

The portable core now defines generic input contexts, overlay-visibility policy and analogue strafe math. RiftDeck maps menu and automap states into it; detailed inventory, dialogue, text, console and intermission adapters remain open.
