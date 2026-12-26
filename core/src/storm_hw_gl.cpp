#include "storm_hw_gl.hpp"

#include <algorithm>
#include <cstring>

#ifdef _WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <windows.h>
#include <GL/gl.h>
#elif defined(__ANDROID__)
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#ifndef EGL_OPENGL_ES3_BIT_KHR
#define EGL_OPENGL_ES3_BIT_KHR 0x00000040
#endif
#ifndef EGL_CONTEXT_MAJOR_VERSION_KHR
#define EGL_CONTEXT_MAJOR_VERSION_KHR 0x3098
#endif
#ifndef EGL_CONTEXT_MINOR_VERSION_KHR
#define EGL_CONTEXT_MINOR_VERSION_KHR 0x30FB
#endif
#endif

namespace storm {

namespace {

#ifdef _WIN32
#ifndef APIENTRY
#define APIENTRY __stdcall
#endif
#define GL_FRAMEBUFFER_EXT_C            0x8D40u
#define GL_READ_FRAMEBUFFER_EXT_C       0x8CA8u
#define GL_DRAW_FRAMEBUFFER_EXT_C       0x8CA9u
#define GL_RENDERBUFFER_EXT_C           0x8D41u
#define GL_COLOR_ATTACHMENT0_EXT_C      0x8CE0u
#define GL_DEPTH_ATTACHMENT_EXT_C       0x8D00u
#define GL_STENCIL_ATTACHMENT_EXT_C     0x8D20u
#define GL_DEPTH_STENCIL_ATTACHMENT_C   0x821Au
#define GL_DEPTH24_STENCIL8_C           0x88F0u
#define GL_FRAMEBUFFER_COMPLETE_EXT_C   0x8CD5u
#define GL_CLAMP_TO_EDGE_C              0x812Fu

#define WGL_CONTEXT_MAJOR_VERSION_ARB_C 0x2091
#define WGL_CONTEXT_MINOR_VERSION_ARB_C 0x2092
#define WGL_CONTEXT_PROFILE_MASK_ARB_C  0x9126
#define WGL_CONTEXT_CORE_PROFILE_BIT_C  0x00000001
#define WGL_CONTEXT_COMPAT_BIT_C        0x00000002

using PFN_glGenFramebuffers = void (APIENTRY*)(GLsizei, GLuint*);
using PFN_glDeleteFramebuffers = void (APIENTRY*)(GLsizei, const GLuint*);
using PFN_glBindFramebuffer = void (APIENTRY*)(GLenum, GLuint);
using PFN_glFramebufferTexture2D = void (APIENTRY*)(GLenum, GLenum, GLenum, GLuint, GLint);
using PFN_glFramebufferRenderbuffer = void (APIENTRY*)(GLenum, GLenum, GLenum, GLuint);
using PFN_glCheckFramebufferStatus = GLenum (APIENTRY*)(GLenum);
using PFN_glGenRenderbuffers = void (APIENTRY*)(GLsizei, GLuint*);
using PFN_glDeleteRenderbuffers = void (APIENTRY*)(GLsizei, const GLuint*);
using PFN_glBindRenderbuffer = void (APIENTRY*)(GLenum, GLuint);
using PFN_glRenderbufferStorage = void (APIENTRY*)(GLenum, GLenum, GLsizei, GLsizei);
using PFN_wglCreateContextAttribsARB = HGLRC (WINAPI*)(HDC, HGLRC, const int*);
#endif

} // namespace

struct StormHwGlHost::Impl {
#ifdef _WIN32
    HWND hwnd = nullptr;
    HDC hdc = nullptr;
    HGLRC hglrc = nullptr;
    HGLRC shared_hglrc = nullptr;
    HGLRC external_shared_hglrc = nullptr;
    int req_major = 3;
    int req_minor = 3;
    int req_profile = WGL_CONTEXT_CORE_PROFILE_BIT_C;
    HMODULE opengl32 = nullptr;

