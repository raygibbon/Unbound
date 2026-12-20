# Physical controller configuration — audit in progress

Scope: user-requested M1–M12; status NOT COMPLETE. Current branch:
`feature/android-platform`. Preserve existing uncommitted library changes.

`src/common/platform/posix/sdl/i_joystick.cpp` opens SDL2 game controllers
when SDL supplies a mapping and otherwise falls back to raw SDL joystick input.
The launcher now offers a native physical controller settings dialog using the
active touch controller profile. It stages separate gameplay and menu button
bindings; changes save into `physical.*` profile preferences and pass to the
engine as CVARs at launch. Profile duplication copies these preferences.
Unassigned defaults retain existing engine bindings and custom/mod keys.
Touch input remains separate. The physical adapter records source ownership,
releases held targets across context changes, and waits for the source release
before accepting another press. No GameSir-specific mapping was added.

The dialog offers per-binding capture, clearing, conflict swapping and reset,
full reset, dead zones, movement/aim sensitivities, aim inversion, stick swap,
and optional trigger press/release thresholds. The SDL adapter applies trigger
hysteresis when custom thresholds are enabled. The Android diagnostic shows
Android device identity, keys and axis values; it is not an SDL diagnostic.

M1: PARTIAL. Root cause of the reported hardware mapping remains unverified;
Android capture versus SDL mapping, raw joystick capture and reconnect need
hardware validation. M2–M7: PARTIAL. Missing axis-to-action and multiple
bindings, comprehensive action coverage, automatic device-specific profile
selection and full integration into the existing touch editor. M8: existing
touch coexistence, expanded validation PARTIAL. M9: PARTIAL, Android input
only, without SDL GUID/mapping, action state or visual controller. M10: PARTIAL,
unit tests cover mapping, ownership, configuration and calibration but not the
complete input-to-game-action pipeline or all requested cases. M11: host and
desktop results are recorded below; real physical-controller save/restart and
in-game testing NOT RUN. M12: PARTIAL. This revision is not complete.


## Independent touch menu layout scope

The existing launcher dialog now switches between gameplay and menu layouts.
Menu settings use `menu_layout.*` preferences in the selected controller
profile and are sent as `touch_menuctrl_*` CVARs at game launch; profile copy
includes these keys. The engine-independent overlay calculates menu geometry
for both picking and drawing, retaining the original dynamic default positions.
A visible recovery target enables disabled menu navigation in the live engine.
The host suite covers default and changed menu geometry and disabled picking;
the native selector and three-control preview were opened and cancelled on the
previously authorized Android tablet. Full device persistence and switching
checks are NOT RUN. Cart Android APK PASS; host regression PASS. Build logs:
`/tmp/unbound-menu-updated-apk.log` and `/tmp/unbound-menu-host-last.log`.
The separate physical-controller interface is described above.

Final menu-layout serialization host suite PASS (`/tmp/unbound-menu-host-storage.log`),
including cancelled staged edits, profile copy/isolation and reset. Cart Android
APK PASS (`/tmp/unbound-menu-storage-apk.log`); it was not installed over the
active game session. Desktop CMake build PASS with OpenAL and Vulkan disabled
(`/tmp/unbound-physical-desktop.log`). The native selector preview was checked
on a previous APK whose menu UI matches this final version; device save/restart
and profile switching remain NOT RUN.

## Physical settings validation continuation

On `feature/android-platform` at `c1828727d` with local changes, the final
source passed `sh tools/riftdeck/test-host.sh` (including ASan/UBSan ownership
and mapping checks; `/tmp/unbound-physical-host-final3.log`), desktop CMake
build with OpenAL/Vulkan disabled (`/tmp/unbound-physical-desktop-final.log`),
and Cart Android APK (`/tmp/unbound-physical-cart-final.log`). The APK was
installed on the previously authorized tablet. Settings > Physical Controller
opened, displayed a GameSir device, and the Fire assignment prompt opened and
cancelled by touch; the settings dialog was also cancelled. The device name
reported was `GameSir-X5s Consumer Control`, which may be a different Android
input node from its gamepad node. Actual button capture, SDL mapping, saved
profile persistence after restart and gameplay action dispatch remain NOT RUN.
Next: inspect all Android input nodes for the GameSir and compare captured
Android events with SDL's semantic gamepad events before relying on remaps.
