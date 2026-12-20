# T11 ANDROID VALIDATION AND FINAL POLISH

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Validate appearance and gameplay on Android. Preserve the game presentation and existing user settings.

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

Host tests cover core context and visibility policy, joystick directions and bar geometry/math; device screenshots, controller transitions, multitouch and complete acceptance remain NOT RUN.

2026-12-01: Cart built and verified APK SHA-256 `b2dbf7c4382d9e23fd934e6f4fe3cf4eb5e82eb4ee20f677426de493f169daeb` at implementation commit `8c7721ba0`, and installed it without clearing data on the Redmi Pad SE 8.7. The launcher and layout editor opened; the existing saved layout, compact strafe preview and control catalogue were observed. The editor was cancelled without saving. Local screenshots were captured for inspection and contain the user's device state; they are not committed. Gameplay strafing, menu touch, controller transitions, lifecycle and multitouch acceptance remain NOT RUN.
