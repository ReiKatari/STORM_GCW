#include "storm_gcw_core.h"
#include "storm_internal.hpp"
#include "storm_dynlib.hpp"
#include "storm_hw_gl.hpp"
#include "storm_zip_inflate.hpp"

extern "C" {
#include "libretro.h"
#ifdef __ANDROID__
#include <vulkan/vulkan.h>
#include "libretro_vulkan.h"
#endif
#include "rc_hash.h"
#include "rc_consoles.h"
}

#ifdef __ANDROID__
namespace storm {
bool vk_is_ready();
void vk_set_hw_active(bool active);
bool vk_fill_hw_negotiation(VkInstance* out_inst, VkPhysicalDevice* out_phys, VkDevice* out_dev,
                            VkQueue* out_queue, uint32_t* out_qf,
                            PFN_vkGetInstanceProcAddr* out_get_inst_proc,
                            PFN_vkGetDeviceProcAddr* out_get_dev_proc,
                            VkSurfaceKHR* out_surface);
void vk_hw_set_image(VkImage image, VkImageView view, VkImageLayout layout, VkFormat format);
void vk_hw_set_dimensions(uint32_t w, uint32_t h);
uint32_t vk_hw_get_sync_index();
uint32_t vk_hw_get_sync_index_mask();
void vk_hw_wait_sync_index();
void vk_hw_lock_queue();
void vk_hw_unlock_queue();
}
#endif

#include <algorithm>
#include <array>
#include <atomic>
#include <cctype>
#include <chrono>
#include <cmath>
#include <cstdarg>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#ifdef _WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <windows.h>
#include <sys/stat.h>
#else
#include <sys/stat.h>
#include <csignal>
#ifdef __ANDROID__
namespace {
struct ScopedDisableSigaltstack {
    stack_t prev{};
    bool restore = false;
    ScopedDisableSigaltstack() {
        if (sigaltstack(nullptr, &prev) == 0 &&
            (prev.ss_flags & SS_DISABLE) == 0 &&
            (prev.ss_flags & SS_ONSTACK) == 0) {
            stack_t dis{};
            dis.ss_flags = SS_DISABLE;
            if (sigaltstack(&dis, nullptr) == 0) {
                restore = true;
            }
        }
    }
    ~ScopedDisableSigaltstack() {
        if (restore) {
            sigaltstack(&prev, nullptr);
        }
    }
};
} // namespace
#endif
#endif

namespace {

struct LibretroApi {
    storm::StormDynLib lib;
    void (*init)(void) = nullptr;
    void (*deinit)(void) = nullptr;
    unsigned (*api_version)(void) = nullptr;
    void (*get_system_info)(struct retro_system_info*) = nullptr;
    void (*get_system_av_info)(struct retro_system_av_info*) = nullptr;
    void (*set_environment)(retro_environment_t) = nullptr;
    void (*set_video_refresh)(retro_video_refresh_t) = nullptr;
    void (*set_audio_sample)(retro_audio_sample_t) = nullptr;
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t) = nullptr;
    void (*set_input_poll)(retro_input_poll_t) = nullptr;
    void (*set_input_state)(retro_input_state_t) = nullptr;
    void (*set_controller_port_device)(unsigned, unsigned) = nullptr;
    void (*reset)(void) = nullptr;
    void (*run)(void) = nullptr;
    size_t (*serialize_size)(void) = nullptr;
    bool (*serialize)(void*, size_t) = nullptr;
    bool (*unserialize)(const void*, size_t) = nullptr;
    void (*cheat_reset)(void) = nullptr;
    void (*cheat_set)(unsigned, bool, const char*) = nullptr;
    bool (*load_game)(const struct retro_game_info*) = nullptr;
    bool (*load_game_special)(unsigned, const struct retro_game_info*, size_t) = nullptr;
    void (*unload_game)(void) = nullptr;
    unsigned (*get_region)(void) = nullptr;
    void* (*get_memory_data)(unsigned) = nullptr;
    size_t (*get_memory_size)(unsigned) = nullptr;

    bool load() {
        if (lib.is_loaded() && init && run) return true;
#ifdef _WIN32
        const char* dll_name = "dolphin_libretro.dll";
#else
        const char* dll_name = "libdolphin_libretro.so";
#endif
        if (!lib.load_near_self(dll_name)) return false;
        bool ok = true;
        ok &= lib.symbol("retro_init", init);
        ok &= lib.symbol("retro_deinit", deinit);
        ok &= lib.symbol("retro_api_version", api_version);
        ok &= lib.symbol("retro_get_system_info", get_system_info);
        ok &= lib.symbol("retro_get_system_av_info", get_system_av_info);
        ok &= lib.symbol("retro_set_environment", set_environment);
        ok &= lib.symbol("retro_set_video_refresh", set_video_refresh);
        ok &= lib.symbol("retro_set_audio_sample", set_audio_sample);
        ok &= lib.symbol("retro_set_audio_sample_batch", set_audio_sample_batch);
        ok &= lib.symbol("retro_set_input_poll", set_input_poll);
        ok &= lib.symbol("retro_set_input_state", set_input_state);
        ok &= lib.symbol("retro_set_controller_port_device", set_controller_port_device);
        ok &= lib.symbol("retro_reset", reset);
        ok &= lib.symbol("retro_run", run);
        ok &= lib.symbol("retro_serialize_size", serialize_size);
        ok &= lib.symbol("retro_serialize", serialize);
        ok &= lib.symbol("retro_unserialize", unserialize);
        ok &= lib.symbol("retro_cheat_reset", cheat_reset);
        ok &= lib.symbol("retro_cheat_set", cheat_set);
        ok &= lib.symbol("retro_load_game", load_game);
        lib.symbol("retro_load_game_special", load_game_special);
        ok &= lib.symbol("retro_unload_game", unload_game);
        ok &= lib.symbol("retro_get_region", get_region);
        ok &= lib.symbol("retro_get_memory_data", get_memory_data);
        ok &= lib.symbol("retro_get_memory_size", get_memory_size);
        if (!ok) {
            lib.unload();
            return false;
        }
        return true;
    }
};

static FILE* storm_fopen_utf8(const char* path, const char* mode) {
    if (!path || !path[0] || !mode) return nullptr;
#ifdef _WIN32
    int wlen = MultiByteToWideChar(CP_UTF8, 0, path, -1, nullptr, 0);
    int mlen = MultiByteToWideChar(CP_UTF8, 0, mode, -1, nullptr, 0);
    if (wlen > 0 && mlen > 0) {
        std::wstring wpath(static_cast<size_t>(wlen), L'\0');
        std::wstring wmode(static_cast<size_t>(mlen), L'\0');
        MultiByteToWideChar(CP_UTF8, 0, path, -1, &wpath[0], wlen);
        MultiByteToWideChar(CP_UTF8, 0, mode, -1, &wmode[0], mlen);
        FILE* f = _wfopen(wpath.c_str(), wmode.c_str());
        if (f) return f;
    }
#endif
    return std::fopen(path, mode);
}

static uint64_t get_file_size_utf8(const char* path) {
    if (!path || !path[0]) return 0;
#ifdef _WIN32
    int wlen = MultiByteToWideChar(CP_UTF8, 0, path, -1, nullptr, 0);
    if (wlen > 0) {
        std::wstring wpath(static_cast<size_t>(wlen), L'\0');
        MultiByteToWideChar(CP_UTF8, 0, path, -1, &wpath[0], wlen);
        struct _stat64 st{};
        if (_wstat64(wpath.c_str(), &st) == 0 && st.st_size > 0) {
            return static_cast<uint64_t>(st.st_size);
        }
    }
#else
    struct stat st{};
    if (stat(path, &st) == 0 && st.st_size > 0) {
        return static_cast<uint64_t>(st.st_size);
    }
#endif
    return 0;
}

static bool read_file_head(const char* path, size_t max_bytes, std::vector<uint8_t>& out, uint64_t* out_total_size = nullptr) {
    if (!path || !path[0]) return false;
    uint64_t total = get_file_size_utf8(path);
    if (out_total_size) *out_total_size = total;
    FILE* f = storm_fopen_utf8(path, "rb");
    if (!f) return false;
    size_t to_read = (total > 0 && total < max_bytes) ? static_cast<size_t>(total) : max_bytes;
    if (to_read == 0) to_read = max_bytes;
    out.resize(to_read);
    size_t got = std::fread(out.data(), 1, to_read, f);
    std::fclose(f);
    out.resize(got);
    if (out_total_size && *out_total_size == 0) *out_total_size = got;
    return got > 0;
}

static bool read_file_bytes(const char* path, std::vector<uint8_t>& out) {
    if (!path || !path[0]) return false;
    uint64_t sz = get_file_size_utf8(path);
    if (sz == 0 || sz > 64ULL * 1024ULL * 1024ULL) return false;
    FILE* f = storm_fopen_utf8(path, "rb");
    if (!f) return false;
    out.resize(static_cast<size_t>(sz));
    size_t got = std::fread(out.data(), 1, out.size(), f);
    std::fclose(f);
    out.resize(got);
    return got > 0;
}

static bool write_file_bytes(const char* path, const void* data, size_t size) {
    if (!path || !path[0] || !data) return false;
    FILE* f = storm_fopen_utf8(path, "wb");
    if (!f) return false;
    size_t wrote = std::fwrite(data, 1, size, f);
    std::fclose(f);
    return wrote == size;
}

static std::string to_lower_str(const char* s) {
    if (!s) return {};
    std::string out(s);
    for (char& c : out) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return out;
}

static std::string to_lower_ext(const char* path) {
    if (!path) return {};
    std::string s(path);
    auto dot = s.rfind('.');
    if (dot == std::string::npos) return {};
    return to_lower_str(s.substr(dot).c_str());
}

static std::string dirname_of(const char* path) {
    if (!path || !path[0]) return ".";
    std::string s(path);
    auto pos = s.find_last_of("/\\");
    if (pos == std::string::npos) return ".";
    if (pos == 0) return s.substr(0, 1);
    return s.substr(0, pos);
}

static std::string basename_no_ext(const char* path) {
    if (!path || !path[0]) return "GCW";
    std::string s(path);
    auto slash = s.find_last_of("/\\");
    if (slash != std::string::npos) s = s.substr(slash + 1);
    auto dot = s.rfind('.');
    if (dot != std::string::npos) s = s.substr(0, dot);
    std::string low = to_lower_str(s.c_str());
    if (low.size() > 5 && low.compare(low.size() - 5, 5, ".nkit") == 0) {
        s.erase(s.size() - 5);
    }
    return s.empty() ? std::string("GCW") : s;
}

static bool is_gcw_image_ext(const std::string& ext) {
    return ext == ".iso" || ext == ".gcm" || ext == ".gcz" || ext == ".rvz" ||
           ext == ".ciso" || ext == ".wia" || ext == ".wbfs" || ext == ".wad" ||
           ext == ".dol" || ext == ".elf" || ext == ".tgc" || ext == ".m3u" ||
           ext == ".m3u8" || ext == ".chd";
}

static bool is_small_memory_ext(const std::string& ext) {
    return ext == ".dol" || ext == ".elf";
}

static uint32_t read_be32(const uint8_t* p) {
    return (static_cast<uint32_t>(p[0]) << 24) |
           (static_cast<uint32_t>(p[1]) << 16) |
           (static_cast<uint32_t>(p[2]) << 8) |
           static_cast<uint32_t>(p[3]);
}

static bool extract_small_rom_from_zip(const std::vector<uint8_t>& zip_bytes,
                                       std::vector<uint8_t>& out_rom,
                                       std::string& out_name) {
    const uint8_t* p = zip_bytes.data();
    const size_t n = zip_bytes.size();
    size_t off = 0;
    auto rd16 = [](const uint8_t* d) -> uint16_t {
        return static_cast<uint16_t>(d[0]) | (static_cast<uint16_t>(d[1]) << 8);
    };
    auto rd32 = [](const uint8_t* d) -> uint32_t {
        return static_cast<uint32_t>(d[0]) | (static_cast<uint32_t>(d[1]) << 8) |
               (static_cast<uint32_t>(d[2]) << 16) | (static_cast<uint32_t>(d[3]) << 24);
    };

    while (off + 30 <= n) {
        if (p[off] != 0x50 || p[off + 1] != 0x4B || p[off + 2] != 0x03 || p[off + 3] != 0x04) break;
        uint16_t method = rd16(p + off + 8);
        uint32_t comp_sz = rd32(p + off + 18);
        uint32_t uncomp_sz = rd32(p + off + 22);
        uint16_t name_len = rd16(p + off + 26);
        uint16_t extra_len = rd16(p + off + 28);
        size_t hdr_end = off + 30 + name_len + extra_len;
        if (hdr_end > n || hdr_end + comp_sz > n) break;

        std::string ename(reinterpret_cast<const char*>(p + off + 30), name_len);
        std::string eext = to_lower_ext(ename.c_str());
        if (is_gcw_image_ext(eext) && uncomp_sz > 0 && uncomp_sz <= 64u * 1024u * 1024u) {
            const uint8_t* src = p + hdr_end;
            if (method == 0) {
                out_rom.assign(src, src + comp_sz);
                out_name = ename;
                return true;
            } else if (method == 8) {
                if (storm::zip::inflate_raw(src, comp_sz, uncomp_sz, out_rom)) {
                    out_name = ename;
                    return !out_rom.empty();
                }
            }
        }
        off = hdr_end + comp_sz;
    }
    return false;
}

static bool inspect_zip_file_gcw(const char* zip_path,
                                 std::vector<uint8_t>& out_head,
                                 std::string& out_inner_name,
                                 uint64_t& out_uncomp_size,
                                 uint16_t* out_method = nullptr,
                                 uint64_t* out_data_offset = nullptr,
                                 uint64_t* out_comp_size = nullptr) {
    out_head.clear();
    out_inner_name.clear();
    out_uncomp_size = 0;
    FILE* f = storm_fopen_utf8(zip_path, "rb");
    if (!f) return false;
    auto rd16 = [](const uint8_t* d) -> uint16_t {
        return static_cast<uint16_t>(d[0]) | (static_cast<uint16_t>(d[1]) << 8);
    };
    auto rd32 = [](const uint8_t* d) -> uint32_t {
        return static_cast<uint32_t>(d[0]) | (static_cast<uint32_t>(d[1]) << 8) |
               (static_cast<uint32_t>(d[2]) << 16) | (static_cast<uint32_t>(d[3]) << 24);
    };
    uint64_t file_len = get_file_size_utf8(zip_path);
    uint64_t off = 0;
    bool found = false;
    while (off + 30 <= file_len) {
        uint8_t hdr[30]{};
        if (std::fseek(f, static_cast<long>(off), SEEK_SET) != 0 || std::fread(hdr, 1, 30, f) != 30) break;
        if (hdr[0] != 0x50 || hdr[1] != 0x4B || hdr[2] != 0x03 || hdr[3] != 0x04) break;
        uint16_t flags = rd16(hdr + 6);
        uint16_t method = rd16(hdr + 8);
        uint32_t comp_sz = rd32(hdr + 18);
        uint32_t uncomp_sz = rd32(hdr + 22);
        uint16_t name_len = rd16(hdr + 26);
        uint16_t extra_len = rd16(hdr + 28);
        uint64_t data_off = off + 30 + name_len + extra_len;
        if (name_len == 0 || data_off > file_len) break;
        std::string ename(name_len, '\0');
        if (std::fread(&ename[0], 1, name_len, f) != name_len) break;
        std::string eext = to_lower_ext(ename.c_str());
        if ((flags & 0x08u) == 0 && is_gcw_image_ext(eext) && uncomp_sz > 0) {
            out_inner_name = ename;
            out_uncomp_size = uncomp_sz;
            if (out_method) *out_method = method;
            if (out_data_offset) *out_data_offset = data_off;
            if (out_comp_size) *out_comp_size = comp_sz;
            if (method == 0 && data_off + std::min<uint64_t>(comp_sz, 65536u) <= file_len) {
                size_t to_rd = static_cast<size_t>(std::min<uint64_t>(comp_sz, 65536u));
                out_head.resize(to_rd);
                if (std::fseek(f, static_cast<long>(data_off), SEEK_SET) == 0) {
                    size_t got = std::fread(out_head.data(), 1, to_rd, f);
                    out_head.resize(got);
                }
            } else if (method == 8 && comp_sz <= 64u * 1024u * 1024u && data_off + comp_sz <= file_len) {
                std::vector<uint8_t> comp(comp_sz);
                if (std::fseek(f, static_cast<long>(data_off), SEEK_SET) == 0 &&
                    std::fread(comp.data(), 1, comp_sz, f) == comp_sz) {
                    std::vector<uint8_t> full;
                    if (storm::zip::inflate_raw(comp.data(), comp.size(), uncomp_sz, full) && !full.empty()) {
                        size_t n = std::min<size_t>(full.size(), 65536u);
                        out_head.assign(full.begin(), full.begin() + n);
                    }
                }
            }
            if (out_head.empty()) {
                // Header could not be inflated in RAM (e.g. >64MB deflated): provide synthetic zeroed head so filename/ext platform detection still succeeds safely
                out_head.assign(256, 0);
            }
            found = true;
            break;
        }
        if ((flags & 0x08u) != 0) break;
        off = data_off + comp_sz;
    }
    std::fclose(f);
    return found;
}

