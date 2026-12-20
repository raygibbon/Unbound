# T05 SWIPE AIMING AND MULTITOUCH

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Independent swipe aim and simultaneous ownership. Preserve the game presentation and existing user settings.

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

Gameplay swipe aiming and independent finger ownership are retained; menu touches are routed to GUI mouse events, including dragging. Context changes cancel held gameplay inputs. Menu-to-game transitions and simultaneous actions need device testing.
