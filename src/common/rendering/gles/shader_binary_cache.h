// Bounded, asynchronous GLES program-binary cache. GPL-3.0-or-later.
#pragma once
#include <chrono>
#include <condition_variable>
#include <cstdint>
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <iterator>
#include <list>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

namespace OpenGLESRenderer {
class ShaderBinaryCache {
public:
    struct Binary { uint32_t format; std::vector<uint8_t> data; };
    using Value = std::shared_ptr<const Binary>;
    static constexpr size_t maxEntries = 128, maxBytes = 32 * 1024 * 1024, maxBinary = 1024 * 1024;
    explicit ShaderBinaryCache(std::string path, unsigned debounceMs = 2000)
        : path_(std::move(path)), debounce_(debounceMs), worker_(&ShaderBinaryCache::runSafe, this) {}
    ~ShaderBinaryCache() {
        { std::lock_guard<std::mutex> lock(mutex_); stop_ = true; }
        changed_.notify_one();
        worker_.join();
    }
    ShaderBinaryCache(const ShaderBinaryCache&) = delete;
    ShaderBinaryCache& operator=(const ShaderBinaryCache&) = delete;
    Value get(const std::string& key) {
        std::lock_guard<std::mutex> lock(mutex_);
        auto it = entries_.find(key);
        if (it == entries_.end()) return {};
        if (std::next(it->second.order) != lru_.end()) {
            lru_.splice(lru_.end(), lru_, it->second.order);
            dirty_ = true; changedAt_ = std::chrono::steady_clock::now(); changed_.notify_one();
        }
        return it->second.value;
    }
    void put(const std::string& key, uint32_t format, std::vector<uint8_t> data) {
        if (!validKey(key) || data.empty() || data.size() > maxBinary) return;
        auto value = std::make_shared<Binary>(Binary{format, std::move(data)});
        std::lock_guard<std::mutex> lock(mutex_);
        insert(key, value);
        dirty_ = true; changedAt_ = std::chrono::steady_clock::now(); changed_.notify_one();
    }
    void erase(const std::string& key) {
        std::lock_guard<std::mutex> lock(mutex_);
        auto it = entries_.find(key);
        if (it == entries_.end()) return;
        bytes_ -= it->second.value->data.size(); lru_.erase(it->second.order); entries_.erase(it);
        dirty_ = true; changedAt_ = std::chrono::steady_clock::now(); changed_.notify_one();
    }
    // Intended for tests and controlled shutdown, never for the rendering loop.
    void waitLoaded() { std::unique_lock<std::mutex> lock(mutex_); loaded_.wait(lock, [this] { return loadedDone_; }); }
private:
    struct Entry { Value value; std::list<std::string>::iterator order; };
    using Record = std::pair<std::string, Value>;
    static bool validKey(const std::string& key) {
        if (key.size() != 32) return false;
        for (char c : key) if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        return true;
    }
    static uint32_t checksum(const std::vector<uint8_t>& data) {
        uint32_t h = 2166136261u; for (uint8_t c : data) h = (h ^ c) * 16777619u; return h;
    }
    void insert(const std::string& key, Value value) {
        auto old = entries_.find(key);
        if (old != entries_.end()) { bytes_ -= old->second.value->data.size(); lru_.erase(old->second.order); entries_.erase(old); }
        while (!lru_.empty() && (entries_.size() >= maxEntries || bytes_ + value->data.size() > maxBytes)) {
            auto victim = entries_.find(lru_.front()); bytes_ -= victim->second.value->data.size(); entries_.erase(victim); lru_.pop_front();
        }
        lru_.push_back(key); bytes_ += value->data.size(); entries_.emplace(key, Entry{std::move(value), std::prev(lru_.end())});
    }
    std::vector<Record> read() {
        std::ifstream in(path_, std::ios::binary); char magic[4]; uint32_t count = 0; size_t total = 0;
        if (!in.read(magic, 4) || std::string(magic, 4) != "ZDC2" || !in.read((char*)&count, 4) || count > maxEntries) return {};
        std::vector<Record> result;
        for (uint32_t i = 0; i < count; ++i) {
            char key[32]; uint32_t format, size, sum;
            if (!in.read(key, 32) || !in.read((char*)&format, 4) || !in.read((char*)&size, 4) || !in.read((char*)&sum, 4)) return {};
            std::string name(key, 32);
            if (!validKey(name) || !size || size > maxBinary || (total += size) > maxBytes) return {};
            for (const auto& item : result) if (item.first == name) return {};
            auto value = std::make_shared<Binary>(); value->format = format; value->data.resize(size);
            if (!in.read((char*)value->data.data(), size) || checksum(value->data) != sum) return {};
            result.emplace_back(std::move(name), std::move(value));
        }
        if (in.peek() != std::ifstream::traits_type::eof()) return {};
        return result;
    }
    void write(const std::vector<Record>& records) {
        std::error_code error; std::filesystem::create_directories(std::filesystem::path(path_).parent_path(), error);
        auto tmp = path_ + ".tmp"; std::ofstream out(tmp, std::ios::binary | std::ios::trunc);
        if (!out) return;
        uint32_t count = static_cast<uint32_t>(records.size()); out.write("ZDC2", 4); out.write((char*)&count, 4);
        for (const auto& item : records) {
            uint32_t size = static_cast<uint32_t>(item.second->data.size()), sum = checksum(item.second->data);
            out.write(item.first.data(), 32); out.write((const char*)&item.second->format, 4); out.write((char*)&size, 4); out.write((char*)&sum, 4);
            out.write((const char*)item.second->data.data(), size);
        }
        out.flush(); bool ok = out.good(); out.close(); ok = ok && !out.fail();
        if (!ok || std::rename(tmp.c_str(), path_.c_str()) != 0) std::remove(tmp.c_str());
    }
    void runSafe() noexcept {
        try { run(); }
        catch (...) { std::lock_guard<std::mutex> lock(mutex_); loadedDone_ = true; loaded_.notify_all(); }
    }
    void run() {
        auto old = read();
        std::unique_lock<std::mutex> lock(mutex_);
        // Keep work produced while the file was loading; only merge older entries that fit.
        for (auto it = old.rbegin(); it != old.rend(); ++it) {
            if (!entries_.count(it->first) && entries_.size() < maxEntries && bytes_ + it->second->data.size() <= maxBytes) {
                lru_.push_front(it->first); bytes_ += it->second->data.size(); entries_.emplace(it->first, Entry{it->second, lru_.begin()});
            }
        }
        loadedDone_ = true; loaded_.notify_all();
        for (;;) {
            changed_.wait(lock, [this] { return stop_ || dirty_; });
            if (!stop_) {
                auto deadline = changedAt_ + debounce_;
                if (changed_.wait_until(lock, deadline, [this, deadline] { return stop_ || changedAt_ + debounce_ != deadline; })) continue;
            }
            if (!dirty_ && stop_) break;
            std::vector<Record> snapshot; snapshot.reserve(entries_.size());
            for (const auto& key : lru_) snapshot.emplace_back(key, entries_.at(key).value);
            dirty_ = false; lock.unlock(); write(snapshot); lock.lock();
            if (stop_ && !dirty_) break;
        }
    }
    std::string path_; std::chrono::milliseconds debounce_;
    std::mutex mutex_; std::condition_variable changed_, loaded_; bool stop_ = false, dirty_ = false, loadedDone_ = false;
    size_t bytes_ = 0; std::map<std::string, Entry> entries_; std::list<std::string> lru_;
    std::chrono::steady_clock::time_point changedAt_{}; std::thread worker_;
};
}
