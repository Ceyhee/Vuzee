package com.newtube.mobile.player;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.util.Log;
import android.view.Surface;

import androidx.annotation.Nullable;
import androidx.media3.decoder.VideoDecoderOutputBuffer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Renders planar YUV420 {@link VideoDecoderOutputBuffer} frames onto any Android {@link Surface}
 * ({@code TextureView} or {@code SurfaceView}) via OpenGL ES 2.0, with an automatic software
 * {@link Canvas} fallback if EGL cannot attach to the surface.
 *
 * <p>Replaces libgav1's native {@code gav1RenderFrame} ({@code ANativeWindow_setBuffersGeometry}
 * with {@code HAL_PIXEL_FORMAT_YV12} + {@code ANativeWindow_lock}), which fails with
 * {@code ANativeWindow error} on many Android 11-15 {@code TextureView} / Gralloc4 surfaces and
 * rejects 10-bit AV1 output.</p>
 */
final class EglYuvSurfaceRenderer {
    private static final String TAG = "EglYuvSurfaceRenderer";

    private static final String VERTEX_SHADER =
            "attribute vec4 aPos;\n"
                    + "attribute vec2 aTex;\n"
                    + "varying vec2 vTex;\n"
                    + "void main() {\n"
                    + "  gl_Position = aPos;\n"
                    + "  vTex = aTex;\n"
                    + "}\n";

    private static final String FRAGMENT_SHADER_8BIT =
            "precision mediump float;\n"
                    + "varying vec2 vTex;\n"
                    + "uniform sampler2D uTexY;\n"
                    + "uniform sampler2D uTexU;\n"
                    + "uniform sampler2D uTexV;\n"
                    + "uniform vec3 uScaleX;\n"
                    + "uniform mat3 uColorConversion;\n"
                    + "void main() {\n"
                    + "  vec3 yuv;\n"
                    + "  yuv.x = texture2D(uTexY, vec2(vTex.x * uScaleX.x, vTex.y)).r - 0.0625;\n"
                    + "  yuv.y = texture2D(uTexU, vec2(vTex.x * uScaleX.y, vTex.y)).r - 0.5;\n"
                    + "  yuv.z = texture2D(uTexV, vec2(vTex.x * uScaleX.z, vTex.y)).r - 0.5;\n"
                    + "  gl_FragColor = vec4(clamp(uColorConversion * yuv, 0.0, 1.0), 1.0);\n"
                    + "}\n";

    // Column-major 3x3 limited-range YUV -> RGB matrices matching Media3's VideoDecoderGLSurfaceView.
    private static final float[] COLOR_CONVERSION_601 = {
            1.164f, 1.164f, 1.164f,
            0.0f, -0.392f, 2.017f,
            1.596f, -0.813f, 0.0f,
    };
    private static final float[] COLOR_CONVERSION_709 = {
            1.164f, 1.164f, 1.164f,
            0.0f, -0.213f, 2.112f,
            1.793f, -0.533f, 0.0f,
    };
    private static final float[] COLOR_CONVERSION_2020 = {
            1.168f, 1.168f, 1.168f,
            0.0f, -0.188f, 2.148f,
            1.683f, -0.652f, 0.0f,
    };

    private static final float[] QUAD_POS = {
            -1f, 1f,
            -1f, -1f,
            1f, 1f,
            1f, -1f,
    };
    private static final float[] QUAD_TEX = {
            0f, 0f,
            0f, 1f,
            1f, 0f,
            1f, 1f,
    };

    private final FloatBuffer mPosBuffer;
    private final FloatBuffer mTexBuffer;

    private EGLDisplay mDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext mContext = EGL14.EGL_NO_CONTEXT;
    private EGLConfig mConfig;
    private EGLSurface mEglSurface = EGL14.EGL_NO_SURFACE;
    @Nullable
    private Surface mBoundSurface;

    private int mProgram;
    private int mPosLoc = -1;
    private int mTexLoc = -1;
    private int mScaleXLoc = -1;
    private int mColorConvLoc = -1;
    private final int[] mTextures = new int[3];
    private final int[] mTexWidths = new int[3];
    private final int[] mTexHeights = new int[3];
    private final int[] mSurfaceDims = new int[2];

    private boolean mEglDisabled;
    @Nullable
    private Bitmap mCanvasBitmap;
    @Nullable
    private int[] mCanvasPixels;

