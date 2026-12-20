# Reference registry

References are implementation research, not blanket permission to copy. Record exact source commit/path, licence (including bundled files), modifications and notices for every adopted component. If uncertain, independently implement behavior or obtain permission. Do not import entire unrelated applications or map editors. Pin reviewed revisions before incorporating code.

| Reference | Relevant scope | Milestones |
|---|---|---|
| [UZDoom 5.0.3](https://github.com/UZDoom/UZDoom/tree/5.0.3), recorded SHA 7910df7102033fd7754a317f3254f24101135926 | Authoritative IWADINFO, src/d_iwad.cpp, resource loading, renderer, SDL events, upstream CMake | R0–R7 |
| [GZDoom Android 2026](https://github.com/manuelsiuro/GZDoom-Android-2026/tree/master) | doom/src/main/java/com/msa/freedoom/ui/launch/{IwadScan,LaunchArgs,LaunchState}.kt, Game.kt, native MobileTouchControls/action mapping; compare behavior, not wholesale Kotlin UI | R1–R6 |
| [Emile Belanger mobile engine](https://github.com/emileb/gzdoom/tree/uz_5.0_pre) | Mobile rendering, native input, Android entry points; different upstream revision | R0,R2,R5 |
| [OpenTouch audio libraries](https://github.com/emileb/AudioLibs_OpenTouch) | FluidSynth-lite and mobile audio dependencies | R0,R5 |
| [Sandstranger Mobile RPG Pack](https://github.com/sandstranger/com.mobilerpgpack.phone) | Archived multi-engine CMake/Android dependencies; SDL3 compatibility approach is research only | R0,R5,R8 |
| [idTech4A++](https://github.com/glKarin/com.n0n3m4.diii4a) | Android multi-engine lifecycle/input/rendering patterns | R2,R3,R5 |
| [SDL2](https://github.com/libsdl-org/SDL/tree/SDL2) | SDLActivity, Android HID, touch and controller APIs; use pinned build revision | R2,R3,R8 |
| [Cart](https://github.com/raygibbon/cart) | External CMake, SDL2/SDL3, Android build orchestration | R0,R8 |
| Local ~/Sync/git/wolf3d-revive | src/platform/touch_overlay.c, touch_tracker.c, virtual_input.c, controller_input.c; Android activity and cart.toml; inspect read-only | R2,R3,R8 |

Wolf3D control source was previously reported GPL-2.0-only; do not copy it into GPLv3 engine components without confirmed compatibility. Reference implementations may differ in version or licence; verify exact API and actual device behavior. Delta Touch proprietary launcher is a behavioral benchmark, not a source dependency. No map editing features are in scope.

### SDL2 Android receiver fix

RiftDeck patch `patches/sdl2/0001-usb-permission-receiver.patch` applies to
SDL 2.32.10 `5d249570393f7a37e037abf22cd6012a4cc56a71`, file
`android-project/app/src/main/java/org/libsdl/app/HIDDeviceManager.java` (SDL
zlib licence). It separates USB system notifications from the app-defined
permission result and marks the latter non-exported on API 33+. The pinned
SDL code already makes the permission PendingIntent package-specific on those
versions. The patch is applied to generated Java staging, not the dependency
checkout. Android's [receiver guidance](https://developer.android.com/develop/background-work/background-tasks/broadcasts)
explains why receivers with different exposure requirements should be separated;
its [Android 14 behavior changes](https://developer.android.com/about/versions/14/behavior-changes-14)
require explicit exposure for non-system context-registered broadcasts. Device
USB permission and Bluetooth controller behavior remain unverified.