static bool copy_zip_stored_to_file(const char* zip_path, uint64_t data_off, uint64_t size, const char* dst_path) {
    FILE* src = storm_fopen_utf8(zip_path, "rb");
    if (!src) return false;
    FILE* dst = storm_fopen_utf8(dst_path, "wb");
    if (!dst) {
        std::fclose(src);
        return false;
    }
    bool ok = true;
    if (std::fseek(src, static_cast<long>(data_off), SEEK_SET) != 0) {
        ok = false;
    } else {
        std::vector<uint8_t> buf(262144);
        uint64_t rem = size;
        while (rem > 0) {
            size_t chunk = static_cast<size_t>(std::min<uint64_t>(rem, buf.size()));
            size_t rd = std::fread(buf.data(), 1, chunk, src);
            if (rd == 0 || std::fwrite(buf.data(), 1, rd, dst) != rd) {
                ok = false;
                break;
            }
            rem -= rd;
        }
    }
    std::fclose(dst);
    std::fclose(src);
    if (!ok) std::remove(dst_path);
    return ok;
}

static int detect_rom_format(const uint8_t* data, size_t size, const char* name_hint) {
    if (size >= 4) {
        if (std::memcmp(data, "RVZ\x01", 4) == 0) return 1;
        if (std::memcmp(data, "WBFS", 4) == 0) return 2;
        if (std::memcmp(data, "WIA\x01", 4) == 0 || std::memcmp(data, "CISO", 4) == 0) return 3;
        if (read_be32(data) == 0x01C00BB1u) return 3; // GCZ
    }
    std::string ext = to_lower_ext(name_hint);
    if (ext == ".rvz") return 1;
    if (ext == ".wbfs") return 2;
    if (ext == ".gcz" || ext == ".ciso" || ext == ".wia") return 3;
    if (ext == ".wad" || ext == ".dol" || ext == ".elf") return 4;
    if (ext == ".chd" || ext == ".zip" || ext == ".m3u" || ext == ".m3u8") return 5;
    return 0;
}

static bool is_triforce_game_id(const char* gid4) {
    static const char* kTriPrefixes[] = {
        "GVSJ", "GVSB", "GFZJ", "GFZE", "GFZP", "GMKJ", "GMKE", "GMKP",
        "GTRJ", "GVJJ", "GWKJ", "S000", "SBLL", "MKGP", "FZER",
    };
    for (const char* p : kTriPrefixes) {
        if (std::strncmp(gid4, p, 4) == 0) return true;
    }
    return false;
}

static const uint8_t* locate_disc_header(const uint8_t* data, size_t size, int* out_wia_disc_type) {
    if (out_wia_disc_type) *out_wia_disc_type = 0;
    if (!data || size < 0x60) return nullptr;
    if (std::memcmp(data, "WBFS", 4) == 0 && size >= 0x260) {
        return data + 0x200;
    }
    if ((std::memcmp(data, "RVZ\x01", 4) == 0 || std::memcmp(data, "WIA\x01", 4) == 0) && size >= 0xD8) {
        if (out_wia_disc_type) {
            *out_wia_disc_type = static_cast<int>(read_be32(data + 0x48));
        }
        return data + 0x58; // WIA/RVZ raw disc header starts at 0x58
    }
    if (std::memcmp(data, "CISO", 4) == 0 && size >= 0x8060) {
        return data + 0x8000;
    }
    return data;
}

static int detect_gcw_platform(const uint8_t* data, size_t size, const char* name_hint, const char* game_id, int wia_disc_type) {
    std::string lower = to_lower_str(name_hint);
    std::string ext = to_lower_ext(name_hint);

    if (lower.find("triforce") != std::string::npos ||
        lower.find("f-zero ax") != std::string::npos || lower.find("fzero ax") != std::string::npos ||
        lower.find("mario kart arcade") != std::string::npos ||
        lower.find("virtua striker") != std::string::npos || is_triforce_game_id(game_id)) {
        return STORM_PLATFORM_TRIFORCE;
    }
    if (lower.find("wii based") != std::string::npos || lower.find("wii_based") != std::string::npos ||
        lower.find("wii arcade") != std::string::npos || lower.find("wii-based") != std::string::npos) {
        return STORM_PLATFORM_WII_BASED;
    }
    if (lower.find("panasonic q") != std::string::npos || lower.find("panasonic_q") != std::string::npos ||
        lower.find("[panasonic]") != std::string::npos || lower.find("(panasonic)") != std::string::npos ||
        lower.find("sl-gc10") != std::string::npos) {
        return STORM_PLATFORM_PANASONIC_Q;
    }
    if (data && size >= 0x20 && read_be32(data + 0x18) == 0x5D1C9EA3u) {
        return STORM_PLATFORM_WII;
    }
    if (data && size >= 0x20 && read_be32(data + 0x1C) == 0xC2339F3Du) {
        return STORM_PLATFORM_GAMECUBE;
    }
    if (ext == ".wbfs" || ext == ".wad" || wia_disc_type == 2) {
        return STORM_PLATFORM_WII;
    }
    if (game_id[0] == 'R' || game_id[0] == 'S' || game_id[0] == 'W' || game_id[0] == 'H') {
        return STORM_PLATFORM_WII;
    }
    if (ext == ".chd") {
        // Only classify unknown .chd as Triforce if filename does not identify GC/Wii
        if (lower.find("wii") != std::string::npos) return STORM_PLATFORM_WII;
        if (lower.find("gamecube") != std::string::npos || lower.find("(gc)") != std::string::npos) {
            return STORM_PLATFORM_GAMECUBE;
        }
        return STORM_PLATFORM_TRIFORCE;
    }
    return STORM_PLATFORM_GAMECUBE;
}

static void compute_md5_hex(const uint8_t* data, size_t size, char out_hex[33]) {
    static const uint32_t kS[64] = {
        7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,
        5,9,14,20,5,9,14,20,5,9,14,20,5,9,14,20,
        4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,
        6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21
    };
    static const uint32_t kK[64] = {
        0xd76aa478u,0xe8c7b756u,0x242070dbu,0xc1bdceeeu,0xf57c0fafu,0x4787c62au,0xa8304613u,0xfd469501u,
        0x698098d8u,0x8b44f7afu,0xffff5bb1u,0x895cd7beu,0x6b901122u,0xfd987193u,0xa679438eu,0x49b40821u,
        0xf61e2562u,0xc040b340u,0x265e5a51u,0xe9b6c7aau,0xd62f105du,0x02441453u,0xd8a1e681u,0xe7d3fbc8u,
        0x21e1cde6u,0xc33707d6u,0xf4d50d87u,0x455a14edu,0xa9e3e905u,0xfcefa3f8u,0x676f02d9u,0x8d2a4c8au,
        0xfffa3942u,0x8771f681u,0x6d9d6122u,0xfde5380cu,0xa4beea44u,0x4bdecfa9u,0xf6bb4b60u,0xbebfbc70u,
        0x289b7ec6u,0xeaa127fau,0xd4ef3085u,0x04881d05u,0xd9d4d039u,0xe6db99e5u,0x1fa27cf8u,0xc4ac5665u,
        0xf4292244u,0x432aff97u,0xab9423a7u,0xfc93a039u,0x655b59c3u,0x8f0ccc92u,0xffeff47du,0x85845dd1u,
        0x6fa87e4fu,0xfe2ce6e0u,0xa3014314u,0x4e0811a1u,0xf7537e82u,0xbd3af235u,0x2ad7d2bbu,0xeb86d391u
    };
    uint32_t a0 = 0x67452301u, b0 = 0xefcdab89u, c0 = 0x98badcfeu, d0 = 0x10325476u;
    uint64_t bit_len = static_cast<uint64_t>(size) * 8ULL;
    size_t padded = ((size + 8) / 64 + 1) * 64;
    std::vector<uint8_t> msg(padded, 0);
    if (size > 0) std::memcpy(msg.data(), data, size);
    msg[size] = 0x80;
    for (int i = 0; i < 8; ++i) {
        msg[padded - 8 + i] = static_cast<uint8_t>((bit_len >> (i * 8)) & 0xFFu);
    }
    for (size_t off = 0; off < padded; off += 64) {
        uint32_t M[16];
        for (int i = 0; i < 16; ++i) {
            const uint8_t* q = msg.data() + off + i * 4;
            M[i] = static_cast<uint32_t>(q[0]) | (static_cast<uint32_t>(q[1]) << 8) |
                   (static_cast<uint32_t>(q[2]) << 16) | (static_cast<uint32_t>(q[3]) << 24);
        }
        uint32_t A = a0, B = b0, C = c0, D = d0;
        for (uint32_t i = 0; i < 64; ++i) {
            uint32_t F = 0, g = 0;
            if (i < 16) { F = (B & C) | ((~B) & D); g = i; }
            else if (i < 32) { F = (D & B) | ((~D) & C); g = (5 * i + 1) % 16; }
            else if (i < 48) { F = B ^ C ^ D; g = (3 * i + 5) % 16; }
            else { F = C ^ (B | (~D)); g = (7 * i) % 16; }
            F = F + A + kK[i] + M[g];
            A = D; D = C; C = B;
            B = B + ((F << kS[i]) | (F >> (32 - kS[i])));
        }
        a0 += A; b0 += B; c0 += C; d0 += D;
    }
    uint32_t digest[4] = {a0, b0, c0, d0};
    for (int i = 0; i < 16; ++i) {
        uint8_t b = static_cast<uint8_t>((digest[i / 4] >> ((i % 4) * 8)) & 0xFFu);
        std::snprintf(out_hex + i * 2, 3, "%02x", b);
    }
    out_hex[32] = '\0';
}

static void fill_rom_info(const uint8_t* data, size_t head_size, uint64_t total_size,
                          const char* name_hint, StormGcwRomInfo* out) {
    std::memset(out, 0, sizeof(*out));
    if (!data || head_size == 0) return;

    int wia_disc_type = 0;
    const uint8_t* hdr = locate_disc_header(data, head_size, &wia_disc_type);
    bool valid_disc = false;
    char game_id[7] = {};
    if (hdr && head_size >= static_cast<size_t>(hdr - data) + 0x60) {
        uint32_t wii_magic = read_be32(hdr + 0x18);
        uint32_t gc_magic = read_be32(hdr + 0x1C);
        if (wii_magic == 0x5D1C9EA3u || gc_magic == 0xC2339F3Du) {
            valid_disc = true;
            for (int i = 0; i < 6; ++i) {
                char c = static_cast<char>(hdr[i]);
                game_id[i] = std::isalnum(static_cast<unsigned char>(c)) ? c : '0';
            }
            game_id[6] = '\0';
        }
    }

    int plat = detect_gcw_platform(hdr ? hdr : data, head_size, name_hint, game_id, wia_disc_type);
    out->platform = plat;
    out->rom_format = detect_rom_format(data, head_size, name_hint);
    out->rom_size = (total_size > 0) ? total_size : static_cast<uint64_t>(head_size);
    out->crc32 = storm::calc_crc32(data, std::min<size_t>(head_size, 65536u));
    compute_md5_hex(data, std::min<size_t>(head_size, 65536u), out->md5);
    std::snprintf(out->active_core, sizeof(out->active_core), "%s", STORM_CORE_BRAND_NAME);

    std::string title = basename_no_ext(name_hint);
    if (valid_disc && hdr[0x20] != 0) {
        char internal_name[64] = {};
        std::memcpy(internal_name, hdr + 0x20, 63);
        int end = 62;
        while (end >= 0 && (internal_name[end] == ' ' || internal_name[end] == '\0')) {
            internal_name[end--] = '\0';
        }
        bool printable = (end >= 1);
        for (int i = 0; i <= end && printable; ++i) {
            unsigned char ch = static_cast<unsigned char>(internal_name[i]);
            if (ch < 0x20 || ch > 0x7E) printable = false;
        }
        if (printable && title == "GCW") {
            title = internal_name;
        }
    }
    std::snprintf(out->title, sizeof(out->title), "%s", title.c_str());

    char region_char = valid_disc ? static_cast<char>(game_id[3]) : 'E';
    std::string lower = to_lower_str(name_hint);
    if (region_char == 'P' || region_char == 'D' || region_char == 'F' ||
        region_char == 'I' || region_char == 'S' || region_char == 'X' ||
        lower.find("(europe)") != std::string::npos || lower.find("(pal)") != std::string::npos ||
        lower.find("(e)") != std::string::npos) {
        std::snprintf(out->region, sizeof(out->region), "EUR");
        out->hw_flags |= STORM_HW_PAL_TIMING;
    } else if (region_char == 'J' || lower.find("(japan)") != std::string::npos ||
               lower.find("(j)") != std::string::npos) {
        std::snprintf(out->region, sizeof(out->region), "JPN");
    } else {
        std::snprintf(out->region, sizeof(out->region), "USA");
    }

    if (valid_disc) {
        std::snprintf(out->game_code, sizeof(out->game_code), "%s", game_id);
        out->maker[0] = game_id[4];
        out->maker[1] = game_id[5];
        out->maker[2] = '\0';
        out->disc_number = static_cast<int>(hdr[6]) + 1;
    } else if (plat == STORM_PLATFORM_TRIFORCE) {
        const char* inferred_code = "TRIFORCE";
        if (lower.find("f-zero ax") != std::string::npos || lower.find("fzero ax") != std::string::npos ||
            lower.find("gfzj") != std::string::npos) {
            inferred_code = (lower.find("(e)") != std::string::npos || lower.find("eur") != std::string::npos) ? "GFZP8P" :
                            (lower.find("(u)") != std::string::npos || lower.find("usa") != std::string::npos) ? "GFZE8P" : "GFZJ8P";
        } else if (lower.find("virtua striker 2002") != std::string::npos || lower.find("gvsj") != std::string::npos) {
            inferred_code = "GVSJ8P";
        } else if (lower.find("virtua striker 4") != std::string::npos || lower.find("gvjj") != std::string::npos) {
            inferred_code = "GVJJ8P";
        } else if (lower.find("mario kart arcade") != std::string::npos || lower.find("gmk") != std::string::npos) {
            inferred_code = "GMKJ01";
        }
        std::snprintf(out->game_code, sizeof(out->game_code), "%s", inferred_code);
        out->disc_number = 1;
    } else if (plat == STORM_PLATFORM_WII_BASED) {
        std::snprintf(out->game_code, sizeof(out->game_code), "WIIARC");
        out->disc_number = 1;
    } else if (plat == STORM_PLATFORM_PANASONIC_Q) {
        std::snprintf(out->game_code, sizeof(out->game_code), "PANQ");
        out->disc_number = 1;
    } else if (plat == STORM_PLATFORM_WII) {
        std::snprintf(out->game_code, sizeof(out->game_code), "WII");
        out->disc_number = 1;
    } else {
        std::snprintf(out->game_code, sizeof(out->game_code), "GC");
        out->disc_number = 1;
    }

    out->hw_flags |= STORM_HW_MEMCARD;
    if (plat == STORM_PLATFORM_WII) out->hw_flags |= STORM_HW_WIIMOTE | STORM_HW_NUNCHUK | STORM_HW_CLASSIC;
    if (plat == STORM_PLATFORM_WII_BASED) out->hw_flags |= STORM_HW_WIIMOTE | STORM_HW_WII_ARCADE;
    if (plat == STORM_PLATFORM_TRIFORCE) out->hw_flags |= STORM_HW_TRIFORCE;
    if (plat == STORM_PLATFORM_PANASONIC_Q) out->hw_flags |= STORM_HW_PANASONIC_DVD;
}

struct ActiveCheat {
    std::string name;
    std::string code;
    bool enabled = true;
};

} // namespace

static LibretroApi& shared_libretro() {
    static LibretroApi* s_api = new LibretroApi();
    return *s_api;
}

struct StormGcwContext {
    std::recursive_mutex core_mu;
    StormGcwConfig cfg{};
    StormGcwAudioConfig audio_cfg{};
    StormGcwRomInfo rom_info{};

    bool rom_loaded = false;
    LibretroApi& libretro = shared_libretro();
    std::vector<uint8_t> rom_data;
    std::string rom_virtual_name;
    std::string temp_rom_path;
    std::string ext_dir;
    std::string ext_name;
    std::string ext_ext;
    retro_game_info_ext game_info_ext{};
    std::string system_dir = ".";
    std::string save_dir = ".";
    bool vars_dirty = true;

