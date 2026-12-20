# R6: Graphical mod pack library

Status: OPEN (not accepted). Depends on: R5.

## Baseline
Current spinner/library is prototype; no full mod profiles.

## Scope and implementation
Create touch-friendly game/mod library, profile editing, explicit IWAD association, ordered mods, artwork, recent games, per-pack graphics/input settings, portable TOML manifests, safe import/export and separate saves; offline/no ads/accounts; no editor.

## References
Android reference LaunchState.kt and LaunchArgs.kt; RiftDeck architecture and native launch adapter.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Import base game once, create two distinct mod packs, reorder mods, launch each, save independently, restart app and restore profiles; no terminal required; test malformed archives and missing files.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.
