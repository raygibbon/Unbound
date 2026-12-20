# Android renderer investigation

Status: in progress. The rendering regression has not been fixed or accepted.

## Device and renderer

On the Redmi Pad SE 8.7, SurfaceFlinger reports ARM Mali-G52 MC2 and OpenGL ES
3.2, driver `v1.r49p1-03bet0`. This describes the system compositor's context;
it does not establish the version negotiated by Unbound. Unbound requests ES
2.0 and its GLES renderer selects GLSL 100. Its mapped-buffer setting defaults
to false; an isolated DF01 run used GLES backend 2. The negotiated engine
context version and runtime function availability still need verification.

Unbound already prints the GL version during engine startup, but the ordinary
Android logcat capture does not contain that console output. An isolated
attempt used `-logfile` rather than the supported `+logfile`, so it did not
verify the logfile path. The process working directory was `/`, where a
relative logfile cannot normally be created by the app.
Do not infer the app's context version from SurfaceFlinger's version.

## Upstream comparison

* `emileb/gzdoom`, `uz_5.0_pre`, revision `6f0a067d23df7eb30f735deea5d2ba0fcfaef2c0`, requests GLES 3.1 on mobile, with an explicit GLES 2 option. It also has renderer differences; the context request alone is not evidence that a port improves this workload.
* `glKarin/com.n0n3m4.diii4a`, revision `4a14e1ab186160394ed37dc8c204104bc725b218`, includes a ZDoom GLES renderer with selectable renderer modes and guards that retain GLSL 100 and extension checks on GLES. No device-specific Mali fix has yet been established as applicable to this stall.
* `sub314xxl/Mobile-RPG-Pack`, revision `8493b3a796d41795841c46c1f53b1deab6181e3e`, exposes GLES 2.0, 3.0 and 3.2 selections; its UZDoom engine is a separate submodule at `ae5080779c661a0a9ea43874e7371a8a01c5ca21`. The wrapper alone does not establish the corresponding renderer compatibility or performance.

No upstream renderer change has been adopted; verify the actual context and
compare the relevant code and device results before changing the context.

## Observations

An earlier animated-menu capture with document-provider content showed a worst
frame of 8.98 seconds. Perfetto attributed most of that frame to sleep; the
renderer worker had repeated wakeups from an external-storage provider binder
thread. This is evidence of a storage-backed wait in that run, not proof that
the same bottleneck applies to private local files or DF01. A Vulkan attempt
failed the engine's minimum device requirements, so no valid Vulkan comparison
is available.

DF01 was launched using hash-verified private copies of DOOM2.WAD and
brutal22test6.pk3, an isolated copy of the active configuration, and a separate
test save directory. The first capture received 1,432 native frames from level
tic 1 but is marked incomplete because the engine ended before capture stop was
acknowledged. Within the received samples, the first 30 seconds averaged 20.75
FPS and the worst frame was 522 ms; the following 30 seconds averaged 16.50
FPS. These are exploratory figures, not an accepted benchmark: the player died
and the capture is incomplete. Raw data is at `/tmp/unbound-df01-private`.

No user saves or profiles were cleared, and no user content was changed. The
automated isolated run is not a substitute for representative Horde combat.

A repeat with capture started before launch and stopped before the test ended
is complete: 1,374 ordered frames, no missing samples, and an acknowledged
stop. It started at level tic 1. The first 30 seconds averaged 25.62 FPS
(95th-percentile frame time 57.19 ms; worst frame 527.38 ms); seconds 30–60
averaged 18.65 FPS (95th percentile 70.31 ms; worst 84.51 ms). The run included
an automated fire input and subsequently user interaction, so its workload
is not controlled enough for a causal comparison. Across the capture the GLES
diagnostics recorded zero map/unmap calls, consistent with mapped buffers
being disabled. Data and HTML report: `/tmp/unbound-df01-private-repeat`.
The user observed that this private-copy run looked smooth; that observation
and these samples do not prove why it differed from the previous experience.

The user subsequently reported that DF01 using the runner's default provider
mode ran poorly again, while the explicit private mode ran perfectly. This is
strong comparative evidence for investigating the storage path, but the runs
were not controlled enough to quantify its contribution. In normal launches,
`DocumentSession` represented selected content by private marker paths and
reopened the source through `ContentResolver`; private benchmark mode instead
used verified local copies.

The normal launcher now uses the benchmark's extracted `PrivateContent` copy
implementation for document-backed content. Copies are stored separately from
the library under `files/launch-content/content/<sha256>/<name>`, verified
before reuse, and copied through a temporary file with size and fingerprint
checks and a free-space reserve. Copy failures stop launch. The original
library identities, selection order, profiles and control arguments remain
in use. The launcher displays copy and verification progress.

On the Redmi Pad, the signed RelWithDebInfo candidate was installed using
`adb install -r` after a private-data backup. The normal launcher started the
animated Brutal Doom title with direct private paths for the selected WAD and
PK3, and the on-device copies matched their expected hashes. A second normal
launch reused those files. Host regressions and the Android private-copy
regression passed. The user reported the normal launch felt good after a
couple of seconds. DF03 gameplay and a controlled comparison remain to be
validated; no claim of full Horde acceptance is made.
