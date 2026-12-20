# R2: Touchscreen gameplay

Status: OPEN (not accepted). Depends on: R1.

## Baseline
Native rift_touch.cpp exists, but fixed layout and default bindings are incomplete; build inclusion is unverified until R0.

## Scope and implementation
Review local Wolf3D read-only; adapt behavior to SDL2 and UZDoom renderer; implement independent finger ownership, analog movement, horizontal/vertical aim, fire/alt-fire, use, jump, crouch, weapons, pause, menu and mod actions; configurable sensitivity, opacity and layout; release inputs on focus loss; respect safe areas and aspect ratios.

## References
Local ~/Sync/git/wolf3d-revive/src/platform/{touch_overlay,controller_input,virtual_input,touch_tracker}.c; reference MobileTouchControls and port_act_defs.h; UZDoom SDL input and 2D renderer.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Complete a level touch-only; simultaneous movement/aim/fire; test menus, remapped bindings, orientation/screen sizes, pause/resume and no stuck keys; record input/frame observations. Verify actual APK contains implementation.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.