    PFN_glGenFramebuffers glGenFramebuffers = nullptr;
    PFN_glDeleteFramebuffers glDeleteFramebuffers = nullptr;
    PFN_glBindFramebuffer glBindFramebuffer = nullptr;
    PFN_glFramebufferTexture2D glFramebufferTexture2D = nullptr;
    PFN_glFramebufferRenderbuffer glFramebufferRenderbuffer = nullptr;
    PFN_glCheckFramebufferStatus glCheckFramebufferStatus = nullptr;
    PFN_glGenRenderbuffers glGenRenderbuffers = nullptr;
    PFN_glDeleteRenderbuffers glDeleteRenderbuffers = nullptr;
    PFN_glBindRenderbuffer glBindRenderbuffer = nullptr;
    PFN_glRenderbufferStorage glRenderbufferStorage = nullptr;

    bool load_fbo_procs() {
        auto gp = [&](const char* s) -> void* {
            PROC p = wglGetProcAddress(s);
            uintptr_t pv = reinterpret_cast<uintptr_t>(p);
            if (pv == 0 || pv == 1 || pv == 2 || pv == 3 || pv == static_cast<uintptr_t>(-1)) {
                p = opengl32 ? GetProcAddress(opengl32, s) : nullptr;
            }
            return reinterpret_cast<void*>(p);
        };
        glGenFramebuffers = reinterpret_cast<PFN_glGenFramebuffers>(gp("glGenFramebuffers"));
        glDeleteFramebuffers = reinterpret_cast<PFN_glDeleteFramebuffers>(gp("glDeleteFramebuffers"));
        glBindFramebuffer = reinterpret_cast<PFN_glBindFramebuffer>(gp("glBindFramebuffer"));
        glFramebufferTexture2D = reinterpret_cast<PFN_glFramebufferTexture2D>(gp("glFramebufferTexture2D"));
        glFramebufferRenderbuffer = reinterpret_cast<PFN_glFramebufferRenderbuffer>(gp("glFramebufferRenderbuffer"));
        glCheckFramebufferStatus = reinterpret_cast<PFN_glCheckFramebufferStatus>(gp("glCheckFramebufferStatus"));
        glGenRenderbuffers = reinterpret_cast<PFN_glGenRenderbuffers>(gp("glGenRenderbuffers"));
        glDeleteRenderbuffers = reinterpret_cast<PFN_glDeleteRenderbuffers>(gp("glDeleteRenderbuffers"));
        glBindRenderbuffer = reinterpret_cast<PFN_glBindRenderbuffer>(gp("glBindRenderbuffer"));
        glRenderbufferStorage = reinterpret_cast<PFN_glRenderbufferStorage>(gp("glRenderbufferStorage"));
        return glGenFramebuffers && glBindFramebuffer && glFramebufferTexture2D && glCheckFramebufferStatus;
    }
#elif defined(__ANDROID__)
    EGLDisplay display = EGL_NO_DISPLAY;
    EGLConfig egl_config = nullptr;
    EGLSurface surface = EGL_NO_SURFACE;
    EGLContext context = EGL_NO_CONTEXT;
    EGLSurface shared_surface = EGL_NO_SURFACE;
    EGLContext shared_context = EGL_NO_CONTEXT;
    EGLContext external_shared_context = EGL_NO_CONTEXT;
    int gles_major = 3;
    int gles_minor = 0;
#endif
};

bool StormHwGlHost::init(uint32_t hw_context_type, unsigned major, unsigned minor, bool depth, bool stencil) {
    destroy();
    use_depth_ = depth;
    use_stencil_ = stencil;
    impl_ = new Impl();

#ifdef _WIN32
    impl_->opengl32 = LoadLibraryA("opengl32.dll");
    impl_->hwnd = CreateWindowExW(
        0, L"STATIC", L"STORM_HW_GL", WS_POPUP,
        0, 0, 64, 64, nullptr, nullptr, nullptr, nullptr);
    if (!impl_->hwnd) {
        destroy();
        return false;
    }
    impl_->hdc = GetDC(impl_->hwnd);
    if (!impl_->hdc) {
        destroy();
        return false;
    }

    PIXELFORMATDESCRIPTOR pfd{};
    pfd.nSize = sizeof(pfd);
    pfd.nVersion = 1;
    pfd.dwFlags = PFD_DRAW_TO_WINDOW | PFD_SUPPORT_OPENGL | PFD_DOUBLEBUFFER;
    pfd.iPixelType = PFD_TYPE_RGBA;
    pfd.cColorBits = 32;
    pfd.cDepthBits = depth ? 24 : 0;
    pfd.cStencilBits = stencil ? 8 : 0;
    int pf = ChoosePixelFormat(impl_->hdc, &pfd);
    if (pf == 0 || !SetPixelFormat(impl_->hdc, pf, &pfd)) {
        destroy();
        return false;
    }

    HGLRC base_ctx = wglCreateContext(impl_->hdc);
    if (!base_ctx || !wglMakeCurrent(impl_->hdc, base_ctx)) {
        if (base_ctx) wglDeleteContext(base_ctx);
        destroy();
        return false;
    }

    impl_->hglrc = base_ctx;
    impl_->req_profile = (hw_context_type == 3) ? WGL_CONTEXT_CORE_PROFILE_BIT_C : WGL_CONTEXT_COMPAT_BIT_C;
    impl_->req_major = (major >= 3) ? static_cast<int>(major) : 3;
    impl_->req_minor = (major >= 3) ? static_cast<int>(minor) : 3;
    // Upgrade to explicit core/compat context if requested (RETRO_HW_CONTEXT_OPENGL_CORE = 3)
    auto create_attribs = reinterpret_cast<PFN_wglCreateContextAttribsARB>(
        wglGetProcAddress("wglCreateContextAttribsARB"));
    if (create_attribs && (hw_context_type == 3 || major >= 3)) {
        const int attribs[] = {
            WGL_CONTEXT_MAJOR_VERSION_ARB_C, impl_->req_major,
            WGL_CONTEXT_MINOR_VERSION_ARB_C, impl_->req_minor,
            WGL_CONTEXT_PROFILE_MASK_ARB_C, impl_->req_profile,
            0
        };
        HGLRC modern = create_attribs(impl_->hdc, impl_->external_shared_hglrc, attribs);
        if (modern) {
            wglMakeCurrent(nullptr, nullptr);
            wglDeleteContext(base_ctx);
            impl_->hglrc = modern;
            if (!wglMakeCurrent(impl_->hdc, impl_->hglrc)) {
                destroy();
                return false;
            }
        }
    }

    if (!impl_->load_fbo_procs()) {
        destroy();
        return false;
    }
    ready_ = true;
    return ensure_fbo(640, 480);

#elif defined(__ANDROID__)
    (void)hw_context_type;
    impl_->display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (impl_->display == EGL_NO_DISPLAY || !eglInitialize(impl_->display, nullptr, nullptr)) {
        destroy();
        return false;
    }
    const EGLint cfg_attribs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
        EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, depth ? 24 : 0,
        EGL_STENCIL_SIZE, stencil ? 8 : 0,
        EGL_NONE
    };
    EGLConfig cfg = nullptr;
    EGLint num_cfg = 0;
    if (!eglChooseConfig(impl_->display, cfg_attribs, &cfg, 1, &num_cfg) || num_cfg <= 0 || !cfg) {
        destroy();
        return false;
    }
    impl_->egl_config = cfg;