    storm::StormHwGlHost hw_gl;
    retro_hw_render_callback hw_render{};
    bool has_hw_render = false;
    bool hw_context_reset_done = false;
#ifdef __ANDROID__
    retro_hw_render_context_negotiation_interface_vulkan vk_neg_if{};
    bool has_vk_neg_if = false;
    retro_hw_render_interface_vulkan vk_hw_if{};
#endif
    retro_rumble_interface rumble_if{};
    bool has_rumble_if = false;
    retro_disk_control_callback disk_cb{};
    retro_disk_control_ext_callback disk_ext_cb{};
    bool has_disk_cb = false;
    bool has_disk_ext_cb = false;

    int video_w = 640;
    int video_h = 528;
    float fps = 60.0f;
    double src_sample_rate = 48000.0;
    unsigned libretro_pixfmt = RETRO_PIXEL_FORMAT_XRGB8888;
    std::vector<uint32_t> raw_rgba_buf;
    std::vector<uint32_t> pp_rgba_buf;
    std::vector<uint32_t> upscaled_rgba_buf;
    storm::VideoPostProcessor video_pp;

    storm::AudioDsp audio_dsp;
    std::atomic<float> fast_forward{1.0f};
    int upscale_scale = 1;
    int upscale_mode = STORM_UPSCALE_NONE;
    int cpu_overclock_pct = 100;
    int frame_skip = 0;
    int frame_skip_counter = 0;
    int optimization_profile = STORM_OPT_BALANCED;
    bool user_rewind_custom = false;
    float rewind_step_accum = 0.0f;

    uint32_t player_keys[4] = {0, 0, 0, 0};
    int16_t stick_x[4] = {0, 0, 0, 0};
    int16_t stick_y[4] = {0, 0, 0, 0};
    int16_t c_stick_x[4] = {0, 0, 0, 0};
    int16_t c_stick_y[4] = {0, 0, 0, 0};
    uint8_t trig_l[4] = {0, 0, 0, 0};
    uint8_t trig_r[4] = {0, 0, 0, 0};
    int16_t ir_x[4] = {0, 0, 0, 0};
    int16_t ir_y[4] = {0, 0, 0, 0};
    bool ir_offscreen[4] = {true, true, true, true};
    float accel[4][3] = {{0.f, -1.f, 0.f}, {0.f, -1.f, 0.f}, {0.f, -1.f, 0.f}, {0.f, -1.f, 0.f}};
    float gyro[4][3] = {};
    float rumble_strength[4] = {0.f, 0.f, 0.f, 0.f};
    int coin_frames = 0;
    int service_frames = 0;
    int test_frames = 0;

    std::vector<retro_memory_descriptor> mem_descs;
    storm::RewindRingBuffer rewind;
    std::vector<uint8_t> scratch_state;
    std::vector<uint8_t> runahead_state;
    std::vector<ActiveCheat> cheats;
    storm::MemSearchSession mem_search;
    storm::StormCompiler compiler;
    storm::StormRaState* ra_state = nullptr;
    bool hardcore_mode = false;
    bool sram_dirty = false;
    std::vector<uint8_t> last_sram_snapshot;
    char loaded_ra_hash[33] = {};
    storm::StormNetplayTransport netplay{};
    storm::StormTripleBuffer<std::vector<uint32_t>> b2_triple_buf{};
};

namespace {

static std::recursive_mutex g_libretro_mu;
static StormGcwContext* g_active_ctx = nullptr;
static StormGcwContext* g_loaded_ctx = nullptr;

static void retro_log_cb(enum retro_log_level /*level*/, const char* /*fmt*/, ...) {
}

static uintptr_t RETRO_CALLCONV storm_hw_get_fbo(void) {
    StormGcwContext* ctx = g_active_ctx;
    return ctx ? ctx->hw_gl.fbo_id() : 0;
}

static void RETRO_CALLCONV storm_hw_get_proc_address_unused_marker() {}
#ifdef __ANDROID__
static void storm_vk_set_image_cb(void* /*handle*/, const struct retro_vulkan_image* image,
                                  uint32_t /*num_semaphores*/, const VkSemaphore* /*semaphores*/,
                                  uint32_t /*src_queue_family*/) {
    if (image) {
        storm::vk_hw_set_image(image->create_info.image, image->image_view,
                               image->image_layout, image->create_info.format);
    }
}
static uint32_t storm_vk_get_sync_index_cb(void* /*handle*/) { return storm::vk_hw_get_sync_index(); }
static uint32_t storm_vk_get_sync_index_mask_cb(void* /*handle*/) { return storm::vk_hw_get_sync_index_mask(); }
static void storm_vk_set_command_buffers_cb(void* /*handle*/, uint32_t /*num_cmd*/, const VkCommandBuffer* /*cmd*/) {}
static void storm_vk_wait_sync_index_cb(void* /*handle*/) { storm::vk_hw_wait_sync_index(); }
static void storm_vk_lock_queue_cb(void* /*handle*/) { storm::vk_hw_lock_queue(); }
static void storm_vk_unlock_queue_cb(void* /*handle*/) { storm::vk_hw_unlock_queue(); }
static void storm_vk_set_signal_semaphore_cb(void* /*handle*/, VkSemaphore /*semaphore*/) {}

static VkDevice storm_vk_create_device_wrapper_cb(VkPhysicalDevice gpu, void* opaque, const VkDeviceCreateInfo* /*ci*/) {
    auto* ctx = static_cast<StormGcwContext*>(opaque);
    (void)ctx;
    (void)gpu;
    VkDevice dev = VK_NULL_HANDLE;
    storm::vk_fill_hw_negotiation(nullptr, nullptr, &dev, nullptr, nullptr, nullptr, nullptr, nullptr);
    return dev;
}
#endif

static retro_proc_address_t RETRO_CALLCONV storm_hw_get_proc_address(const char* sym) {
    (void)storm_hw_get_proc_address_unused_marker;
    StormGcwContext* ctx = g_active_ctx;
    return ctx ? reinterpret_cast<retro_proc_address_t>(ctx->hw_gl.get_proc_address(sym)) : nullptr;
}

static bool RETRO_CALLCONV storm_set_rumble_state(unsigned port, enum retro_rumble_effect effect, uint16_t strength) {
    StormGcwContext* ctx = g_active_ctx;
    if (!ctx || port >= 4) return false;
    (void)effect;
    ctx->rumble_strength[port] = static_cast<float>(strength) / 65535.0f;
    return true;
}

static bool RETRO_CALLCONV storm_set_sensor_state(unsigned /*port*/, enum retro_sensor_action /*action*/, unsigned /*rate*/) {
    return true;
}

static float RETRO_CALLCONV storm_get_sensor_input(unsigned port, unsigned id) {
    StormGcwContext* ctx = g_active_ctx;
    if (!ctx || port >= 4) return 0.0f;
    switch (id) {
        case RETRO_SENSOR_ACCELEROMETER_X: return ctx->accel[port][0];
        case RETRO_SENSOR_ACCELEROMETER_Y: return ctx->accel[port][1];
        case RETRO_SENSOR_ACCELEROMETER_Z: return ctx->accel[port][2];
        case RETRO_SENSOR_GYROSCOPE_X:     return ctx->gyro[port][0];
        case RETRO_SENSOR_GYROSCOPE_Y:     return ctx->gyro[port][1];
        case RETRO_SENSOR_GYROSCOPE_Z:     return ctx->gyro[port][2];
        default:                           return 0.0f;
    }
}

static int resolve_effective_ctrl_mode(const StormGcwContext* ctx, unsigned port) {
    if (!ctx || port >= 4) return STORM_GCW_CTRL_GAMECUBE;
    int m = ctx->cfg.controller_mode[port];
    if (m != STORM_GCW_CTRL_AUTO) return m;
    switch (ctx->rom_info.platform) {
        case STORM_PLATFORM_WII:       return STORM_GCW_CTRL_WIIMOTE_UPRIGHT;
        case STORM_PLATFORM_WII_BASED: return STORM_GCW_CTRL_WII_ARCADE;
        case STORM_PLATFORM_TRIFORCE:  return STORM_GCW_CTRL_TRIFORCE_ARCADE;
        default:                       return STORM_GCW_CTRL_GAMECUBE;
    }
}

static unsigned map_ctrl_mode_to_libretro_device(const StormGcwContext* ctx, unsigned port) {
    int mode = resolve_effective_ctrl_mode(ctx, port);
    bool is_wii = (ctx->rom_info.platform == STORM_PLATFORM_WII ||
                   ctx->rom_info.platform == STORM_PLATFORM_WII_BASED);
    switch (mode) {
        case STORM_GCW_CTRL_WIIMOTE_UPRIGHT:    return 1u;
        case STORM_GCW_CTRL_WIIMOTE_SIDEWAYS:   return (2u << 8) | 1u;
        case STORM_GCW_CTRL_WIIMOTE_NUNCHUK:    return (3u << 8) | 1u;
        case STORM_GCW_CTRL_CLASSIC:            return (4u << 8) | 1u;
        case STORM_GCW_CTRL_CLASSIC_PRO:        return (5u << 8) | 1u;
        case STORM_GCW_CTRL_MOTIONPLUS:         return (7u << 8) | 1u;
        case STORM_GCW_CTRL_MOTIONPLUS_NUNCHUK: return (9u << 8) | 1u;
        case STORM_GCW_CTRL_WII_ARCADE:         return (4u << 8) | 1u;
        case STORM_GCW_CTRL_GAMECUBE:
        case STORM_GCW_CTRL_TRIFORCE_ARCADE:
        default:
            return is_wii ? ((6u << 8) | 1u) : RETRO_DEVICE_JOYPAD;
    }
}

static bool get_core_variable(StormGcwContext* ctx, struct retro_variable* var) {
    if (!ctx || !var || !var->key) return false;
    const char* k = var->key;
    static thread_local char val_buf[64];

    auto set_val = [&](const char* v) -> bool {
        std::snprintf(val_buf, sizeof(val_buf), "%s", v);
        var->value = val_buf;
        return true;
    };

    if (std::strcmp(k, "dolphin_renderer") == 0) return set_val("Hardware");
    if (std::strcmp(k, "dolphin_efb_scale") == 0) {
        int s = std::clamp(ctx->cfg.resolution_scale, 1, 4);
        std::snprintf(val_buf, sizeof(val_buf), "%d", s);
        var->value = val_buf;
        return true;
    }
    if (std::strcmp(k, "dolphin_shader_compilation_mode") == 0) {
        return set_val("2"); // Asynchronous (Ubershaders) - accurate rendering without shader pop-in
    }
    if (std::strcmp(k, "dolphin_cache_hires_textures") == 0) {
        return set_val("disabled");
    }
    if (std::strcmp(k, "dolphin_wait_for_shaders") == 0) {
        return set_val("disabled");
    }
    if (std::strcmp(k, "dolphin_cpu_core") == 0) {
        if (ctx->cfg.cpu_core == STORM_GCW_CPU_INTERP) {
            return set_val("0");
        }
        if (ctx->cfg.cpu_core == STORM_GCW_CPU_CACHED_INTERP) return set_val("5");
#if defined(__aarch64__)
        return set_val("4");
#else
        return set_val("1");
#endif
    }
    if (std::strcmp(k, "dolphin_cpu_clock_rate") == 0) {
        int pct = ctx->hardcore_mode ? 100 : std::clamp(ctx->cpu_overclock_pct, 50, 300);
        std::snprintf(val_buf, sizeof(val_buf), "%.2f", static_cast<double>(pct) / 100.0);
        var->value = val_buf;
        return true;
    }
    if (std::strcmp(k, "dolphin_main_cpu_thread") == 0) {
#ifdef __ANDROID__
        // Keep Dolphin dual-core CPU thread disabled on Android GLES to prevent cross-thread EGL races.
        return set_val("disabled");
#else
        return set_val(ctx->cfg.dual_core ? "enabled" : "disabled");
#endif
    }
    if (std::strcmp(k, "dolphin_fastmem") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_fastmem_arena") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_fast_disc_speed") == 0) return set_val(ctx->cfg.fast_disc_speed ? "enabled" : "disabled");
    if (std::strcmp(k, "dolphin_skip_gc_bios") == 0) return set_val(ctx->cfg.skip_gc_bios ? "enabled" : "disabled");
    if (std::strcmp(k, "dolphin_widescreen") == 0) return set_val(ctx->cfg.widescreen_16_9 ? "enabled" : "disabled");
    if (std::strcmp(k, "dolphin_widescreen_hack") == 0) return set_val(ctx->cfg.widescreen_16_9 ? "enabled" : "disabled");
    if (std::strcmp(k, "dolphin_aspect_ratio") == 0) return set_val(ctx->cfg.widescreen_16_9 ? "1" : "2");
    if (std::strcmp(k, "dolphin_progressive_scan") == 0) return set_val(ctx->cfg.progressive_scan ? "enabled" : "disabled");
    if (std::strcmp(k, "dolphin_pal60") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_sensor_bar_position") == 0) return set_val(ctx->cfg.sensor_bar_top ? "1" : "0");
    if (std::strcmp(k, "dolphin_enable_rumble") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_dsp_hle") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_dsp_jit") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_efb_scaled_copy") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_efb_to_texture") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_xfb_to_texture_enable") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_defer_efb_copies") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_skip_dupe_frames") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_early_xfb_output") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_fast_texture_sampling") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_fast_depth_calculation") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_force_true_color") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_disable_copy_filter") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_osd_enabled") == 0) return set_val("disabled");
    if (std::strcmp(k, "dolphin_log_popups_enabled") == 0) return set_val("disabled");
    if (std::strcmp(k, "dolphin_gpu_texture_decoding") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_early_presentation") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_rush_presentation") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_bbox_enabled") == 0) return set_val("disabled");
    if (std::strcmp(k, "dolphin_immediate_xfb") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_efb_access_defer_invalidation") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_texture_cache_accuracy") == 0) return set_val("128");
    if (std::strcmp(k, "dolphin_max_anisotropy") == 0) return set_val("1");
    if (std::strcmp(k, "dolphin_wiimote_default_device") == 0) return set_val("frontend");
    if (std::strcmp(k, "dolphin_ir_mode") == 0) return set_val("1");
    if (std::strcmp(k, "dolphin_ir_passthrough") == 0) return set_val("enabled");
    if (std::strcmp(k, "dolphin_cheats_enabled") == 0) {
        return set_val((ctx->cheats.empty() || ctx->hardcore_mode) ? "disabled" : "enabled");
    }
    if (std::strcmp(k, "dolphin_gc_sp1") == 0) {
        return set_val(ctx->rom_info.platform == STORM_PLATFORM_TRIFORCE ? "6" : "255");
    }
    if (std::strcmp(k, "dolphin_language") == 0) {
        int lang = std::clamp(ctx->cfg.wii_language, 0, 9);
        if (ctx->rom_info.platform == STORM_PLATFORM_PANASONIC_Q) {
            if (ctx->cfg.region_mode == STORM_REGION_NTSC_J) lang = 0;
            else if (ctx->cfg.region_mode == STORM_REGION_NTSC_U) lang = 1;
        }
        std::snprintf(val_buf, sizeof(val_buf), "%d", lang);
        var->value = val_buf;
        return true;
    }
    return false;
}

