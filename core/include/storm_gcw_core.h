#ifndef STORM_GCW_CORE_H
#define STORM_GCW_CORE_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#if defined(_WIN32)
  #if defined(STORM_GCW_STATIC)
    #define STORM_GCW_API
  #elif defined(STORM_GCW_EXPORTS)
    #define STORM_GCW_API __declspec(dllexport)
  #else
    #define STORM_GCW_API __declspec(dllimport)
  #endif
#else
  #define STORM_GCW_API __attribute__((visibility("default")))
#endif

#define STORM_GCW_VERSION_STRING  "1.3.14"
#define STORM_CORE_BRAND_NAME     "STORM CORE"
#define STORM_COMPILER_BRAND_NAME "STORM COMPILER"

/* GameCube / Panasonic Q / Wii / Triforce / Wii Based Key bitmask */
enum {
    STORM_KEY_A             = 1u << 0,
    STORM_KEY_B             = 1u << 1,
    STORM_KEY_X             = 1u << 2,
    STORM_KEY_Y             = 1u << 3,
    STORM_KEY_Z             = 1u << 4,
    STORM_KEY_START         = 1u << 5,
    STORM_KEY_UP            = 1u << 6,
    STORM_KEY_DOWN          = 1u << 7,
    STORM_KEY_LEFT          = 1u << 8,
    STORM_KEY_RIGHT         = 1u << 9,
    STORM_KEY_L             = 1u << 10,
    STORM_KEY_R             = 1u << 11,
    STORM_KEY_L2            = 1u << 12, /* Full L / ZL */
    STORM_KEY_R2            = 1u << 13, /* Full R / ZR */
    STORM_KEY_MINUS         = 1u << 14, /* Wiimote - / Select */
    STORM_KEY_PLUS          = 1u << 15, /* Wiimote + */
    STORM_KEY_ONE           = 1u << 16, /* Wiimote 1 */
    STORM_KEY_TWO           = 1u << 17, /* Wiimote 2 */
    STORM_KEY_HOME          = 1u << 18, /* Wiimote HOME */
    STORM_KEY_C             = 1u << 19, /* Nunchuk C */
    STORM_KEY_SHAKE         = 1u << 20, /* Wiimote Shake */
    STORM_KEY_NUNCHUK_SHAKE = 1u << 21, /* Nunchuk Shake */
    STORM_KEY_COIN          = 1u << 22, /* Triforce / Wii Arcade Coin */
    STORM_KEY_SERVICE       = 1u << 23, /* Triforce / Wii Arcade Service */
    STORM_KEY_TEST          = 1u << 24, /* Triforce / Wii Arcade Test */
    STORM_KEY_POWER         = 1u << 25, /* Power / Reset */
    STORM_KEY_DISC_SWAP     = 1u << 26, /* Multi-disc swap */
    STORM_KEY_DVD_MODE      = 1u << 27, /* Panasonic Q DVD/Game mode toggle */
    STORM_KEY_L3            = 1u << 28,
    STORM_KEY_R3            = 1u << 29,
};

/* 5 Official STORM GCW Platforms */
enum {
    STORM_PLATFORM_NONE        = 0,
    STORM_PLATFORM_GAMECUBE    = 1, /* Nintendo GameCube */
    STORM_PLATFORM_PANASONIC_Q = 2, /* Panasonic Q */
    STORM_PLATFORM_WII         = 3, /* Nintendo Wii */
    STORM_PLATFORM_TRIFORCE    = 4, /* Sega Triforce */
    STORM_PLATFORM_WII_BASED   = 5, /* Nintendo Wii Based */
};

/* Controller / Wiimote device modes per port */
enum {
    STORM_GCW_CTRL_AUTO              = 0,
    STORM_GCW_CTRL_GAMECUBE          = 1,
    STORM_GCW_CTRL_WIIMOTE_UPRIGHT   = 2,
    STORM_GCW_CTRL_WIIMOTE_SIDEWAYS  = 3,
    STORM_GCW_CTRL_WIIMOTE_NUNCHUK   = 4,
    STORM_GCW_CTRL_CLASSIC           = 5,
    STORM_GCW_CTRL_CLASSIC_PRO       = 6,
    STORM_GCW_CTRL_MOTIONPLUS        = 7,
    STORM_GCW_CTRL_MOTIONPLUS_NUNCHUK = 8,
    STORM_GCW_CTRL_TRIFORCE_ARCADE   = 9,
    STORM_GCW_CTRL_WII_ARCADE        = 10,
};

