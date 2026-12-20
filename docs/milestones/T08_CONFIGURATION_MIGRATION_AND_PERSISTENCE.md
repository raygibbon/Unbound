# T08 CONFIGURATION MIGRATION AND PERSISTENCE

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Preserve and migrate user settings. Preserve the game presentation and existing user settings.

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

## Context and strafe continuation

Prior per-control settings are retained. Visibility value 2 remains disabled gameplay touch; new value 3 permits swipe aiming with buttons hidden. Persistence and Android upgrade require device verification.