    const EGLint pb_attribs[] = { EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE };
    impl_->surface = eglCreatePbufferSurface(impl_->display, cfg, pb_attribs);
    if (impl_->surface == EGL_NO_SURFACE) {
        destroy();
        return false;
    }

    // Try GLES 3.2 -> 3.1 -> 3.0 fallback depending on requested version
    struct VerPair { int maj; int min; };
    std::vector<VerPair> candidates;
    if (major == 3 && minor >= 2) {
        candidates.push_back({3, 2});
        candidates.push_back({3, 1});
    } else if (major == 3 && minor == 1) {
        candidates.push_back({3, 1});
    }
    candidates.push_back({3, 0});

    EGLContext share_with = impl_->external_shared_context;
    for (const auto& vp : candidates) {
        EGLContext ctx_try = EGL_NO_CONTEXT;
        if (vp.min > 0) {
            const EGLint ver_attribs[] = {
                EGL_CONTEXT_MAJOR_VERSION_KHR, vp.maj,
                EGL_CONTEXT_MINOR_VERSION_KHR, vp.min,
                EGL_NONE
            };
            ctx_try = eglCreateContext(impl_->display, cfg, share_with, ver_attribs);
        }
        if (ctx_try == EGL_NO_CONTEXT && vp.min == 0) {
            const EGLint ctx_attribs[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
            ctx_try = eglCreateContext(impl_->display, cfg, share_with, ctx_attribs);
        }
        if (ctx_try != EGL_NO_CONTEXT) {
            if (eglMakeCurrent(impl_->display, impl_->surface, impl_->surface, ctx_try) == EGL_TRUE) {
                impl_->context = ctx_try;
                impl_->gles_major = vp.maj;
                impl_->gles_minor = vp.min;
                break;
            }
            eglDestroyContext(impl_->display, ctx_try);
        }
    }

    if (impl_->context == EGL_NO_CONTEXT) {
        destroy();
        return false;
    }
    ready_ = true;
    return ensure_fbo(640, 480);
#else
    (void)hw_context_type;
    (void)major;
    (void)minor;
    destroy();
    return false;
#endif
}

bool StormHwGlHost::make_current() {
    if (!ready_ || !impl_) return false;
#ifdef _WIN32
    return wglMakeCurrent(impl_->hdc, impl_->hglrc) != FALSE;
#elif defined(__ANDROID__)
    return eglMakeCurrent(impl_->display, impl_->surface, impl_->surface, impl_->context) == EGL_TRUE;
#else
    return false;
#endif
}

bool StormHwGlHost::clear_current() {
#ifdef _WIN32
    return wglMakeCurrent(nullptr, nullptr) != FALSE;
#elif defined(__ANDROID__)
    if (impl_ && impl_->display != EGL_NO_DISPLAY) {
        return eglMakeCurrent(impl_->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT) == EGL_TRUE;
    }
    return true;
#else
    return false;
#endif
}

bool StormHwGlHost::create_shared_context() {
    if (!ready_ || !impl_) return false;
#ifdef _WIN32
    if (impl_->shared_hglrc) return true;
    auto create_attribs = reinterpret_cast<PFN_wglCreateContextAttribsARB>(
        wglGetProcAddress("wglCreateContextAttribsARB"));
    if (create_attribs && impl_->hdc && impl_->hglrc) {
        const int attribs[] = {
            WGL_CONTEXT_MAJOR_VERSION_ARB_C, impl_->req_major,
            WGL_CONTEXT_MINOR_VERSION_ARB_C, impl_->req_minor,
            WGL_CONTEXT_PROFILE_MASK_ARB_C, impl_->req_profile,
            0
        };
        impl_->shared_hglrc = create_attribs(impl_->hdc, impl_->hglrc, attribs);
        if (impl_->shared_hglrc) return true;
    }
    if (impl_->hdc && impl_->hglrc) {
        HGLRC s = wglCreateContext(impl_->hdc);
        if (s && wglShareLists(impl_->hglrc, s)) {
            impl_->shared_hglrc = s;
            return true;
        }
        if (s) wglDeleteContext(s);
    }
    return false;
#elif defined(__ANDROID__)
    if (impl_->shared_context != EGL_NO_CONTEXT) return true;
    if (impl_->display == EGL_NO_DISPLAY || !impl_->egl_config || impl_->context == EGL_NO_CONTEXT) return false;
    if (impl_->shared_surface == EGL_NO_SURFACE) {
        const EGLint pb_attribs[] = { EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE };
        impl_->shared_surface = eglCreatePbufferSurface(impl_->display, impl_->egl_config, pb_attribs);
        if (impl_->shared_surface == EGL_NO_SURFACE) return false;
    }
    if (impl_->gles_minor > 0) {
        const EGLint ver_attribs[] = {
            EGL_CONTEXT_MAJOR_VERSION_KHR, impl_->gles_major,
            EGL_CONTEXT_MINOR_VERSION_KHR, impl_->gles_minor,
            EGL_NONE
        };
        impl_->shared_context = eglCreateContext(impl_->display, impl_->egl_config, impl_->context, ver_attribs);
    }
    if (impl_->shared_context == EGL_NO_CONTEXT) {
        const EGLint ctx_attribs[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
        impl_->shared_context = eglCreateContext(impl_->display, impl_->egl_config, impl_->context, ctx_attribs);
    }
    return impl_->shared_context != EGL_NO_CONTEXT;
#else
    return false;
#endif
}

bool StormHwGlHost::set_shared_context(void* shared_ctx) {
    if (!impl_) return false;
#ifdef _WIN32
    impl_->external_shared_hglrc = static_cast<HGLRC>(shared_ctx);
    return true;
#elif defined(__ANDROID__)
    impl_->external_shared_context = static_cast<EGLContext>(shared_ctx);
    return true;
#else
    (void)shared_ctx;
    return false;
#endif
}

bool StormHwGlHost::make_shared_current() {
    if (!ready_ || !impl_) return false;
#ifdef _WIN32
    if (!impl_->shared_hglrc && !create_shared_context()) return false;
    return wglMakeCurrent(impl_->hdc, impl_->shared_hglrc) != FALSE;
#elif defined(__ANDROID__)
    if (impl_->shared_context == EGL_NO_CONTEXT && !create_shared_context()) return false;
    return eglMakeCurrent(impl_->display, impl_->shared_surface, impl_->shared_surface, impl_->shared_context) == EGL_TRUE;
#else
    return false;
#endif
}

void* StormHwGlHost::raw_context() const {
    if (!impl_) return nullptr;
#ifdef _WIN32
    return impl_->hglrc;
#elif defined(__ANDROID__)
    return impl_->context;
#else
    return nullptr;
#endif
}

void* StormHwGlHost::raw_shared_context() const {
    if (!impl_) return nullptr;
#ifdef _WIN32
    return impl_->shared_hglrc;
#elif defined(__ANDROID__)
    return impl_->shared_context;
#else
    return nullptr;
#endif
}

bool StormHwGlHost::ensure_fbo(uint32_t width, uint32_t height) {
    if (!ready_ || !impl_) return false;
    width = std::clamp(width, 64u, 4096u);
    height = std::clamp(height, 64u, 4096u);
    if (fbo_ != 0 && fbo_w_ == width && fbo_h_ == height) return true;
    if (!make_current()) return false;

#ifdef _WIN32
    if (fbo_ != 0) {
        impl_->glDeleteFramebuffers(1, &fbo_);
        fbo_ = 0;
    }
    if (color_tex_ != 0) {
        glDeleteTextures(1, &color_tex_);
        color_tex_ = 0;
    }
    if (depth_rbo_ != 0 && impl_->glDeleteRenderbuffers) {
        impl_->glDeleteRenderbuffers(1, &depth_rbo_);
        depth_rbo_ = 0;
    }

    glGenTextures(1, &color_tex_);
    glBindTexture(GL_TEXTURE_2D, color_tex_);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE_C);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE_C);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, static_cast<GLsizei>(width), static_cast<GLsizei>(height),
                 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
    glBindTexture(GL_TEXTURE_2D, 0);

