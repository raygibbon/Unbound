# R5: Audio and graphics

Status: OPEN (not accepted). Depends on: R4.

## Baseline
GLES works on test device; Vulkan failed initialization; OpenAL stream and native MP3 decode reported but audible playback not verified.

## Scope and implementation
Verify sound effects, MIDI/SoundFont and digital music; audit FluidLite and codecs; fix GLES compatibility and widescreen; investigate Vulkan capability/fallback independently; keep working GLES; expose renderer/audio diagnostics.

## References
OpenTouch AudioLibs, emileb mobile engine, Sandstranger dependency builds, glKarin, ZMusic, OpenAL Soft and UZDoom GLES/Vulkan paths.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Listen to actual game audio and music in representative base/mod cases; verify rendering and aspect ratio; document Vulkan supported/unsupported device results and stable fallback; regress R1-R4.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
No acceptance evidence recorded for this milestone yet. Existing prototype observations are baseline only. Add dated evidence with commit links and mark PASS, FAIL, BLOCKED or NOT RUN per test. Never commit proprietary game data or private device logs.

2026-12-01: user reports music but missing Brutal Doom weapon and character effects. All three profile volume CVARs match UZDoom definitions. The previously packaged APK lacked libsndfile, which ZMusic needs for non-MP3 compressed effects and WAV; original Doom DMX has a separate raw path, so the reported symptom's complete cause is not established. Commit `67309e51d` builds the missing codec chain and adds failure diagnostics. On the Redmi Pad SE 8.7, `test-android-audio.sh` successfully loaded the ARM64 libraries and decoded generated WAV, Ogg Vorbis, FLAC, Opus and MP3 to nonzero PCM; invalid input and a missing library were rejected. This does not test ZMusic integration, DMX, MIDI, OpenAL playback, or human audibility. Those and the full game matrix remain NOT RUN.

Read-only inspection identified the imported `brutal22test6.pk3` (SHA-256 `d897fb2f0e2332c1e3886169dd49ab626d75962261f2f7522a553a94661a6fc7`): among audio-extension entries, 1,118 have Vorbis headers, 12 have RIFF headers, and one is empty or another format. The matching Doom II plus mod profile has `snd_backend=openal`, 128 channels and saved master, music and effects volumes of 1. This establishes a relevant decoder gap but not in-engine loading or audible output. The temporary inspection copy was removed.

Four actual Vorbis samples selected from the mod's COMBAT, PLAYER, MONSTERS and WORLD folders were decoded to nonzero PCM on the tablet through the new libsndfile; the temporary samples were removed. APK SHA-256 `409e141c487a4e5cc45f743686162437e6d7eb3d6db900a13e6abf173e048743` built and passed the corrected signature, ARM64, dependency and versioned-symbol verifier and was installed using Cart without clearing app data. The first Cart verification run failed because its symbol matcher did not allow ELF symbol versions; the checker was corrected and rerun successfully. The launcher started. Game audio playback and audible acceptance for this APK remain NOT RUN.

Subsequent device runtime observation: the user launched Doom II with the selected Brutal Doom package. The app process logged successful loading of libsndfile, OpenAL initialized and Android AudioTrack reported nonzero output. This is a runtime initialization and output-signal observation; it does not distinguish music from effects or establish audible gameplay acceptance.

User audible confirmation, 2026-12-01: in response to the request to test firing, damage, a door and an enemy in Doom II with Brutal Doom, the user reported "Yes, effects and music work" on the installed APK above. This supersedes the earlier missing-effects report and confirms the reported combination now produces audible effects and music. The response does not separately document each sound category, and the remaining game, format and lifecycle acceptance cases remain open.
