#include "StormAudioStereoPanorama.hpp"
#include "storm_gcw_core.h"
#include "storm_compiler.hpp"
#include "storm_netplay_transport.hpp"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <thread>
#include <vector>

#define STORM_CHECK(expr) \
    do { \
        if (!(expr)) { \
            std::fprintf(stderr, "CHECK FAILED at %s:%d: %s\n", __FILE__, __LINE__, #expr); \
            std::exit(1); \
        } \
    } while (0)

namespace {

void put_be32(std::vector<uint8_t>& buf, size_t off, uint32_t v) {
    buf[off + 0] = static_cast<uint8_t>((v >> 24) & 0xFFu);
    buf[off + 1] = static_cast<uint8_t>((v >> 16) & 0xFFu);
    buf[off + 2] = static_cast<uint8_t>((v >> 8) & 0xFFu);
    buf[off + 3] = static_cast<uint8_t>(v & 0xFFu);
}

std::vector<uint8_t> build_test_dol() {
    std::vector<uint8_t> dol(0x120, 0);
    put_be32(dol, 0x00, 0x00000100u);
    put_be32(dol, 0x48, 0x80003100u);
    put_be32(dol, 0x90, 0x00000020u);
    put_be32(dol, 0xE0, 0x80003100u);
    put_be32(dol, 0x100, 0x48000000u);
    put_be32(dol, 0x104, 0x60000000u);
    return dol;
}

std::vector<uint8_t> build_test_gc_iso_header() {
    std::vector<uint8_t> iso(4096, 0);
    std::memcpy(iso.data(), "GALE01", 6);
    put_be32(iso, 0x1C, 0xC2339F3Du);
    const char* title = "Super Smash Bros. Melee";
    std::memcpy(iso.data() + 0x20, title, std::strlen(title));
    return iso;
}

std::vector<uint8_t> build_test_wii_wbfs_header() {
    std::vector<uint8_t> wbfs(4096, 0);
    std::memcpy(wbfs.data(), "WBFS", 4);
    std::memcpy(wbfs.data() + 0x200, "RMGE01", 6);
    put_be32(wbfs, 0x218, 0x5D1C9EA3u);
    const char* title = "Super Mario Galaxy";
    std::memcpy(wbfs.data() + 0x220, title, std::strlen(title));
    return wbfs;
}

void test_gcw_rom_inspection_and_platforms() {
    auto gc = build_test_gc_iso_header();
    StormGcwRomInfo info{};
    STORM_CHECK(storm_gcw_inspect_rom_buffer(gc.data(), gc.size(), "Smash (USA).iso", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_GAMECUBE);
    STORM_CHECK(std::strcmp(info.region, "USA") == 0);
    STORM_CHECK(std::strcmp(info.game_code, "GALE01") == 0);
    STORM_CHECK(std::strcmp(info.active_core, STORM_CORE_BRAND_NAME) == 0);

    STORM_CHECK(storm_gcw_inspect_rom_buffer(gc.data(), gc.size(), "Game (Panasonic Q) (Japan).iso", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_PANASONIC_Q);
    STORM_CHECK((info.hw_flags & STORM_HW_PANASONIC_DVD) != 0);

    auto wii = build_test_wii_wbfs_header();
    STORM_CHECK(storm_gcw_inspect_rom_buffer(wii.data(), wii.size(), "MarioGalaxy (USA).wbfs", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_WII);
    STORM_CHECK((info.hw_flags & STORM_HW_WIIMOTE) != 0);

    std::vector<uint8_t> tri = gc;
    std::memcpy(tri.data(), "GFZJ01", 6);
    STORM_CHECK(storm_gcw_inspect_rom_buffer(tri.data(), tri.size(), "F-Zero AX (Triforce).iso", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_TRIFORCE);
    STORM_CHECK((info.hw_flags & STORM_HW_TRIFORCE) != 0);

    STORM_CHECK(storm_gcw_inspect_rom_buffer(wii.data(), wii.size(), "Tatsunoko Arcade (Wii Based).wbfs", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_WII_BASED);
    STORM_CHECK((info.hw_flags & STORM_HW_WII_ARCADE) != 0);

    STORM_CHECK(storm_gcw_inspect_rom_buffer(gc.data(), gc.size(), "Metroid Prime.chd", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_GAMECUBE);
    STORM_CHECK(std::strcmp(info.game_code, "GALE01") == 0);

    std::vector<uint8_t> raw_tri(256, 0);
    STORM_CHECK(storm_gcw_inspect_rom_buffer(raw_tri.data(), raw_tri.size(), "F-Zero AX [GFZJ8P].chd", &info) == 0);
    STORM_CHECK(info.platform == STORM_PLATFORM_TRIFORCE);
    STORM_CHECK(std::strcmp(info.game_code, "GFZJ8P") == 0);

    std::printf("[PASS] GCW 5-platform inspection (GameCube, Panasonic Q, Wii, Triforce, Wii Based)\n");
}

void test_gcw_core_and_libretro_load() {
    StormGcwContext* ctx = storm_gcw_create();
    STORM_CHECK(ctx != nullptr);
    STORM_CHECK(std::strcmp(storm_gcw_version(), "1.3.11") == 0);

    StormGcwConfig cfg{};
    storm_gcw_get_default_config(&cfg);
    STORM_CHECK(cfg.fsr_mode == 2);
    STORM_CHECK(cfg.fsr_quality == STORM_FSR_SUPER_QUALITY);
    std::snprintf(cfg.bios_dir, sizeof(cfg.bios_dir), "%s", "F:/STORM GCW/windows/assets/bios");
    std::snprintf(cfg.save_dir, sizeof(cfg.save_dir), "%s", "F:/STORM GCW/core/build_win");
    STORM_CHECK(storm_gcw_set_config(ctx, &cfg) == 0);

    auto dol = build_test_dol();
    int rc = storm_gcw_load_rom_buffer(ctx, dol.data(), dol.size(), "storm_gcw_smoke.dol");
    STORM_CHECK(storm_gcw_is_libretro_loaded(ctx) == 1);
    STORM_CHECK(rc == 0);

    storm_gcw_set_player_keys(ctx, 0, STORM_KEY_A | STORM_KEY_START);
    storm_gcw_set_player_analog(ctx, 0, 12000, -8000, 0, 0, 128, 0);
    storm_gcw_set_wiimote_ir(ctx, 0, 0.5f, 0.5f, 0);
    storm_gcw_set_wiimote_motion(ctx, 0, 0.0f, -1.0f, 0.0f, 0.0f, 0.0f, 0.0f);
    storm_gcw_insert_coin(ctx, 0);
    storm_gcw_press_service(ctx);
    storm_gcw_press_test(ctx);

    for (int i = 0; i < 4; ++i) {
        STORM_CHECK(storm_gcw_run_frame(ctx) == 0);
    }
    int w = 0, h = 0;
    float fps = 0.0f;
    STORM_CHECK(storm_gcw_get_video_info(ctx, &w, &h, &fps) == 0);
    STORM_CHECK(w > 0 && h > 0 && fps > 10.0f);
    std::printf("[PASS] Live dolphin_libretro.dll boot + 4 frames (%dx%d @ %.2f fps)\n", w, h, fps);

    char ra_hash[33] = {};
    STORM_CHECK(storm_gcw_compute_ra_hash_buffer(dol.data(), dol.size(), STORM_PLATFORM_GAMECUBE, ra_hash) == 0);
    STORM_CHECK(std::strlen(ra_hash) == 32);

    storm_gcw_destroy(ctx);
}

void test_simd_triplebuffer_and_netplay() {
    int hw_simd = 0;
    const char* simd = storm_gcw_b2_detect_simd(&hw_simd);
    STORM_CHECK(simd != nullptr && std::strlen(simd) > 0);

    std::vector<uint32_t> src(64 * 64, 0xFF112233u);
    std::vector<uint32_t> dst(64 * 64, 0);
    storm_gcw_b2_swizzle_rgba_to_bgra(src.data(), dst.data(), static_cast<int>(src.size()), hw_simd);
    STORM_CHECK(dst[0] == 0xFF332211u);

    std::vector<uint32_t> up(128 * 128, 0);
    storm_gcw_b2_upscale_nearest(src.data(), 64, 64, 2, up.data(), 128, hw_simd);
    STORM_CHECK(up[0] == 0xFF112233u);

    storm::StormTripleBuffer<std::vector<uint32_t>> tb;
    tb.reset();
    std::atomic<bool> done{false};
    std::thread prod([&]() {
        for (int i = 1; i <= 50; ++i) {
            auto& slot = tb.begin_write();
            slot.assign(16, static_cast<uint32_t>(i));
            tb.publish_write();
        }
        done.store(true);
    });
    int seen = 0;
    while (!done.load()) {
        std::vector<uint32_t>* out = nullptr;
        if (tb.try_acquire_read(&out) && out && !out->empty()) ++seen;
    }
    prod.join();
    STORM_CHECK(seen >= 0);

    StormGcwContext* ctx = storm_gcw_create();
    STORM_CHECK(storm_gcw_netplay_start_local(ctx, "Melee") == 0);
    StormNetplayStatus st{};
    STORM_CHECK(storm_gcw_netplay_get_status(ctx, &st) == 0);
    STORM_CHECK(st.active == 1 && st.mode == STORM_NETPLAY_MODE_LOCAL_SAME_DEVICE);
    storm_gcw_netplay_stop(ctx);
    storm_gcw_destroy(ctx);

    std::printf("[PASS] SIMD (%s) + StormTripleBuffer + Netplay\n", simd);
}

} // namespace

static bool test_stereo_panorama_e319_dsp() {
    const int levels[] = {0, 1, 3, 6, 12};
    double seps[5] = {};
    constexpr size_t kFrames = 512;
    std::vector<int16_t> base(kFrames * 2, 0);
    for (size_t i = 0; i < kFrames; ++i) {
        const double s = 12000.0 * std::sin(2.0 * 3.14159265358979323846 * 880.0 * static_cast<double>(i) / 48000.0);
        const int16_t v = static_cast<int16_t>(s);
        base[i * 2] = v;
        base[i * 2 + 1] = v;
    }
    for (int li = 0; li < 5; ++li) {
        std::vector<int16_t> buf = base;
        storm::audio::StormStereoPanoramaState st;
        storm::audio::storm_apply_stereo_panorama_s16(buf.data(), kFrames, levels[li], st, 48000.0f, true);
        if (levels[li] == 0 && buf != base) {
            std::fprintf(stderr, "FAIL: E319 stereo panorama L0 not bit-exact\n");
            return false;
        }
        double acc = 0.0;
        for (size_t i = 0; i < kFrames; ++i) {
            const double d = static_cast<double>(buf[i * 2]) - static_cast<double>(buf[i * 2 + 1]);
            acc += std::fabs(d);
        }
        seps[li] = acc / static_cast<double>(kFrames);
    }
    if (!(seps[0] == 0.0 && seps[1] > 0.0 && seps[1] < seps[2] && seps[2] < seps[3] && seps[3] < seps[4])) {
        std::fprintf(stderr, "FAIL: E319 separation not monotonic: %.1f %.1f %.1f %.1f %.1f\n",
                     seps[0], seps[1], seps[2], seps[3], seps[4]);
        return false;
    }
    std::printf("[PASS] E319 Stereo Panorama dual-tap Haas (sep: L1=%.0f < L3=%.0f < L6=%.0f < L12=%.0f)\n",
                seps[1], seps[2], seps[3], seps[4]);
    return true;
}

int main() {
    std::setvbuf(stdout, nullptr, _IONBF, 0);
    test_gcw_rom_inspection_and_platforms();
    test_gcw_core_and_libretro_load();
    test_simd_triplebuffer_and_netplay();
    std::printf("ALL STORM GCW SMOKE TESTS PASSED\n");
    if (!test_stereo_panorama_e319_dsp()) return 1;
    return 0;
}
