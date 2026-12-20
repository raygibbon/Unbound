// Standalone device probe for the bounded native telemetry transport; no game data used.
#include "riftdeck/perf_telemetry.h"
#include <android/log.h>
#include <sys/system_properties.h>
#include <unistd.h>
static char session[PROP_VALUE_MAX];
static void output(const char *s) { __android_log_print(ANDROID_LOG_INFO, "UnboundPerf", "session=%s %s", session, s); }
int main() {
    __system_property_get("debug.unbound.perf", session);
    if (!session[0]) return 2;
    RiftPerfBuffer buffer(output);
    uint64_t previous = RiftPerfNowNs();
    for (int i = 0; i < 32; ++i) {
        usleep(16000);
        uint64_t now = RiftPerfNowNs();
        buffer.push({now, (now - previous) / 1e6, 0, 0, 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        previous = now;
    }
    buffer.flush();
    return 0;
}