static bool RETRO_CALLCONV storm_environ_cb(unsigned cmd, void* data) {
    StormGcwContext* ctx = g_active_ctx;
    switch (cmd) {
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            if (!data) return false;
            auto fmt = *static_cast<const enum retro_pixel_format*>(data);
            if (fmt == RETRO_PIXEL_FORMAT_XRGB8888 || fmt == RETRO_PIXEL_FORMAT_RGB565 || fmt == RETRO_PIXEL_FORMAT_0RGB1555) {
                if (ctx) ctx->libretro_pixfmt = fmt;
                return true;
            }
            return false;
        }
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
            if (!data) return false;
            *static_cast<const char**>(data) = ctx ? ctx->system_dir.c_str() : ".";
            return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            if (!data) return false;
            *static_cast<const char**>(data) = ctx ? ctx->save_dir.c_str() : ".";
            return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE:
            if (!data) return false;
            return get_core_variable(ctx, static_cast<struct retro_variable*>(data));
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: {
            if (!data) return false;
            bool dirty = ctx ? ctx->vars_dirty : false;
            if (ctx) ctx->vars_dirty = false;
            *static_cast<bool*>(data) = dirty;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:
            return true;
        case RETRO_ENVIRONMENT_GET_CAN_DUPE:
            if (data) *static_cast<bool*>(data) = true;
            return true;
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            if (data) {
                static_cast<struct retro_log_callback*>(data)->log = retro_log_cb;
                return true;
            }
            return false;
        case RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER:
            if (!data) return false;
#ifdef __ANDROID__
            *static_cast<unsigned*>(data) = RETRO_HW_CONTEXT_OPENGLES_VERSION;
#else
            *static_cast<unsigned*>(data) = RETRO_HW_CONTEXT_OPENGL_CORE;
#endif
            return true;
        case RETRO_ENVIRONMENT_SET_HW_RENDER: {
            if (!data || !ctx) return false;
            auto* cb = static_cast<struct retro_hw_render_callback*>(data);
#ifdef __ANDROID__
            if (cb->context_type == RETRO_HW_CONTEXT_VULKAN) {
                // Reject Dolphin libretro Vulkan on Android so it falls back cleanly to OpenGL ES 3.2.
                return false;
            }
#endif
            if (!ctx->hw_gl.init(cb->context_type, cb->version_major, cb->version_minor, cb->depth, cb->stencil)) {
                return false;
            }
            ctx->hw_gl.clear_current();
            cb->get_current_framebuffer = storm_hw_get_fbo;
            cb->get_proc_address = storm_hw_get_proc_address;
            ctx->hw_render = *cb;
            ctx->has_hw_render = true;
            ctx->hw_context_reset_done = false;
            return true;
        }
#ifdef __ANDROID__
        case RETRO_ENVIRONMENT_GET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_SUPPORT: {
            if (!data) return false;
            auto* nif = static_cast<struct retro_hw_render_context_negotiation_interface*>(data);
            if (nif->interface_type == RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN) {
                nif->interface_version = RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN_VERSION;
                return true;
            }
            return false;
        }
        case RETRO_ENVIRONMENT_SET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE: {
            if (!data || !ctx) return false;
            const auto* base = static_cast<const struct retro_hw_render_context_negotiation_interface*>(data);
            if (base->interface_type == RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN) {
                const auto* vn = static_cast<const struct retro_hw_render_context_negotiation_interface_vulkan*>(data);
                std::memset(&ctx->vk_neg_if, 0, sizeof(ctx->vk_neg_if));
                ctx->vk_neg_if.interface_type = vn->interface_type;
                ctx->vk_neg_if.interface_version = vn->interface_version;
                ctx->vk_neg_if.get_application_info = vn->get_application_info;
                ctx->vk_neg_if.create_device = vn->create_device;
                ctx->vk_neg_if.destroy_device = vn->destroy_device;
                if (vn->interface_version >= 2) {
                    ctx->vk_neg_if.create_instance = vn->create_instance;
                    ctx->vk_neg_if.create_device2 = vn->create_device2;
                }
                ctx->has_vk_neg_if = true;
                return true;
            }
            return false;
        }
        case RETRO_ENVIRONMENT_GET_HW_RENDER_INTERFACE: {
            if (!data || !ctx || ctx->hw_render.context_type != RETRO_HW_CONTEXT_VULKAN) return false;
            VkInstance inst = VK_NULL_HANDLE;
            VkPhysicalDevice phys = VK_NULL_HANDLE;
            VkDevice dev = VK_NULL_HANDLE;
            VkQueue queue = VK_NULL_HANDLE;
            uint32_t qf = 0;
            PFN_vkGetInstanceProcAddr gip = nullptr;
            PFN_vkGetDeviceProcAddr gdp = nullptr;
            if (!storm::vk_fill_hw_negotiation(&inst, &phys, &dev, &queue, &qf, &gip, &gdp, nullptr)) {
                return false;
            }
            std::memset(&ctx->vk_hw_if, 0, sizeof(ctx->vk_hw_if));
            ctx->vk_hw_if.interface_type = RETRO_HW_RENDER_INTERFACE_VULKAN;
            ctx->vk_hw_if.interface_version = RETRO_HW_RENDER_INTERFACE_VULKAN_VERSION;
            ctx->vk_hw_if.handle = ctx;
            ctx->vk_hw_if.instance = inst;
            ctx->vk_hw_if.gpu = phys;
            ctx->vk_hw_if.device = dev;
            ctx->vk_hw_if.get_device_proc_addr = gdp;
            ctx->vk_hw_if.get_instance_proc_addr = gip;
            ctx->vk_hw_if.queue = queue;
            ctx->vk_hw_if.queue_index = qf;
            ctx->vk_hw_if.set_image = storm_vk_set_image_cb;
            ctx->vk_hw_if.get_sync_index = storm_vk_get_sync_index_cb;
            ctx->vk_hw_if.get_sync_index_mask = storm_vk_get_sync_index_mask_cb;
            ctx->vk_hw_if.set_command_buffers = storm_vk_set_command_buffers_cb;
            ctx->vk_hw_if.wait_sync_index = storm_vk_wait_sync_index_cb;
            ctx->vk_hw_if.lock_queue = storm_vk_lock_queue_cb;
            ctx->vk_hw_if.unlock_queue = storm_vk_unlock_queue_cb;
            ctx->vk_hw_if.set_signal_semaphore = storm_vk_set_signal_semaphore_cb;
            *static_cast<const struct retro_hw_render_interface**>(data) =
                reinterpret_cast<const struct retro_hw_render_interface*>(&ctx->vk_hw_if);
            return true;
        }
#endif
        case RETRO_ENVIRONMENT_SET_HW_SHARED_CONTEXT:
            if (ctx && ctx->hw_gl.is_ready()) {
                return ctx->hw_gl.create_shared_context();
            }
            return true;
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:
        case RETRO_ENVIRONMENT_SET_GEOMETRY: {
            if (!data || !ctx) return false;
            const auto* av = static_cast<const struct retro_system_av_info*>(data);
            if (av->geometry.base_width > 0 && av->geometry.base_height > 0) {
                ctx->video_w = static_cast<int>(av->geometry.base_width);
                ctx->video_h = static_cast<int>(av->geometry.base_height);
            }
            if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
                uint32_t mw = std::max<uint32_t>(av->geometry.max_width, static_cast<uint32_t>(ctx->video_w));
                uint32_t mh = std::max<uint32_t>(av->geometry.max_height, static_cast<uint32_t>(ctx->video_h));
                if (mw >= 64 && mh >= 64) ctx->hw_gl.ensure_fbo(mw, mh);
            }
            if (cmd == RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO) {
                if (av->timing.fps > 1.0) ctx->fps = static_cast<float>(av->timing.fps);
                if (av->timing.sample_rate > 1000.0) ctx->src_sample_rate = av->timing.sample_rate;
            }
            return true;
        }
        case RETRO_ENVIRONMENT_SET_MEMORY_MAPS: {
            if (!data || !ctx) return false;
            const auto* map = static_cast<const struct retro_memory_map*>(data);
            if (map->descriptors && map->num_descriptors > 0) {
                ctx->mem_descs.assign(map->descriptors, map->descriptors + map->num_descriptors);
            }
            return true;
        }
        case RETRO_ENVIRONMENT_GET_GAME_INFO_EXT:
            if (!data || !ctx) return false;
            *static_cast<const struct retro_game_info_ext**>(data) = &ctx->game_info_ext;
            return true;
        case RETRO_ENVIRONMENT_GET_RUMBLE_INTERFACE:
            if (!data || !ctx) return false;
            static_cast<struct retro_rumble_interface*>(data)->set_rumble_state = storm_set_rumble_state;
            ctx->has_rumble_if = true;
            return true;
        case RETRO_ENVIRONMENT_GET_SENSOR_INTERFACE:
            if (!data) return false;
            static_cast<struct retro_sensor_interface*>(data)->set_sensor_state = storm_set_sensor_state;
            static_cast<struct retro_sensor_interface*>(data)->get_sensor_input = storm_get_sensor_input;
            return true;
        case RETRO_ENVIRONMENT_SET_DISK_CONTROL_INTERFACE:
            if (data && ctx) {
                ctx->disk_cb = *static_cast<const struct retro_disk_control_callback*>(data);
                ctx->has_disk_cb = true;
                return true;
            }
            return false;
        case RETRO_ENVIRONMENT_SET_DISK_CONTROL_EXT_INTERFACE:
            if (data && ctx) {
                ctx->disk_ext_cb = *static_cast<const struct retro_disk_control_ext_callback*>(data);
                ctx->has_disk_ext_cb = true;
                return true;
            }
            return false;
        case RETRO_ENVIRONMENT_SET_CONTENT_INFO_OVERRIDE:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_INTL:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL:
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_DISPLAY:
        case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
            return true;
        case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
            if (data) *static_cast<unsigned*>(data) = 2;
            return true;
        default:
            return false;
    }
}

static void RETRO_CALLCONV storm_video_refresh_cb(const void* data, unsigned width, unsigned height, size_t pitch) {
    StormGcwContext* ctx = g_active_ctx;
    if (!ctx || !data || width == 0 || height == 0) return;
    ctx->video_w = static_cast<int>(width);
    ctx->video_h = static_cast<int>(height);

    if (data == RETRO_HW_FRAME_BUFFER_VALID) {
#ifdef __ANDROID__
        if (ctx->has_hw_render && ctx->hw_render.context_type == RETRO_HW_CONTEXT_VULKAN) {
            storm::vk_hw_set_dimensions(width, height);
            return;
        }
#endif
        if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
            ctx->hw_gl.read_framebuffer_rgba(width, height, ctx->raw_rgba_buf, ctx->hw_render.bottom_left_origin);
            ctx->hw_gl.ensure_fbo(width, height);
        }
        return;
    }

    const size_t total = static_cast<size_t>(width) * static_cast<size_t>(height);
    ctx->raw_rgba_buf.resize(total);
    uint32_t* dst = ctx->raw_rgba_buf.data();

    if (ctx->libretro_pixfmt == RETRO_PIXEL_FORMAT_XRGB8888) {
        const auto* src = static_cast<const uint8_t*>(data);
        for (unsigned y = 0; y < height; ++y) {
            const auto* srow = reinterpret_cast<const uint32_t*>(src + static_cast<size_t>(y) * pitch);
            uint32_t* drow = dst + static_cast<size_t>(y) * width;
            for (unsigned x = 0; x < width; ++x) {
                uint32_t p = srow[x];
                drow[x] = 0xFF000000u | ((p & 0xFFu) << 16) | (p & 0x0000FF00u) | ((p >> 16) & 0xFFu);
            }
        }
    } else if (ctx->libretro_pixfmt == RETRO_PIXEL_FORMAT_RGB565) {
        const auto* src = static_cast<const uint8_t*>(data);
        for (unsigned y = 0; y < height; ++y) {
            const auto* srow = reinterpret_cast<const uint16_t*>(src + static_cast<size_t>(y) * pitch);
            uint32_t* drow = dst + static_cast<size_t>(y) * width;
            for (unsigned x = 0; x < width; ++x) {
                uint16_t p = srow[x];
                uint32_t r = ((p >> 11) & 0x1Fu) * 255u / 31u;
                uint32_t g = ((p >> 5) & 0x3Fu) * 255u / 63u;
                uint32_t b = (p & 0x1Fu) * 255u / 31u;
                drow[x] = 0xFF000000u | (b << 16) | (g << 8) | r;
            }
        }
    } else {
        const auto* src = static_cast<const uint8_t*>(data);
        for (unsigned y = 0; y < height; ++y) {
            const auto* srow = reinterpret_cast<const uint16_t*>(src + static_cast<size_t>(y) * pitch);
            uint32_t* drow = dst + static_cast<size_t>(y) * width;
            for (unsigned x = 0; x < width; ++x) {
                uint16_t p = srow[x];
                uint32_t r = ((p >> 10) & 0x1Fu) * 255u / 31u;
                uint32_t g = ((p >> 5) & 0x1Fu) * 255u / 31u;
                uint32_t b = (p & 0x1Fu) * 255u / 31u;
                drow[x] = 0xFF000000u | (b << 16) | (g << 8) | r;
            }
        }
    }
}

static size_t RETRO_CALLCONV storm_audio_sample_batch_cb(const int16_t* data, size_t frames) {
    StormGcwContext* ctx = g_active_ctx;
    if (ctx && data && frames > 0) {
        ctx->audio_dsp.push_source_frames(data, static_cast<int>(frames), ctx->src_sample_rate, ctx->audio_cfg);
    }
    return frames;
}

static void RETRO_CALLCONV storm_audio_sample_cb(int16_t left, int16_t right) {
    int16_t buf[2] = {left, right};
    storm_audio_sample_batch_cb(buf, 1);
}

static void RETRO_CALLCONV storm_input_poll_cb(void) {
}

static uint16_t map_storm_keys_to_retro_mask(const StormGcwContext* ctx, unsigned port) {
    if (!ctx || port >= 4) return 0;
    uint32_t k = ctx->player_keys[port];
    uint16_t mask = 0;
    int mode = resolve_effective_ctrl_mode(ctx, port);

    // Mirror stick <-> digital directions for Triforce & Wii Arcade so 8-way lever always drives menus & gameplay
    const bool mirror_stick_dir = (mode == STORM_GCW_CTRL_TRIFORCE_ARCADE || mode == STORM_GCW_CTRL_WII_ARCADE ||
                                   mode == STORM_GCW_CTRL_WIIMOTE_UPRIGHT || mode == STORM_GCW_CTRL_WIIMOTE_SIDEWAYS);
    if ((k & STORM_KEY_UP)    || (mirror_stick_dir && ctx->stick_y[port] < -9000)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_UP);
    if ((k & STORM_KEY_DOWN)  || (mirror_stick_dir && ctx->stick_y[port] >  9000)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_DOWN);
    if ((k & STORM_KEY_LEFT)  || (mirror_stick_dir && ctx->stick_x[port] < -9000)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_LEFT);
    if ((k & STORM_KEY_RIGHT) || (mirror_stick_dir && ctx->stick_x[port] >  9000)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_RIGHT);

    // Verified 1-to-1 against DolphinLibretro/Input.cpp (exact A/B/X/Y/1/2/C/Z bindings!)
    if (mode == STORM_GCW_CTRL_WIIMOTE_UPRIGHT || mode == STORM_GCW_CTRL_MOTIONPLUS) {
        if (k & STORM_KEY_A)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_A);
        if (k & STORM_KEY_B)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_B);
        if (k & STORM_KEY_ONE)   mask |= (1u << RETRO_DEVICE_ID_JOYPAD_X);
        if (k & STORM_KEY_TWO)   mask |= (1u << RETRO_DEVICE_ID_JOYPAD_Y);
        if (k & STORM_KEY_MINUS) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if (k & (STORM_KEY_PLUS | STORM_KEY_START)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_START);
        if (k & STORM_KEY_HOME)  mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R3);
        if (k & STORM_KEY_SHAKE) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R2);
    } else if (mode == STORM_GCW_CTRL_WIIMOTE_SIDEWAYS) {
        if (k & STORM_KEY_ONE)   mask |= (1u << RETRO_DEVICE_ID_JOYPAD_B);
        if (k & STORM_KEY_TWO)   mask |= (1u << RETRO_DEVICE_ID_JOYPAD_A);
        if (k & STORM_KEY_A)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_X);
        if (k & STORM_KEY_B)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_Y);
        if (k & STORM_KEY_MINUS) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if (k & (STORM_KEY_PLUS | STORM_KEY_START)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_START);
        if (k & STORM_KEY_HOME)  mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R3);
        if (k & STORM_KEY_SHAKE) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R2);
    } else if (mode == STORM_GCW_CTRL_WIIMOTE_NUNCHUK || mode == STORM_GCW_CTRL_MOTIONPLUS_NUNCHUK) {
        if (k & STORM_KEY_A)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_A);
        if (k & STORM_KEY_B)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_B);
        if (k & STORM_KEY_C)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_X);
        if (k & STORM_KEY_Z)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_Y);
        if (k & (STORM_KEY_ONE | STORM_KEY_START)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_START);
        if (k & STORM_KEY_TWO)   mask |= (1u << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if (k & STORM_KEY_MINUS) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L);
        if (k & STORM_KEY_PLUS)  mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R);
        if (k & STORM_KEY_SHAKE) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R2);
        if (k & STORM_KEY_NUNCHUK_SHAKE) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L2);
        if (k & STORM_KEY_HOME)  mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R3);
    } else if (mode == STORM_GCW_CTRL_CLASSIC_PRO) {
        if (k & STORM_KEY_A)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_A);
        if (k & STORM_KEY_B)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_B);
        if (k & STORM_KEY_X)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_X);
        if (k & STORM_KEY_Y)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_Y);
        if (k & STORM_KEY_L)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L);
        if (k & STORM_KEY_R)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R);
        if (k & STORM_KEY_L2)    mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L2);
        if (k & STORM_KEY_R2)    mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R2);
        if (k & STORM_KEY_MINUS) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if (k & (STORM_KEY_PLUS | STORM_KEY_START)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_START);
        if (k & STORM_KEY_HOME)  mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R3);
    } else if (mode == STORM_GCW_CTRL_CLASSIC || mode == STORM_GCW_CTRL_WII_ARCADE) {
        if (k & STORM_KEY_A)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_A);
        if (k & STORM_KEY_B)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_B);
        if (k & STORM_KEY_X)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_X);
        if (k & STORM_KEY_Y)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_Y);
        if (k & STORM_KEY_L)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L2);
        if (k & STORM_KEY_R)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R2);
        if (k & STORM_KEY_L2)    mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L);
        if (k & STORM_KEY_R2)    mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R);
        if (k & STORM_KEY_MINUS) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if (k & (STORM_KEY_PLUS | STORM_KEY_START)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_START);
        if (k & STORM_KEY_HOME)  mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R3);
    } else {
        // GameCube / Panasonic Q / Triforce
        if (k & STORM_KEY_A)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_A);
        if (k & STORM_KEY_B)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_B);
        if (k & STORM_KEY_X)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_X);
        if (k & STORM_KEY_Y)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_Y);
        if (k & STORM_KEY_Z)     mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R);
        if (k & STORM_KEY_START) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_START);
        if (k & (STORM_KEY_L | STORM_KEY_L2)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L2);
        if (k & (STORM_KEY_R | STORM_KEY_R2)) mask |= (1u << RETRO_DEVICE_ID_JOYPAD_R2);
    }

    if (port == 0) {
        if ((k & STORM_KEY_COIN) || ctx->coin_frames > 0)       mask |= (1u << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if ((k & STORM_KEY_TEST) || ctx->test_frames > 0)       mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L);
        if ((k & STORM_KEY_SERVICE) || ctx->service_frames > 0) {
            mask |= (1u << RETRO_DEVICE_ID_JOYPAD_L3) | (1u << RETRO_DEVICE_ID_JOYPAD_R3);
        }
    }
    return mask;
}

