# R9: Public release

Status: OPEN (not accepted). Depends on: R0-R8.

## Baseline
Debug prototype is not release-ready.

## Scope and implementation
Audit all licences and corresponding source; exclude commercial IWADs/mods without permission; clean reproducible release build, CI, installation and compatibility guide, signing and upgrade/data preservation; free offline app, no ads/accounts; defer desktop optional work.

## References
UZDoom and dependency licence notices, Android signing/distribution docs, project architecture.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
All prior gates accepted; install/upgrade signed release on supported devices; publish matching source, notices and known limitations; no critical gameplay defects; verify no proprietary bundled content.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.
