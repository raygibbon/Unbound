# R7: Gameplay performance and stability

Status: OPEN (not accepted). Depends on: R6.

## Baseline
No measured performance baseline yet.

## P0: Brutal Doom Horde Level 3 performance incident (2026-12-01)

Start immediately in parallel with remaining input and launcher work; do not wait for R6 acceptance. User reports Horde mode level 3 is unplayable, including its starting menu, whereas Hell on Earth runs smoothly on the Redmi Pad SE 8.7. Changing sector lighting to Classic and disabling graphics effects produced only slight improvements. These are qualitative observations, not measured FPS. Confirm exact mod version, IWAD, map identifier, skill, menu scene and APK before benchmarking; do not assume the previously imported Brutal Doom version is the same workload.

1. **P0-A build audit:** Check actual CMakeCache.txt, compile commands and native binary for optimisation level and debug assertions. tools/riftdeck/build-android-engine.sh does not explicitly select CMAKE_BUILD_TYPE; root CMake falls back to Debug if unset, but toolchain or cache may set another value. Verify rather than assume. Establish reproducible explicit Release/RelWithDebInfo builds with symbol files for profiling; validate APK identity and compare like-for-like settings.
2. **P0-B paired baseline:** Capture the Horde level starting menu, idle scene and active combat versus Hell on Earth at identical settings and thermal conditions. Measure game tick, render CPU, GPU/frame timing, actor/thinker counts, sprite/draw counts, lights, allocations, audio and VM costs. Capture exact mod/map identity, p50/p95/p99 frame times and repeated runs. Use existing diagnostics and Simpleperf/engine profiler; add bounded opt-in instrumentation if needed.
3. **P0-C isolate:** Compare normal vs freeze (verify actual simulation pause semantics), reduced resolution, effects disabled, menu open/closed and fixed camera. Separate simulation cost, renderer submission, GPU fill and synchronisation. A slight settings improvement does not prove CPU limitation.
4. **P0-D ARM64 VM:** Root CMakeLists.txt enables HAVE_VM_JIT for x86_64; src/common/scripting/jit/jitintern.h uses asmjit/x86.h and X86Compiler. Normal ARM64 builds therefore lack this x86 JIT. Confirm actual runtime VM backend, profile interpreter dispatch and native calls; compare desktop JIT enabled/disabled where supported and Android reference port on identical content. Optimise interpreter or measured native hotspots first; assess ARM64 JIT as a separate feasibility project only if evidence warrants it. Never enable x86 codegen on ARM or claim a JIT port exists.
5. **P0-E repair:** Apply measured data-oriented C++ / C11 / NEON / GLES improvements in small commits. Keep same gameplay, effects, mod semantics and save compatibility. Test each change against paired workload; reject changes within noise or causing regressions.
6. **P0-F acceptance:** Aim for playable Horde performance (initial target stable 30 FPS where feasible, then 60 FPS); preserve smooth Hell on Earth and original visual settings. Record actual results and sustained thermal behaviour. Device evidence remains NOT RUN until collected. No automatic quality reduction as a substitute for optimisation.

