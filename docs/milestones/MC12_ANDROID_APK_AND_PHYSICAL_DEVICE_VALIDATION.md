# MC12: Android APK and physical device validation

Status: OPEN.

## Scope

Android APK and physical device validation. Preserve original game presentation and existing layouts.

## Acceptance

Implement and verify the scoped behavior; record exact evidence and unresolved defects.

## Evidence

NOT RUN unless recorded below or in the implementation ledger.

## Current evidence

User confirmed strafe works but reported repeated menu navigation on APK b2dbf7c4382d9e23fd934e6f4fe3cf4eb5e82eb4ee20f677426de493f169daeb. A new controller/diagnostics build and reproduction are pending.

Corrected Cart build at `e1bb0589c` passed APK and signature/ELF verification with SHA-256 `1b16c9ad8d9a11fb33cdc57b24124fa364bc8b159eb9b22ebb60530b2a8b0e4b`. The first build attempt failed on a missing logging declaration; this was corrected. The new APK is not yet installed: a game session was active during the device check. Menu controls and ghost-input reproduction remain NOT RUN.

After the user exited the game, Cart installed the new APK without clearing data and started the launcher. The user reported that the earlier spontaneous cursor movement "looks like it stopped" before this installation. This observation does not establish the cause or prove the new menu-controller behavior; its physical test remains pending.

Cart installed the subsequent accelerometer-joystick fix APK, SHA-256
`fa6f56b6f94200b6a30db9b10971779c073bdf0d368dfb14f6bcd85bcf96958e`,
without clearing app data. On the Redmi tablet the user reports that the menu
cursor stays still while the tablet is untouched. Other menu interactions,
physical controllers and full device acceptance remain NOT RUN.