    impl_->glGenFramebuffers(1, &fbo_);
    impl_->glBindFramebuffer(GL_FRAMEBUFFER_EXT_C, fbo_);
    impl_->glFramebufferTexture2D(GL_FRAMEBUFFER_EXT_C, GL_COLOR_ATTACHMENT0_EXT_C, GL_TEXTURE_2D, color_tex_, 0);

    if ((use_depth_ || use_stencil_) && impl_->glGenRenderbuffers && impl_->glBindRenderbuffer &&
        impl_->glRenderbufferStorage && impl_->glFramebufferRenderbuffer) {
        impl_->glGenRenderbuffers(1, &depth_rbo_);
        impl_->glBindRenderbuffer(GL_RENDERBUFFER_EXT_C, depth_rbo_);
        impl_->glRenderbufferStorage(GL_RENDERBUFFER_EXT_C, GL_DEPTH24_STENCIL8_C,
                                     static_cast<GLsizei>(width), static_cast<GLsizei>(height));
        impl_->glFramebufferRenderbuffer(GL_FRAMEBUFFER_EXT_C, GL_DEPTH_STENCIL_ATTACHMENT_C,
                                         GL_RENDERBUFFER_EXT_C, depth_rbo_);
    }

    GLenum st = impl_->glCheckFramebufferStatus(GL_FRAMEBUFFER_EXT_C);
    if (st != GL_FRAMEBUFFER_COMPLETE_EXT_C) {
        impl_->glBindFramebuffer(GL_FRAMEBUFFER_EXT_C, 0);
        return false;
    }
    fbo_w_ = width;
    fbo_h_ = height;
    glViewport(0, 0, static_cast<GLsizei>(width), static_cast<GLsizei>(height));
    return true;

#elif defined(__ANDROID__)
    if (fbo_ != 0) { glDeleteFramebuffers(1, &fbo_); fbo_ = 0; }
    if (color_tex_ != 0) { glDeleteTextures(1, &color_tex_); color_tex_ = 0; }
    if (depth_rbo_ != 0) { glDeleteRenderbuffers(1, &depth_rbo_); depth_rbo_ = 0; }