Source audit references: [root build configuration](https://github.com/raygibbon/RiftDeck/blob/eb3e0de24cd08b66e4a55f3c2437791a88746bbc/CMakeLists.txt#L280), [JIT implementation](https://github.com/raygibbon/RiftDeck/blob/eb3e0de24cd08b66e4a55f3c2437791a88746bbc/src/common/scripting/jit/jitintern.h), [Android build script](https://github.com/raygibbon/RiftDeck/blob/eb3e0de24cd08b66e4a55f3c2437791a88746bbc/tools/riftdeck/build-android-engine.sh).

## Scope and implementation
Measure baseline FPS/frame times, input responsiveness, memory, thermal behavior and audio glitches; optimize measured bottlenecks; settings presets; lifecycle and repeated launches; no quality regressions.

## References
UZDoom renderer and profiler; Android performance tooling; Redmi Pad SE 8.7 then Pixel 7 if available.

See [reference registry](../REFERENCES.md) for source provenance and licence rules.

## Acceptance gate
Record reproducible 30-minute sessions and frame-time distributions on representative base/mod content; aim for 60 FPS where hardware permits, document actual results and tradeoffs; no critical crashes, sustained leaks or stuck inputs; resume/relaunch tests.


## R07-C: Hybrid data-oriented C++ / C11 / ARM64 / GPU optimisation campaign

Status: OPEN; no measured speedups or device acceptance yet. Execute after a reproducible baseline, prioritising the active Android hardware renderer. Preserve UZDoom gameplay, ZScript, mod support and upstream integration. Do not rewrite the engine, introduce a general optimisation framework, or replace C++ solely for language preference.

### Language and Android architecture strategy
- Preserve the existing UZDoom C++20 engine and upstream interfaces. Use data-oriented, procedural C++ as the primary strategy for hot engine code: simple structures, functions, contiguous storage, predictable access and bounded allocations; use RAII, constexpr, templates and type safety where useful.
- Use C11 selectively for standalone bulk numerical kernels, pixel blending, texture conversion, audio sample processing and software rendering loops where a clean interface and benchmark justify extraction. C++ is equally valid for these kernels. Do not assume C is faster.
- Use ARM64 NEON intrinsics in either language, with portable scalar fallbacks and existing x86 SIMD support. Keep dispatch outside inner loops; avoid per-element language-boundary calls.
- Optimise the active OpenGL ES hardware path first when profiles warrant it: batch compatible draws, reduce redundant state changes and uploads, improve shader efficiency, minimise CPU/GPU synchronisation and bandwidth. Preserve rendering semantics and mod compatibility.
- Use Android NDK Clang with target-scoped language standards and flags; compare O2/O3, ThinLTO and optional PGO using equivalent release workloads. Preserve cross-platform builds.
- Prefer measured improvements to cache locality, structure-of-arrays or array-of-structures layout as appropriate, spatial indexing, traversal, allocation reuse and redundant work. Do not globally ban object-oriented features or STL; avoid virtual dispatch, pointer chasing and heap churn only where they are measured costs. Avoid unnecessary threading, false sharing and contention.
- Evaluate sustained frame pacing, thermal throttling, memory and battery/power impact on real Android devices. Do not trade visual quality, gameplay fidelity, input responsiveness or mod support for headline FPS.

### Reference audit
Compare [Emile's Android fork at 6f0a067](https://github.com/emileb/gzdoom/tree/6f0a067d23df7eb30f735deea5d2ba0fcfaef2c0) against [RiftDeck at 101b079](https://github.com/raygibbon/RiftDeck/tree/101b079fd5148e8d67f3166b990166b0d1f969a8). Both contain the GLES backend; Emile's mobile/Android_src.mk defines NO_SSE. Both inspected software lighting implementations use 1.0f / (dist2 * 0.01f) in the NO_SSE branch, which is not mathematically equivalent to reciprocal square root. Treat this as a correctness investigation, not a verified performance defect. Audit Android-specific context selection and ETC1 reference code for relevance, licensing, and actual usage before borrowing anything. Differences between engine revisions are not automatically mobile optimisations.

### Ordered work packages
| ID | Work | Evidence / gate |
| --- | --- | --- |
| R07-C00 | Capture release-build CPU profiles with Simpleperf, GPU/frame traces where supported, renderer identity, resolution, frame pacing, memory and thermal baseline. Use reproducible vanilla and heavy-mod workloads on Redmi Pad SE 8.7; Pixel 7 if available. | Record exact APK, device, content, settings, p50/p95/p99 frame times and CPU hotspots; distinguish CPU from GPU limits. |
| R07-C01 | Audit GLES renderer state changes, draw submission, texture uploads, dynamic-light packing and vertex processing. Compare Emile-specific changes with current upstream. | Identify measured costs; avoid quality reductions masquerading as optimisations. |
| R07-C02 | Profile actor simulation, collision, particles and ZScript native/VM boundaries under heavy mods. | Rank inclusive/exclusive costs and call counts; preserve simulation order, RNG and scripting semantics. |
| R07-C03 | Optimise measured hotspots in data-oriented C++; selectively extract standalone C11 bulk kernels when justified. Prioritise algorithms, allocation reuse, cache locality, batching and spatial indexing. | Scalar reference, differential tests, standalone microbenchmarks and end-to-end benchmarks. |
| R07-C04 | Add ARM64 NEON variants where profitable; retain portable scalar C11 or C++ fallback and existing x86 acceleration. | Verify tails, alignment, bounds, aliasing, overflow, floating-point tolerances and dispatch. |
| R07-C05 | If software renderer is relevant, audit r_draw_pal.cpp AddLightsColumn and other NO_SSE branches, r_draw_rgba.cpp AddTiltedLights / DrawTiltedSpan, existing SSE2 span/wall/sprite kernels, and r_particle.cpp DrawMaskedSegsBehindParticle. | Investigate reciprocal-square-root mismatch separately from speed changes; compare lighting against intended reference, handle zero/nonfinite distances, preserve portal and draw order. Do not optimise inactive paths ahead of measured active ones. |
| R07-C06 | Profile texture conversion, decompression, loading and audio only if traces identify material costs. | Preserve format handling, audio output and mod load order; compare cold/warm loading and memory. |
| R07-C07 | Evaluate release -O2/-O3, ThinLTO and optional PGO with equivalent settings. | No global fast-math; retain only measured gains and verify ABI/build compatibility. |
| R07-C08 | Run full regression and sustained performance validation. | Base games, legally supplied Brutal Doom and other representative mods, touch/controller, saves, audio, lifecycle, sanitizers and 30-minute device runs; record thermal throttling and power/battery observations where measurable. |

### Implementation constraints
- Use the existing C++20 standard for C++ changes; extracted C kernels use ISO C11 (target-scoped C_STANDARD 11 / C_STANDARD_REQUIRED ON or equivalent). Choose C11 or C++ based on measured performance, maintainability and upstream compatibility; use extern "C" guards on C-compatible headers. No unnecessary runtime dependency or per-pixel C/C++ boundary call.
- Keep upstream C++ interfaces and scalar/reference paths. Use fixed-width types, explicit buffer lengths and documented alignment/ownership. Keep architecture-specific code guarded.
- Each candidate must have a named original function, source location, profile evidence, test vectors, benchmark commands and results. Compare identical content, renderer, resolution, visual settings and thermal conditions over repeated runs. Record variance and regressions.
- Accept only meaningful repeatable gains beyond measurement noise with no material end-to-end regression; reject or revert unsuccessful rewrites. Do not claim an FPS gain from microbenchmarks alone.
- Keep correctness changes separate from performance changes. Preserve licensing and provenance; never copy proprietary assets.
- Device-dependent checks without access remain NOT RUN/BLOCKED, never PASS. Continue independent tasks while documenting blockers. Update implementation ledger and compatibility matrix. Human release acceptance remains unchanged.

## Required evidence
- [ ] Scoped commits and exact engine, dependency and APK revisions/hashes.
- [ ] Automated tests with commands, exit codes and logs; do not suppress failures.
- [ ] Device tests where applicable, including device/OS and exact content versions; record observed results, not inferred success.
- [ ] Regression checks for previously accepted milestones; preserve user data.
- [ ] Update [compatibility matrix](../COMPATIBILITY_MATRIX.md) and [implementation ledger](../IMPLEMENTATION_STATUS.md), including blockers and residual risks.
- [ ] Independent human review and explicit acceptance before public release; implementation may advance under the roadmap execution policy.

## Evidence / unresolved defects
2026-12-01: The previous engine and SDL, OpenAL, mpg123 and FluidLite native
builds used Debug without compiler optimization. Codec libraries used Release.
ARM64 does not enable the existing x86-64 VM JIT and falls back to `VMExec`.
Upstream's existing per-file fast-math options are unchanged; no global
fast-math option was added. Existing optimized UZDoom configurations also enable
ThinLTO when the toolchain supports it.

Commit `f1df0e395` adds Debug, Release (-O3), RelWithDebInfo (-O2 with debug
symbols, default) and Profiling (-O2 with debug symbols and frame pointers)
native profiles, independent of debug APK signing. CMake reconfigures affected
native targets when profiles change. Host regression suite and Cart ARM64 debug
APK build/verification passed; effective engine flags include `-O2 -g -DNDEBUG`
and `-flto=thin`. OpenAL's upstream RelWithDebInfo configuration intentionally
uses `_DEBUG` instead of `NDEBUG`. Unstripped engine symbols remain in the build
tree. APK SHA-256 `4bcc5df0fe2c24b9654abe113c86cf14d2425256d384f66fc0570ca4bcdd325b`
was installed on the Redmi tablet with Cart's data-preserving upgrade after the
user exited the game. On returning to the Horde workload, the user reported it
was running "really well". Full gameplay, audio and device regression tests
remain pending.

On the Redmi Pad SE 8.7, Android 16, user supplied the slow Horde Level 3 menu
or gameplay workload on the earlier installed debug-native APK. A 10-second
Simpleperf app CPU sample recorded 2,460 samples with no reported loss. Its
largest sampled functions included OpenAL cubic resampling (22.28%), OPL3 slot
processing (15.04%), OpenAL atomic load and mix wait (6.30% and 5.57%), and
checked VM execution (1.50%). Percentages cover sampled CPU time across all
app threads and do not establish frame time, GPU cost or causal bottlenecks.
The optimized build's 10-second sample recorded 1,759 samples with no reported
loss. Leading sampled functions included OPL3 slot processing (19.22%), OpenAL
cubic resampling (7.16%), OPL3 generation (5.51%) and OpenAL filtering (3.75%).
Scene and thread scheduling may differ; these percentages do not establish
FPS, a causal performance comparison, or the remaining bottleneck. Exact
mod/IWAD versions, scene and settings, frame-time distributions, CPU/GPU
isolation and complete gameplay regressions are NOT RUN. Raw diagnostic and
profile files remain in temporary storage, not Git.