static int16_t RETRO_CALLCONV storm_input_state_cb(unsigned port, unsigned device, unsigned index, unsigned id) {
    StormGcwContext* ctx = g_active_ctx;
    if (!ctx || port >= 4) return 0;

    if (device == RETRO_DEVICE_JOYPAD) {
        uint16_t m = map_storm_keys_to_retro_mask(ctx, port);
        if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return static_cast<int16_t>(m);
        if (id < 16) return (m & (1u << id)) ? 1 : 0;
        return 0;
    }
    if (device == RETRO_DEVICE_ANALOG) {
        if (index == RETRO_DEVICE_INDEX_ANALOG_LEFT) {
            if (id == RETRO_DEVICE_ID_ANALOG_X) {
                if (ctx->stick_x[port] != 0) return ctx->stick_x[port];
                if (ctx->rom_info.platform == STORM_PLATFORM_TRIFORCE || ctx->rom_info.platform == STORM_PLATFORM_WII_BASED) {
                    if (ctx->player_keys[port] & STORM_KEY_LEFT)  return -32767;
                    if (ctx->player_keys[port] & STORM_KEY_RIGHT) return  32767;
                }
                return 0;
            }
            if (id == RETRO_DEVICE_ID_ANALOG_Y) {
                if (ctx->stick_y[port] != 0) return ctx->stick_y[port];
                if (ctx->rom_info.platform == STORM_PLATFORM_TRIFORCE || ctx->rom_info.platform == STORM_PLATFORM_WII_BASED) {
                    if (ctx->player_keys[port] & STORM_KEY_UP)   return -32767;
                    if (ctx->player_keys[port] & STORM_KEY_DOWN) return  32767;
                }
                return 0;
            }
        } else if (index == RETRO_DEVICE_INDEX_ANALOG_RIGHT) {
            if (id == RETRO_DEVICE_ID_ANALOG_X) return ctx->c_stick_x[port];
            if (id == RETRO_DEVICE_ID_ANALOG_Y) return ctx->c_stick_y[port];
        } else if (index == RETRO_DEVICE_INDEX_ANALOG_BUTTON) {
            uint32_t k = ctx->player_keys[port];
            if (id == RETRO_DEVICE_ID_JOYPAD_L2) {
                if (k & (STORM_KEY_L | STORM_KEY_L2)) return 32767;
                return static_cast<int16_t>((static_cast<int>(ctx->trig_l[port]) * 32767) / 255);
            }
            if (id == RETRO_DEVICE_ID_JOYPAD_R2) {
                if (k & (STORM_KEY_R | STORM_KEY_R2)) return 32767;
                // F-Zero AX: allow A / START to also depress Accelerator to skip the License Card prompt effortlessly
                if (ctx->rom_info.platform == STORM_PLATFORM_TRIFORCE &&
                    (std::strncmp(ctx->rom_info.game_code, "GFZJ", 4) == 0 ||
                     std::strncmp(ctx->rom_info.game_code, "GFZE", 4) == 0 ||
                     std::strncmp(ctx->rom_info.game_code, "GFZP", 4) == 0 ||
                     std::strncmp(ctx->rom_info.game_code, "FZER", 4) == 0 ||
                     std::strncmp(ctx->rom_info.game_code, "SBGG", 4) == 0)) {
                    if (k & (STORM_KEY_A | STORM_KEY_START)) return 32767;
                }
                return static_cast<int16_t>((static_cast<int>(ctx->trig_r[port]) * 32767) / 255);
            }
        }
        return 0;
    }
    if (device == RETRO_DEVICE_POINTER) {
        if (port == 0 && index < 4) {
            if (ctx->ir_offscreen[index]) return 0;
            if (id == RETRO_DEVICE_ID_POINTER_X) return ctx->ir_x[index];
            if (id == RETRO_DEVICE_ID_POINTER_Y) return ctx->ir_y[index];
            if (id == RETRO_DEVICE_ID_POINTER_PRESSED) return 1;
        }
        return 0;
    }
    if (device == RETRO_DEVICE_LIGHTGUN) {
        if (port < 4) {
            const uint32_t k = ctx->player_keys[port];
            if (id == RETRO_DEVICE_ID_LIGHTGUN_IS_OFFSCREEN) return ctx->ir_offscreen[port] ? 1 : 0;
            if (id == RETRO_DEVICE_ID_LIGHTGUN_SCREEN_X) {
                if (ctx->ir_offscreen[port]) return -0x8000;
                const int32_t sx = static_cast<int32_t>(ctx->ir_x[port]) * 2 - 32767;
                return static_cast<int16_t>(std::clamp(sx, -32767, 32767));
            }
            if (id == RETRO_DEVICE_ID_LIGHTGUN_SCREEN_Y) {
                if (ctx->ir_offscreen[port]) return -0x8000;
                const int32_t sy = static_cast<int32_t>(ctx->ir_y[port]) * 2 - 32767;
                return static_cast<int16_t>(std::clamp(sy, -32767, 32767));
            }
            if (id == RETRO_DEVICE_ID_LIGHTGUN_TRIGGER) return (k & STORM_KEY_B) ? 1 : 0;
            if (id == RETRO_DEVICE_ID_LIGHTGUN_AUX_A)   return (k & STORM_KEY_A) ? 1 : 0;
            if (id == RETRO_DEVICE_ID_LIGHTGUN_AUX_B)   return (k & (STORM_KEY_ONE | STORM_KEY_TWO)) ? 1 : 0;
            if (id == RETRO_DEVICE_ID_LIGHTGUN_START)   return (k & (STORM_KEY_PLUS | STORM_KEY_START)) ? 1 : 0;
            if (id == RETRO_DEVICE_ID_LIGHTGUN_SELECT)  return (k & STORM_KEY_MINUS) ? 1 : 0;
        }
        return 0;
    }
    if (device == RETRO_DEVICE_MOUSE && port == 0) {
        if (id == RETRO_DEVICE_ID_MOUSE_MIDDLE) {
            return (ctx->player_keys[0] & STORM_KEY_SHAKE) ? 1 : 0;
        }
        return 0;
    }
    return 0;
}

static void apply_controller_ports(StormGcwContext* ctx) {
    if (!ctx || !ctx->rom_loaded || !ctx->libretro.lib.is_loaded()) return;
    for (unsigned p = 0; p < 4; ++p) {
        ctx->libretro.set_controller_port_device(p, map_ctrl_mode_to_libretro_device(ctx, p));
    }
}

static void bind_fastmem_regions(StormGcwContext* ctx) {
    ctx->compiler.fastmem().invalidate();
    if (!ctx->rom_loaded || !ctx->libretro.lib.is_loaded()) return;
    void* ram = ctx->libretro.get_memory_data(RETRO_MEMORY_SYSTEM_RAM);
    size_t ram_sz = ctx->libretro.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    if (ram && ram_sz > 0) ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_0, ram, ram_sz);
    void* sram = ctx->libretro.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t sram_sz = ctx->libretro.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (sram && sram_sz > 0) ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_1, sram, sram_sz);
    if (!ctx->rom_data.empty()) ctx->compiler.fastmem().bind(storm::FASTMEM_SLOT_5, ctx->rom_data.data(), ctx->rom_data.size());
}

static void reapply_cheats(StormGcwContext* ctx) {
    if (!ctx || !ctx->rom_loaded || !ctx->libretro.lib.is_loaded()) return;
    ctx->libretro.cheat_reset();
    if (ctx->hardcore_mode) return;
    unsigned idx = 0;
    for (const auto& ch : ctx->cheats) {
        if (!ch.enabled) continue;
        auto lines = storm::parse_and_normalize_cheat_lines(ch.code.c_str(), ctx->rom_info.platform);
        for (const auto& line : lines) {
            ctx->libretro.cheat_set(idx++, true, line.code.c_str());
        }
    }
}

static void unload_backend_locked(StormGcwContext* ctx) {
    if (!ctx) return;
    if (ctx->rom_loaded && ctx->libretro.lib.is_loaded()) {
        g_active_ctx = ctx;
#ifdef __ANDROID__
        if (ctx->has_hw_render && ctx->hw_render.context_type == RETRO_HW_CONTEXT_VULKAN) {
            if (ctx->hw_context_reset_done && ctx->hw_render.context_destroy) {
                ctx->hw_render.context_destroy();
            }
            ScopedDisableSigaltstack sig_guard_vk;
            ctx->libretro.unload_game();
            ctx->libretro.deinit();
            if (ctx->has_vk_neg_if && ctx->vk_neg_if.destroy_device) {
                ctx->vk_neg_if.destroy_device();
            }
            storm::vk_set_hw_active(false);
            if (g_loaded_ctx == ctx) g_loaded_ctx = nullptr;
        } else
#endif
        {
            if (ctx->has_hw_render && ctx->hw_render.context_destroy && ctx->hw_gl.is_ready()) {
                if (ctx->hw_context_reset_done && ctx->hw_gl.make_current()) {
                    ctx->hw_render.context_destroy();
                }
            } else if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
                ctx->hw_gl.make_current();
            }
#ifdef __ANDROID__
            // Guard against Dolphin retro_unload_game calling free() on ART's mmap'd sigaltstack.
            ScopedDisableSigaltstack sig_guard;
#endif
            ctx->libretro.unload_game();
            ctx->hw_gl.clear_current();
            ctx->libretro.deinit();
            if (g_loaded_ctx == ctx) g_loaded_ctx = nullptr;
        }
    }
    if (g_active_ctx == ctx) g_active_ctx = nullptr;
#ifdef __ANDROID__
    if (ctx->has_hw_render && ctx->hw_render.context_type == RETRO_HW_CONTEXT_VULKAN) {
        storm::vk_set_hw_active(false);
    }
    ctx->has_vk_neg_if = false;
    std::memset(&ctx->vk_neg_if, 0, sizeof(ctx->vk_neg_if));
#endif
    ctx->hw_gl.clear_current();
    ctx->hw_gl.destroy();
    ctx->has_hw_render = false;
    ctx->hw_context_reset_done = false;
    ctx->rom_loaded = false;
    ctx->mem_descs.clear();
    ctx->compiler.fastmem().invalidate();
    ctx->rewind.reset();
    ctx->video_pp.reset();
    ctx->audio_dsp.reset();
    ctx->runahead_state.clear();
    ctx->last_sram_snapshot.clear();
    ctx->sram_dirty = false;
    ctx->loaded_ra_hash[0] = '\0';
    if (!ctx->temp_rom_path.empty()) {
        std::remove(ctx->temp_rom_path.c_str());
        ctx->temp_rom_path.clear();
    }
}

static int init_backend_with_rom_locked(StormGcwContext* ctx, const std::vector<uint8_t>& head_buf, uint64_t total_size) {
    if (!ctx || head_buf.empty()) return -1;
    if (head_buf.size() >= 4 && std::memcmp(head_buf.data(), "PK\x03\x04", 4) == 0) return -3;
    if (!ctx->libretro.load()) return -2;

    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    if (g_loaded_ctx && g_loaded_ctx != ctx) {
        unload_backend_locked(g_loaded_ctx);
    }
    if (ctx->rom_loaded) {
        unload_backend_locked(ctx);
    }

    int mode = storm_gcw_resolve_compiler_mode(ctx->cfg.compiler_mode);
    ctx->compiler.configure(true, mode);

    fill_rom_info(head_buf.data(), head_buf.size(), total_size, ctx->rom_virtual_name.c_str(), &ctx->rom_info);
    if (ctx->cfg.bios_dir[0]) {
        ctx->system_dir = ctx->cfg.bios_dir;
    } else if (!ctx->rom_virtual_name.empty() && ctx->rom_virtual_name.find_first_of("/\\") != std::string::npos) {
        ctx->system_dir = dirname_of(ctx->rom_virtual_name.c_str());
    }
    if (ctx->cfg.save_dir[0]) {
        ctx->save_dir = ctx->cfg.save_dir;
    } else if (!ctx->rom_virtual_name.empty() && ctx->rom_virtual_name.find_first_of("/\\") != std::string::npos) {
        ctx->save_dir = dirname_of(ctx->rom_virtual_name.c_str());
    }

    // Dolphin reads discs/executables from filesystem path; materialize buffer ROM if needed
    std::string boot_path = ctx->rom_virtual_name;
    if (!ctx->temp_rom_path.empty() && get_file_size_utf8(ctx->temp_rom_path.c_str()) > 0) {
        boot_path = ctx->temp_rom_path;
    } else if (!ctx->rom_data.empty() && get_file_size_utf8(boot_path.c_str()) == 0) {
        std::string ext = to_lower_ext(boot_path.c_str());
        if (ext.empty()) ext = ".dol";
        std::string base_dir = (!ctx->save_dir.empty() && ctx->save_dir != ".") ? ctx->save_dir : ".";
        ctx->temp_rom_path = base_dir + "/storm_gcw_temp" + ext;
        if (write_file_bytes(ctx->temp_rom_path.c_str(), ctx->rom_data.data(), ctx->rom_data.size())) {
            boot_path = ctx->temp_rom_path;
        }
    }

    g_active_ctx = ctx;
    ctx->vars_dirty = true;
    ctx->libretro_pixfmt = RETRO_PIXEL_FORMAT_XRGB8888;
    ctx->has_hw_render = false;
    ctx->hw_context_reset_done = false;

    ctx->libretro.set_environment(storm_environ_cb);
    ctx->libretro.set_video_refresh(storm_video_refresh_cb);
    ctx->libretro.set_audio_sample(storm_audio_sample_cb);
    ctx->libretro.set_audio_sample_batch(storm_audio_sample_batch_cb);
    ctx->libretro.set_input_poll(storm_input_poll_cb);
    ctx->libretro.set_input_state(storm_input_state_cb);
    ctx->libretro.init();

    ctx->ext_dir = dirname_of(boot_path.c_str());
    ctx->ext_name = basename_no_ext(boot_path.c_str());
    ctx->ext_ext = to_lower_ext(boot_path.c_str());
    if (!ctx->ext_ext.empty() && ctx->ext_ext[0] == '.') ctx->ext_ext.erase(0, 1);

    std::memset(&ctx->game_info_ext, 0, sizeof(ctx->game_info_ext));
    ctx->game_info_ext.full_path = boot_path.c_str();
    ctx->game_info_ext.dir = ctx->ext_dir.c_str();
    ctx->game_info_ext.name = ctx->ext_name.c_str();
    ctx->game_info_ext.ext = ctx->ext_ext.c_str();
    ctx->game_info_ext.data = ctx->rom_data.empty() ? nullptr : ctx->rom_data.data();
    ctx->game_info_ext.size = ctx->rom_data.size();

    struct retro_game_info ginfo{};
    ginfo.path = boot_path.c_str();
    ginfo.data = ctx->rom_data.empty() ? nullptr : ctx->rom_data.data();
    ginfo.size = ctx->rom_data.size();

    if (!ctx->libretro.load_game(&ginfo)) {
        ctx->hw_gl.clear_current();
#ifdef __ANDROID__
        ScopedDisableSigaltstack sig_guard_fail;
#endif
        ctx->libretro.deinit();
        ctx->hw_gl.destroy();
        return -3;
    }

    // Defer hw_render.context_reset() to first storm_gcw_run_frame() on StormGcwEmuThread,
    // and ensure loader thread does NOT hold the EGL/GL context current.
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
        ctx->hw_gl.clear_current();
    }

    struct retro_system_av_info av{};
    ctx->libretro.get_system_av_info(&av);
    if (av.geometry.base_width > 0 && av.geometry.base_height > 0) {
        ctx->video_w = static_cast<int>(av.geometry.base_width);
        ctx->video_h = static_cast<int>(av.geometry.base_height);
    }
    if (av.timing.fps > 1.0) ctx->fps = static_cast<float>(av.timing.fps);
    if (av.timing.sample_rate > 1000.0) ctx->src_sample_rate = av.timing.sample_rate;

    ctx->rom_loaded = true;
    g_loaded_ctx = ctx;

    apply_controller_ports(ctx);
    bind_fastmem_regions(ctx);
    reapply_cheats(ctx);

    ctx->rewind.configure(ctx->cfg.rewind_enabled != 0 && !ctx->hardcore_mode,
                          ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);

    const uint32_t ra_console = (ctx->rom_info.platform == STORM_PLATFORM_WII ||
                                 ctx->rom_info.platform == STORM_PLATFORM_WII_BASED)
                                ? RC_CONSOLE_WII : RC_CONSOLE_GAMECUBE;
    std::snprintf(ctx->loaded_ra_hash, sizeof(ctx->loaded_ra_hash), "%s", ctx->rom_info.md5);
    if (!ctx->rom_data.empty()) {
        char rc_buf[33] = {};
        if (rc_hash_generate_from_buffer(rc_buf, ra_console, ctx->rom_data.data(), ctx->rom_data.size())) {
            std::snprintf(ctx->loaded_ra_hash, sizeof(ctx->loaded_ra_hash), "%s", rc_buf);
        }
    }

    void* sram = ctx->libretro.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t sram_sz = ctx->libretro.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (sram && sram_sz > 0) {
        const auto* sp = static_cast<const uint8_t*>(sram);
        ctx->last_sram_snapshot.assign(sp, sp + sram_sz);
    } else {
        ctx->last_sram_snapshot.clear();
    }
    ctx->sram_dirty = false;
    return 0;
}

} // namespace