    glGenTextures(1, &color_tex_);
    glBindTexture(GL_TEXTURE_2D, color_tex_);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, static_cast<GLsizei>(width), static_cast<GLsizei>(height),
                 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
    glBindTexture(GL_TEXTURE_2D, 0);

    glGenFramebuffers(1, &fbo_);
    glBindFramebuffer(GL_FRAMEBUFFER, fbo_);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color_tex_, 0);
    if (use_depth_ || use_stencil_) {
        glGenRenderbuffers(1, &depth_rbo_);
        glBindRenderbuffer(GL_RENDERBUFFER, depth_rbo_);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8,
                              static_cast<GLsizei>(width), static_cast<GLsizei>(height));
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, depth_rbo_);
    }
    if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        return false;
    }
    fbo_w_ = width;
    fbo_h_ = height;
    glViewport(0, 0, static_cast<GLsizei>(width), static_cast<GLsizei>(height));
    return true;
#else
    return false;
#endif
}

void* StormHwGlHost::get_proc_address(const char* sym) const {
    if (!sym || !sym[0]) return nullptr;
#ifdef _WIN32
    PROC p = wglGetProcAddress(sym);
    uintptr_t pv = reinterpret_cast<uintptr_t>(p);
    if (pv == 0 || pv == 1 || pv == 2 || pv == 3 || pv == static_cast<uintptr_t>(-1)) {
        p = (impl_ && impl_->opengl32) ? GetProcAddress(impl_->opengl32, sym) : nullptr;
    }
    return reinterpret_cast<void*>(p);
#elif defined(__ANDROID__)
    return reinterpret_cast<void*>(eglGetProcAddress(sym));
#else
    return nullptr;
#endif
}

