# MC02: Root-cause repair and regression tests

Status: OPEN.

## Scope

Root-cause repair and regression tests. Preserve original game presentation and existing layouts.

## Acceptance

Implement and verify the scoped behavior; record exact evidence and unresolved defects.

## Evidence

NOT RUN unless recorded below or in the implementation ledger.

## Current evidence

Audit identified a cancellation hazard: releasing a captured direct menu touch at its old coordinates can activate an item. Cancellation now sends release outside menu items. Whether this caused the reported repeated navigation remains unproven.

During the user's untouched-menu reproduction, diagnostic logs recorded repeated
SDL joystick instance 0 axis-2 positive key events after the touch controls had
released. That key navigates down in the engine menu. Android's input device
list showed no physical game controller, and SDL2's Android joystick backend
registers the device accelerometer as a three-axis joystick by default. Android
joystick initialization now disables this virtual accelerometer joystick while
retaining normal physical controller support. The host regression suite passes,
and the user confirms the menu cursor stays still while the tablet is untouched
on the installed fix build. Physical controller and broader regression testing
remain NOT RUN.
