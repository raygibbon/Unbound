# T04 JOYSTICK MOVEMENT AND TURNING

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Classic analog movement and automatic running. Preserve the game presentation and existing user settings.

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

The former strafe modifier is now an independent analogue bar; default classic joystick horizontal movement still turns. Shared C tests cover both strafe directions and neutral. Android multitouch and actual movement require device testing.
