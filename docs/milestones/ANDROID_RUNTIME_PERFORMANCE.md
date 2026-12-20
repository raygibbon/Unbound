# Android runtime performance investigation

Status: **instrumented capture validated on Freedoom and the removable-card
DOOM2.WAD/mod launch path; user-workload investigation remains in progress**.
A previous real session did not contain native frames or phase markers. The
user reports that several minutes on the in-engine main menu improve menu
responsiveness and subsequent gameplay. The five-minute menu comparison so far
used isolated Freedoom, not the user's full workload; a matched cold-versus-warm
gameplay comparison with that workload remains outstanding. The removable
storage A/B below identifies a launch/read-latency cost but does not explain the
measured in-game frame rates. The root cause remains unknown. The PSS increase
and CPU-frequency changes in the previous capture are observations, not proof
of a cause. The previous collector selected the first sensor's `mStatus`, not
necessarily the aggregate thermal status; the new collector reads
`Thermal Status:` and leaves it unavailable if that field is absent.

## Existing instrumentation

`stat fps` uses engine frame timestamps; `stat think` shows the latest thinker
count and elapsed time; `stat rendertimes` enables hardware renderer profiling;
`stat gpu` depends on renderer/driver support; `stat sound` exposes audio
statistics; `stat ACS` measures ACS; and `profilethinkers` /
`profilecsthinkers` run per-class profiling. Most of these are on-screen or
console statistics, not continuous Android telemetry. ACS is not ZScript.

## Implemented, not yet accepted

- Android native telemetry is enabled by a temporary debug system property at
  engine startup or during an already running engine. The collector chooses a unique
  session value and clears it on normal exit, then waits for a native flush and
  stop acknowledgement. Property changes are checked at game-loop boundaries;
  a stalled engine cannot acknowledge until it resumes. An abrupt collector kill
  can leave the property set. The disabled path reads a shared-memory Android
  property each game-loop iteration but produces no telemetry samples or logs.
- Fixed-size native batches contain individual monotonic frame intervals,
  simulation and display wall times and main-thread CPU times, GC check wall
  time, GC bytes, allocated bytes since the previous check and GC state, music
  update wall time, the most recent thinker tick count/time, and deltas from
  existing VM timing/call counters. VM counters can reset when the VM stat is
  displayed; such intervals are marked unavailable. Thinker values can repeat
  across frames and must not be summed as frame work. GC bytes are the engine
  GC's own accounting, not all native or GPU allocations.
- GLES shader compile, program-link and texture upload calls are counted and
  timed on the CPU; upload bytes are approximate source bytes, not resident GPU memory.
  GLES cache miss creation time and count cover `BindOrCreate`; they are not
  total cache hit/miss statistics. Startup shader, link, upload and miss totals are emitted as a separate
  startup resource record and reset before the first gameplay frame.
  GLES `SDL_GL_SwapWindow` wall time includes waits but is not a GPU timer.
  Vulkan pipeline, shader and upload activity is not captured. The main-thread
  display interval includes event handling, GC and renderer work; it is not a
  standalone renderer CPU timer. These limitations preclude root-cause claims.
- Every emitted frame has a session-local sequence; the collector checks gaps,
  duplicates, order and the final acknowledged sequence before calling a capture
  complete. The final unfinished frame is deliberately omitted because its duration
  is unknown. Frames carry continuous menu state and the actual selected backend.
  The frame buffer splits messages below the device's logcat limit. A device
  probe initially lost 6 of 32 samples to logcat truncation; after the fix,
  all 32 synthetic samples arrived. The probe is an independent Android native
  executable, **not** a run of the game engine.
- Native engine-start, engine-shutdown, first observed menu visibility, level
  load start/completion, and observed level transitions/time resets are logged.
  The hooks were observed in isolated Freedoom menu and map tests. Menu and
  level events remain engine-state observations; a same-map reload or time
  reset does not by itself prove the user's intended restart. Abnormal termination
  may prevent shutdown or final-batch logging.
