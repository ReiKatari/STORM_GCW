package com.stormgcw.emulator.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import ru.stormgames.gcw.NativeCore
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale

internal object OffscreenGlesPreviewEngine {
    private val renderLock = Any()

    private val nativeSlangPreviewMethod by lazy {
        runCatching {
            NativeCore::class.java.getDeclaredMethod(
                "nativeRenderSlangPresetPreview",
                IntArray::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
                IntArray::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            )
        }.getOrNull()
    }

    private val nativeReleasePreviewMethod by lazy {
        runCatching {
            NativeCore::class.java.getDeclaredMethod("nativeReleaseSlangPreviewer")
        }.getOrNull()
    }

    private const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    private const val FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform sampler2D uTex;
uniform vec2 uSrcSize;
uniform vec2 uDstSize;
uniform int uMode;
uniform int uCcMode;
uniform float uCurvature;
uniform float uScanStrength;
uniform float uSharpness;

vec3 applyColorCorrection(vec3 c, int cc) {
    if (cc == 1) {
        return pow(clamp(c, 0.0, 1.0), vec3(1.12));
    } else if (cc == 2) {
        return clamp(mix(vec3(dot(c, vec3(0.299, 0.587, 0.114))), c, 1.08), 0.0, 1.0);
    } else if (cc == 3) {
        return clamp(mix(vec3(dot(c, vec3(0.299, 0.587, 0.114))), c, 1.22) * 1.04, 0.0, 1.0);
    } else if (cc == 4 || cc == 5) {
        return clamp((c - 0.5) * 0.86 + 0.5, 0.0, 1.0);
    } else if (cc == 6) {
        return pow(clamp(c, 0.0, 1.0), vec3(1.06));
    } else if (cc == 7) {
        vec3 ntsc = vec3(
            c.r * 1.06 - c.g * 0.03 - c.b * 0.02,
            c.r * 0.02 + c.g * 0.99 - c.b * 0.01,
            c.r * 0.01 + c.g * 0.04 + c.b * 0.96
        );
        return clamp(pow(max(ntsc, 0.0), vec3(1.08)), 0.0, 1.0);
    }
    return c;
}

vec2 sharpUv(vec2 uv, vec2 texSize, float sharp) {
    vec2 texel = uv * texSize;
    vec2 f = fract(texel);
    vec2 i = floor(texel);
    vec2 edge = clamp((f - 0.5) * sharp + 0.5, 0.0, 1.0);
    return (i + edge) / texSize;
}

vec3 sampleXbrzLite(vec2 uv, vec2 px) {
    vec3 c = texture(uTex, uv).rgb;
    vec3 n = texture(uTex, uv + vec2(0.0, -px.y)).rgb;
    vec3 s = texture(uTex, uv + vec2(0.0,  px.y)).rgb;
    vec3 w = texture(uTex, uv + vec2(-px.x, 0.0)).rgb;
    vec3 e = texture(uTex, uv + vec2( px.x, 0.0)).rgb;
    vec3 avg = (n + s + w + e) * 0.25;
    float edge = length(c - avg);
    return mix(mix(c, avg, 0.35), c, smoothstep(0.06, 0.28, edge));
}

vec3 sampleRcas(vec2 uv, vec2 px, float amount) {
    vec3 c = texture(uTex, uv).rgb;
    vec3 n = texture(uTex, uv + vec2(0.0, -px.y)).rgb;
    vec3 s = texture(uTex, uv + vec2(0.0,  px.y)).rgb;
    vec3 w = texture(uTex, uv + vec2(-px.x, 0.0)).rgb;
    vec3 e = texture(uTex, uv + vec2( px.x, 0.0)).rgb;
    vec3 mn = min(c, min(min(n, s), min(w, e)));
    vec3 mx = max(c, max(max(n, s), max(w, e)));
    vec3 blur = (n + s + w + e) * 0.25;
    vec3 sharp = c + (c - blur) * amount;
    return clamp(sharp, mn * 0.92, mx * 1.06);
}

void main() {
    vec2 uv = vUv;
    vec2 px = 1.0 / max(uSrcSize, vec2(1.0));
    if (uCurvature > 0.001) {
        vec2 centered = uv * 2.0 - 1.0;
        vec2 offset = centered.yx * uCurvature;
        centered += centered * offset * offset;
        uv = centered * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
            fragColor = vec4(0.02, 0.02, 0.03, 1.0);
            return;
        }
    }