bool StormHwGlHost::read_framebuffer_rgba(uint32_t width, uint32_t height, std::vector<uint32_t>& out_rgba, bool flip_y) {
    if (!ready_ || !impl_ || fbo_ == 0 || width == 0 || height == 0) return false;
    if (!make_current()) return false;

    const size_t total = static_cast<size_t>(width) * static_cast<size_t>(height);
    out_rgba.resize(total);

#ifdef _WIN32
    impl_->glBindFramebuffer(GL_READ_FRAMEBUFFER_EXT_C, fbo_);
    glReadBuffer(GL_COLOR_ATTACHMENT0_EXT_C);
    glPixelStorei(GL_PACK_ALIGNMENT, 4);
    glReadPixels(0, 0, static_cast<GLsizei>(width), static_cast<GLsizei>(height),
                 GL_RGBA, GL_UNSIGNED_BYTE, out_rgba.data());
    impl_->glBindFramebuffer(GL_FRAMEBUFFER_EXT_C, fbo_);
#elif defined(__ANDROID__)
    glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo_);
    glReadBuffer(GL_COLOR_ATTACHMENT0);
    glPixelStorei(GL_PACK_ALIGNMENT, 4);
    glReadPixels(0, 0, static_cast<GLsizei>(width), static_cast<GLsizei>(height),
                 GL_RGBA, GL_UNSIGNED_BYTE, out_rgba.data());
    glBindFramebuffer(GL_FRAMEBUFFER, fbo_);
