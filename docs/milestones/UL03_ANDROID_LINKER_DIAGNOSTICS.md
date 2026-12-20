# Android native linker investigation

On 2026-12-02 the workspace filesystem had approximately 188–191 MiB free
and the failed engine build had no `src/libmain.so`. The link command uses NDK
27.0.12077973 and LLD 18.0.1 with ThinLTO. Retrying the existing link command
from its original build directory, changing only the output and dependency-file
paths to `/tmp`, succeeded in 44 seconds and produced a 215 MiB AArch64 shared
library. The observed linker RSS peaked at least 2.4 GiB during sampling; this
is not a measured maximum. The output contained the staged source marker
`5.0.3-riftdeck-g7df2270cea35-dirty-src3932ac1568f7`. The engine archive index
listing passed and no zero-byte `.o` or `.a` files were found. A successful link
does not prove every unused archive member is intact.

The original output could not fit in the measured free space. This is strong
evidence for disk exhaustion as the cause of the failed link, but the original
crash log and kernel log were unavailable; this does not establish the exact
signal mechanism or rule out memory pressure. `dmesg` was permission denied,
and the accessible journal contained no kernel entries. No concurrent linker
or build process was observed during the retry; that is not proof that none
was active during the original failure. This is not evidence of a general NDK
linker defect. Compiler and CMake warnings were not treated as the failure.

The Android build entry points now use an advisory lock for a shared dependency
directory, and the engine entry point checks available space before staging.
The default minimum is 512 MiB; it is a guard, not a guarantee that a clean
build has enough room. `RIFTDECK_DEPS_DIR` can select a filesystem with more
space; a prepared dependency directory or dependency rebuild is needed there.
`RIFTDECK_MIN_FREE_MIB` adjusts the minimum for a known incremental build.
Directly invoking CMake or tools outside these entry points bypasses the lock.
The guard tests cover low space, invalid configuration and lock contention.

Packaging the exact retried library with pinned existing dependencies and a
separate temporary Gradle build directory succeeded. Static verification passed
signature, AArch64 ELF, native dependencies, JNI/SDL exports, resources and the
source marker; APK SHA-256 was
`fc23a8ce8ed29edfc1d1015043e1c84760e546d2bfce67d2ba12307c13a2bea4`.
The standard Cart command correctly stopped at the new low-space guard, so a
successful end-to-end Cart run is not claimed. Device installation failed with
`INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`; installation,
launch, gameplay and device regression checks are not claimed.
