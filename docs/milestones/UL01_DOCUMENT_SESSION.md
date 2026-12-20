# Document session prototype

Status: prototype only. The launcher and UZDoom do not yet use this class.

`DocumentSession` holds each provider descriptor for the lifetime of a session,
creates a private symlink to `/proc/self/fd/<n>` (no content copy), and checks
that the alias can be reopened and independently sought. Providers that return
pipes or cannot support this access are rejected. The original filename is
retained for engine identification. Descriptor lifetime, system-provider
permissions, engine reopening, and cleanup across process termination still need
integration and validation. This approach must not be advertised as working
zero-copy gameplay until those checks pass.

On 2026-12-02 a separately packaged temporary test app was installed on a
Redmi Pad SE 8.7 (24075RP89G). Its private test content provider returned a
four-byte regular file or a pipe. The probe opened a `DocumentSession` alias
twice, performed interleaved seek/read operations and verified the bytes; it
also verified that a pipe was rejected. Logcat reported `PASS reopen,
independent seek/read, reject pipe`. The test app was removed after the test;
the existing application and its data were not removed or replaced. This is
not evidence for the Android system document provider, SD cards, real archives,
UZDoom loading, restart or reboot behavior. Debug APK assembly also passed.

## Provider-backed reopening experiment, 2026-12-02

The `/proc/self/fd` symlink prototype failed against the Android system storage
provider on the Redmi Pad SE 8.7. The current working-tree implementation uses
empty private path markers and intercepts Android `FileSys::myfopen`, reopening
registered documents via `ContentResolver` for each reader. A device test
registered an existing games folder through the system picker and launched its
referenced Doom WAD to the credits screen. A second test registered a separate
folder with a 153-byte test PK3 and launched it alongside that WAD. While the
engine was running, `/proc/<engine pid>/fd` showed descriptors targeting the
original shared-storage WAD and two descriptors targeting the test PK3; both
private path markers were zero bytes. These tests do not establish gameplay,
mod functionality, large-archive behavior, descriptor leak freedom, reboot
persistence, removable storage or performance acceptance. The generated fixture
remains in `Download/UnboundSAFProbe` and its reference and assignment remain
in the test installation.

The host regression suite passed. Android APK assembly passed after an
incremental native rebuild, but static APK verification failed because the
incremental build was invoked without the usual source-version environment
marker. The first full build attempt had stopped on an SDL include path error;
the header was fixed in the checkout and staged source before the incremental
rebuild. A clean, reproducible Cart build and APK verification are still
required. The implementation is uncommitted and incomplete; the application
identity, migration, individual file registration and other acceptance gates
remain open.

The working tree also adds individual document registration with persisted read
grants. On the test device, selecting the generated PK3 through the individual
file picker reported one registered file; after a force-stop and restart the
catalogue database retained one individual mod reference and the mod remained
visible alongside its folder reference. This does not establish behavior after
a device reboot, grant revocation or storage removal. APK assembly and the host
regression suite passed; the source-marker verification issue described above
remains unresolved. These changes are not yet a completed milestone.

A fresh engine build in `/tmp/unbound-clean-build` reused pinned dependency
artifacts, and APK static verification passed including the engine source marker.
The updated Java UI was then packaged against that engine and verified; the
resulting APK SHA-256 was
`aaac1224453298a3b09bd0972c7e5061c8364dcbc50139f9d8e3c5d353ec53b7`.
This is not a full Cart dependency build or a device test of every change. On
the test device, Manage Folders listed both registered folders and their
counts. Removing the generated test folder reference left the original 153-byte
PK3 intact and retained its separate individual-file reference. The host suite
passed with a test for moving mod entries in both directions. Reference-based
pack manifest export remains explicitly unavailable rather than treating a
reference ID as a content checksum. Full rename, cross-ID migration, storage
lifecycle, gameplay, realistic PK3 compatibility and performance gates remain
open.