#endif

    if (flip_y && height > 1) {
        if (row_tmp_.size() < width) row_tmp_.resize(width);
        for (uint32_t y = 0; y < height / 2; ++y) {
            uint32_t* top = out_rgba.data() + static_cast<size_t>(y) * width;
            uint32_t* bot = out_rgba.data() + static_cast<size_t>(height - 1 - y) * width;
            std::memcpy(row_tmp_.data(), top, static_cast<size_t>(width) * sizeof(uint32_t));
            std::memcpy(top, bot, static_cast<size_t>(width) * sizeof(uint32_t));
            std::memcpy(bot, row_tmp_.data(), static_cast<size_t>(width) * sizeof(uint32_t));
        }
    }
    return true;
}

void StormHwGlHost::destroy() {
    if (!impl_) {
        ready_ = false;
        fbo_ = 0;
        color_tex_ = 0;
        depth_rbo_ = 0;
        fbo_w_ = 0;
        fbo_h_ = 0;
        return;
    }

#ifdef _WIN32
    if (impl_->hdc && impl_->hglrc) {
        if (impl_->shared_hglrc) {
            wglDeleteContext(impl_->shared_hglrc);
            impl_->shared_hglrc = nullptr;
        }
        wglMakeCurrent(impl_->hdc, impl_->hglrc);
        if (fbo_ != 0 && impl_->glDeleteFramebuffers) impl_->glDeleteFramebuffers(1, &fbo_);
        if (color_tex_ != 0) glDeleteTextures(1, &color_tex_);
        if (depth_rbo_ != 0 && impl_->glDeleteRenderbuffers) impl_->glDeleteRenderbuffers(1, &depth_rbo_);
        wglMakeCurrent(nullptr, nullptr);
        wglDeleteContext(impl_->hglrc);
    }
    if (impl_->hwnd && impl_->hdc) ReleaseDC(impl_->hwnd, impl_->hdc);
    if (impl_->hwnd) DestroyWindow(impl_->hwnd);
    if (impl_->opengl32) FreeLibrary(impl_->opengl32);
#elif defined(__ANDROID__)
    if (impl_->display != EGL_NO_DISPLAY) {
        if (impl_->surface != EGL_NO_SURFACE && impl_->context != EGL_NO_CONTEXT) {
            eglMakeCurrent(impl_->display, impl_->surface, impl_->surface, impl_->context);
            if (fbo_ != 0) glDeleteFramebuffers(1, &fbo_);
            if (color_tex_ != 0) glDeleteTextures(1, &color_tex_);
            if (depth_rbo_ != 0) glDeleteRenderbuffers(1, &depth_rbo_);
        }
        eglMakeCurrent(impl_->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (impl_->shared_context != EGL_NO_CONTEXT) eglDestroyContext(impl_->display, impl_->shared_context);
        if (impl_->shared_surface != EGL_NO_SURFACE) eglDestroySurface(impl_->display, impl_->shared_surface);
        if (impl_->context != EGL_NO_CONTEXT) eglDestroyContext(impl_->display, impl_->context);
        if (impl_->surface != EGL_NO_SURFACE) eglDestroySurface(impl_->display, impl_->surface);
        // Never call eglTerminate(EGL_DEFAULT_DISPLAY) on Android: it tears down the process-wide EGL display used by GLSurfaceView/HWUI.
    }
#endif

    delete impl_;
    impl_ = nullptr;
    ready_ = false;
    fbo_ = 0;
    color_tex_ = 0;
    depth_rbo_ = 0;
    fbo_w_ = 0;
    fbo_h_ = 0;
}

} // namespace storm
