# R3: Physical controllers

Status: OPEN (not accepted). Depends on: R2.

## Baseline
Android 16 SDL HID receiver-export exception reported; controller play unverified.

## Scope and implementation
Diagnose receiver exception and use narrowly scoped compatible fix; gamepad mappings, analog axes/deadzones, sensitivity, remapping, hotplug and focus cleanup; overlay hides when controller actively used and restores when disconnected; support Bluetooth/USB where available.

## References
SDL2 Android Java/HID sources at pinned revision, UZDoom i_joystick.cpp, Wolf3D controller_input.c, reference Android native controls.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Complete level with Bluetooth controller; reconnect/disconnect during gameplay; touch fallback and no stuck inputs; test menus, remapping and background/resume; record controller/device/OS.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.