    vec3 col;
    if (uMode == 0) {
        vec2 nearUv = (floor(uv * uSrcSize) + 0.5) / uSrcSize;
        col = texture(uTex, nearUv).rgb;
    } else if (uMode == 1) {
        col = texture(uTex, uv).rgb;
    } else if (uMode == 2) {
        vec2 cell = fract(uv * uSrcSize);
        col = texture(uTex, sharpUv(uv, uSrcSize, 3.0)).rgb;
        float gx = smoothstep(0.0, 0.14, cell.x) * smoothstep(1.0, 0.86, cell.x);
        float gy = smoothstep(0.0, 0.14, cell.y) * smoothstep(1.0, 0.86, cell.y);
        col *= mix(0.76, 1.05, gx * gy);
    } else if (uMode == 3) {
        vec2 cell = fract(uv * uSrcSize);
        col = texture(uTex, sharpUv(uv, uSrcSize, 3.5)).rgb;
        float subX = cell.x * 3.0;
        vec3 mask = vec3(
            smoothstep(0.0, 0.25, subX) * (1.0 - smoothstep(0.9, 1.25, subX)),
            smoothstep(0.85, 1.15, subX) * (1.0 - smoothstep(1.9, 2.25, subX)),
            smoothstep(1.85, 2.15, subX)
        );
        col *= mix(vec3(0.78), vec3(1.14), mask);
        col *= mix(0.84, 1.04, smoothstep(0.0, 0.18, cell.y) * smoothstep(1.0, 0.82, cell.y));
    } else if (uMode == 4) {
        col = sampleXbrzLite(uv, px);
    } else if (uMode == 5) {
        vec2 su = sharpUv(uv, uSrcSize, 2.4);
        col = texture(uTex, su).rgb;
        float scan = sin(uv.y * uSrcSize.y * 3.14159265);
        float beam = mix(1.0 - uScanStrength, 1.08, scan * scan);
        float slot = mod(floor(gl_FragCoord.x), 3.0);
        vec3 mask = slot < 0.5 ? vec3(1.05, 0.94, 0.96) : (slot < 1.5 ? vec3(0.95, 1.05, 0.95) : vec3(0.96, 0.94, 1.05));
        col *= beam * mask;
    } else if (uMode == 6) {
        col = texture(uTex, sharpUv(uv, uSrcSize, 3.2)).rgb;
    } else if (uMode == 7) {
        col = sampleRcas(sharpUv(uv, uSrcSize, 2.6), px, 0.72 * uSharpness);
    } else {
        col = sampleRcas(sharpUv(uv, uSrcSize, 3.0), px, 1.12 * uSharpness);
    }

    col = applyColorCorrection(col, uCcMode);
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    fun tryNativeSlangPreview(
        srcPx: IntArray,
        nw: Int,
        nh: Int,
        playablePath: String,
        outPx: IntArray,
        dw: Int,
        dh: Int,
        ccMode: Int,
    ): Boolean {
        val m = nativeSlangPreviewMethod ?: return false
        return runCatching {
            (m.invoke(null, srcPx, nw, nh, playablePath, outPx, dw, dh, ccMode) as? Boolean) == true
        }.getOrDefault(false)
    }

    fun releaseNativePreviewer() {
        val m = nativeReleasePreviewMethod ?: return
        runCatching { m.invoke(null) }
    }

