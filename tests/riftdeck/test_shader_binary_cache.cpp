#include "common/rendering/gles/shader_binary_cache.h"
#include <cassert>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <string>
#include <vector>
using OpenGLESRenderer::ShaderBinaryCache;
static std::string key(int n) { char value[33]; std::snprintf(value, sizeof(value), "%032x", n); return value; }
int main(int argc, char** argv) {
    assert(argc == 2);
    std::string path = std::string(argv[1]) + "/cache/programs";
    std::filesystem::remove(path); std::filesystem::remove(path + ".tmp");
    {
        ShaderBinaryCache cache(path, 60000); cache.waitLoaded();
        for (int i = 0; i < 128; ++i) cache.put(key(i), i, {uint8_t(i)});
        assert(cache.get(key(0))); // This is now most recently used.
        cache.put(key(128), 128, {42});
        assert(cache.get(key(0)) && !cache.get(key(1)) && cache.get(key(128)));
        cache.put("invalid", 0, {1});
        cache.put(key(500), 0, std::vector<uint8_t>(ShaderBinaryCache::maxBinary + 1));
        assert(!cache.get(key(500)));
        assert(!std::filesystem::exists(path)); // No per-shader write.
    }
    {
        ShaderBinaryCache cache(path, 60000); cache.waitLoaded();
        assert(cache.get(key(0)) && !cache.get(key(1)));
        auto binary = cache.get(key(128)); assert(binary && binary->format == 128 && binary->data == std::vector<uint8_t>{42});
        cache.erase(key(128)); assert(!cache.get(key(128)));
    }
    {
        ShaderBinaryCache cache(path, 60000); cache.waitLoaded(); assert(!cache.get(key(128)) && cache.get(key(0)));
    }
    { std::ofstream out(path, std::ios::binary | std::ios::trunc); out << "ZDC2\xff\xff"; }
    { ShaderBinaryCache cache(path, 60000); cache.waitLoaded(); assert(!cache.get(key(0))); cache.put(key(2), 7, {1,2,3}); }
    { ShaderBinaryCache cache(path, 60000); cache.waitLoaded(); assert(cache.get(key(2))); }
    { std::fstream out(path, std::ios::binary | std::ios::in | std::ios::out); out.seekp(-1, std::ios::end); out.put(0); }
    { ShaderBinaryCache cache(path, 60000); cache.waitLoaded(); assert(!cache.get(key(2))); }
    {
        ShaderBinaryCache cache(path, 60000); cache.waitLoaded();
        std::vector<std::thread> threads;
        for (int t = 0; t < 4; ++t) threads.emplace_back([&cache, t] {
            for (int i = 0; i < 100; ++i) { cache.put(key(t * 100 + i), t, {uint8_t(i)}); cache.get(key(t * 100 + i)); }
        });
        for (auto& thread : threads) thread.join();
    }
    { ShaderBinaryCache cache(path, 60000); cache.waitLoaded(); int found = 0;
      for (int i = 0; i < 400; ++i) { if (cache.get(key(i))) ++found; }
      assert(found == 128); }
    { ShaderBinaryCache cache("/dev/null/programs", 1); cache.waitLoaded(); cache.put(key(1), 1, {1}); }
    std::cout << "PASS: deferred shader cache, LRU, warm reload and corrupt fallback\n";
}
