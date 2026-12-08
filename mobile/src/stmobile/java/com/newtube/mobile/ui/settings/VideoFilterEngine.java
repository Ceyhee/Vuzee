package com.newtube.mobile.ui.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.view.TextureView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

/**
 * Full real-time GPU Video Filter Engine for MeeTube's TextureView.
 * Supports true 3x3 Unsharp-Mask Sharpen, Clarity (wide local detail), Brightness, Contrast,
 * Saturation, Vibrance, Warmth/Eye-Care, Tint, Gamma, Hue Shift, Vignette, Grayscale, and Invert.
 * Uses Android 13+ AGSL RuntimeShader for full spatial sharpening + color grading at 60fps,
 * with automatic ColorMatrix RenderEffect fallback on Android 12 (API 31-32).
 */
public final class VideoFilterEngine {
    private static final String PREFS = "vuzee_video_filter";

    private static final String K_ENABLED = "enabled";
    private static final String K_PRESET = "preset";
    private static final String K_SHARPEN = "sharpen";         // 0..100
    private static final String K_CLARITY = "clarity";         // 0..100
    private static final String K_BRIGHTNESS = "brightness";   // -50..50
    private static final String K_CONTRAST = "contrast";       // -50..80
    private static final String K_SATURATION = "saturation";   // -100..100
    private static final String K_VIBRANCE = "vibrance";       // -100..100
    private static final String K_WARMTH = "warmth";           // -50..50
    private static final String K_TINT = "tint";               // -50..50
    private static final String K_GAMMA = "gamma";             // 50..180 (100 = 1.0)
    private static final String K_HUE = "hue";                 // -180..180
    private static final String K_VIGNETTE = "vignette";       // 0..100
    private static final String K_GRAYSCALE = "grayscale";
    private static final String K_INVERT = "invert";

    public static final String PRESET_NORMAL = "Normal";
    public static final String PRESET_SHARP = "Ultra Sharp";
    public static final String PRESET_VIVID = "Vivid HDR";
    public static final String PRESET_ANIME = "Anime Crisp";
    public static final String PRESET_CINEMA = "Cinema";
    public static final String PRESET_NIGHT = "Night Eye-Care";
    public static final String PRESET_COOL = "Cool Studio";
    public static final String PRESET_BW = "B&W Film";
    public static final String PRESET_INVERT = "Invert";
    public static final String PRESET_CUSTOM = "Custom";

    public static final String[] PRESETS = {
            PRESET_NORMAL,
            PRESET_SHARP,
            PRESET_VIVID,
            PRESET_ANIME,
            PRESET_CINEMA,
            PRESET_NIGHT,
            PRESET_COOL,
            PRESET_BW,
            PRESET_INVERT
    };

    public static final class State {
        public boolean enabled;
        public String preset = PRESET_NORMAL;
        public int sharpen;     // 0..100
        public int clarity;     // 0..100
        public int brightness;  // -50..50
        public int contrast;    // -50..80
        public int saturation;  // -100..100
        public int vibrance;    // -100..100
        public int warmth;      // -50..50
        public int tint;        // -50..50
        public int gamma = 100; // 50..180
        public int hue;         // -180..180
        public int vignette;    // 0..100
        public boolean grayscale;
        public boolean invert;

        public boolean hasEffect() {
            return enabled && (sharpen != 0 || clarity != 0 || brightness != 0 || contrast != 0
                    || saturation != 0 || vibrance != 0 || warmth != 0 || tint != 0
                    || gamma != 100 || hue != 0 || vignette != 0 || grayscale || invert);
        }
    }

    @Nullable
    private static volatile Runnable sLiveListener;

    private VideoFilterEngine() {
    }

    public static void setLiveListener(@Nullable Runnable listener) {
        sLiveListener = listener;
    }