/* CPU Core modes */
enum {
    STORM_GCW_CPU_AUTO          = 0,
    STORM_GCW_CPU_JIT           = 1,
    STORM_GCW_CPU_CACHED_INTERP = 2,
    STORM_GCW_CPU_INTERP        = 3,
};

/* 5-profile STORM COMPILER execution modes */
enum {
    STORM_COMPILER_LOW_LATENCY   = 0,
    STORM_COMPILER_BALANCED      = 1,
    STORM_COMPILER_PERFORMANCE   = 2,
    STORM_COMPILER_MAXIMUM       = 3,
    STORM_COMPILER_ACCURACY      = 4,
    STORM_COMPILER_AUTO          = 5,
    STORM_COMPILER_OFF           = 0,
    STORM_COMPILER_COMPATIBILITY = 0,
    STORM_COMPILER_ULTRA         = 3,
};

/* Device Optimization Profiles */
enum {
    STORM_OPT_LITE          = 0,
    STORM_OPT_BALANCED      = 1,
    STORM_OPT_PERFORMANCE   = 2,
    STORM_OPT_HIGH_ACCURACY = 3,
};

/* Region timing & Panasonic Q JP/US dual region override */
enum {
    STORM_REGION_AUTO   = 0,
    STORM_REGION_NTSC_U = 1,
    STORM_REGION_NTSC_J = 2,
    STORM_REGION_PAL    = 3,
};

/* Pixel output formats */
enum {
    STORM_PIXEL_FORMAT_RGBA8888 = 0,
    STORM_PIXEL_FORMAT_BGRA8888 = 1,
};

/* Color correction modes */
enum {
    STORM_COLOR_CORRECTION_DISABLED        = 0,
    STORM_COLOR_CORRECTION_CORRECT_CURVES  = 1,
    STORM_COLOR_CORRECTION_MODERN_BALANCED = 2,
    STORM_COLOR_CORRECTION_MODERN_BOOST    = 3,
    STORM_COLOR_CORRECTION_REDUCE_CONTRAST = 4,
    STORM_COLOR_CORRECTION_LOW_CONTRAST    = 5,
    STORM_COLOR_CORRECTION_MODERN_ACCURATE = 6,
    STORM_COLOR_CORRECTION_GBA_AGB_AGS     = 7,
};

/* Video filter modes */
enum {
    STORM_VIDEO_FILTER_NEAREST        = 0,
    STORM_VIDEO_FILTER_BILINEAR       = 1,
    STORM_VIDEO_FILTER_LCD_GRID       = 2,
    STORM_VIDEO_FILTER_RGB_SUBPIXEL   = 3,
    STORM_VIDEO_FILTER_XBRZ_LITE      = 4,
    STORM_VIDEO_FILTER_CRT_SCANLINES  = 5,
    STORM_VIDEO_FILTER_SHARP_BILINEAR = 6,
    STORM_VIDEO_FILTER_FSR1           = 7,
    STORM_VIDEO_FILTER_FSR3           = 8,
};

/* 6-tier AMD FSR 3.1 quality presets (default SUPER_QUALITY = 80%) */
enum {
    STORM_FSR_NATIVE_AA         = 0, /* 100% */
    STORM_FSR_SUPER_QUALITY     = 1, /* 80% default */
    STORM_FSR_QUALITY           = 2, /* 67% */
    STORM_FSR_BALANCED          = 3, /* 59% */
    STORM_FSR_PERFORMANCE       = 4, /* 50% */
    STORM_FSR_ULTRA_PERFORMANCE = 5, /* 33% */
};

/* Audio high-pass filter modes */
enum {
    STORM_AUDIO_HIGHPASS_OFF       = 0,
    STORM_AUDIO_HIGHPASS_ACCURATE  = 1,
    STORM_AUDIO_HIGHPASS_REMOVE_DC = 2,
};

