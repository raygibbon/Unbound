# T00 OVERLAY AUDIT AND REFERENCE RESEARCH

Status: OPEN; implementation and acceptance are not complete.

## Objective and scope

Audit current overlay and references. Preserve the game presentation and existing user settings.

## Dependencies

Existing RiftDeck touch and Android build baseline.

## Implementation tasks

- Implement the scope using the shared core and the RiftDeck adapter where applicable.
- Review compatibility with existing layouts, controls and physical controllers.

## Acceptance criteria

- The scoped behavior works without changing the original game HUD or default classic turning.
- Existing settings and input ownership remain safe.

## Automated tests

- Add focused regression tests for the implemented behavior and run the host suite.

## Manual validation

- Verify relevant behavior on an Android device, including lifecycle and multitouch where applicable.

## Evidence

NOT RUN unless recorded in the implementation ledger.

## Audit and references

The existing Java editor persists normalized coordinates under `layout.<role>.x/y`
in activity preferences and sends `+touch_<role>_x/y` tokens at launch. Touch
settings use the `touch.*` preference keys and engine CVARs. No schema reset is
needed for added optional settings; existing stored values take precedence.
The native overlay owns pointers until release, merges touch axes into SDL
controller axes, and clears state on menu/focus/controller transitions. The
owner previously confirmed classic left/right turning on the tablet. The editor
currently uses independent preview geometry and supports dragging only. The
runtime draws into UZDoom's 2D layer at its framebuffer resolution, not a
separate native-display overlay. These remain design limitations.

[Delta Touch](https://opentouchgaming.com/delta-touch/),
[Quad Touch](https://opentouchgaming.com/quad-touch/) and
[Zeta Touch](https://opentouchgaming.com/zeta-touch/) advertise configurable
touch controls; their proprietary implementation and artwork were not copied.
[Activision's controls guide](https://blog.activision.com/call-of-duty/2019-10/Getting-a-Grip-on-the-Call-of-Duty-Mobile-Controls.html)
describes resizing and rearranging controls. The MIT-licensed
[RetroTouch project](https://github.com/Andiweli/RetroTouch) describes a
separate engine adapter, normalized layouts and pointer-ID ownership; it was
reviewed for architecture only, and its implementation was not imported.
Further reference and source-level review remains open.

The published RetroTouch beta.12 source archive was also inspected read-only
(SHA-256 `ba5abc3f6db9d5081bfe1d69d8ed47028ae1879fbf37e758e84d00a0ed8141ee`).
Its Android view maps pointer IDs to owned controls, explicitly resets input on
cancellation, and exposes action/movement/look callbacks to a game bridge. Its
editor and safe-inset handling are Android View based; RiftDeck's requested C17
core and renderer integration remain separate. No reference source was copied.