- The collector records unique sessions, PID observations, readable CPU and
  per-thread procfs counters, system frequency and thermal data, PSS, native
  heap and graphics summaries where Android exposes them, and
  start/end host-device wall-clock correlations. It estimates native event and
  frame alignment from logcat epoch timestamps; round-trip and logging latency
  limit precision. CPU thread data may be inaccessible without root.
- Phase labels can be supplied on stdin, including a pipe, or through the
  separate marker utility while capture is active. Reports include native-frame
  CSV/JSON, a frame-time graph, mean FPS and tail-average 1%/0.1% lows, and
  conditional first 30 seconds and 4:30–5:00 menu-window summaries,
  including system CPU, thread CPU, frequency, PSS and native heap where available. The default
  capture duration includes an extra minute for startup. Empty native captures fail
  explicitly. Low-FPS estimates from short captures are statistically weak.

A data-preserving device test backed up app-private files, preferences and
databases to `/tmp/unbound-perf-appdata-before-20261203.tar` (SHA-256
`10e9ab27d69fa3b8688b2f49debedce6c70f0714702bb816683a21d714862d92`),
checked matching signing certificates and installed the candidate with
`adb install -r`. A private activity launch through `run-as am` was rejected by
Android's package identity check. An Android instrumentation test then launched
the private activity under app identity with a separate test config and save
folder. The first test WAD was an empty provider placeholder and failed; a
verified Freedoom 0.13.0 test IWAD subsequently produced 896 real engine frame
records, an engine-start event, a menu-visible event, and a separate marker.
This was a short transport/engine integration test, not the user's mod or a
five-minute benchmark. The engine process ended without a native shutdown event,
so lifecycle completion is not yet validated. Afterwards the original APK was
restored with `adb install -r` and its SHA-256 matched the pre-test APK
`6d8b338e748a9c6b7215d4dcc1f2a1a508f3ed45c9098e0e10025b990280d9b9`.
No application data was cleared or removed. The standalone test APK and test
files remain installed/in the app cache.

A later isolated Freedoom menu test captured 896 frames with VM, GLES program
link and upload, GC, swap and main-thread render measurements, plus a menu
observation and a manual marker. After changing the thread sampler to a single
`awk` process, three-second requested sample intervals were approximately
3.5–3.9 seconds rather than 5.9–7.0 seconds. Sampling overhead is not yet
quantified. A simultaneous 40-second Perfetto trace identified 5,284 SDLThread
scheduler slices and CPU-frequency data. This is synthetic validation, not an
analysis of the user's warm-up issue.

The optimised `RelWithDebInfo` APK and host suite passed after adding cache-miss
instrumentation and frame-alignment correction. The candidate APK SHA-256 is
`4a9421250155836a9e72f8e0dd9de2f374b843f3fa209da6d556bee056fd0de1`;
the engine CMake configuration reports `-O2 -g -DNDEBUG`. An isolated Freedoom MAP01 run using the corrected frame
alignment captured 1,656 real engine frames, a manual marker, level-load start
and completion, level entry, same-map reload and level-time reset. In that
sample, no frame's measured simulation, display and music wall-time sum
exceeded its frame interval by more than 0.5 ms. This validates a basic
consistency property, not complete timing accuracy. The test reported nonzero
GLES miss, compile, link, upload, swap, GC, render and VM fields. A separate
30-second disabled-path run emitted zero telemetry messages. In one pair of
matched short Freedoom menu tests, Perfetto measured SDLThread CPU time of
12.027 s for the original APK and 12.104 s for the candidate with telemetry
disabled (about 0.6% higher). This single pair has uncontrolled run-to-run
variation and no native FPS baseline, so it does not establish negligible
overhead or gameplay equivalence. The candidate was restored to the original
APK with `adb install -r`; its full SHA-256 matched the original again. A later
isolated run of the original APK verified Android's native-heap allocated and
graphics-memory summary fields; the collector correctly rejected that run for
lacking native frames. These are process-wide snapshots, not per-texture GPU
residency or individual allocation events.

