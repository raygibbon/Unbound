# S02: In-game quick settings

Status: **in progress; not accepted**.

An opt-in `menu_unbound_quick` entry uses a separately named, protected
engine menu and the existing UZDoom menu responder and pause handling. Its
first version links resume, save/load, graphics, audio, touch, controller,
console, the original menu and return to launcher. The existing Options menu
now links to it; this leaves touch and controller button bindings unchanged.
Engine menu controls operate existing cvars and do not change them simply by
opening the menu.

This is an initial entry point, not the completed requested overlay. It still
needs a direct touch and controller entry that preserves existing
bindings, Unbound-specific visual treatment, full settings persistence,
full touch/controller configuration, Android software-keyboard support, and
device tests of pause and input ownership. The existing engine console is
linked but its Android text-entry work belongs to S03.

Validation so far: the optimized Android debug build and host regression
suite passed. After installing the candidate with `adb install -r` and using
the normal launcher to prepare its engine assets, issuing
`menu_unbound_quick` through the native console opened the new menu on the
device. This establishes that the menu definition is packaged and can be
loaded, but does not establish that it is ready for normal use. The text was
too small on the test device. A subsequent optimized candidate was installed
with `adb install -r` (APK SHA-256
`13e9c6623e930a084afe1e6cbe71c472f9892337bfb4fc3edbd7ef213722283c`).
Using the normal launcher with DOOM2 and Brutal Doom, touch navigation from
Options opened the quick menu and its touch settings screen. No existing
control binding was changed.

An explicit Save touch settings action now updates only changed values in the
controller profile selected when the engine started. A host regression checks
unchanged values, bounds and non-finite values. An Android instrumentation
test launched Freedoom with an independently generated test preference file,
invoked the native save command, and verified that the changed opacity reached
the other process without writing unchanged size or sensitivity values. This
does not yet prove the complete launcher return-and-relaunch workflow or the
user's actual controller profiles. The menu still needs larger, touch-friendly
layout and end-to-end tests before acceptance.

The build initially exposed a stale incremental engine archive. The separate
resource dependency fix was verified by the host regression suite and by
checking that the installed archive contains this menu definition. Full
interaction, pause, persistence, styling and gameplay acceptance remain open.