    EglYuvSurfaceRenderer() {
        mPosBuffer = ByteBuffer.allocateDirect(QUAD_POS.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        mPosBuffer.put(QUAD_POS).position(0);
        mTexBuffer = ByteBuffer.allocateDirect(QUAD_TEX.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        mTexBuffer.put(QUAD_TEX).position(0);
    }

    /**
     * Draws one decoded YUV frame to {@code surface}. Returns {@code false} only when the surface
     * is currently invalid or detached (transient during surface swaps), never throwing on benign
     * window-transition states.
     */
    boolean render(VideoDecoderOutputBuffer buffer, @Nullable Surface surface) {
        if (surface == null || !surface.isValid()) {
            return false;
        }
        ByteBuffer[] planes = buffer.yuvPlanes;
        int[] strides = buffer.yuvStrides;
        int width = buffer.width;
        int height = buffer.height;
        if (planes == null || strides == null || planes.length < 3 || strides.length < 3
                || planes[0] == null || planes[1] == null || planes[2] == null
                || width <= 0 || height <= 0) {
            return false;
        }

        if (!mEglDisabled) {
            if (renderWithEgl(buffer, surface, planes, strides, width, height)) {
                return true;
            }
            // If EGL failed on a valid surface, tear down EGL and try software Canvas rendering.
            releaseEgl();
            mEglDisabled = true;
            Log.w(TAG, "Falling back from EGL YUV renderer to software Canvas renderer");
        }
        return renderWithCanvas(surface, planes, strides, width, height, buffer.colorspace);
    }

    /** Releases the window surface when the player detaches or switches outputs. */
    void detachSurface() {
        destroyWindowSurface();
        mBoundSurface = null;
        mEglDisabled = false;
    }

    /** Releases all EGL, GL, and Canvas resources. */
    void release() {
        releaseEgl();
        if (mCanvasBitmap != null) {
            mCanvasBitmap.recycle();
            mCanvasBitmap = null;
        }
        mCanvasPixels = null;
        mBoundSurface = null;
        mEglDisabled = false;
    }

    private boolean renderWithEgl(VideoDecoderOutputBuffer buffer, Surface surface,
                                  ByteBuffer[] planes, int[] strides, int width, int height) {
        try {
            if (!ensureEglForSurface(surface)) {
                return false;
            }
            if (!EGL14.eglMakeCurrent(mDisplay, mEglSurface, mEglSurface, mContext)) {
                int err = EGL14.eglGetError();
                Log.w(TAG, "eglMakeCurrent failed: 0x" + Integer.toHexString(err));
                // Recreate EGL context/surface once on transient context loss.
                releaseEgl();
                if (!ensureEglForSurface(surface)
                        || !EGL14.eglMakeCurrent(mDisplay, mEglSurface, mEglSurface, mContext)) {
                    return false;
                }
            }

            EGL14.eglQuerySurface(mDisplay, mEglSurface, EGL14.EGL_WIDTH, mSurfaceDims, 0);
            EGL14.eglQuerySurface(mDisplay, mEglSurface, EGL14.EGL_HEIGHT, mSurfaceDims, 1);
            int surfW = mSurfaceDims[0] > 0 ? mSurfaceDims[0] : width;
            int surfH = mSurfaceDims[1] > 0 ? mSurfaceDims[1] : height;
            GLES20.glViewport(0, 0, surfW, surfH);

            GLES20.glUseProgram(mProgram);
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);

            int uvW = (width + 1) / 2;
            int uvH = (height + 1) / 2;
            int[] planeWidths = {width, uvW, uvW};
            int[] planeHeights = {height, uvH, uvH};
            float[] scaleX = new float[3];

            for (int i = 0; i < 3; i++) {
                int stride = strides[i];
                int pw = planeWidths[i];
                int ph = planeHeights[i];
                if (stride < pw || ph <= 0) {
                    return false;
                }
                ByteBuffer plane = planes[i].duplicate();
                if (plane.remaining() < stride * ph) {
                    return false;
                }
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + i);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mTextures[i]);
                if (mTexWidths[i] != stride || mTexHeights[i] != ph) {
                    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE,
                            stride, ph, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, plane);
                    mTexWidths[i] = stride;
                    mTexHeights[i] = ph;
                } else {
                    GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0,
                            stride, ph, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, plane);
                }
                scaleX[i] = stride == pw ? 1.0f : (pw - 0.5f) / (float) stride;
            }

            GLES20.glUniform3f(mScaleXLoc, scaleX[0], scaleX[1], scaleX[2]);
            GLES20.glUniformMatrix3fv(mColorConvLoc, 1, false, colorMatrixFor(buffer.colorspace), 0);

            GLES20.glEnableVertexAttribArray(mPosLoc);
            GLES20.glVertexAttribPointer(mPosLoc, 2, GLES20.GL_FLOAT, false, 0, mPosBuffer);
            GLES20.glEnableVertexAttribArray(mTexLoc);
            GLES20.glVertexAttribPointer(mTexLoc, 2, GLES20.GL_FLOAT, false, 0, mTexBuffer);

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

            boolean swapped = EGL14.eglSwapBuffers(mDisplay, mEglSurface);
            if (!swapped) {
                int err = EGL14.eglGetError();
                Log.w(TAG, "eglSwapBuffers failed: 0x" + Integer.toHexString(err));
                destroyWindowSurface();
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "EGL render threw", e);
            return false;
        }
    }

    private boolean ensureEglForSurface(Surface surface) {
        if (mDisplay == EGL14.EGL_NO_DISPLAY) {
            mDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (mDisplay == EGL14.EGL_NO_DISPLAY) {
                return false;
            }
            int[] version = new int[2];
            if (!EGL14.eglInitialize(mDisplay, version, 0, version, 1)) {
                mDisplay = EGL14.EGL_NO_DISPLAY;
                return false;
            }
            int[] attribList = {
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(mDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
                    || numConfigs[0] <= 0) {
                return false;
            }
            mConfig = configs[0];
            int[] ctxAttribs = {
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
            };
            mContext = EGL14.eglCreateContext(mDisplay, mConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0);
            if (mContext == EGL14.EGL_NO_CONTEXT) {
                return false;
            }
        }

        if (mBoundSurface != surface || mEglSurface == EGL14.EGL_NO_SURFACE) {
            destroyWindowSurface();
            int[] surfAttribs = {EGL14.EGL_NONE};
            mEglSurface = EGL14.eglCreateWindowSurface(mDisplay, mConfig, surface, surfAttribs, 0);
            if (mEglSurface == EGL14.EGL_NO_SURFACE) {
                int err = EGL14.eglGetError();
                Log.w(TAG, "eglCreateWindowSurface failed: 0x" + Integer.toHexString(err));
                return false;
            }
            mBoundSurface = surface;
            if (!EGL14.eglMakeCurrent(mDisplay, mEglSurface, mEglSurface, mContext)) {
                destroyWindowSurface();
                return false;
            }
            if (mProgram == 0 && !initGlProgram()) {
                return false;
            }
        }
        return true;
    }

    private boolean initGlProgram() {
        int vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_8BIT);
        if (vs == 0 || fs == 0) {
            return false;
        }
        mProgram = GLES20.glCreateProgram();
        GLES20.glAttachShader(mProgram, vs);
        GLES20.glAttachShader(mProgram, fs);
        GLES20.glLinkProgram(mProgram);
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(mProgram, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] != GLES20.GL_TRUE) {
            Log.e(TAG, "Program link failed: " + GLES20.glGetProgramInfoLog(mProgram));
            GLES20.glDeleteProgram(mProgram);
            mProgram = 0;
            return false;
        }
        GLES20.glUseProgram(mProgram);
        mPosLoc = GLES20.glGetAttribLocation(mProgram, "aPos");
        mTexLoc = GLES20.glGetAttribLocation(mProgram, "aTex");
        mScaleXLoc = GLES20.glGetUniformLocation(mProgram, "uScaleX");
        mColorConvLoc = GLES20.glGetUniformLocation(mProgram, "uColorConversion");

        GLES20.glGenTextures(3, mTextures, 0);
        String[] samplers = {"uTexY", "uTexU", "uTexV"};
        for (int i = 0; i < 3; i++) {
            GLES20.glUniform1i(GLES20.glGetUniformLocation(mProgram, samplers[i]), i);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + i);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mTextures[i]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            mTexWidths[i] = 0;
            mTexHeights[i] = 0;
        }
        return true;
    }

    private static int compileShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile failed: " + GLES20.glGetShaderInfoLog(shader));
            GLES20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }

    private static float[] colorMatrixFor(int colorspace) {
        switch (colorspace) {
            case VideoDecoderOutputBuffer.COLORSPACE_BT601:
                return COLOR_CONVERSION_601;
            case VideoDecoderOutputBuffer.COLORSPACE_BT2020:
                return COLOR_CONVERSION_2020;
            case VideoDecoderOutputBuffer.COLORSPACE_BT709:
            default:
                return COLOR_CONVERSION_709;
        }
    }

    private void destroyWindowSurface() {
        if (mDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(mDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (mEglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(mDisplay, mEglSurface);
                mEglSurface = EGL14.EGL_NO_SURFACE;
            }
        }
    }

    private void releaseEgl() {
        if (mDisplay != EGL14.EGL_NO_DISPLAY) {
            if (mContext != EGL14.EGL_NO_CONTEXT && mEglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(mDisplay, mEglSurface, mEglSurface, mContext);
                if (mTextures[0] != 0) {
                    GLES20.glDeleteTextures(3, mTextures, 0);
                    mTextures[0] = mTextures[1] = mTextures[2] = 0;
                }
                if (mProgram != 0) {
                    GLES20.glDeleteProgram(mProgram);
                    mProgram = 0;
                }
            }
            destroyWindowSurface();
            if (mContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(mDisplay, mContext);
                mContext = EGL14.EGL_NO_CONTEXT;
            }
            EGL14.eglTerminate(mDisplay);
            mDisplay = EGL14.EGL_NO_DISPLAY;
        }
        mConfig = null;
        mProgram = 0;
        mTexWidths[0] = mTexWidths[1] = mTexWidths[2] = 0;
        mTexHeights[0] = mTexHeights[1] = mTexHeights[2] = 0;
    }

    /** Software fallback if EGL cannot bind to a surface. */
    private boolean renderWithCanvas(Surface surface, ByteBuffer[] planes, int[] strides,
                                     int width, int height, int colorspace) {
        try {
            if (mCanvasBitmap == null || mCanvasBitmap.getWidth() != width || mCanvasBitmap.getHeight() != height) {
                if (mCanvasBitmap != null) {
                    mCanvasBitmap.recycle();
                }
                mCanvasBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                mCanvasPixels = new int[width * height];
            }
            ByteBuffer yBuf = planes[0].duplicate();
            ByteBuffer uBuf = planes[1].duplicate();
            ByteBuffer vBuf = planes[2].duplicate();
            int yPos = yBuf.position();
            int uPos = uBuf.position();
            int vPos = vBuf.position();
            int yStride = strides[0];
            int uStride = strides[1];
            int vStride = strides[2];
            int[] pixels = mCanvasPixels;
            boolean bt601 = colorspace == VideoDecoderOutputBuffer.COLORSPACE_BT601;

            for (int row = 0; row < height; row++) {
                int yRow = yPos + row * yStride;
                int uvRow = row >> 1;
                int uRow = uPos + uvRow * uStride;
                int vRow = vPos + uvRow * vStride;
                int outRow = row * width;
                for (int col = 0; col < width; col++) {
                    int y = (yBuf.get(yRow + col) & 0xFF) - 16;
                    if (y < 0) y = 0;
                    int uvCol = col >> 1;
                    int u = (uBuf.get(uRow + uvCol) & 0xFF) - 128;
                    int v = (vBuf.get(vRow + uvCol) & 0xFF) - 128;
                    int y1192 = 1192 * y;
                    int r = bt601 ? (y1192 + 1634 * v) : (y1192 + 1836 * v);
                    int g = bt601 ? (y1192 - 833 * v - 400 * u) : (y1192 - 546 * v - 218 * u);
                    int b = bt601 ? (y1192 + 2066 * u) : (y1192 + 2163 * u);
                    r = r < 0 ? 0 : (r > 262143 ? 255 : (r >> 10));
                    g = g < 0 ? 0 : (g > 262143 ? 255 : (g >> 10));
                    b = b < 0 ? 0 : (b > 262143 ? 255 : (b >> 10));
                    pixels[outRow + col] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
            mCanvasBitmap.setPixels(pixels, 0, width, 0, 0, width, height);
            Canvas canvas = surface.lockCanvas(null);
            if (canvas == null) {
                return false;
            }
            try {
                canvas.drawBitmap(mCanvasBitmap, null, new Rect(0, 0, canvas.getWidth(), canvas.getHeight()), null);
            } finally {
                surface.unlockCanvasAndPost(canvas);
            }
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Canvas fallback render failed", e);
            return false;
        }
    }
}