    private static void notifyLive() {
        Runnable r = sLiveListener;
        if (r != null) {
            r.run();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @NonNull
    public static State load(Context context) {
        SharedPreferences p = prefs(context);
        State s = new State();
        s.enabled = p.getBoolean(K_ENABLED, false);
        s.preset = p.getString(K_PRESET, PRESET_NORMAL);
        s.sharpen = p.getInt(K_SHARPEN, 0);
        s.clarity = p.getInt(K_CLARITY, 0);
        s.brightness = p.getInt(K_BRIGHTNESS, 0);
        s.contrast = p.getInt(K_CONTRAST, 0);
        s.saturation = p.getInt(K_SATURATION, 0);
        s.vibrance = p.getInt(K_VIBRANCE, 0);
        s.warmth = p.getInt(K_WARMTH, 0);
        s.tint = p.getInt(K_TINT, 0);
        s.gamma = p.getInt(K_GAMMA, 100);
        s.hue = p.getInt(K_HUE, 0);
        s.vignette = p.getInt(K_VIGNETTE, 0);
        s.grayscale = p.getBoolean(K_GRAYSCALE, false);
        s.invert = p.getBoolean(K_INVERT, false);
        return s;
    }

    public static void save(Context context, State s) {
        prefs(context).edit()
                .putBoolean(K_ENABLED, s.enabled)
                .putString(K_PRESET, s.preset)
                .putInt(K_SHARPEN, s.sharpen)
                .putInt(K_CLARITY, s.clarity)
                .putInt(K_BRIGHTNESS, s.brightness)
                .putInt(K_CONTRAST, s.contrast)
                .putInt(K_SATURATION, s.saturation)
                .putInt(K_VIBRANCE, s.vibrance)
                .putInt(K_WARMTH, s.warmth)
                .putInt(K_TINT, s.tint)
                .putInt(K_GAMMA, s.gamma)
                .putInt(K_HUE, s.hue)
                .putInt(K_VIGNETTE, s.vignette)
                .putBoolean(K_GRAYSCALE, s.grayscale)
                .putBoolean(K_INVERT, s.invert)
                .apply();
        notifyLive();
    }

    public static State presetState(String preset) {
        State s = new State();
        s.preset = preset;
        s.enabled = !PRESET_NORMAL.equals(preset);
        switch (preset) {
            case PRESET_SHARP:
                s.sharpen = 65;
                s.clarity = 28;
                s.contrast = 10;
                s.vibrance = 12;
                break;
            case PRESET_VIVID:
                s.sharpen = 32;
                s.clarity = 18;
                s.contrast = 24;
                s.saturation = 26;
                s.vibrance = 25;
                s.gamma = 106;
                break;
            case PRESET_ANIME:
                s.sharpen = 75;
                s.clarity = 24;
                s.contrast = 16;
                s.saturation = 24;
                s.vibrance = 20;
                break;
            case PRESET_CINEMA:
                s.sharpen = 18;
                s.contrast = 26;
                s.saturation = -10;
                s.warmth = 14;
                s.gamma = 94;
                s.vignette = 28;
                break;
            case PRESET_NIGHT:
                s.brightness = -10;
                s.contrast = -4;
                s.saturation = -12;
                s.warmth = 44;
                break;
            case PRESET_COOL:
                s.sharpen = 22;
                s.contrast = 12;
                s.warmth = -26;
                break;
            case PRESET_BW:
                s.sharpen = 25;
                s.contrast = 22;
                s.grayscale = true;
                s.vignette = 22;
                break;
            case PRESET_INVERT:
                s.invert = true;
                break;
            case PRESET_NORMAL:
            default:
                s.enabled = false;
                break;
        }
        return s;
    }

    public static boolean isActive(Context context) {
        return load(context).hasEffect();
    }

    @NonNull
    public static String summary(Context context) {
        State s = load(context);
        if (!s.hasEffect()) {
            return "Off";
        }
        if (!PRESET_CUSTOM.equals(s.preset) && !PRESET_NORMAL.equals(s.preset)) {
            return s.sharpen > 0 ? s.preset + " · Sharp " + s.sharpen + "%" : s.preset;
        }
        if (s.sharpen > 0) {
            return "Custom · Sharp " + s.sharpen + "%";
        }
        return "Custom";
    }

    /**
     * Applies the current filter state directly onto MeeTube's video TextureView.
     * Safe to call on every slider change (zero Media3 pipeline rebuild).
     */
    public static void applyToTexture(@Nullable TextureView textureView, Context context) {
        if (textureView == null) {
            return;
        }
        State s = load(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applyApi33(textureView, s);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyApi31(textureView, s);
        }
    }

    private static final String AGSL_SHADER =
            "uniform shader video;\n" +
            "uniform float2 iResolution;\n" +
            "uniform float uSharpen;\n" +
            "uniform float uClarity;\n" +
            "uniform float uBrightness;\n" +
            "uniform float uContrast;\n" +
            "uniform float uSaturation;\n" +
            "uniform float uVibrance;\n" +
            "uniform float uWarmth;\n" +
            "uniform float uTint;\n" +
            "uniform float uGamma;\n" +
            "uniform float uHue;\n" +
            "uniform float uVignette;\n" +
            "uniform float uGrayscale;\n" +
            "uniform float uInvert;\n" +
            "half4 main(float2 fragCoord) {\n" +
            "    half4 center = video.eval(fragCoord);\n" +
            "    float3 rgb = float3(center.rgb);\n" +
            "    // 1. True 3x3 Unsharp-Mask Sharpen\n" +
            "    if (uSharpen > 0.001) {\n" +
            "        float3 n = float3(video.eval(fragCoord + float2(0.0, -1.0)).rgb);\n" +
            "        float3 s = float3(video.eval(fragCoord + float2(0.0,  1.0)).rgb);\n" +
            "        float3 e = float3(video.eval(fragCoord + float2( 1.0, 0.0)).rgb);\n" +
            "        float3 w = float3(video.eval(fragCoord + float2(-1.0, 0.0)).rgb);\n" +
            "        float3 blur = (n + s + e + w) * 0.25;\n" +
            "        float3 detail = rgb - blur;\n" +
            "        rgb = clamp(rgb + detail * (uSharpen * 2.2), 0.0, 1.0);\n" +
            "    }\n" +
            "    // 2. Wide-radius Clarity / Local Contrast\n" +
            "    if (uClarity > 0.001) {\n" +
            "        float3 d1 = float3(video.eval(fragCoord + float2( 2.5,  2.5)).rgb);\n" +
            "        float3 d2 = float3(video.eval(fragCoord + float2(-2.5,  2.5)).rgb);\n" +
            "        float3 d3 = float3(video.eval(fragCoord + float2( 2.5, -2.5)).rgb);\n" +
            "        float3 d4 = float3(video.eval(fragCoord + float2(-2.5, -2.5)).rgb);\n" +
            "        float3 wide = (d1 + d2 + d3 + d4) * 0.25;\n" +
            "        rgb = clamp(rgb + (rgb - wide) * (uClarity * 0.85), 0.0, 1.0);\n" +
            "    }\n" +
            "    // 3. Brightness & Contrast\n" +
            "    rgb = (rgb - 0.5) * (1.0 + uContrast) + 0.5 + uBrightness;\n" +
            "    rgb = clamp(rgb, 0.0, 1.0);\n" +
            "    // 4. Gamma\n" +
            "    if (abs(uGamma - 1.0) > 0.005) {\n" +
            "        rgb = pow(max(rgb, float3(0.0001)), float3(1.0 / max(uGamma, 0.2)));\n" +
            "    }\n" +
            "    // 5. Warmth & Tint\n" +
            "    if (abs(uWarmth) > 0.001 || abs(uTint) > 0.001) {\n" +
            "        rgb.r *= (1.0 + uWarmth * 0.28 + uTint * 0.14);\n" +
            "        rgb.g *= (1.0 + uWarmth * 0.04 - uTint * 0.22);\n" +
            "        rgb.b *= (1.0 - uWarmth * 0.42 + uTint * 0.14);\n" +
            "        rgb = clamp(rgb, 0.0, 1.0);\n" +
            "    }\n" +
            "    // 6. Hue Rotation (Rodrigues rotation around (1,1,1))\n" +
            "    if (abs(uHue) > 0.001) {\n" +
            "        float cosA = cos(uHue);\n" +
            "        float sinA = sin(uHue);\n" +
            "        float3 k = float3(0.57735);\n" +
            "        rgb = rgb * cosA + cross(k, rgb) * sinA + k * dot(k, rgb) * (1.0 - cosA);\n" +
            "        rgb = clamp(rgb, 0.0, 1.0);\n" +
            "    }\n" +
            "    // 7. Vibrance (boost muted colors more than saturated ones)\n" +
            "    if (abs(uVibrance) > 0.001) {\n" +
            "        float mx = max(rgb.r, max(rgb.g, rgb.b));\n" +
            "        float avg = (rgb.r + rgb.g + rgb.b) / 3.0;\n" +
            "        float amt = (mx - avg) * (-3.0 * uVibrance);\n" +
            "        rgb = mix(rgb, float3(mx), clamp(amt, -0.8, 0.8));\n" +
            "        rgb = clamp(rgb, 0.0, 1.0);\n" +
            "    }\n" +
            "    // 8. Saturation & Grayscale\n" +
            "    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));\n" +
            "    if (uGrayscale > 0.5) {\n" +
            "        rgb = float3(luma);\n" +
            "    } else if (abs(uSaturation) > 0.001) {\n" +
            "        rgb = clamp(mix(float3(luma), rgb, 1.0 + uSaturation), 0.0, 1.0);\n" +
            "    }\n" +
            "    // 9. Vignette\n" +
            "    if (uVignette > 0.001) {\n" +
            "        float2 uv = fragCoord / max(iResolution, float2(1.0));\n" +
            "        float dist = distance(uv, float2(0.5, 0.5));\n" +
            "        float vig = smoothstep(0.85, 0.28, dist);\n" +
            "        rgb *= mix(1.0, vig, uVignette * 0.85);\n" +
            "    }\n" +
            "    // 10. Invert\n" +
            "    if (uInvert > 0.5) {\n" +
            "        rgb = 1.0 - rgb;\n" +
            "    }\n" +
            "    return half4(half3(clamp(rgb, 0.0, 1.0)), center.a);\n" +
            "}\n";

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private static void applyApi33(TextureView textureView, State s) {
        if (!s.hasEffect()) {
            textureView.setRenderEffect(null);
            return;
        }
        try {
            RuntimeShader shader = new RuntimeShader(AGSL_SHADER);
            float w = Math.max(1f, textureView.getWidth());
            float h = Math.max(1f, textureView.getHeight());
            shader.setFloatUniform("iResolution", w, h);
            shader.setFloatUniform("uSharpen", s.sharpen / 100f);
            shader.setFloatUniform("uClarity", s.clarity / 100f);
            shader.setFloatUniform("uBrightness", s.brightness / 100f);
            shader.setFloatUniform("uContrast", s.contrast / 100f);
            shader.setFloatUniform("uSaturation", s.saturation / 100f);
            shader.setFloatUniform("uVibrance", s.vibrance / 100f);
            shader.setFloatUniform("uWarmth", s.warmth / 100f);
            shader.setFloatUniform("uTint", s.tint / 100f);
            shader.setFloatUniform("uGamma", s.gamma / 100f);
            shader.setFloatUniform("uHue", (float) Math.toRadians(s.hue));
            shader.setFloatUniform("uVignette", s.vignette / 100f);
            shader.setFloatUniform("uGrayscale", s.grayscale ? 1f : 0f);
            shader.setFloatUniform("uInvert", s.invert ? 1f : 0f);
            textureView.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "video"));
        } catch (Throwable ignored) {
            applyApi31(textureView, s);
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static void applyApi31(TextureView textureView, State s) {
        if (!s.hasEffect()) {
            textureView.setRenderEffect(null);
            return;
        }
        ColorMatrix cm = new ColorMatrix();
        float sat = s.grayscale ? 0f : Math.max(0f, Math.min(2.2f, 1f + (s.saturation + s.vibrance * 0.4f) / 100f));
        ColorMatrix satMat = new ColorMatrix();
        satMat.setSaturation(sat);
        cm.postConcat(satMat);

        float contrastScale = Math.max(0.25f, Math.min(2.2f, 1f + s.contrast / 100f));
        float contrastShift = (-0.5f * contrastScale + 0.5f) * 255f;
        float brightShift = (s.brightness / 100f) * 180f;
        cm.postConcat(new ColorMatrix(new float[]{
                contrastScale, 0, 0, 0, contrastShift + brightShift,
                0, contrastScale, 0, 0, contrastShift + brightShift,
                0, 0, contrastScale, 0, contrastShift + brightShift,
                0, 0, 0, 1, 0
        }));

        if (s.warmth != 0 || s.tint != 0) {
            float w = s.warmth / 100f;
            float t = s.tint / 100f;
            cm.postConcat(new ColorMatrix(new float[]{
                    1f + w * 0.28f + t * 0.14f, 0, 0, 0, 0,
                    0, 1f + w * 0.04f - t * 0.22f, 0, 0, 0,
                    0, 0, 1f - w * 0.42f + t * 0.14f, 0, 0,
                    0, 0, 0, 1, 0
            }));
        }

        if (s.invert) {
            cm.postConcat(new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0
            }));
        }

        textureView.setRenderEffect(RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm)));
    }
}
