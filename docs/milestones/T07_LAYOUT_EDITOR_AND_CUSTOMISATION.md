# T07 LAYOUT EDITOR AND CUSTOMISATION

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Interactive editing and runtime geometry agreement. Preserve the game presentation and existing user settings.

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

The editor retains normalized saved coordinates, and adds per-control size and
opacity with a selection preview. Circle fitting is shared with the gameplay
adapter through the C geometry API and a JNI bridge; device safe areas and the
engine's extra global scale can still differ from preview assumptions. The
editor has no drag resize handles or game-specific optional-action catalogue. The
prior editor build opened on the tablet; the shared-geometry revision has not
yet been tested on-device.

## Context and strafe continuation

The editor now has a control catalogue, including hidden controls, and previews the strafe bar. Per-control enablement, location, size and opacity use existing preferences. Actual safe-area matching, resize handles and complete game-specific action catalogue remain open.