    fun renderOffscreenGpu(
        @Suppress("UNUSED_PARAMETER") context: Context,
        source: Bitmap,
        dstW: Int,
        dstH: Int,
        effectiveMode: Int,
        ccMode: Int,
        slangpPath: String,
    ): Bitmap? = synchronized(renderLock) {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                return null
            }
            val cfg = configs[0] ?: return null
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return null

            val surfAttribs = intArrayOf(EGL14.EGL_WIDTH, dstW, EGL14.EGL_HEIGHT, dstH, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, cfg, surfAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) return null
            if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) return null

            val program = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            if (program == 0) return null

            val texIds = IntArray(1)
            GLES30.glGenTextures(1, texIds, 0)
            val texId = texIds[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            val minMag = if (effectiveMode == NativeCore.FILTER_NEAREST) GLES30.GL_NEAREST else GLES30.GL_LINEAR
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, minMag)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, minMag)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_BASE_LEVEL, 0)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAX_LEVEL, 0)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, source, 0)

            val presetHints = parseSlangpHints(slangpPath)
            GLES30.glViewport(0, 0, dstW, dstH)
            GLES30.glUseProgram(program)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTex"), 0)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uSrcSize"), source.width.toFloat(), source.height.toFloat())
            GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uDstSize"), dstW.toFloat(), dstH.toFloat())
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uMode"), effectiveMode)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uCcMode"), ccMode)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uCurvature"), presetHints.curvature)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uScanStrength"), presetHints.scanStrength)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uSharpness"), presetHints.sharpness)

            val quad: FloatBuffer = ByteBuffer.allocateDirect(4 * 4 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(
                    floatArrayOf(
                        -1f, -1f, 0f, 0f,
                        1f, -1f, 1f, 0f,
                        -1f, 1f, 0f, 1f,
                        1f, 1f, 1f, 1f,
                    ),
                )
            quad.position(0)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quad)
            quad.position(2)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quad)

            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glFinish()

            val pixelBuf = ByteBuffer.allocateDirect(dstW * dstH * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, dstW, dstH, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuf)
            pixelBuf.rewind()

            GLES30.glDeleteTextures(1, texIds, 0)
            GLES30.glDeleteProgram(program)

            val outBmp = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
            outBmp.copyPixelsFromBuffer(pixelBuf)
            outBmp
        } catch (_: Throwable) {
            null
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            }
        }
    }

    private data class SlangPresetHints(
        val curvature: Float = 0f,
        val scanStrength: Float = 0.28f,
        val sharpness: Float = 1.0f,
    )

    private val slangpHintsCache = java.util.concurrent.ConcurrentHashMap<String, SlangPresetHints>()

    // Executed on the offscreen GL worker thread (never on the UI thread; use Dispatchers.IO for callers).
    private fun parseSlangpHints(slangpPath: String): SlangPresetHints {
        if (slangpPath.isBlank()) return SlangPresetHints()
        slangpHintsCache[slangpPath]?.let { return it }
        val lower = slangpPath.lowercase(Locale.ROOT)
        val raw = runCatching { File(slangpPath).takeIf { it.isFile && it.length() < 65536 }?.readText() }.getOrNull().orEmpty()
        val hasCurvature = lower.contains("geom") || lower.contains("curved") || raw.contains("warpX", ignoreCase = true)
        val scan = when {
            lower.contains("lottes") || lower.contains("guest") -> 0.36f
            lower.contains("crt") || lower.contains("scanline") || lower.contains("zfast") -> 0.30f
            else -> 0.24f
        }
        val sharp = if (lower.contains("cas") || lower.contains("sharp") || lower.contains("fsr")) 1.15f else 1.0f
        val parsed = SlangPresetHints(
            curvature = if (hasCurvature) 0.14f else 0f,
            scanStrength = scan,
            sharpness = sharp,
        )
        slangpHintsCache[slangpPath] = parsed
        return parsed
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        if (id == 0) return 0
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        val status = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES30.glDeleteShader(id)
            return 0
        }
        return id
    }

    private fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return 0
        }
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            GLES30.glDeleteProgram(prog)
            return 0
        }
        return prog
    }
}
