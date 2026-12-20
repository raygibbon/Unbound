// Bounded, opt-in Android frame telemetry. No file I/O or per-frame logging.
#pragma once
#include <stdint.h>
#include <stdio.h>
#include <time.h>

struct RiftPerfSample {
    uint64_t timestamp_ns;
    double frame_ms, simulation_ms, display_ms, gc_ms, music_ms;
    int level_time;
    double thinker_ms;
    int thinker_count;
    double shader_ms, texture_upload_ms;
    uint64_t shader_count, texture_upload_count, texture_upload_bytes;
    double swap_ms;
    uint64_t gc_bytes, gc_allocated_bytes;
    int gc_state;
    double simulation_cpu_ms, display_cpu_ms;
    double pipeline_ms;
    uint64_t pipeline_count;
    double vm_ms;
    int vm_calls;
    double render_cpu_ms, render_wall_ms;
    double texture_miss_ms;
    uint64_t texture_miss_count;
    uint64_t sequence;
    int menu_state, backend;
};

class RiftPerfBuffer {
public:
    static constexpr unsigned capacity = 8;
    using Sink = void (*)(const char *);
    explicit RiftPerfBuffer(Sink callback) : sink(callback) {}
    void push(const RiftPerfSample &sample) {
        samples[count++] = sample;
        if (count == capacity) flush();
    }
    void flush() {
        if (!count) return;
        // Android logcat may truncate messages near 1 KiB. Split batches by
        // encoded length as well as sample count to avoid silently losing data.
        char message[900] = "frames";
        size_t length = 6;
        for (unsigned i = 0; i < count; ++i) {
            const auto &s = samples[i];
            char item[512];
            int written = snprintf(item, sizeof(item),
                " %llu,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%.3f,%d,%.3f,%.3f,%llu,%llu,%llu,%.3f,%llu,%llu,%d,%.3f,%.3f,%.3f,%llu,%.3f,%d,%.3f,%.3f,%.3f,%llu,%llu,%d,%d",
                (unsigned long long)s.timestamp_ns, s.frame_ms, s.simulation_ms,
                s.display_ms, s.gc_ms, s.music_ms, s.level_time, s.thinker_ms, s.thinker_count,
                s.shader_ms, s.texture_upload_ms, (unsigned long long)s.shader_count,
                (unsigned long long)s.texture_upload_count, (unsigned long long)s.texture_upload_bytes, s.swap_ms, (unsigned long long)s.gc_bytes,
                (unsigned long long)s.gc_allocated_bytes, s.gc_state, s.simulation_cpu_ms, s.display_cpu_ms, s.pipeline_ms, (unsigned long long)s.pipeline_count, s.vm_ms, s.vm_calls, s.render_cpu_ms, s.render_wall_ms, s.texture_miss_ms, (unsigned long long)s.texture_miss_count, (unsigned long long)s.sequence, s.menu_state, s.backend);
            if (written < 0 || (size_t)written >= sizeof(item)) continue;
            if (length + (size_t)written >= sizeof(message)) {
                sink(message);
                snprintf(message, sizeof(message), "frames");
                length = 6;
            }
            for (int j = 0; j <= written; ++j) message[length + j] = item[j];
            length += written;
        }
        if (length > 6) sink(message);
        count = 0;
    }
private:
    Sink sink;
    RiftPerfSample samples[capacity]{};
    unsigned count = 0;
};

inline uint64_t RiftPerfNowNs() {
    timespec t{};
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (uint64_t)t.tv_sec * 1000000000ull + (uint64_t)t.tv_nsec;
}

inline uint64_t RiftPerfThreadCpuNs() {
    timespec t{};
    clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
    return (uint64_t)t.tv_sec * 1000000000ull + (uint64_t)t.tv_nsec;
}

#ifdef __ANDROID__
bool RiftPerfIsEnabled();
void RiftPerfLevelEvent(const char *name);
void RiftPerfRecordShader(uint64_t elapsed_ns);
void RiftPerfRecordPipeline(uint64_t elapsed_ns);
void RiftPerfRecordSwap(uint64_t elapsed_ns);
void RiftPerfRecordTextureUpload(uint64_t elapsed_ns, uint64_t bytes);
void RiftPerfRecordTextureMiss(uint64_t elapsed_ns);
enum RiftPerfStorageAsset { RP_STORAGE_IWAD, RP_STORAGE_MOD, RP_STORAGE_ASSET_COUNT };
enum RiftPerfStorageSource { RP_STORAGE_DOCUMENT, RP_STORAGE_PRIVATE, RP_STORAGE_SOURCE_COUNT };
void RiftPerfRecordStorageOpen(int asset, int source, uint64_t elapsed_ns, bool success);
void RiftPerfRecordStorageRead(int asset, int source, uint64_t bytes, uint64_t elapsed_ns);
void RiftPerfRecordStorageSeek(int asset, int source, uint64_t elapsed_ns);
void RiftPerfRecordStorageDecompression(uint64_t bytes, uint64_t elapsed_ns);
#endif

// Opt-in GLES call timing; labels identify the statically selected call site.
enum RiftPerfGLOp { RP_BIND_TEXTURE, RP_TEX_IMAGE, RP_TEX_SUBIMAGE, RP_MIPMAP,
    RP_BUFFER_DATA, RP_BUFFER_SUBDATA, RP_MAP, RP_UNMAP, RP_DRAW_ELEMENTS,
    RP_DRAW_ARRAYS, RP_READ_PIXELS, RP_FINISH, RP_FLUSH, RP_FENCE, RP_WAIT_SYNC,
    RP_FRAMEBUFFER, RP_BSP_WAIT, RP_SPRITE_SETUP, RP_TRIM, RP_DECODE, RP_RENDER_VIEW, RP_END_2D, RP_OVERLAYS, RP_GL_COUNT };
#ifdef __ANDROID__
void RiftPerfRecordGLCall(int op, const char *site, uint64_t wall, uint64_t cpu);
struct RiftPerfGLScope {
    int op; const char *site; bool active; uint64_t wall, cpu;
    RiftPerfGLScope(int o, const char *s) : op(o), site(s), active(RiftPerfIsEnabled()),
        wall(active ? RiftPerfNowNs() : 0), cpu(active ? RiftPerfThreadCpuNs() : 0) {}
    ~RiftPerfGLScope() { if (active) RiftPerfRecordGLCall(op, site, RiftPerfNowNs()-wall, RiftPerfThreadCpuNs()-cpu); }
};
#define RIFT_PERF_GL(op, site, expression) ([&]() { RiftPerfGLScope scope(op, site); return (expression); }())
#else
#define RIFT_PERF_GL(op, site, expression) (expression)
#endif
