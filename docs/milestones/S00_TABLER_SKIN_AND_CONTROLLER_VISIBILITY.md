# S00: Tabler skin and controller visibility

Status: OPEN; physical-device and full acceptance checks remain NOT RUN.

## Implemented and host-verified

- Commit `c4ffe5b6f` vendors the MIT-licensed Tabler outline SVGs at upstream
  revision `273b383392db26a84eca0046df405c438fae47fa`, adds a reproducible
  offline atlas generator, renderer and editor skin selection, visual-only
  joystick interpolation, and portable controller-activity visibility state.
- Commit `e5eba6f02` adds an independently editable visibility control,
  last-controller access recovery when the toggle is disabled, and the optional
  `rift_toggle_overlay` command for an existing engine key binding.
- The host suite, including portable controller activity/disconnect transitions,
  input ownership, layout contract and configuration checks, passed.
- The earlier `c4ffe5b6f` optimized Android build and APK verification passed
  (SHA-256 `eec2c10e3a8a46d4511cc0988df8322e58cfe92c47f032246e6f85f49c9a8c5c`).
  It does not include the later visibility control and was not installed.

## Remaining work

The later APK build and physical-device visual, input, controller, context,
audio, texture lifecycle and Horde performance checks are pending. The current
controller binding is an engine console/key-binding command, not a dedicated
launcher setting. Manual toggle persistence across launches, fully integrated
clean-screen recovery and its configuration UI, editor animation and complete
visibility/migration tests are not finished. Existing input context coverage
and physical controller noise/hotplug behavior also need real-device validation.