## Perfetto investigation

The connected device provides Perfetto v49. A three-second non-root device-file
trace with `sched` and `freq` was pulled and analysed with the official trace
processor: it contained 5,063 scheduler slices across eight CPUs and 182 CPU
frequency counter samples. A separate 40-second synthetic engine trace also
attributed CPU slices to SDL, audio and driver threads. A five-minute trace and
its clock correlation with native telemetry remain unvalidated. Direct `adb exec-out perfetto -o -` mixed diagnostic text with
the binary on this device; use a device trace file or a robust wrapper instead.
See [Perfetto Android tracing](https://perfetto.dev/docs/learning-more/android),
[CPU scheduling](https://perfetto.dev/docs/data-sources/cpu-scheduling), and
[Android memory summaries](https://developer.android.com/topic/performance/memory/guide/tools-overview).
No permanent system tracing property was changed.

## Remaining investigation and limitations

Continue measuring opt-in/disabled overhead, shutdown handling, capture loss and clock
alignment under the user workload. Engine/menu events, level load and same-map reload, a manual marker,
and basic frame interval consistency have been observed on a synthetic test.
Add Vulkan pipeline/cache and texture/resource instrumentation, renderer GPU
timing where supported, native allocation and finer ZScript profiling, reliable
process restart and loss reporting, and correlate Perfetto with native timestamps.
The host regression suite and optimised APK build/verification pass for this candidate.
Actual GPU timing, complete cache-hit/residency accounting and allocation events remain unavailable; do not infer them from zeroes.

Once ready, use a fixed build, device state, DOOM2.WAD, brutal22test6.pk3 and
identical settings. Record startup and five stationary minutes on the in-engine
main menu; compare the first 30 seconds after confirmed menu visibility with
minutes 4:30–5:00, including frame time, thread activity, compilation, loading,
GPU synchronisation and allocations. Then use the same map, settings and
workload for matched cold and warm gameplay. Document instrumentation overhead,
missing counters and actual phase boundaries. Never introduce a wait or reduce
quality as a workaround.


## Continuation from b6d72e919

The data-preserving backup `/tmp/unbound-perf-appdata-before-b6-followup.tar`
has SHA-256 `10e9ab27d69fa3b8688b2f49debedce6c70f0714702bb816683a21d714862d92`.
The package name, version and signing certificate matched before upgrade. The
new RelWithDebInfo candidate was installed with `adb install -r`; the pulled
installed APK matched candidate SHA-256
`2527ffe9562c8d1674734b2204b0989a2d081e392edd1fb5312dc01d35f0dc26`.
The native build cache confirms `-O2 -g -DNDEBUG`. This candidate remains installed.
The isolated Freedoom stationary-menu validation uses the test-only
configuration and save directory, not the user's profile.

An earlier native run on candidate `bd311edf4a6ce2e78c8a51dde0337ac7ef8fdde86a9cb7dd594656d642642a33`
recorded five minutes of menu and 11,736 consecutive frames. Its stop
acknowledgement matched, but report generation failed on a system-sample record,
so system samples were lost. Reprocessing its native log produced cold and warm
frame summaries; it is not counted as the final end-to-end validation. A later
short live-session test recorded 432 consecutive frames and a matching stop
acknowledgement while the engine remained running. Regression tests now cover
ordinary sample records and a process-group Ctrl-C. The final APK additionally
resets counters at each session boundary to avoid attributing earlier work to a
new recording.

The final candidate produced `/tmp/unbound-menu-five-minute-final/report.html`
and `capture.json`. All 10,906 native frames, sequences 1–10,906, arrived in
order and the engine acknowledged stopping. The 30-second cold and warm menu
windows contain 1,047 and 1,051 frames respectively; mean FPS was 34.90 and
35.00, and 1% lows were 23.36 and 30.65 FPS. This isolated Freedoom test is
not evidence about Brutal Doom or the user's root cause. The report includes
separate startup resource totals, measured system samples and continuous menu
and active GLES state.

A paired exploratory CPU measurement on the same isolated process measured
SDLThread for three eight-second intervals near the warm window with telemetry
on (32.55%, 32.20%, 32.05% of one core) and three intervals after stopping it
(32.94%, 32.55%, 33.18%). Workload variation, timing and the system sampler
confound this small experiment, so it does not establish zero cost or bound
overhead in gameplay. The profiler batches logs and performs no per-frame file
writes; disabled telemetry still checks the shared-memory property each loop.

The final candidate's five-minute recording stopped with its engine process
still alive and the property empty; a subsequent opt-in capture in that running
engine began and produced native frames. The engine changed process during that
short recording and the collector rejected it for a missing stop acknowledgement,
as intended. A full stop acknowledgement in an already-running engine was also
observed in the earlier 432-frame live-session test. The app was left running
after the process transition and no package was restored or uninstalled.

## Removable microSD provider A/B (2026-12-03)

The current library records `DOOM2.WAD` and `brutal22test6.pk3` through
`com.android.externalstorage.documents`, volume `3533-3831` (the removable
microSD). The A run used those provider-backed document references; B used
fully materialized, hash-verified copies in app-private storage. Both used the
same empty test configuration, GLES2, 800x1340 output, and MAP01. Each run
started a fresh engine process. Page-cache state was not cleared or independently
verified, so these results do not represent a guaranteed cold-media test.
The benchmark used its cache-only config and save directories; it did not
change the library, user profiles, saves, mappings, or original content.

Both native captures lasted about 56 seconds and passed sequence, ordering, and
stop-acknowledgement checks. In the matched first 25 seconds after observed
level entry:

| Metric | A: document provider | B: private files |
| --- | ---: | ---: |
| Mean FPS | 88.34 | 88.11 |
| Slowest-1% FPS | 23.83 | 23.98 |
| p99 frame time | 19.63 ms | 24.13 ms |
| BSP worker-wait slow samples | 3 (max 159.8 ms) | 0 |

These are single short runs; the near-identical mean and 1% low do not confirm
that provider I/O causes ongoing gameplay frame stalls. The differing p99 and
small worker-wait sample count are not sufficient to establish causality.

Native cumulative read time was **1.52 s vs 0.061 s** for the WAD and **6.20 s
vs 0.370 s** for the mod (A vs B). Engine-start to level-entry time was **19.33
s vs 9.19 s**. This confirms a substantial storage-path cost during resource
loading, not a steady-state FPS improvement. No persistent resource cache or
runtime/GPU optimization was added.

The paired 75-second Perfetto traces were queried with the pinned local
Trace Processor. A recorded **229 Binder transactions in each direction**
between the engine and `com.android.externalstorage`; mean transaction-to-
receive time was **0.119 ms** engine-to-provider and **0.136 ms** provider-to-
engine (maxima **0.768 ms** and **3.483 ms**). The scheduler trace recorded 62
wakeups of the provider Binder worker attributable to the game engine. B had
no transactions to or from the provider and no game-attributed provider
wakeups; its provider process had four wakeups total. A had 5,457 wakeups
across provider threads, but most were attributed to system_server, the media
provider, or an unknown/kernel waker and must not be assigned to the game.
These counts confirm provider activity in A, but the measured Binder
transaction latencies are too small to explain the aggregate native read time
by themselves. FUSE-specific events were unavailable, leaving kernel FUSE wait
time unmeasured.

At the subsequent device check, `GameActivity` and an engine process were still
active. No further launch, input, process stop, APK install, or app-data action
was attempted.