extern "C" {

STORM_GCW_API const char* storm_gcw_version(void) {
    return STORM_GCW_VERSION_STRING;
}

STORM_GCW_API StormGcwContext* storm_gcw_create(void) {
    auto* ctx = new StormGcwContext();
    storm_gcw_get_default_config(&ctx->cfg);
    ctx->audio_cfg.highpass_mode = ctx->cfg.audio_highpass_mode;
    ctx->audio_cfg.interp_mode = ctx->cfg.audio_interp_mode;
    for (int i = 0; i < 6; ++i) ctx->audio_cfg.channel_volumes[i] = ctx->cfg.channel_volumes[i];
    ctx->audio_cfg.master_volume = ctx->cfg.master_volume;
    ctx->audio_cfg.dynamic_rate_control = ctx->cfg.dynamic_rate_control;
    ctx->audio_cfg.drc_max_skew = ctx->cfg.drc_max_skew;
    ctx->audio_cfg.target_sample_rate = 48000;
    ctx->ra_state = storm::ra_create();
    ctx->compiler.configure(true, storm_gcw_resolve_compiler_mode(ctx->cfg.compiler_mode));
    return ctx;
}

STORM_GCW_API void storm_gcw_destroy(StormGcwContext* ctx) {
    if (!ctx) return;
    {
        std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
        std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
        ctx->netplay.stop();
        unload_backend_locked(ctx);
        if (ctx->ra_state) {
            storm::ra_destroy(ctx->ra_state);
            ctx->ra_state = nullptr;
        }
    }
    delete ctx;
}

STORM_GCW_API void storm_gcw_reset(StormGcwContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    if (!ctx->rom_loaded || !ctx->libretro.lib.is_loaded()) return;
    g_active_ctx = ctx;
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
        ctx->hw_gl.make_current();
    }
    ctx->libretro.reset();
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
        ctx->hw_gl.clear_current();
    }
    ctx->rewind.reset();
    ctx->audio_dsp.reset();
    ctx->video_pp.reset();
}

STORM_GCW_API void storm_gcw_get_default_config(StormGcwConfig* out_cfg) {
    if (!out_cfg) return;
    std::memset(out_cfg, 0, sizeof(*out_cfg));
    out_cfg->compiler_mode = STORM_COMPILER_BALANCED;
    out_cfg->region_mode = STORM_REGION_AUTO;
    out_cfg->cpu_core = STORM_GCW_CPU_AUTO;
    out_cfg->resolution_scale = 2;
    out_cfg->dual_core = 1;
    out_cfg->fast_disc_speed = 0;
    out_cfg->skip_gc_bios = 1;
    out_cfg->widescreen_16_9 = 0;
    out_cfg->progressive_scan = 1;
    out_cfg->wii_language = 1;
    out_cfg->sensor_bar_top = 0;
    for (int i = 0; i < 4; ++i) out_cfg->controller_mode[i] = STORM_GCW_CTRL_AUTO;
    out_cfg->fsr_mode = 2; // FSR 3.1
    out_cfg->fsr_quality = STORM_FSR_SUPER_QUALITY; // 80% default
    out_cfg->color_correction_mode = STORM_COLOR_CORRECTION_DISABLED;
    out_cfg->video_filter = STORM_VIDEO_FILTER_FSR3;
    out_cfg->audio_highpass_mode = STORM_AUDIO_HIGHPASS_ACCURATE;
    out_cfg->audio_interp_mode = STORM_AUDIO_INTERP_HERMITE;
    for (int i = 0; i < 6; ++i) out_cfg->channel_volumes[i] = 1.0f;
    out_cfg->master_volume = 1.0f;
    out_cfg->run_ahead_frames = 0;
    out_cfg->rewind_enabled = 0;
    out_cfg->rewind_buffer_mb = 32;
    out_cfg->rewind_interval = 4;
    out_cfg->dynamic_rate_control = 1;
    out_cfg->drc_max_skew = 0.005f;
    out_cfg->optimization_profile = STORM_OPT_BALANCED;
}

STORM_GCW_API int storm_gcw_set_config(StormGcwContext* ctx, const StormGcwConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cfg = *cfg;
    ctx->vars_dirty = true;
    ctx->audio_cfg.highpass_mode = cfg->audio_highpass_mode;
    ctx->audio_cfg.interp_mode = cfg->audio_interp_mode;
    for (int i = 0; i < 6; ++i) ctx->audio_cfg.channel_volumes[i] = cfg->channel_volumes[i];
    ctx->audio_cfg.master_volume = cfg->master_volume;
    ctx->audio_cfg.dynamic_rate_control = cfg->dynamic_rate_control;
    ctx->audio_cfg.drc_max_skew = cfg->drc_max_skew;
    ctx->compiler.configure(true, storm_gcw_resolve_compiler_mode(cfg->compiler_mode));
    if (!ctx->user_rewind_custom) {
        ctx->rewind.configure(cfg->rewind_enabled != 0 && !ctx->hardcore_mode, cfg->rewind_buffer_mb, cfg->rewind_interval);
    }
    if (ctx->rom_loaded) apply_controller_ports(ctx);
    return 0;
}

STORM_GCW_API int storm_gcw_set_audio_config(StormGcwContext* ctx, const StormGcwAudioConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->audio_cfg = *cfg;
    if (ctx->audio_cfg.target_sample_rate <= 0) ctx->audio_cfg.target_sample_rate = 48000;
    return 0;
}

STORM_GCW_API int storm_gcw_load_rom_file(StormGcwContext* ctx, const char* rom_path) {
    if (!ctx || !rom_path) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::string ext = to_lower_ext(rom_path);
    std::vector<uint8_t> head_buf;
    uint64_t total_size = 0;
    ctx->rom_data.clear();
    ctx->rom_virtual_name = rom_path;
    if (!ctx->temp_rom_path.empty()) {
        std::remove(ctx->temp_rom_path.c_str());
        ctx->temp_rom_path.clear();
    }

    if (ext == ".zip") {
        std::vector<uint8_t> zip_raw;
        bool loaded_small = false;
        if (read_file_bytes(rom_path, zip_raw)) {
            std::string inner_name;
            if (extract_small_rom_from_zip(zip_raw, ctx->rom_data, inner_name)) {
                ctx->rom_virtual_name = inner_name;
                total_size = ctx->rom_data.size();
                head_buf.assign(ctx->rom_data.begin(),
                                ctx->rom_data.begin() + std::min<size_t>(ctx->rom_data.size(), 65536u));
                loaded_small = true;
            }
        }
        if (!loaded_small) {
            std::string inner_name;
            uint16_t method = 0;
            uint64_t data_off = 0, comp_sz = 0;
            if (!inspect_zip_file_gcw(rom_path, head_buf, inner_name, total_size, &method, &data_off, &comp_sz)) {
                return -3;
            }
            if (method != 0) {
                return -3;
            }
            std::string iext = to_lower_ext(inner_name.c_str());
            std::string base_dir = (!ctx->cfg.save_dir[0] ? dirname_of(rom_path) : std::string(ctx->cfg.save_dir));
            ctx->temp_rom_path = base_dir + "/storm_gcw_temp" + iext;
            if (!copy_zip_stored_to_file(rom_path, data_off, comp_sz, ctx->temp_rom_path.c_str())) {
                ctx->temp_rom_path.clear();
                return -3;
            }
            ctx->rom_virtual_name = std::string(rom_path) + "/" + inner_name;
        }
    }
    if (head_buf.empty()) {
        if (!read_file_head(rom_path, 65536u, head_buf, &total_size)) return -1;
        if (head_buf.size() >= 4 && std::memcmp(head_buf.data(), "PK\x03\x04", 4) == 0) {
            return -3;
        }
        if (is_small_memory_ext(ext) && total_size <= 64ULL * 1024ULL * 1024ULL) {
            read_file_bytes(rom_path, ctx->rom_data);
        }
    }
    return init_backend_with_rom_locked(ctx, head_buf, total_size);
}