/* Audio interpolation modes */
enum {
    STORM_AUDIO_INTERP_NEAREST = 0,
    STORM_AUDIO_INTERP_LINEAR  = 1,
    STORM_AUDIO_INTERP_HERMITE = 2,
};

/* Hardware capability flags */
enum {
    STORM_HW_MEMCARD       = 1u << 0,
    STORM_HW_WIIMOTE       = 1u << 1,
    STORM_HW_NUNCHUK       = 1u << 2,
    STORM_HW_CLASSIC       = 1u << 3,
    STORM_HW_TRIFORCE      = 1u << 4,
    STORM_HW_WII_ARCADE    = 1u << 5,
    STORM_HW_PANASONIC_DVD = 1u << 6,
    STORM_HW_PAL_TIMING    = 1u << 7,
};

/* Memory regions */
enum {
    STORM_MEM_SYSTEM_RAM = 0, /* GC MEM1 (24 MiB) / Wii MEM1+MEM2 */
    STORM_MEM_SAVE_RAM   = 1, /* Memory Card / NAND / SRAM */
    STORM_MEM_DISC_IMAGE = 2, /* Disc / ROM image */
    STORM_MEM_SYSTEM_BUS = 3, /* Full mapped address space */
};

/* Resolution upscale algorithms */
enum {
    STORM_UPSCALE_NONE      = 0,
    STORM_UPSCALE_XBRZ      = 1,
    STORM_UPSCALE_SCALE_EPX = 2,
    STORM_UPSCALE_MMPX      = 3,
    STORM_UPSCALE_LCD_HD    = 4,
    STORM_UPSCALE_CRT_HD    = 5,
};

/* RAM Cheat Finder comparison operators */
enum {
    STORM_SEARCH_EQ        = 0,
    STORM_SEARCH_NEQ       = 1,
    STORM_SEARCH_GT        = 2,
    STORM_SEARCH_LT        = 3,
    STORM_SEARCH_CHANGED   = 4,
    STORM_SEARCH_UNCHANGED = 5,
    STORM_SEARCH_INCREASED = 6,
    STORM_SEARCH_DECREASED = 7,
};

typedef struct StormGcwContext StormGcwContext;

typedef struct StormGcwRomInfo {
    int      platform;
    char     title[64];
    char     game_code[16];
    char     maker[8];
    char     region[16];
    uint32_t crc32;
    char     md5[33];
    uint64_t rom_size;
    uint32_t hw_flags;
    int      disc_number;
    int      rom_format; /* 0=iso/gcm, 1=rvz, 2=wbfs, 3=gcz/ciso/wia, 4=wad/dol/elf, 5=chd/zip/m3u */
    char     active_core[16];
} StormGcwRomInfo;

typedef struct StormGcwAudioConfig {
    int   highpass_mode;
    int   interp_mode;
    float channel_volumes[6];
    float master_volume;
    int   dynamic_rate_control;
    float drc_max_skew;
    int   target_sample_rate;
} StormGcwAudioConfig;

typedef struct StormGcwConfig {
    int      compiler_mode;
    int      region_mode;            /* STORM_REGION_* (incl. Panasonic Q JP/US dual region) */
    int      cpu_core;               /* STORM_GCW_CPU_* */
    int      resolution_scale;       /* 1..4 (Dolphin EFB scale) */
    int      dual_core;              /* 0 or 1 */
    int      fast_disc_speed;        /* 0 or 1 */
    int      skip_gc_bios;           /* 0 or 1 */
    int      widescreen_16_9;        /* 0 or 1 */
    int      progressive_scan;       /* 0 or 1 */
    int      wii_language;           /* 0..9 */
    int      sensor_bar_top;         /* 0=Bottom, 1=Top */
    int      controller_mode[4];     /* STORM_GCW_CTRL_* per port */
    int      fsr_mode;               /* 0=Off, 1=FSR1, 2=FSR3.1 */
    int      fsr_quality;            /* STORM_FSR_* (default 1 = Super Quality 80%) */
    char     bios_dir[512];          /* Bundled BIOS / dolphin-emu/Sys root */
    char     save_dir[512];          /* Writable saves / User root */
    int      color_correction_mode;
    int      video_filter;
    int      audio_highpass_mode;
    int      audio_interp_mode;
    float    channel_volumes[6];
    float    master_volume;
    int      run_ahead_frames;
    int      rewind_enabled;
    int      rewind_buffer_mb;
    int      rewind_interval;
    int      dynamic_rate_control;
    float    drc_max_skew;
    int      optimization_profile;
} StormGcwConfig;

