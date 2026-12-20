# R1: Base game compatibility

Status: OPEN (not accepted). Depends on: R0.

## Baseline
Ledger reports Ultimate Doom gameplay and Doom II/TNT/Plutonia title screens only; user reports loading failures. WadInfo.java duplicates partial identification rules.

## Scope and implementation
Keep structural validation and hash checks, but delegate final compatibility to engine; preserve filenames and multiple games; support valid standalone packages; diagnose exact failed load phase; isolate configurations and saves; avoid overwriting TNT or user data.

## References
UZDoom src/d_iwad.cpp and IWADINFO; Android reference IwadScan.kt, LaunchState.kt; RiftDeck ManagedGames.java, WadInfo.java, LauncherActivity.java.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
For each available Doom/Ultimate Doom/Doom II/TNT/Plutonia/Freedoom 1/2 and rerelease IWAD: verify source/import hashes, native identification, new game, representative level completion, save/load, return and relaunch. Use a temporary physical controller or ADB input if touch needs R2; re-test with touch after R2. Compare failing files with desktop 5.0.3; unavailable commercial content is explicitly blocked, never fabricated.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.
