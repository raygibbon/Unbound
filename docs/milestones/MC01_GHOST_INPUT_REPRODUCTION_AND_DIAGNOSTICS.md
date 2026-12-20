# MC01: Ghost input reproduction and diagnostics

Status: OPEN.

## Scope

Ghost input reproduction and diagnostics. Preserve original game presentation and existing layouts.

## Acceptance

Implement and verify the scoped behavior; record exact evidence and unresolved defects.

## Evidence

NOT RUN unless recorded below or in the implementation ledger.

## Current evidence

User reports the menu skull moves up and down and menu touches can move or select repeatedly. A disabled-by-default touch_debug trace now records SDL2 touch device/finger IDs, timestamps, normalized/window coordinates, ownership, key edges and duplicate downs. A trace of the reported sequence has not yet been captured; no cause is claimed.

The first trace implementation wrote to the engine console rather than logcat; commit `9a34390e9` corrects this and records controller key edges. APK SHA-256 `8509a37e159025ee219e9f9c0f6e5ecbcfd18e6e5b6c873d719bd3f72b3af7f7` passed Cart verification and was installed after the user's game session ended.

The subsequent reproduction recorded joystick axis-2 menu navigation after
touch release with no physical controller listed. SDL2's Android backend
registers the accelerometer as a joystick by default. Commit `71b96c5c1`
disables that virtual joystick; after installing the fix, the user reports
that the menu cursor stays still while the tablet is untouched. Other menu and
controller regressions remain open.