typedef struct StormGcwCompilerStats {
    int      enabled;
    int      mode;
    int      idle_opt_active;
    int      simd_enabled;
    uint64_t fastmem_hits;
    uint64_t fastmem_misses;
    uint64_t simd_frames_processed;
    uint64_t simd_rewind_blocks_scanned;
    uint64_t zero_copy_frames;
    double   avg_frame_time_us;
    char     compiler_name[32];
    char     core_name[32];
    char     simd_backend[32];
} StormGcwCompilerStats;

/* Lifecycle */
STORM_GCW_API const char* storm_gcw_version(void);
STORM_GCW_API StormGcwContext* storm_gcw_create(void);
STORM_GCW_API void storm_gcw_destroy(StormGcwContext* ctx);
STORM_GCW_API void storm_gcw_reset(StormGcwContext* ctx);

/* Configuration */
STORM_GCW_API void storm_gcw_get_default_config(StormGcwConfig* out_cfg);
STORM_GCW_API int storm_gcw_set_config(StormGcwContext* ctx, const StormGcwConfig* cfg);
STORM_GCW_API int storm_gcw_set_audio_config(StormGcwContext* ctx, const StormGcwAudioConfig* cfg);

/* ROM / Disc loading & inspection */
STORM_GCW_API int storm_gcw_load_rom_file(StormGcwContext* ctx, const char* rom_path);
STORM_GCW_API int storm_gcw_load_rom_buffer(StormGcwContext* ctx, const void* data, size_t size, const char* virtual_name);
STORM_GCW_API void storm_gcw_unload_rom(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_inspect_rom_file(const char* rom_path, StormGcwRomInfo* out_info);
STORM_GCW_API int storm_gcw_inspect_rom_buffer(const void* data, size_t size, const char* virtual_name, StormGcwRomInfo* out_info);
STORM_GCW_API int storm_gcw_get_rom_info(const StormGcwContext* ctx, StormGcwRomInfo* out_info);
STORM_GCW_API int storm_gcw_is_libretro_loaded(const StormGcwContext* ctx);

/* IPS/UPS/BPS soft patching */
STORM_GCW_API int storm_gcw_apply_patch_file(StormGcwContext* ctx, const char* patch_path);
STORM_GCW_API int storm_gcw_apply_patch_buffer(const void* rom_data, size_t rom_size,
                                               const void* patch_data, size_t patch_size,
                                               uint8_t** out_patched, size_t* out_size);
STORM_GCW_API void storm_gcw_free_buffer(void* ptr);

/* Execution & Peripherals */
STORM_GCW_API void storm_gcw_set_keys(StormGcwContext* ctx, uint32_t mask);
STORM_GCW_API void storm_gcw_set_player_keys(StormGcwContext* ctx, int player_0_to_3, uint32_t mask);
STORM_GCW_API void storm_gcw_set_player_analog(StormGcwContext* ctx, int player_0_to_3,
                                               int16_t stick_x, int16_t stick_y,
                                               int16_t c_stick_x, int16_t c_stick_y,
                                               uint8_t trig_l, uint8_t trig_r);
STORM_GCW_API void storm_gcw_set_wiimote_ir(StormGcwContext* ctx, int player_0_to_3, float norm_x, float norm_y, int offscreen);
STORM_GCW_API void storm_gcw_set_wiimote_motion(StormGcwContext* ctx, int player_0_to_3,
                                                float accel_x, float accel_y, float accel_z,
                                                float gyro_x, float gyro_y, float gyro_z);
STORM_GCW_API void storm_gcw_set_controller_mode(StormGcwContext* ctx, int player_0_to_3, int ctrl_mode);
STORM_GCW_API float storm_gcw_get_rumble_strength(const StormGcwContext* ctx, int player_0_to_3);
STORM_GCW_API void storm_gcw_insert_coin(StormGcwContext* ctx, int slot);
STORM_GCW_API void storm_gcw_press_service(StormGcwContext* ctx);
STORM_GCW_API void storm_gcw_press_test(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_disc_swap_next(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_disc_get_status(const StormGcwContext* ctx, int* out_disc, int* out_num_discs);
STORM_GCW_API int storm_gcw_run_frame(StormGcwContext* ctx);
STORM_GCW_API void storm_gcw_set_fast_forward(StormGcwContext* ctx, float mult);

/* Video */
STORM_GCW_API int storm_gcw_get_video_info(const StormGcwContext* ctx, int* out_w, int* out_h, float* out_fps);
STORM_GCW_API int storm_gcw_copy_frame(StormGcwContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format);
STORM_GCW_API int storm_gcw_get_raw_frame_rgba(const StormGcwContext* ctx, const uint32_t** out_ptr, int* out_w, int* out_h);

/* Audio */
STORM_GCW_API int storm_gcw_read_audio(StormGcwContext* ctx, int16_t* dst_interleaved, int max_frames);
STORM_GCW_API void storm_gcw_set_audio_buffer_level(StormGcwContext* ctx, float fill_ratio);
STORM_GCW_API void storm_gcw_set_rewind_active(StormGcwContext* ctx, int active);
STORM_GCW_API void storm_gcw_flush_rewind_audio(StormGcwContext* ctx);
STORM_GCW_API void storm_gcw_set_audio_latency_ms(StormGcwContext* ctx, int latency_ms);
STORM_GCW_API void storm_gcw_set_audio_stereo_panorama(StormGcwContext* ctx, int level_0_to_12);

/* Savestates & SRAM */
STORM_GCW_API int storm_gcw_save_state_file(StormGcwContext* ctx, const char* path);
STORM_GCW_API int storm_gcw_load_state_file(StormGcwContext* ctx, const char* path);
STORM_GCW_API int storm_gcw_save_state_buffer(StormGcwContext* ctx, void* dst, size_t capacity, size_t* out_size);
STORM_GCW_API int storm_gcw_load_state_buffer(StormGcwContext* ctx, const void* src, size_t size);
STORM_GCW_API int storm_gcw_save_sram_file(StormGcwContext* ctx, const char* path);
STORM_GCW_API int storm_gcw_load_sram_file(StormGcwContext* ctx, const char* path);
STORM_GCW_API int storm_gcw_is_sram_dirty(const StormGcwContext* ctx);

/* Rewind */
STORM_GCW_API int storm_gcw_rewind_step(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_rewind_step_speed(StormGcwContext* ctx, float speed_mult);
STORM_GCW_API int storm_gcw_rewind_available_frames(const StormGcwContext* ctx);

/* Cheats */
STORM_GCW_API void storm_gcw_cheats_clear(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_cheat_add(StormGcwContext* ctx, const char* name, const char* code, int enabled);

/* Memory & Upscaling & Compiler */
STORM_GCW_API int storm_gcw_read_memory(const StormGcwContext* ctx, int region, uint32_t addr, uint8_t* dst, size_t len);
STORM_GCW_API int storm_gcw_write_memory(StormGcwContext* ctx, int region, uint32_t addr, const uint8_t* src, size_t len);
STORM_GCW_API int storm_gcw_compute_ra_hash(const char* rom_path, int platform, char out_md5_33[33]);
STORM_GCW_API int storm_gcw_compute_ra_hash_buffer(const void* data, size_t size, int platform, char out_md5_33[33]);
STORM_GCW_API int storm_gcw_get_loaded_ra_hash(const StormGcwContext* ctx, char out_md5_33[33]);

STORM_GCW_API void storm_gcw_set_upscale(StormGcwContext* ctx, int scale, int mode);
STORM_GCW_API int storm_gcw_get_upscaled_size(const StormGcwContext* ctx, int* out_w, int* out_h);
STORM_GCW_API int storm_gcw_copy_upscaled_frame(StormGcwContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format);
STORM_GCW_API void storm_gcw_set_performance(StormGcwContext* ctx, int cpu_overclock_pct, int frame_skip);

STORM_GCW_API int storm_gcw_mem_search_reset(StormGcwContext* ctx, int region, int value_size);
STORM_GCW_API int storm_gcw_mem_search_filter(StormGcwContext* ctx, int op, uint32_t target_value);
STORM_GCW_API int storm_gcw_mem_search_get_results(const StormGcwContext* ctx, uint32_t* out_addrs, uint32_t* out_vals, int max_count);

STORM_GCW_API void storm_gcw_set_optimization_profile(StormGcwContext* ctx, int profile);
STORM_GCW_API int storm_gcw_set_compiler_config(StormGcwContext* ctx, int enabled, int mode);
STORM_GCW_API int storm_gcw_get_compiler_stats(const StormGcwContext* ctx, StormGcwCompilerStats* out_stats);
STORM_GCW_API int storm_gcw_resolve_compiler_mode(int requested_mode);

/* RetroAchievements Runtime */
enum {
    STORM_ERR_HARDCORE_BLOCKED = -10,
};

enum {
    STORM_RA_EVENT_NONE              = 0,
    STORM_RA_EVENT_ACH_TRIGGERED     = 1,
    STORM_RA_EVENT_ACH_PRIMED        = 2,
    STORM_RA_EVENT_ACH_UNPRIMED      = 3,
    STORM_RA_EVENT_ACH_MEASURED      = 4,
    STORM_RA_EVENT_ACH_RESET         = 5,
    STORM_RA_EVENT_LBOARD_STARTED    = 6,
    STORM_RA_EVENT_LBOARD_UPDATED    = 7,
    STORM_RA_EVENT_LBOARD_CANCELED   = 8,
    STORM_RA_EVENT_LBOARD_TRIGGERED  = 9,
};

typedef struct StormGcwRaEvent {
    int32_t  type;
    uint32_t id;
    int32_t  value;
    int32_t  target;
    char     formatted[64];
} StormGcwRaEvent;

STORM_GCW_API int storm_gcw_set_hardcore_mode(StormGcwContext* ctx, int enabled);
STORM_GCW_API int storm_gcw_get_hardcore_mode(const StormGcwContext* ctx);
STORM_GCW_API void storm_gcw_ra_reset(StormGcwContext* ctx);
STORM_GCW_API void storm_gcw_ra_clear_all(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_ra_activate_achievement(StormGcwContext* ctx, uint32_t id, const char* memaddr);
STORM_GCW_API void storm_gcw_ra_deactivate_achievement(StormGcwContext* ctx, uint32_t id);
STORM_GCW_API int storm_gcw_ra_activate_leaderboard(StormGcwContext* ctx, uint32_t id, const char* memaddr, const char* format);
STORM_GCW_API void storm_gcw_ra_deactivate_leaderboard(StormGcwContext* ctx, uint32_t id);
STORM_GCW_API int storm_gcw_ra_activate_rich_presence(StormGcwContext* ctx, const char* script);
STORM_GCW_API int storm_gcw_ra_poll_event(StormGcwContext* ctx, StormGcwRaEvent* out_event);
STORM_GCW_API int storm_gcw_ra_get_rich_presence(StormGcwContext* ctx, char* out_buf, int buf_size);
STORM_GCW_API int storm_gcw_ra_get_achievement_measured(const StormGcwContext* ctx, uint32_t id, uint32_t* out_val, uint32_t* out_target);
STORM_GCW_API int storm_gcw_ra_get_achievement_state(const StormGcwContext* ctx, uint32_t id);
STORM_GCW_API int storm_gcw_ra_serialize_progress(const StormGcwContext* ctx, uint8_t* dst, int capacity);
STORM_GCW_API int storm_gcw_ra_deserialize_progress(StormGcwContext* ctx, const uint8_t* src, int size);

STORM_GCW_API int storm_gcw_ra_build_login_request(const char* user, const char* password, const char* token,
                                                   char* out_url, int url_cap, char* out_post, int post_cap);
STORM_GCW_API int storm_gcw_ra_build_start_session_request(const char* username, const char* api_token, uint32_t game_id,
                                                           const char* game_hash, int hardcore,
                                                           char* out_url, int url_cap, char* out_post, int post_cap);
STORM_GCW_API int storm_gcw_ra_build_award_request(const char* user, const char* token, uint32_t ach_id, int hardcore, const char* game_hash,
                                                   char* out_url, int url_cap, char* out_post, int post_cap);
STORM_GCW_API int storm_gcw_ra_build_lboard_request(const char* user, const char* token, uint32_t lboard_id, int32_t score, const char* game_hash,
                                                    char* out_url, int url_cap, char* out_post, int post_cap);
STORM_GCW_API int storm_gcw_ra_build_ping_request(const char* username, const char* api_token, uint32_t game_id,
                                                  const char* rich_presence, const char* game_hash, int hardcore,
                                                  char* out_url, int url_cap, char* out_post, int post_cap);

/* Netplay & SIMD */
enum {
    STORM_NETPLAY_MODE_NONE                = 0,
    STORM_NETPLAY_MODE_LOCAL_SAME_DEVICE   = 1,
    STORM_NETPLAY_MODE_LAN_HOST            = 2,
    STORM_NETPLAY_MODE_LAN_CLIENT          = 3,
    STORM_NETPLAY_MODE_INTERNET_HOST       = 4,
    STORM_NETPLAY_MODE_INTERNET_CLIENT     = 5,
    STORM_NETPLAY_MODE_INTERNET_LOCAL_HOST = 6,
    STORM_NETPLAY_MODE_INTERNET_LOCAL_JOIN = 7,
};

typedef struct StormNetplayStatus {
    int      mode;
    int      active;
    int      connected;
    int      player_slot;
    int      player_count;
    int      ping_ms;
    uint64_t tx_packets;
    uint64_t rx_packets;
    char     room_code[16];
    char     status_text[128];
} StormNetplayStatus;

typedef struct StormNetplayLanRoom {
    char     host_ip[64];
    uint16_t port;
    char     room_name[64];
    char     emulator[32];
    char     game_title[64];
    int      player_count;
} StormNetplayLanRoom;

typedef int (*StormNetplayRelaySendCallback)(const char* room_code, uint32_t frame, uint16_t channel,
                                             uint8_t player_slot, uint8_t flags,
                                             const uint8_t* payload, uint16_t payload_len, void* user_data);

STORM_GCW_API int storm_gcw_netplay_start_local(StormGcwContext* ctx, const char* game_title);
STORM_GCW_API int storm_gcw_netplay_start_lan_host(StormGcwContext* ctx, const char* game_title, const char* room_name, uint16_t tcp_port);
STORM_GCW_API int storm_gcw_netplay_start_lan_client(StormGcwContext* ctx, const char* host_ip, uint16_t tcp_port);
STORM_GCW_API int storm_gcw_netplay_start_internet(StormGcwContext* ctx, int mode, const char* room_code, int player_slot,
                                                   const char* game_title, StormNetplayRelaySendCallback relay_cb, void* user_data);
STORM_GCW_API int storm_gcw_netplay_discover_lan(StormNetplayLanRoom* out_rooms, int max_rooms, int timeout_ms);
STORM_GCW_API int storm_gcw_netplay_push_relay_packet(StormGcwContext* ctx, uint32_t frame, uint16_t channel, uint8_t player_slot,
                                                      uint8_t flags, const uint8_t* payload, uint16_t payload_len);
STORM_GCW_API int storm_gcw_netplay_get_status(const StormGcwContext* ctx, StormNetplayStatus* out_status);
STORM_GCW_API void storm_gcw_netplay_stop(StormGcwContext* ctx);
STORM_GCW_API int storm_gcw_netplay_send_input(StormGcwContext* ctx, uint32_t frame, uint8_t player_slot, uint32_t pad_mask);
STORM_GCW_API int storm_gcw_netplay_poll_input(StormGcwContext* ctx, uint32_t* out_frame, uint8_t* out_player_slot, uint32_t* out_pad_mask);
STORM_GCW_API int storm_gcw_netplay_set_relay_info(StormGcwContext* ctx, int player_count, int ping_ms);

STORM_GCW_API const char* storm_gcw_b2_detect_simd(int* out_hw_simd);
STORM_GCW_API void storm_gcw_b2_swizzle_rgba_to_bgra(const uint32_t* src, uint32_t* dst, int count, int use_simd);
STORM_GCW_API void storm_gcw_b2_upscale_nearest(const uint32_t* src, int sw, int sh, int scale, uint32_t* dst, int dst_stride_px, int use_simd);

#ifdef __cplusplus
}
#endif

#endif /* STORM_GCW_CORE_H */