STORM_GCW_API int storm_gcw_load_rom_buffer(StormGcwContext* ctx, const void* data, size_t size, const char* virtual_name) {
    if (!ctx || !data || size == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    const char* vname = (virtual_name && virtual_name[0]) ? virtual_name : "game.dol";
    const auto* bytes = static_cast<const uint8_t*>(data);
    std::string ext = to_lower_ext(vname);
    ctx->rom_data.clear();
    ctx->rom_virtual_name = vname;

    if (ext == ".zip") {
        std::vector<uint8_t> zip_raw(bytes, bytes + size);
        std::string inner_name;
        if (!extract_small_rom_from_zip(zip_raw, ctx->rom_data, inner_name)) return -1;
        ctx->rom_virtual_name = inner_name;
    } else {
        ctx->rom_data.assign(bytes, bytes + size);
    }

    std::vector<uint8_t> head_buf(ctx->rom_data.begin(),
                                  ctx->rom_data.begin() + std::min<size_t>(ctx->rom_data.size(), 65536u));
    return init_backend_with_rom_locked(ctx, head_buf, ctx->rom_data.size());
}

STORM_GCW_API void storm_gcw_unload_rom(StormGcwContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    unload_backend_locked(ctx);
    ctx->rom_data.clear();
}

STORM_GCW_API int storm_gcw_inspect_rom_file(const char* rom_path, StormGcwRomInfo* out_info) {
    if (!rom_path || !out_info) return -1;
    std::string ext = to_lower_ext(rom_path);
    if (ext == ".zip") {
        std::vector<uint8_t> head;
        std::string inner_name;
        uint64_t total = 0;
        if (!inspect_zip_file_gcw(rom_path, head, inner_name, total)) return -3;
        std::string hint = std::string(rom_path) + "/" + inner_name;
        fill_rom_info(head.data(), head.size(), total, hint.c_str(), out_info);
        return 0;
    }
    std::vector<uint8_t> head;
    uint64_t total = 0;
    if (!read_file_head(rom_path, 65536u, head, &total)) return -1;
    fill_rom_info(head.data(), head.size(), total, rom_path, out_info);
    return 0;
}

STORM_GCW_API int storm_gcw_inspect_rom_buffer(const void* data, size_t size, const char* virtual_name, StormGcwRomInfo* out_info) {
    if (!data || size == 0 || !out_info) return -1;
    fill_rom_info(static_cast<const uint8_t*>(data), std::min<size_t>(size, 65536u), size,
                  virtual_name ? virtual_name : "game.iso", out_info);
    return 0;
}

STORM_GCW_API int storm_gcw_get_rom_info(const StormGcwContext* ctx, StormGcwRomInfo* out_info) {
    if (!ctx || !out_info) return -1;
    std::lock_guard<std::recursive_mutex> lock(const_cast<StormGcwContext*>(ctx)->core_mu);
    if (!ctx->rom_loaded) return -1;
    *out_info = ctx->rom_info;
    return 0;
}

STORM_GCW_API int storm_gcw_is_libretro_loaded(const StormGcwContext* ctx) {
    return (ctx && ctx->libretro.lib.is_loaded()) ? 1 : 0;
}

STORM_GCW_API int storm_gcw_apply_patch_file(StormGcwContext* ctx, const char* patch_path) {
    if (!ctx || !patch_path || ctx->rom_data.empty()) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::vector<uint8_t> patch;
    if (!read_file_bytes(patch_path, patch)) return -1;
    std::vector<uint8_t> patched;
    if (!storm::apply_soft_patch(ctx->rom_data.data(), ctx->rom_data.size(), patch.data(), patch.size(), patched)) {
        return -1;
    }
    ctx->rom_data = std::move(patched);
    std::vector<uint8_t> head_buf(ctx->rom_data.begin(),
                                  ctx->rom_data.begin() + std::min<size_t>(ctx->rom_data.size(), 65536u));
    return init_backend_with_rom_locked(ctx, head_buf, ctx->rom_data.size());
}

STORM_GCW_API int storm_gcw_apply_patch_buffer(const void* rom_data, size_t rom_size,
                                               const void* patch_data, size_t patch_size,
                                               uint8_t** out_patched, size_t* out_size) {
    if (!rom_data || !patch_data || !out_patched || !out_size) return -1;
    std::vector<uint8_t> patched;
    if (!storm::apply_soft_patch(static_cast<const uint8_t*>(rom_data), rom_size,
                                   static_cast<const uint8_t*>(patch_data), patch_size, patched)) {
        return -1;
    }
    auto* buf = static_cast<uint8_t*>(std::malloc(patched.size()));
    if (!buf) return -1;
    std::memcpy(buf, patched.data(), patched.size());
    *out_patched = buf;
    *out_size = patched.size();
    return 0;
}

STORM_GCW_API void storm_gcw_free_buffer(void* ptr) {
    std::free(ptr);
}

STORM_GCW_API void storm_gcw_set_keys(StormGcwContext* ctx, uint32_t mask) {
    if (ctx) ctx->player_keys[0] = mask;
}

STORM_GCW_API void storm_gcw_set_player_keys(StormGcwContext* ctx, int player_0_to_3, uint32_t mask) {
    if (ctx && player_0_to_3 >= 0 && player_0_to_3 < 4) ctx->player_keys[player_0_to_3] = mask;
}

STORM_GCW_API void storm_gcw_set_player_analog(StormGcwContext* ctx, int player_0_to_3,
                                               int16_t stick_x, int16_t stick_y,
                                               int16_t c_stick_x, int16_t c_stick_y,
                                               uint8_t trig_l, uint8_t trig_r) {
    if (!ctx || player_0_to_3 < 0 || player_0_to_3 >= 4) return;
    ctx->stick_x[player_0_to_3] = stick_x;
    ctx->stick_y[player_0_to_3] = stick_y;
    ctx->c_stick_x[player_0_to_3] = c_stick_x;
    ctx->c_stick_y[player_0_to_3] = c_stick_y;
    ctx->trig_l[player_0_to_3] = trig_l;
    ctx->trig_r[player_0_to_3] = trig_r;
}

STORM_GCW_API void storm_gcw_set_wiimote_ir(StormGcwContext* ctx, int player_0_to_3, float norm_x, float norm_y, int offscreen) {
    if (!ctx || player_0_to_3 < 0 || player_0_to_3 >= 4) return;
    ctx->ir_offscreen[player_0_to_3] = (offscreen != 0);
    // DolphinLibretro IRPassthrough reads X0+/Y0+ over [0..+32767] and clamps negative to 0!
    const float nx = std::clamp(norm_x, 0.0f, 1.0f);
    const float ny = std::clamp(norm_y, 0.0f, 1.0f);
    ctx->ir_x[player_0_to_3] = static_cast<int16_t>(std::clamp(nx * 32767.0f, 0.0f, 32767.0f));
    ctx->ir_y[player_0_to_3] = static_cast<int16_t>(std::clamp(ny * 32767.0f, 0.0f, 32767.0f));
}

STORM_GCW_API void storm_gcw_set_wiimote_motion(StormGcwContext* ctx, int player_0_to_3,
                                                float accel_x, float accel_y, float accel_z,
                                                float gyro_x, float gyro_y, float gyro_z) {
    if (!ctx || player_0_to_3 < 0 || player_0_to_3 >= 4) return;
    ctx->accel[player_0_to_3][0] = accel_x;
    ctx->accel[player_0_to_3][1] = accel_y;
    ctx->accel[player_0_to_3][2] = accel_z;
    ctx->gyro[player_0_to_3][0] = gyro_x;
    ctx->gyro[player_0_to_3][1] = gyro_y;
    ctx->gyro[player_0_to_3][2] = gyro_z;
}

STORM_GCW_API void storm_gcw_set_controller_mode(StormGcwContext* ctx, int player_0_to_3, int ctrl_mode) {
    if (!ctx || player_0_to_3 < 0 || player_0_to_3 >= 4) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cfg.controller_mode[player_0_to_3] = ctrl_mode;
    if (ctx->rom_loaded && ctx->libretro.lib.is_loaded()) {
        ctx->libretro.set_controller_port_device(static_cast<unsigned>(player_0_to_3),
                                                 map_ctrl_mode_to_libretro_device(ctx, static_cast<unsigned>(player_0_to_3)));
    }
}

STORM_GCW_API float storm_gcw_get_rumble_strength(const StormGcwContext* ctx, int player_0_to_3) {
    if (!ctx || player_0_to_3 < 0 || player_0_to_3 >= 4) return 0.0f;
    return ctx->rumble_strength[player_0_to_3];
}

STORM_GCW_API void storm_gcw_insert_coin(StormGcwContext* ctx, int /*slot*/) {
    if (ctx) ctx->coin_frames = 10;
}

STORM_GCW_API void storm_gcw_press_service(StormGcwContext* ctx) {
    if (ctx) ctx->service_frames = 10;
}

STORM_GCW_API void storm_gcw_press_test(StormGcwContext* ctx) {
    if (ctx) ctx->test_frames = 10;
}

STORM_GCW_API int storm_gcw_disc_swap_next(StormGcwContext* ctx) {
    if (!ctx || !ctx->rom_loaded) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    g_active_ctx = ctx;
    if (ctx->has_disk_ext_cb && ctx->disk_ext_cb.get_num_images && ctx->disk_ext_cb.get_image_index &&
        ctx->disk_ext_cb.set_eject_state && ctx->disk_ext_cb.set_image_index) {
        unsigned n = ctx->disk_ext_cb.get_num_images();
        if (n <= 1) return 0;
        unsigned next = (ctx->disk_ext_cb.get_image_index() + 1u) % n;
        ctx->disk_ext_cb.set_eject_state(true);
        ctx->disk_ext_cb.set_image_index(next);
        ctx->disk_ext_cb.set_eject_state(false);
        ctx->rom_info.disc_number = static_cast<int>(next) + 1;
        return 0;
    }
    if (ctx->has_disk_cb && ctx->disk_cb.get_num_images && ctx->disk_cb.get_image_index &&
        ctx->disk_cb.set_eject_state && ctx->disk_cb.set_image_index) {
        unsigned n = ctx->disk_cb.get_num_images();
        if (n <= 1) return 0;
        unsigned next = (ctx->disk_cb.get_image_index() + 1u) % n;
        ctx->disk_cb.set_eject_state(true);
        ctx->disk_cb.set_image_index(next);
        ctx->disk_cb.set_eject_state(false);
        ctx->rom_info.disc_number = static_cast<int>(next) + 1;
        return 0;
    }
    return -1;
}

STORM_GCW_API int storm_gcw_disc_get_status(const StormGcwContext* ctx, int* out_disc, int* out_num_discs) {
    if (!ctx) return -1;
    int cur = ctx->rom_info.disc_number > 0 ? ctx->rom_info.disc_number - 1 : 0;
    int total = 1;
    if (ctx->has_disk_ext_cb && ctx->disk_ext_cb.get_num_images && ctx->disk_ext_cb.get_image_index) {
        total = static_cast<int>(ctx->disk_ext_cb.get_num_images());
        cur = static_cast<int>(ctx->disk_ext_cb.get_image_index());
    } else if (ctx->has_disk_cb && ctx->disk_cb.get_num_images && ctx->disk_cb.get_image_index) {
        total = static_cast<int>(ctx->disk_cb.get_num_images());
        cur = static_cast<int>(ctx->disk_cb.get_image_index());
    }
    if (out_disc) *out_disc = cur;
    if (out_num_discs) *out_num_discs = std::max(1, total);
    return 0;
}

STORM_GCW_API int storm_gcw_run_frame(StormGcwContext* ctx) {
    if (!ctx || !ctx->rom_loaded || !ctx->libretro.lib.is_loaded()) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);

    g_active_ctx = ctx;
#ifdef __ANDROID__
    if (ctx->has_hw_render && ctx->hw_render.context_type == RETRO_HW_CONTEXT_VULKAN) {
        if (!ctx->hw_context_reset_done) {
            if (ctx->has_vk_neg_if) {
                VkInstance inst = VK_NULL_HANDLE;
                VkPhysicalDevice phys = VK_NULL_HANDLE;
                VkDevice dev = VK_NULL_HANDLE;
                VkQueue queue = VK_NULL_HANDLE;
                uint32_t qf = 0;
                PFN_vkGetInstanceProcAddr gip = nullptr;
                VkSurfaceKHR surf = VK_NULL_HANDLE;
                if (!storm::vk_fill_hw_negotiation(&inst, &phys, &dev, &queue, &qf, &gip, nullptr, &surf)) {
                    return -4;
                }
                struct retro_vulkan_context vk_ctx{};
                bool neg_ok = true;
                if (ctx->vk_neg_if.interface_version >= 2 && ctx->vk_neg_if.create_device2) {
                    neg_ok = ctx->vk_neg_if.create_device2(
                        &vk_ctx, inst, phys, surf, gip, storm_vk_create_device_wrapper_cb, ctx);
                } else if (ctx->vk_neg_if.create_device) {
                    const char* req_exts[] = { VK_KHR_SWAPCHAIN_EXTENSION_NAME };
                    neg_ok = ctx->vk_neg_if.create_device(
                        &vk_ctx, inst, phys, surf, gip, req_exts, 1, nullptr, 0, nullptr);
                }
                if (!neg_ok) return -4;
            }
            if (ctx->hw_render.context_reset) {
                ctx->hw_render.context_reset();
            }
            ctx->hw_context_reset_done = true;
        }
    } else
#endif
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
        if (!ctx->hw_gl.make_current()) return -4;
        uint32_t efb = static_cast<uint32_t>(std::clamp(ctx->cfg.resolution_scale, 1, 4));
        uint32_t target_w = std::max<uint32_t>(640u * efb, static_cast<uint32_t>(std::max(0, ctx->video_w)));
        uint32_t target_h = std::max<uint32_t>(528u * efb, static_cast<uint32_t>(std::max(0, ctx->video_h)));
        ctx->hw_gl.ensure_fbo(target_w, target_h);
        if (!ctx->hw_context_reset_done && ctx->hw_render.context_reset) {
            ctx->hw_render.context_reset();
            ctx->hw_context_reset_done = true;
        }
    }

    auto t0 = std::chrono::steady_clock::now();
    ctx->libretro.run();
    auto t1 = std::chrono::steady_clock::now();
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) {
        ctx->hw_gl.clear_current();
    }
    double us = std::chrono::duration<double, std::micro>(t1 - t0).count();
    ctx->compiler.record_frame_time_us(us);

    if (!ctx->raw_rgba_buf.empty()) {
        auto& slot = ctx->b2_triple_buf.begin_write();
        slot = ctx->raw_rgba_buf;
        ctx->b2_triple_buf.publish_write();
    }

    if (ctx->coin_frames > 0) --ctx->coin_frames;
    if (ctx->service_frames > 0) --ctx->service_frames;
    if (ctx->test_frames > 0) --ctx->test_frames;

    if (ctx->rewind.enabled() && ctx->rewind.should_capture_frame()) {
        size_t sz = ctx->libretro.serialize_size();
        if (sz > 0 && sz <= 32u * 1024u * 1024u) {
            ctx->scratch_state.resize(sz);
            if (ctx->libretro.serialize(ctx->scratch_state.data(), sz)) {
                uint64_t blocks = 0;
                ctx->rewind.push_state(ctx->scratch_state.data(), sz, ctx->compiler.simd_active(), &blocks);
                ctx->compiler.record_rewind_blocks(blocks);
            }
        }
    }

    if (ctx->ra_state) {
        storm::ra_do_frame(ctx->ra_state, ctx);
    }
    return 0;
}

STORM_GCW_API void storm_gcw_set_fast_forward(StormGcwContext* ctx, float mult) {
    if (!ctx) return;
    float m = (mult <= 0.0f || !(mult == mult)) ? 16.0f : std::clamp(mult, 0.25f, 16.0f);
    ctx->fast_forward.store(m, std::memory_order_relaxed);
    ctx->audio_dsp.set_fast_forward_mult(m);
}

STORM_GCW_API int storm_gcw_get_video_info(const StormGcwContext* ctx, int* out_w, int* out_h, float* out_fps) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(const_cast<StormGcwContext*>(ctx)->core_mu);
    if (out_w) *out_w = ctx->video_w;
    if (out_h) *out_h = ctx->video_h;
    if (out_fps) *out_fps = ctx->fps;
    return 0;
}

STORM_GCW_API int storm_gcw_copy_frame(StormGcwContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format) {
    if (!ctx || !dst) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->raw_rgba_buf.empty() || ctx->video_w <= 0 || ctx->video_h <= 0) return -1;
    int stride = (dst_stride_px > 0) ? dst_stride_px : ctx->video_w;
    ctx->video_pp.process_frame(ctx->raw_rgba_buf.data(), ctx->video_w, ctx->video_h,
                                ctx->cfg.color_correction_mode, 0, ctx->cfg.video_filter, false,
                                dst, stride, pixel_format, ctx->compiler.simd_active());
    ctx->compiler.record_simd_frame();
    return 0;
}

STORM_GCW_API int storm_gcw_get_raw_frame_rgba(const StormGcwContext* ctx, const uint32_t** out_ptr, int* out_w, int* out_h) {
    if (!ctx || !out_ptr) return -1;
    std::lock_guard<std::recursive_mutex> lock(const_cast<StormGcwContext*>(ctx)->core_mu);
    if (ctx->raw_rgba_buf.empty()) return -1;
    *out_ptr = ctx->raw_rgba_buf.data();
    if (out_w) *out_w = ctx->video_w;
    if (out_h) *out_h = ctx->video_h;
    return 0;
}

STORM_GCW_API int storm_gcw_read_audio(StormGcwContext* ctx, int16_t* dst_interleaved, int max_frames) {
    if (!ctx || !dst_interleaved || max_frames <= 0) return 0;
    return ctx->audio_dsp.read_frames(dst_interleaved, max_frames);
}

STORM_GCW_API void storm_gcw_set_audio_buffer_level(StormGcwContext* ctx, float fill_ratio) {
    if (ctx) ctx->audio_dsp.set_external_fill_ratio(fill_ratio);
}

STORM_GCW_API void storm_gcw_set_rewind_active(StormGcwContext* ctx, int active) {
    if (ctx) ctx->audio_dsp.set_rewind_active(active != 0);
}

STORM_GCW_API void storm_gcw_flush_rewind_audio(StormGcwContext* ctx) {
    if (ctx) ctx->audio_dsp.flush_rewind_audio();
}

STORM_GCW_API void storm_gcw_set_audio_latency_ms(StormGcwContext* ctx, int latency_ms) {
    if (ctx) ctx->audio_dsp.set_audio_latency_ms(latency_ms);
}

STORM_GCW_API void storm_gcw_set_audio_stereo_panorama(StormGcwContext* ctx, int level_0_to_12) {
    if (ctx) ctx->audio_dsp.set_stereo_panorama(level_0_to_12);
}

STORM_GCW_API int storm_gcw_save_state_file(StormGcwContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    size_t sz = ctx->libretro.serialize_size();
    if (sz == 0) return -1;
    std::vector<uint8_t> buf(sz);
    g_active_ctx = ctx;
    if (!ctx->libretro.serialize(buf.data(), sz)) return -1;
    return write_file_bytes(path, buf.data(), buf.size()) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_load_state_file(StormGcwContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded) return -1;
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    std::vector<uint8_t> buf;
    if (!read_file_bytes(path, buf)) return -1;
    g_active_ctx = ctx;
    return ctx->libretro.unserialize(buf.data(), buf.size()) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_save_state_buffer(StormGcwContext* ctx, void* dst, size_t capacity, size_t* out_size) {
    if (!ctx || !ctx->rom_loaded) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    size_t sz = ctx->libretro.serialize_size();
    if (out_size) *out_size = sz;
    if (sz == 0 || !dst || capacity < sz) return -1;
    g_active_ctx = ctx;
    return ctx->libretro.serialize(dst, sz) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_load_state_buffer(StormGcwContext* ctx, const void* src, size_t size) {
    if (!ctx || !src || size == 0 || !ctx->rom_loaded) return -1;
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    g_active_ctx = ctx;
    return ctx->libretro.unserialize(src, size) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_save_sram_file(StormGcwContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    void* sram = ctx->libretro.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t sz = ctx->libretro.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!sram || sz == 0) return 0;
    if (!write_file_bytes(path, sram, sz)) return -1;
    ctx->sram_dirty = false;
    return 0;
}

STORM_GCW_API int storm_gcw_load_sram_file(StormGcwContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    void* sram = ctx->libretro.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t sz = ctx->libretro.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!sram || sz == 0) return 0;
    std::vector<uint8_t> buf;
    if (!read_file_bytes(path, buf)) return -1;
    size_t n = std::min(sz, buf.size());
    std::memcpy(sram, buf.data(), n);
    ctx->last_sram_snapshot.assign(static_cast<const uint8_t*>(sram), static_cast<const uint8_t*>(sram) + sz);
    ctx->sram_dirty = false;
    return 0;
}

STORM_GCW_API int storm_gcw_is_sram_dirty(const StormGcwContext* ctx) {
    return (ctx && ctx->sram_dirty) ? 1 : 0;
}

STORM_GCW_API int storm_gcw_rewind_step(StormGcwContext* ctx) {
    return storm_gcw_rewind_step_speed(ctx, 1.0f);
}

STORM_GCW_API int storm_gcw_rewind_step_speed(StormGcwContext* ctx, float speed_mult) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    std::lock_guard<std::recursive_mutex> lib_lock(g_libretro_mu);
    if (!ctx->rom_loaded) return -1;
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    const float clamped = std::clamp(speed_mult, 0.02f, 8.0f);
    ctx->rewind_step_accum += clamped;
    int steps = static_cast<int>(ctx->rewind_step_accum);
    if (steps <= 0) {
        return (ctx->rewind.available_frames() > 0) ? 0 : -1;
    }
    ctx->rewind_step_accum -= static_cast<float>(steps);
    std::vector<uint8_t> st;
    int popped = 0;
    for (int i = 0; i < steps; ++i) {
        std::vector<uint8_t> tmp;
        if (!ctx->rewind.pop_state(tmp, ctx->compiler.simd_active())) break;
        st = std::move(tmp);
        ++popped;
    }
    if (popped == 0) {
        ctx->rewind_step_accum = 0.0f;
        return -1;
    }
    g_active_ctx = ctx;
    if (!ctx->libretro.unserialize(st.data(), st.size())) return -1;
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) ctx->hw_gl.make_current();
    ctx->libretro.run();
    if (ctx->has_hw_render && ctx->hw_gl.is_ready()) ctx->hw_gl.clear_current();
    return 0;
}

STORM_GCW_API int storm_gcw_rewind_available_frames(const StormGcwContext* ctx) {
    return ctx ? ctx->rewind.available_frames() : 0;
}

STORM_GCW_API void storm_gcw_cheats_clear(StormGcwContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->cheats.clear();
    reapply_cheats(ctx);
}

STORM_GCW_API int storm_gcw_cheat_add(StormGcwContext* ctx, const char* name, const char* code, int enabled) {
    if (!ctx || !code) return -1;
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ActiveCheat ch;
    ch.name = name ? name : "Cheat";
    ch.code = code;
    ch.enabled = (enabled != 0);
    ctx->cheats.push_back(std::move(ch));
    ctx->vars_dirty = true;
    reapply_cheats(ctx);
    return 0;
}

