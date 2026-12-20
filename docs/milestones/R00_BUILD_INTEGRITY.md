# R0: Build integrity

Status: OPEN (not accepted). Depends on: None.

## Baseline
The original staging pipeline archived import 255e1414 and omitted later native
touch changes. The current checkout is now the authoritative source; the
staging tool snapshots checkout files and applies the Android patch series.
Historical provenance and earlier evidence remain in the implementation ledger.

## Scope and implementation
Choose one authoritative pinned engine source and explicit patch/adapter layout; include all native touch and input changes; invalidate stage on source and patch changes; pin toolchain and dependencies; embed actual source revision; preserve backup and user data.

## References
Inspect build-android-engine.sh, build-android-deps.sh, build-android-apk.sh, Cart configuration and upstream UZDoom 5.0.3 CMake.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Fresh stage and incremental rebuild both contain the latest touch implementation; compare source manifests and APK/native library hashes; install clean APK and verify runtime revision, title and input on device; repeat on fresh checkout; no manual stage edits.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
The Android debug APK at source commit `71b96c5c1` passed Cart build and APK
verification (SHA-256 `fa6f56b6f94200b6a30db9b10971779c073bdf0d368dfb14f6bcd85bcf96958e`)
and was installed without clearing user data. The user confirmed the menu
cursor stays still while the tablet is untouched. This is not full gameplay or
milestone acceptance.

Commit `475d92664` verifies that the existing staged tree still matches a
freshly patched snapshot before reusing it and its build cache. The portable
stage regression and host suite passed. Cart built and verified the Android
debug APK (SHA-256 `8c0cb5b658f472d05df950642f0e0bebafae3ecf6df398a499736a70646e7fc4`);
it has not been installed or run. Fresh-checkout, desktop build, runtime
revision, complete device gameplay and independent acceptance remain NOT RUN.
