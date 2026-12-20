# Dual analogue touch — implementation in progress

Scope M0–M10. Status PARTIAL; this is not a completed milestone.
Branch: feature/android-platform. SDL2 and the existing engine action axes are
retained; no third-party dependency was added.

M0: audited touch ownership, engine axes, launcher layout, profiles and menu
contexts. M1: PARTIAL; dual mode owns a separate camera finger and publishes
right-stick yaw/pitch each poll, while the movement stick publishes left-stick
strafe/forward. Existing swipe aim and classic movement remain in legacy mode.
M2: camera uses the existing circular overlay. M3–M4: PARTIAL; per-profile
layout editor position, size, visibility and opacity and a dual/swipe setting
are implemented. Existing configured launcher profiles select legacy mode when
the new setting is missing; new profiles default to dual. Independent camera
deadzone, response curves, side swapping and floating camera are outstanding.
M5–M7: existing physical and menu systems are retained; complete lifecycle,
multitouch and hotplug validation is outstanding. M8: no frame allocation in
camera processing; physical analogue axis dispatch is reused. M9–M10:
automated and build results must be recorded separately; live SDL input-to-game
verification and Android touch feel/mod/save workflows are NOT RUN.

Next: add complete dual-stick input-to-action tests, independent calibration,
side-swapping and live hardware validation. Verify existing touch profiles and
controller remapping on actual devices before calling this feature complete.

## Validation on current local changes

- Host suite PASS, including ASan/UBSan helpers (`/tmp/unbound-dual-host-final2.log`).
- Desktop CMake PASS with OpenAL and Vulkan disabled
  (`/tmp/unbound-dual-desktop-final.log`).
- Cart Android APK PASS (`/tmp/unbound-dual-apk.log`), APK at
  `android/app/build/outputs/apk/debug/app-debug.apk`.
- Installed on the authorized tablet and opened/cancelled the native layout
  editor; screenshot `build/validation/dual-analogue/unbound-editor.png`.
  On that existing custom layout, including the newly added camera in the
  preview's fit calculation made the controls small. Improve migration or
  placement before claiming layout acceptance. Gameplay, multitouch, save,
  restart, game/mod compatibility and physical feel remain NOT RUN.

Current HEAD c1828727d, branch feature/android-platform; preserve the existing
uncommitted library and controller work (`git status --short`). Next: fix
camera placement for existing customized profiles without shrinking unrelated
controls, add end-to-end camera-axis tests and complete independent controls.
