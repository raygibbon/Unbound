# S00: Android performance baseline

Status: **accepted with measurement limitations**. The reference revision is
`184c6701e290b2bfe8c58ec164b9e0612c518b6b` on `feature/android-platform`.

## Candidate identity

On the connected Redmi Pad SE 8.7, the installed `org.riftdeck.app` APK and
the local debug APK both have SHA-256
`8bfca6d451c3e5172c517096bc53b6b65cf4e5e663dd6ce47a6608895aacf871`.
The APK's ARM64 `libmain.so` has SHA-256
`8ef0198b5a5d0cca94a92b05a88b4480bef8166673d4a0dc82d46d1d72380598`;
`libSDL2.so` has SHA-256
`2f55ac84d3545acdf1be8d880e295d7e6f15e3b62e2ccb9b244159c3ac5167d6`.
The Android engine CMake cache specifies `RelWithDebInfo`, with C and C++
flags `-O2 -g -DNDEBUG`. The APK was installed with `adb install -r` after
backing up application files, preferences and databases; see the preceding
renderer investigation for details.

The configured renderer is OpenGL ES (`vid_preferbackend=2`). The Android
compositor reports ARM Mali-G52 MC2 and OpenGL ES 3.2, but that version is
not proof of the engine's negotiated context. No renderer setting was changed
for this baseline.

## Evidence obtained

* The normal launcher has started the animated Brutal Doom title screen.
  Existing launch logs from four separate launches show the WAD and mod under
  the app's `files/launch-content/content/<SHA-256>/` directory, with profile,
  touch and physical-controller arguments preserved. These launch arguments
  alone do not prove the absence of all provider access during gameplay.
* A prior isolated DF01 private-copy capture had 1,374 ordered native frames,
  no missing samples and an acknowledged stop. Its first 30 seconds averaged
  25.62 FPS, with a 527.38 ms worst frame. Input and game state varied, so it
  is diagnostic evidence rather than a repeatable active-combat acceptance
  benchmark. Raw report: `/tmp/unbound-df01-private-repeat/report.html`.
* The user reported that isolated DF01 private mode ran perfectly, provider
  mode ran poorly, and the normal private-copy launcher felt good after a
  couple of seconds. The user-visible assessment is not a DF03 result.
* `sh tools/riftdeck/test-host.sh` passed at the reference revision. This is
  regression coverage, not evidence of active combat or Android lifecycle.
* The user subsequently confirmed that active combat on DF01 and DF03 through
  fresh normal-launcher sessions felt good. On-device launch logs at 13:39:31,
  13:40:00 and 13:40:13 show private selected-content paths and no document
  marker paths. This is subjective gameplay confirmation; no new per-map FPS
  measurements or continuous syscall trace were collected.
* The normal-launch path passes no document URIs to `GameActivity`, so its
  document-provider session is not created for these selected resources.
  The launch-path/code evidence does not independently trace every possible
  file read during gameplay.

## Outstanding acceptance

* Record the actual engine graphics configuration where observable without
  altering it. Preserve unknown values as unknown.
* Tag the verified source revision `android-performance-baseline-v1`.

Do not change renderer settings, graphics quality, profiles, saves or content
to make the benchmark pass. Gameplay feedback and measured data must be
identified separately.
