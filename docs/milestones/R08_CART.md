# R8: Cart integration

Status: OPEN (not accepted). Depends on: R0; final acceptance after R7.

## Baseline
Current Cart external command test targets work as reported; native SDL2 Android/external CMake support unfinished.

## Scope and implementation
Complete SDL2 and external CMake orchestration while preserving SDL3/Raylib; dependency doctor, build, package, install, run and logs; retain upstream CMake; work in parallel without blocking gameplay.

## References
raygibbon/cart, docs/RIFTDECK_CART.md, cart.toml, pinned Gradle/NDK and existing Wolf3D Android workflow.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Fresh checkout builds and installs APK through documented Cart workflow, with correct revision and dependency pins; regress existing Cart projects. Proposed command syntax must be checked against actual Cart CLI, not claimed implemented.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.
