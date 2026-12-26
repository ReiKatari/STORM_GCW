#ifndef STORM_HW_GL_HPP
#define STORM_HW_GL_HPP

#include <cstdint>
#include <vector>

namespace storm {

class StormHwGlHost {
public:
    StormHwGlHost() = default;
    ~StormHwGlHost() { destroy(); }

    StormHwGlHost(const StormHwGlHost&) = delete;
    StormHwGlHost& operator=(const StormHwGlHost&) = delete;

    bool init(uint32_t hw_context_type, unsigned major, unsigned minor, bool depth, bool stencil);
    bool make_current();
    bool clear_current();
    bool create_shared_context();
    bool set_shared_context(void* shared_ctx);
    bool make_shared_current();
    void* raw_context() const;
    void* raw_shared_context() const;
    bool ensure_fbo(uint32_t width, uint32_t height);
    uint32_t fbo_width() const { return fbo_w_; }
    uint32_t fbo_height() const { return fbo_h_; }
    uintptr_t fbo_id() const { return static_cast<uintptr_t>(fbo_); }
    void* get_proc_address(const char* sym) const;
    bool read_framebuffer_rgba(uint32_t width, uint32_t height, std::vector<uint32_t>& out_rgba, bool flip_y);
    bool is_ready() const { return ready_; }
    void destroy();

private:
    bool ready_ = false;
    bool use_depth_ = true;
    bool use_stencil_ = true;
    uint32_t fbo_w_ = 0;
    uint32_t fbo_h_ = 0;
    uint32_t fbo_ = 0;
    uint32_t color_tex_ = 0;
    uint32_t depth_rbo_ = 0;

    std::vector<uint32_t> row_tmp_;

    struct Impl;
    Impl* impl_ = nullptr;
};

} // namespace storm

#endif // STORM_HW_GL_HPP
