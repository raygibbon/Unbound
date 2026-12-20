#include "riftdeck/perf_telemetry.h"
#include <cassert>
#include <string>
#include <vector>
static int calls;
static std::string last;
static std::vector<std::string> messages;
static void sink(const char *s) { ++calls; last = s; messages.emplace_back(s); }
int main() {
    RiftPerfBuffer buffer(sink);
    RiftPerfSample sample{1000000, 16.5, 2, 3, .2, .1, 35, 1.25, 50, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 2};
    for (int i = 0; i < 7; ++i) buffer.push(sample);
    assert(calls == 0);
    buffer.push(sample);
    assert(calls >= 1 && last.find("1000000,16.500,2.000,3.000,0.200,0.100,35,1.250,50") != std::string::npos);
    int afterFull = calls;
    buffer.flush(); assert(calls == afterFull);
    buffer.push(sample); buffer.flush(); assert(calls == afterFull + 1);
    calls = 0; messages.clear();
    sample.frame_ms = sample.simulation_ms = sample.display_ms = sample.gc_ms = sample.music_ms = 1e25;
    for (unsigned i = 0; i < RiftPerfBuffer::capacity; ++i) buffer.push(sample);
    assert(calls > 1);
    unsigned samples = 0;
    for (const auto &message : messages) {
        assert(message.size() < 900);
        for (char c : message) if (c == ' ') ++samples;
    }
    assert(samples == RiftPerfBuffer::capacity);
}