STORM_GCW_API int storm_gcw_read_memory(const StormGcwContext* ctx, int region, uint32_t addr, uint8_t* dst, size_t len) {
    if (!ctx || !dst || len == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(const_cast<StormGcwContext*>(ctx)->core_mu);
    if (!ctx->rom_loaded) return -1;
    if (region == STORM_MEM_DISC_IMAGE) {
        if (addr >= ctx->rom_data.size()) return -1;
        size_t n = std::min(len, ctx->rom_data.size() - addr);
        std::memcpy(dst, ctx->rom_data.data() + addr, n);
        return static_cast<int>(n);
    }
    unsigned lib_id = (region == STORM_MEM_SAVE_RAM) ? RETRO_MEMORY_SAVE_RAM : RETRO_MEMORY_SYSTEM_RAM;
    const uint8_t* ptr = static_cast<const uint8_t*>(ctx->libretro.get_memory_data(lib_id));
    size_t sz = ctx->libretro.get_memory_size(lib_id);
    if (!ptr || addr >= sz) return -1;
    size_t n = std::min(len, sz - addr);
    std::memcpy(dst, ptr + addr, n);
    return static_cast<int>(n);
}

STORM_GCW_API int storm_gcw_write_memory(StormGcwContext* ctx, int region, uint32_t addr, const uint8_t* src, size_t len) {
    if (!ctx || !src || len == 0) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (!ctx->rom_loaded) return -1;
    if (ctx->hardcore_mode) return STORM_ERR_HARDCORE_BLOCKED;
    unsigned lib_id = (region == STORM_MEM_SAVE_RAM) ? RETRO_MEMORY_SAVE_RAM : RETRO_MEMORY_SYSTEM_RAM;
    uint8_t* ptr = static_cast<uint8_t*>(ctx->libretro.get_memory_data(lib_id));
    size_t sz = ctx->libretro.get_memory_size(lib_id);
    if (!ptr || addr >= sz) return -1;
    size_t n = std::min(len, sz - addr);
    std::memcpy(ptr + addr, src, n);
    return static_cast<int>(n);
}

STORM_GCW_API int storm_gcw_compute_ra_hash(const char* rom_path, int platform, char out_md5_33[33]) {
    if (!rom_path || !out_md5_33) return -1;
    std::vector<uint8_t> head;
    uint64_t total = 0;
    if (!read_file_head(rom_path, 65536u, head, &total)) return -1;
    return storm_gcw_compute_ra_hash_buffer(head.data(), head.size(), platform, out_md5_33);
}

STORM_GCW_API int storm_gcw_compute_ra_hash_buffer(const void* data, size_t size, int platform, char out_md5_33[33]) {
    if (!data || size == 0 || !out_md5_33) return -1;
    std::memset(out_md5_33, 0, 33);
    const uint32_t console_id = (platform == STORM_PLATFORM_WII || platform == STORM_PLATFORM_WII_BASED)
                                ? RC_CONSOLE_WII : RC_CONSOLE_GAMECUBE;
    if (rc_hash_generate_from_buffer(out_md5_33, console_id, static_cast<const uint8_t*>(data), size)) {
        return 0;
    }
    compute_md5_hex(static_cast<const uint8_t*>(data), std::min<size_t>(size, 65536u), out_md5_33);
    return 0;
}

STORM_GCW_API int storm_gcw_get_loaded_ra_hash(const StormGcwContext* ctx, char out_md5_33[33]) {
    if (!ctx || !out_md5_33 || !ctx->loaded_ra_hash[0]) return -1;
    std::memcpy(out_md5_33, ctx->loaded_ra_hash, 33);
    return 0;
}

STORM_GCW_API void storm_gcw_set_upscale(StormGcwContext* ctx, int scale, int mode) {
    if (!ctx) return;
    ctx->upscale_scale = std::clamp(scale, 1, 4);
    ctx->upscale_mode = mode;
}

STORM_GCW_API int storm_gcw_get_upscaled_size(const StormGcwContext* ctx, int* out_w, int* out_h) {
    if (!ctx) return -1;
    int s = std::clamp(ctx->upscale_scale, 1, 4);
    if (out_w) *out_w = ctx->video_w * s;
    if (out_h) *out_h = ctx->video_h * s;
    return 0;
}

STORM_GCW_API int storm_gcw_copy_upscaled_frame(StormGcwContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format) {
    if (!ctx || !dst) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    if (ctx->raw_rgba_buf.empty() || ctx->video_w <= 0 || ctx->video_h <= 0) return -1;
    int s = std::clamp(ctx->upscale_scale, 1, 4);
    int out_w = ctx->video_w * s;
    int stride = (dst_stride_px > 0) ? dst_stride_px : out_w;
    ctx->pp_rgba_buf.resize(static_cast<size_t>(ctx->video_w) * static_cast<size_t>(ctx->video_h));
    ctx->video_pp.process_frame(ctx->raw_rgba_buf.data(), ctx->video_w, ctx->video_h,
                                ctx->cfg.color_correction_mode, 0, ctx->cfg.video_filter, false,
                                ctx->pp_rgba_buf.data(), ctx->video_w, STORM_PIXEL_FORMAT_RGBA8888,
                                ctx->compiler.simd_active());
    storm::upscale_rgba_frame_to(ctx->pp_rgba_buf.data(), ctx->video_w, ctx->video_h,
                                 s, ctx->upscale_mode, dst, stride, pixel_format,
                                 ctx->compiler.simd_active(), ctx->upscaled_rgba_buf);
    return 0;
}

STORM_GCW_API void storm_gcw_set_performance(StormGcwContext* ctx, int cpu_overclock_pct, int frame_skip) {
    if (!ctx) return;
    ctx->cpu_overclock_pct = ctx->hardcore_mode ? 100 : std::clamp(cpu_overclock_pct, 50, 300);
    ctx->frame_skip = std::clamp(frame_skip, 0, 8);
    ctx->vars_dirty = true;
}

STORM_GCW_API int storm_gcw_mem_search_reset(StormGcwContext* ctx, int region, int value_size) {
    if (!ctx || !ctx->rom_loaded) return -1;
    unsigned lib_id = (region == STORM_MEM_SAVE_RAM) ? RETRO_MEMORY_SAVE_RAM : RETRO_MEMORY_SYSTEM_RAM;
    const uint8_t* mem = static_cast<const uint8_t*>(ctx->libretro.get_memory_data(lib_id));
    size_t sz = ctx->libretro.get_memory_size(lib_id);
    if (!mem || sz == 0) return -1;
    ctx->mem_search.reset(region, value_size, mem, sz);
    return ctx->mem_search.count();
}

STORM_GCW_API int storm_gcw_mem_search_filter(StormGcwContext* ctx, int op, uint32_t target_value) {
    if (!ctx || !ctx->rom_loaded) return -1;
    unsigned lib_id = (ctx->mem_search.region() == STORM_MEM_SAVE_RAM) ? RETRO_MEMORY_SAVE_RAM : RETRO_MEMORY_SYSTEM_RAM;
    const uint8_t* mem = static_cast<const uint8_t*>(ctx->libretro.get_memory_data(lib_id));
    size_t sz = ctx->libretro.get_memory_size(lib_id);
    if (!mem || sz == 0) return -1;
    return ctx->mem_search.filter(op, target_value, mem, sz);
}

STORM_GCW_API int storm_gcw_mem_search_get_results(const StormGcwContext* ctx, uint32_t* out_addrs, uint32_t* out_vals, int max_count) {
    if (!ctx || !ctx->rom_loaded) return 0;
    unsigned lib_id = (ctx->mem_search.region() == STORM_MEM_SAVE_RAM) ? RETRO_MEMORY_SAVE_RAM : RETRO_MEMORY_SYSTEM_RAM;
    const uint8_t* mem = static_cast<const uint8_t*>(ctx->libretro.get_memory_data(lib_id));
    size_t sz = ctx->libretro.get_memory_size(lib_id);
    return ctx->mem_search.get_results(out_addrs, out_vals, max_count, mem, sz);
}

STORM_GCW_API void storm_gcw_set_optimization_profile(StormGcwContext* ctx, int profile) {
    if (!ctx) return;
    ctx->optimization_profile = std::clamp(profile, 0, 3);
}

STORM_GCW_API int storm_gcw_set_compiler_config(StormGcwContext* ctx, int enabled, int mode) {
    if (!ctx) return -1;
    int resolved = storm_gcw_resolve_compiler_mode(mode);
    ctx->cfg.compiler_mode = resolved;
    ctx->compiler.configure(enabled != 0, resolved);
    return resolved;
}

STORM_GCW_API int storm_gcw_get_compiler_stats(const StormGcwContext* ctx, StormGcwCompilerStats* out_stats) {
    if (!ctx || !out_stats) return -1;
    ctx->compiler.fill_stats(out_stats, false);
    return 0;
}

STORM_GCW_API int storm_gcw_resolve_compiler_mode(int requested_mode) {
    if (requested_mode == STORM_COMPILER_AUTO) return STORM_COMPILER_BALANCED;
    return std::clamp<int>(requested_mode, STORM_COMPILER_LOW_LATENCY, STORM_COMPILER_ACCURACY);
}

STORM_GCW_API int storm_gcw_set_hardcore_mode(StormGcwContext* ctx, int enabled) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lock(ctx->core_mu);
    ctx->hardcore_mode = (enabled != 0);
    if (ctx->hardcore_mode) {
        ctx->rewind.configure(false, 0, 1);
        ctx->cpu_overclock_pct = 100;
        if (ctx->rom_loaded) {
            reapply_cheats(ctx);
            storm_gcw_ra_reset(ctx);
        }
    } else {
        ctx->rewind.configure(ctx->cfg.rewind_enabled != 0, ctx->cfg.rewind_buffer_mb, ctx->cfg.rewind_interval);
    }
    return 0;
}

STORM_GCW_API int storm_gcw_get_hardcore_mode(const StormGcwContext* ctx) {
    return (ctx && ctx->hardcore_mode) ? 1 : 0;
}

STORM_GCW_API int storm_gcw_netplay_start_local(StormGcwContext* ctx, const char* game_title) {
    if (!ctx) return -1;
    return ctx->netplay.start_local_loopback("STORM GCW", game_title ? game_title : "") ? 0 : -1;
}

STORM_GCW_API int storm_gcw_netplay_start_lan_host(StormGcwContext* ctx, const char* game_title, const char* room_name, uint16_t tcp_port) {
    if (!ctx) return -1;
    const uint16_t port = (tcp_port == 0) ? 54328 : tcp_port;
    return ctx->netplay.start_lan_host("STORM GCW", game_title ? game_title : "", room_name ? room_name : "", port) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_netplay_start_lan_client(StormGcwContext* ctx, const char* host_ip, uint16_t tcp_port) {
    if (!ctx) return -1;
    const uint16_t port = (tcp_port == 0) ? 54328 : tcp_port;
    return ctx->netplay.start_lan_client(host_ip ? host_ip : "127.0.0.1", port) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_netplay_start_internet(StormGcwContext* ctx, int mode, const char* room_code, int player_slot,
                                                   const char* game_title, StormNetplayRelaySendCallback relay_cb, void* user_data) {
    if (!ctx) return -1;
    storm::StormNetplayTransport::RelaySendFn fn = nullptr;
    if (relay_cb) {
        fn = [relay_cb, user_data](const std::string& code, const storm::StormMpPacket& pkt) -> bool {
            const uint8_t* ptr = pkt.payload.empty() ? nullptr : pkt.payload.data();
            const uint16_t len = static_cast<uint16_t>(std::min<size_t>(pkt.payload.size(), 60000u));
            return relay_cb(code.c_str(), pkt.frame, pkt.channel, pkt.player_slot, pkt.flags, ptr, len, user_data) != 0;
        };
    }
    return ctx->netplay.start_internet_room(mode, room_code ? room_code : "", player_slot,
                                            "STORM GCW", game_title ? game_title : "", std::move(fn)) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_netplay_discover_lan(StormNetplayLanRoom* out_rooms, int max_rooms, int timeout_ms) {
    if (!out_rooms || max_rooms <= 0) return 0;
    auto rooms = storm::StormNetplayTransport::discover_lan_rooms(timeout_ms);
    const int n = static_cast<int>(std::min<size_t>(rooms.size(), static_cast<size_t>(max_rooms)));
    for (int i = 0; i < n; ++i) {
        std::memset(&out_rooms[i], 0, sizeof(StormNetplayLanRoom));
        std::snprintf(out_rooms[i].host_ip, sizeof(out_rooms[i].host_ip), "%s", rooms[i].host_ip.c_str());
        out_rooms[i].port = rooms[i].port;
        std::snprintf(out_rooms[i].room_name, sizeof(out_rooms[i].room_name), "%s", rooms[i].room_name.c_str());
        std::snprintf(out_rooms[i].emulator, sizeof(out_rooms[i].emulator), "%s", rooms[i].emulator.c_str());
        std::snprintf(out_rooms[i].game_title, sizeof(out_rooms[i].game_title), "%s", rooms[i].game_title.c_str());
        out_rooms[i].player_count = rooms[i].player_count;
    }
    return n;
}

STORM_GCW_API int storm_gcw_netplay_push_relay_packet(StormGcwContext* ctx, uint32_t frame, uint16_t channel, uint8_t player_slot,
                                                      uint8_t flags, const uint8_t* payload, uint16_t payload_len) {
    if (!ctx) return -1;
    storm::StormMpPacket pkt{};
    pkt.frame = frame;
    pkt.channel = channel;
    pkt.player_slot = player_slot;
    pkt.flags = flags;
    if (payload && payload_len > 0) pkt.payload.assign(payload, payload + payload_len);
    ctx->netplay.push_incoming_relay_packet(pkt);
    return 0;
}

STORM_GCW_API int storm_gcw_netplay_get_status(const StormGcwContext* ctx, StormNetplayStatus* out_status) {
    if (!ctx || !out_status) return -1;
    storm::StormMpStatus st = ctx->netplay.get_status();
    std::memset(out_status, 0, sizeof(StormNetplayStatus));
    out_status->mode = st.mode;
    out_status->active = st.active ? 1 : 0;
    out_status->connected = st.connected ? 1 : 0;
    out_status->player_slot = st.player_slot;
    out_status->player_count = st.player_count;
    out_status->ping_ms = st.ping_ms;
    out_status->tx_packets = st.tx_packets;
    out_status->rx_packets = st.rx_packets;
    std::snprintf(out_status->room_code, sizeof(out_status->room_code), "%s", st.room_code.c_str());
    std::snprintf(out_status->status_text, sizeof(out_status->status_text), "%s", st.status_text.c_str());
    return 0;
}

STORM_GCW_API void storm_gcw_netplay_stop(StormGcwContext* ctx) {
    if (ctx) ctx->netplay.stop();
}

STORM_GCW_API int storm_gcw_netplay_send_input(StormGcwContext* ctx, uint32_t frame, uint8_t player_slot, uint32_t pad_mask) {
    if (!ctx) return -1;
    return ctx->netplay.send_input_state(frame, player_slot, pad_mask) ? 0 : -1;
}

STORM_GCW_API int storm_gcw_netplay_poll_input(StormGcwContext* ctx, uint32_t* out_frame, uint8_t* out_player_slot, uint32_t* out_pad_mask) {
    if (!ctx) return 0;
    uint32_t f = 0;
    uint8_t s = 0;
    uint32_t m = 0;
    if (!ctx->netplay.poll_remote_input(f, s, m)) return 0;
    if (out_frame) *out_frame = f;
    if (out_player_slot) *out_player_slot = s;
    if (out_pad_mask) *out_pad_mask = m;
    return 1;
}

STORM_GCW_API int storm_gcw_netplay_set_relay_info(StormGcwContext* ctx, int player_count, int ping_ms) {
    if (!ctx) return -1;
    ctx->netplay.set_relay_player_count(player_count, ping_ms);
    return 0;
}

STORM_GCW_API const char* storm_gcw_b2_detect_simd(int* out_hw_simd) {
    bool hw = false;
    const char* name = storm::StormCompiler::detect_simd_backend(&hw);
    if (out_hw_simd) *out_hw_simd = hw ? 1 : 0;
    return name;
}

STORM_GCW_API void storm_gcw_b2_swizzle_rgba_to_bgra(const uint32_t* src, uint32_t* dst, int count, int use_simd) {
    storm::StormCompiler::swizzle_rgba_to_bgra(src, dst, count, use_simd != 0);
}

STORM_GCW_API void storm_gcw_b2_upscale_nearest(const uint32_t* src, int sw, int sh, int scale, uint32_t* dst, int dst_stride_px, int use_simd) {
    std::vector<uint32_t> scratch;
    storm::upscale_rgba_frame_to(src, sw, sh, scale, STORM_UPSCALE_NONE, dst, dst_stride_px,
                                 STORM_PIXEL_FORMAT_RGBA8888, use_simd != 0, scratch);
}

} // extern "C"

namespace storm {

StormRaState* ra_state_from_ctx(const StormGcwContext* ctx) {
    return ctx ? ctx->ra_state : nullptr;
}

std::recursive_mutex& core_mutex_from_ctx(const StormGcwContext* ctx) {
    return const_cast<StormGcwContext*>(ctx)->core_mu;
}

bool is_hardcore_from_ctx(const StormGcwContext* ctx) {
    return ctx ? ctx->hardcore_mode : false;
}

uint32_t ra_peek_core_memory(const StormGcwContext* ctx, uint32_t address, uint8_t* buffer, uint32_t num_bytes) {
    if (!ctx || !ctx->rom_loaded || !ctx->libretro.lib.is_loaded() || !buffer || num_bytes == 0) return 0;
    std::memset(buffer, 0, num_bytes);
    const uint8_t* ram = static_cast<const uint8_t*>(ctx->libretro.get_memory_data(RETRO_MEMORY_SYSTEM_RAM));
    const size_t ram_sz = ctx->libretro.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    if (!ram || ram_sz == 0) return 0;
    uint32_t off = address & 0x01FFFFFFu;
    if (off >= ram_sz) return 0;
    uint32_t n = std::min<uint32_t>(num_bytes, static_cast<uint32_t>(ram_sz - off));
    std::memcpy(buffer, ram + off, n);
    return n;
}

} // namespace storm
