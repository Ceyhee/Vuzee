package com.newtube.mobile.ui.common;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * MEETUBE(card avatars, issue #6): channel avatar URLs for the feed cards. The feeds come from the
 * TV client, whose tiles carry no avatar, so cards look avatars up here: filled from the
 * subscribed-channels list, the watch page and channel search results, and kept across launches.
 * Keyed by channel id and by channel name (TV tiles often have no id until opened).
 * ponytail: one prefs entry per channel, never pruned; a few hundred short strings at most.
 */
public final class ChannelAvatars {
    private static final String PREFS = "vuzee_channel_avatars";
    private static SharedPreferences sPrefs;

    public interface Callback {
        void onAvatar(String url);
    }

    /** Still on screen? Read on a worker thread: a stale answer only costs or saves one lookup. */
    public interface Wanted {
        boolean wanted();
    }

    /**
     * Unknown avatars are looked up off the critical path, newest first: a card asks once it is
     * bound and has stayed {@link #FETCH_DELAY_MS} (a fling's cards don't ask), the queue is LIFO so
     * the cards on screen go before ones scrolled past, a lookup nobody wants any more is dropped,
     * and cards of the same channel share one lookup. Found avatars are kept for good; a channel
     * with no match isn't asked again this run. The lookup is an anonymous MWEB channel search for
     * the id or the name (~12 KB; a channel page is ~70 KB), on a plain client: the shared one adds
     * the TV sign-in, which WEB endpoints refuse.
     */
    private static final long PREFETCH_DELAY_MS = 25;
    private static final ExecutorService sFetcher = new java.util.concurrent.ThreadPoolExecutor(10, 10,
            30, TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingDeque<Runnable>() {
                @Override
                public boolean offer(Runnable runnable) {
                    return offerFirst(runnable); // LIFO: the latest cards are the ones on screen
                }
            }, r -> {
                Thread thread = new Thread(() -> {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT + 1);
                    r.run();
                }, "ChannelAvatars");
                thread.setDaemon(true);
                return thread;
            });
    /** Fast in-memory cache in front of SharedPreferences for zero-I/O UI thread lookups. */
    private static final ConcurrentHashMap<String, String> sMemory = new ConcurrentHashMap<>();
    /** Cached blurred-avatar color pairs (packed: primary << 32 | secondary) per channel key. */
    private static final ConcurrentHashMap<String, Long> sColorMemory = new ConcurrentHashMap<>();
    /** Main thread only. */
    private static final java.util.Map<String, PendingBatch> sPending = new java.util.HashMap<>();
    private static final Map<String, Long> sMissUntil = new HashMap<>();
    private static final long MISS_TTL_NOT_FOUND_MS = 25_000L;
    private static final long MISS_TTL_NETWORK_MS = 2_000L;
    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final android.os.Handler sMain = new android.os.Handler(android.os.Looper.getMainLooper());
    private static volatile OkHttpClient sHttp;

    private static OkHttpClient httpClient() {
        OkHttpClient client = sHttp;
        if (client == null) {
            synchronized (ChannelAvatars.class) {
                client = sHttp;
                if (client == null) {
                    Dispatcher dispatcher = new Dispatcher();
                    dispatcher.setMaxRequests(32);
                    dispatcher.setMaxRequestsPerHost(16);
                    client = new OkHttpClient.Builder()
                            .dispatcher(dispatcher)
                            .connectionPool(new ConnectionPool(16, 5, TimeUnit.MINUTES))
                            .connectTimeout(6, TimeUnit.SECONDS)
                            .readTimeout(8, TimeUnit.SECONDS)
                            .callTimeout(10, TimeUnit.SECONDS)
                            .retryOnConnectionFailure(true)
                            .build();
                    sHttp = client;
                }
            }
        }
        return client;
    }

    private static final class PendingBatch {
        final java.util.List<Object[]> listeners = new java.util.ArrayList<>();
        boolean dispatched;
        @Nullable Runnable scheduled;

        synchronized void add(Wanted wanted, Callback callback) {
            listeners.add(new Object[] {wanted, callback});
        }

        synchronized boolean anyWanted() {
            for (Object[] entry : listeners) {
                if (((Wanted) entry[0]).wanted()) {
                    return true;
                }
            }
            return false;
        }

        synchronized java.util.List<Callback> snapshotCallbacks() {
            java.util.List<Callback> out = new java.util.ArrayList<>(listeners.size());
            for (Object[] entry : listeners) {
                out.add((Callback) entry[1]);
            }
            return out;
        }
    }

    private static final class LookupResult {
        @Nullable final String url;
        @Nullable final String matchedChannelId;
        final boolean networkError;
        final boolean sawAnyChannel;

        LookupResult(@Nullable String url, @Nullable String matchedChannelId, boolean networkError, boolean sawAnyChannel) {
            this.url = url;
            this.matchedChannelId = matchedChannelId;
            this.networkError = networkError;
            this.sawAnyChannel = sawAnyChannel;
        }
    }

    /** Strips invisible bidi markers and any trailing metadata ("• views", "   views") from an author string. */
    @Nullable
    public static String cleanName(@Nullable String name) {
        if (name == null) {
            return null;
        }
        String cleaned = name.replaceAll("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        String[] parts = cleaned.split("\\s*[\\u2022\\u00B7]\\s*|[\\s\\u00A0]{2,}");
        if (parts.length > 0 && !parts[0].trim().isEmpty()) {
            cleaned = parts[0].trim();
        }
        return cleaned.isEmpty() ? null : cleaned;
    }

    /** Exact Glide preload/display pixel size matching item_video_card's 36dp avatar ImageView. */
    public static int avatarSizePx(Context context) {
        return Math.max(48, Math.round(36 * context.getResources().getDisplayMetrics().density));
    }

    private static void preloadBitmap(Context app, @Nullable String channelId, @Nullable String name, String url) {
        int size = avatarSizePx(app);
        com.bumptech.glide.RequestBuilder<Drawable> req = com.bumptech.glide.Glide.with(app)
                .load(url)
                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                .circleCrop()
                .override(size, size);
        com.bumptech.glide.request.RequestListener<Drawable> listener = colorListener(app, channelId, name);
        if (listener != null) {
            req = req.listener(listener);
        }
        req.preload(size, size);
    }

    /**
     * Main thread. {@code callback} runs on the main thread, only when an avatar was found.
     * {@code urgent}: immediate execution (0ms delay) for visible cards; non-urgent uses a tiny
     * 25ms settle delay for ahead-of-viewport preloading.
     */
    public static void fetch(Context context, @Nullable String channelId, @Nullable String name,
                             Wanted wanted, Callback callback, boolean urgent) {
        String id = channelId != null && channelId.startsWith("UC") ? channelId : null;
        String clean = cleanName(name);
        String key = id != null ? ("id:" + id) : (clean != null ? ("name:" + clean.toLowerCase(Locale.ROOT)) : "");
        if (key.isEmpty()) {
            return;
        }
        // Fast check in case cache was populated between get() and fetch().
        String cached = get(context, id, clean);
        if (cached != null) {
            callback.onAvatar(cached);
            return;
        }
        Long until = sMissUntil.get(key);
        if (until != null && android.os.SystemClock.uptimeMillis() < until) {
            return;
        }
        Context app = context.getApplicationContext();
        PendingBatch waiting = sPending.get(key);
        if (waiting != null) {
            waiting.add(wanted, callback);
            // Visible card joined a delayed prefetch: promote it immediately.
            if (urgent && !waiting.dispatched && waiting.scheduled != null) {
                sMain.removeCallbacks(waiting.scheduled);
                waiting.scheduled.run();
            }
            return;
        }
        PendingBatch batch = new PendingBatch();
        batch.add(wanted, callback);
        sPending.put(key, batch);
        Runnable dispatch = () -> {
            if (batch.dispatched) {
                return;
            }
            batch.dispatched = true;
            batch.scheduled = null;
            sFetcher.execute(() -> {
                boolean anyone = batch.anyWanted();
                LookupResult result = anyone ? lookup(id, clean) : null;
                boolean asked = anyone;
                sMain.post(() -> {
                    sPending.remove(key);
                    if (result != null && result.url != null) {
                        sMissUntil.remove(key);
                        String resolvedId = id != null ? id : result.matchedChannelId;
                        put(app, resolvedId, clean, result.url);
                        preloadBitmap(app, resolvedId, clean, result.url);
                        for (Callback cb : batch.snapshotCallbacks()) {
                            cb.onAvatar(result.url);
                        }
                    } else if (asked) {
                        long ttl = (result != null && result.networkError) ? MISS_TTL_NETWORK_MS : MISS_TTL_NOT_FOUND_MS;
                        sMissUntil.put(key, android.os.SystemClock.uptimeMillis() + ttl);
                    }
                });
            });
        };
        if (urgent) {
            dispatch.run();
        } else {
            batch.scheduled = dispatch;
            sMain.postDelayed(dispatch, PREFETCH_DELAY_MS);
        }
    }

    /**
     * Looks up a channel avatar via YouTube search. Prefers channel name query (always indexed)
     * while prioritizing exact {@code channelId} match when available, with automatic fallback to
     * raw {@code channelId} query and WEB client on MWEB failure. Worker thread.
     */
    private static LookupResult lookup(@Nullable String channelId, @Nullable String name) {
        String primaryQuery = (name != null && !name.isEmpty()) ? name : channelId;
        if (primaryQuery == null || primaryQuery.isEmpty()) {
            return new LookupResult(null, null, false, false);
        }
        LookupResult res = lookupWithClient(primaryQuery, channelId, name, "MWEB", "2.20251015.01.00", "https://m.youtube.com");
        if (res.url != null) {
            return res;
        }
        // If we had both a channelId and name and searching by name missed, try searching by the UC id directly.
        if (channelId != null && name != null && !name.isEmpty()) {
            LookupResult byId = lookupWithClient(channelId, channelId, name, "MWEB", "2.20251015.01.00", "https://m.youtube.com");
            if (byId.url != null) {
                return byId;
            }
            if (!res.networkError && !byId.networkError && (res.sawAnyChannel || byId.sawAnyChannel)) {
                return new LookupResult(null, null, false, true);
            }
        }
        // Only fall back to WEB when MWEB hit a network error or returned no channels at all.
        if (res.networkError || !res.sawAnyChannel) {
            LookupResult web = lookupWithClient(primaryQuery, channelId, name, "WEB", "2.20251015.01.00", "https://www.youtube.com");
            if (web.url != null) {
                return web;
            }
            return new LookupResult(null, null, res.networkError && web.networkError, res.sawAnyChannel || web.sawAnyChannel);
        }
        return res;
    }

    private static LookupResult lookupWithClient(String query, @Nullable String channelId, @Nullable String name,
                                                 String clientName, String clientVersion, String origin) {
        try {
            org.json.JSONObject body = new org.json.JSONObject()
                    .put("context", new org.json.JSONObject().put("client", new org.json.JSONObject()
                            .put("clientName", clientName)
                            .put("clientVersion", clientVersion)
                            .put("hl", "en")))
                    .put("query", query)
                    .put("params", "EgIQAg=="); // channels only
            Request request = new Request.Builder()
                    .url(origin + "/youtubei/v1/search?prettyPrint=false")
                    .header("User-Agent", MOBILE_UA)
                    .header("Origin", origin)
                    .header("Referer", origin + "/")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .post(RequestBody.create(body.toString(), MediaType.get("application/json")))
                    .build();
            try (Response response = httpClient().newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    return new LookupResult(null, null, true, false);
                }
                org.json.JSONObject root = new org.json.JSONObject(response.body().string());
                boolean[] sawAny = new boolean[1];
                // Pass 1: exact channelId match (if provided), else exact normalized title/handle match.
                String[] exact = find(root, channelId, name, true, sawAny);
                if (exact != null) {
                    return new LookupResult(exact[0], exact[1], false, sawAny[0]);
                }
                // Pass 2: if channelId was present but not matched, or title had minor punctuation differences,
                // try exact/relaxed name match so valid channels are never missed.
                if (name != null && !name.isEmpty()) {
                    String[] byName = find(root, null, name, false, sawAny);
                    if (byName != null) {
                        return new LookupResult(byName[0], byName[1], false, sawAny[0]);
                    }
                }
                return new LookupResult(null, null, false, sawAny[0]);
            }
        } catch (Exception e) {
            return new LookupResult(null, null, true, false);
        }
    }

    /** Returns {avatarUrl, matchedChannelId} or null. */
    @Nullable
    private static String[] find(Object node, @Nullable String channelId, @Nullable String name,
                                 boolean exactOnly, boolean[] sawAny) {
        if (node instanceof org.json.JSONObject) {
            org.json.JSONObject object = (org.json.JSONObject) node;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = object.opt(key);
                if (key.endsWith("hannelRenderer") && value instanceof org.json.JSONObject) {
                    sawAny[0] = true;
                    String[] hit = avatarIfMatch((org.json.JSONObject) value, channelId, name, exactOnly);
                    if (hit != null) {
                        return hit;
                    }
                } else {
                    String[] hit = find(value, channelId, name, exactOnly, sawAny);
                    if (hit != null) {
                        return hit;
                    }
                }
            }
        } else if (node instanceof org.json.JSONArray) {
            org.json.JSONArray array = (org.json.JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                String[] hit = find(array.opt(i), channelId, name, exactOnly, sawAny);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static String normalizeTitle(String value) {
        return value.replaceAll("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]", "")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private static String stripPunctuation(String value) {
        return normalizeTitle(value).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static String readText(@Nullable org.json.JSONObject obj) {
        if (obj == null) {
            return "";
        }
        String text = obj.optString("simpleText", "");
        org.json.JSONArray runs = obj.optJSONArray("runs");
        if (runs != null) {
            StringBuilder sb = new StringBuilder(text);
            for (int i = 0; i < runs.length(); i++) {
                org.json.JSONObject run = runs.optJSONObject(i);
                if (run != null) {
                    sb.append(run.optString("text", ""));
                }
            }
            text = sb.toString();
        }
        return text;
    }

    @Nullable
    private static String[] avatarIfMatch(org.json.JSONObject channel, @Nullable String channelId,
                                          @Nullable String name, boolean exactOnly) {
        String foundId = channel.optString("channelId", "");
        boolean match;
        if (channelId != null) {
            match = channelId.equals(foundId);
        } else {
            String text = readText(channel.optJSONObject("title"));
            String handle = readText(channel.optJSONObject("subscriberCountText"));
            if (name == null || (text.trim().isEmpty() && handle.trim().isEmpty())) {
                match = false;
            } else if (exactOnly) {
                String target = normalizeTitle(name);
                match = normalizeTitle(text).equals(target)
                        || (!handle.isEmpty() && normalizeTitle(handle).equals(target));
            } else {
                String target = normalizeTitle(name);
                String targetStrip = stripPunctuation(name);
                String titleNorm = normalizeTitle(text);
                String titleStrip = stripPunctuation(text);
                // Strip " - topic" suffix on auto-generated music channels for matching.
                String titleNoTopic = titleNorm.endsWith(" - topic")
                        ? titleNorm.substring(0, titleNorm.length() - 8).trim() : titleNorm;
                String targetNoTopic = target.endsWith(" - topic")
                        ? target.substring(0, target.length() - 8).trim() : target;
                match = titleNorm.equals(target)
                        || titleNoTopic.equals(targetNoTopic)
                        || (!titleStrip.isEmpty() && titleStrip.equals(targetStrip))
                        || (!handle.isEmpty() && stripPunctuation(handle).equals(targetStrip));
            }
        }
        org.json.JSONObject thumbnail = channel.optJSONObject("thumbnail");
        org.json.JSONArray thumbnails = thumbnail != null ? thumbnail.optJSONArray("thumbnails") : null;
        if (!match || thumbnails == null || thumbnails.length() == 0) {
            return null;
        }
        String url = thumbnails.optJSONObject(thumbnails.length() - 1).optString("url", "");
        String resolved = url.startsWith("//") ? "https:" + url : (url.startsWith("http") ? url : null);
        if (resolved == null) {
            return null;
        }
        return new String[] {resolved, foundId.startsWith("UC") ? foundId : null};
    }

    private ChannelAvatars() {
    }

    private static SharedPreferences prefs(Context context) {
        if (sPrefs == null) {
            sPrefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }
        return sPrefs;
    }

    public static void put(Context context, @Nullable String channelId, @Nullable String name, @Nullable String url) {
        if (context == null || TextUtils.isEmpty(url) || !url.startsWith("http")) {
            return;
        }
        SharedPreferences.Editor editor = null;
        for (String key : new String[] {idKey(channelId), nameKey(name)}) {
            if (key != null) {
                String prevMem = sMemory.put(key, url);
                if (!url.equals(prevMem) && !url.equals(prefs(context).getString(key, null))) {
                    if (editor == null) {
                        editor = prefs(context).edit();
                    }
                    editor.putString(key, url);
                }
            }
        }
        if (editor != null) {
            editor.apply();
        }
    }

    @Nullable
    public static String get(Context context, @Nullable String channelId, @Nullable String name) {
        String idK = idKey(channelId);
        if (idK != null) {
            String mem = sMemory.get(idK);
            if (mem != null) {
                return mem;
            }
            String disk = prefs(context).getString(idK, null);
            if (disk != null) {
                sMemory.put(idK, disk);
                return disk;
            }
        }
        String nameK = nameKey(name);
        if (nameK != null) {
            String mem = sMemory.get(nameK);
            if (mem != null) {
                return mem;
            }
            String disk = prefs(context).getString(nameK, null);
            if (disk != null) {
                sMemory.put(nameK, disk);
                return disk;
            }
        }
        return null;
    }

    @Nullable
    private static String idKey(@Nullable String channelId) {
        return TextUtils.isEmpty(channelId) ? null : "id:" + channelId;
    }

    @Nullable
    private static String nameKey(@Nullable String name) {
        String clean = cleanName(name);
        return TextUtils.isEmpty(clean) ? null : "name:" + clean.toLowerCase(Locale.ROOT);
    }

    @Nullable
    private static String colorIdKey(@Nullable String channelId) {
        return TextUtils.isEmpty(channelId) ? null : "cid:" + channelId;
    }

    @Nullable
    private static String colorNameKey(@Nullable String name) {
        String clean = cleanName(name);
        return TextUtils.isEmpty(clean) ? null : "cname:" + clean.toLowerCase(Locale.ROOT);
    }

    private static long packColors(int primary, int secondary) {
        return (((long) primary) << 32) | (secondary & 0xFFFFFFFFL);
    }

    @Nullable
    private static Long getCachedColors(@Nullable Context context, @Nullable String channelId, @Nullable String name) {
        String cid = colorIdKey(channelId);
        if (cid != null) {
            Long mem = sColorMemory.get(cid);
            if (mem != null) {
                return mem;
            }
            if (context != null && prefs(context).contains(cid)) {
                long disk = prefs(context).getLong(cid, 0L);
                if (disk != 0L) {
                    sColorMemory.put(cid, disk);
                    return disk;
                }
            }
        }
        String cname = colorNameKey(name);
        if (cname != null) {
            Long mem = sColorMemory.get(cname);
            if (mem != null) {
                return mem;
            }
            if (context != null && prefs(context).contains(cname)) {
                long disk = prefs(context).getLong(cname, 0L);
                if (disk != 0L) {
                    sColorMemory.put(cname, disk);
                    return disk;
                }
            }
        }
        return null;
    }

    private static void putColors(@Nullable Context context, @Nullable String channelId, @Nullable String name,
                                  int primary, int secondary) {
        if (context == null) {
            return;
        }
        long packed = packColors(primary, secondary);
        if (packed == 0L) {
            return;
        }
        SharedPreferences.Editor editor = null;
        for (String key : new String[] {colorIdKey(channelId), colorNameKey(name)}) {
            if (key != null) {
                Long prev = sColorMemory.put(key, packed);
                if (prev == null || prev != packed) {
                    if (editor == null) {
                        editor = prefs(context).edit();
                    }
                    editor.putLong(key, packed);
                }
            }
        }
        if (editor != null) {
            editor.apply();
        }
    }

    /**
     * Samples two representative colors from a loaded avatar bitmap and caches them so future
     * blur placeholders match the real avatar's palette.
     */
    public static void captureColors(@Nullable Context context, @Nullable String channelId,
                                     @Nullable String name, @Nullable Drawable resource) {
        if (context == null || !(resource instanceof android.graphics.drawable.BitmapDrawable)) {
            return;
        }
        if (getCachedColors(context, channelId, name) != null) {
            return;
        }
        android.graphics.Bitmap bmp = ((android.graphics.drawable.BitmapDrawable) resource).getBitmap();
        if (bmp == null || bmp.isRecycled() || bmp.getWidth() < 4 || bmp.getHeight() < 4) {
            return;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        long r1 = 0, g1 = 0, b1 = 0, c1 = 0;
        long r2 = 0, g2 = 0, b2 = 0, c2 = 0;
        // Sample a light 5x5 grid inside the circle (25 pixels max, <0.05ms).
        for (int gy = 1; gy <= 5; gy++) {
            int y = (h * gy) / 6;
            for (int gx = 1; gx <= 5; gx++) {
                int x = (w * gx) / 6;
                int px = bmp.getPixel(x, y);
                int a = (px >>> 24) & 0xFF;
                if (a < 160) {
                    continue;
                }
                int r = (px >>> 16) & 0xFF;
                int g = (px >>> 8) & 0xFF;
                int b = px & 0xFF;
                if (gx + gy <= 6) {
                    r1 += r; g1 += g; b1 += b; c1++;
                } else {
                    r2 += r; g2 += g; b2 += b; c2++;
                }
            }
        }
        if (c1 == 0 && c2 == 0) {
            return;
        }
        int primary = c1 > 0
                ? android.graphics.Color.rgb((int) (r1 / c1), (int) (g1 / c1), (int) (b1 / c1))
                : android.graphics.Color.rgb((int) (r2 / c2), (int) (g2 / c2), (int) (b2 / c2));
        int secondary = c2 > 0
                ? android.graphics.Color.rgb((int) (r2 / c2), (int) (g2 / c2), (int) (b2 / c2))
                : primary;
        putColors(context.getApplicationContext(), channelId, name, primary, secondary);
    }

    /** Glide listener that records the avatar's real colors once decoded (no-op if already cached). */
    @Nullable
    public static com.bumptech.glide.request.RequestListener<Drawable> colorListener(
            @Nullable Context context, @Nullable String channelId, @Nullable String name) {
        if (context == null || getCachedColors(context, channelId, name) != null) {
            return null;
        }
        final Context app = context.getApplicationContext();
        return new com.bumptech.glide.request.RequestListener<Drawable>() {
            @Override
            public boolean onLoadFailed(@Nullable com.bumptech.glide.load.engine.GlideException e,
                                        Object model,
                                        com.bumptech.glide.request.target.Target<Drawable> target,
                                        boolean isFirstResource) {
                return false;
            }

            @Override
            public boolean onResourceReady(Drawable resource,
                                           Object model,
                                           com.bumptech.glide.request.target.Target<Drawable> target,
                                           com.bumptech.glide.load.DataSource dataSource,
                                           boolean isFirstResource) {
                captureColors(app, channelId, name, resource);
                return false;
            }
        };
    }

    /**
     * Soft color-matched blurred orb placeholder while an avatar loads (no text/initials).
     * Uses the channel's real cached avatar colors when known, or a deterministic soft color
     * derived from the channel name before the first load.
     */
    public static Drawable placeholder(@Nullable String name) {
        return placeholder(null, null, name);
    }

    public static Drawable placeholder(@Nullable Context context, @Nullable String channelId, @Nullable String name) {
        String clean = cleanName(name);
        Long cached = getCachedColors(context, channelId, clean);
        if (cached != null) {
            int primary = (int) (cached >>> 32);
            int secondary = (int) (cached & 0xFFFFFFFFL);
            return new BlurOrbDrawable(primary, secondary);
        }
        return new BlurOrbDrawable(clean);
    }

    /** An avatar fades in smoothly over its blurred placeholder instead of popping. */
    public static final com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions FADE =
            com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(
                    new com.bumptech.glide.request.transition.DrawableCrossFadeFactory.Builder(240)
                            .setCrossFadeEnabled(true).build());

    private static final class BlurOrbDrawable extends Drawable {
        /** Breathes gently while loading, then rests so an unresolvable avatar doesn't redraw forever. */
        private static final long PULSE_MS = 6_000;
        private static final long PERIOD_MS = 1_400;
        private final Paint mBase = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mBlob1 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mBlob2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mShine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path mClip = new android.graphics.Path();
        private final int mCoreColor;
        private final int mEdgeColor;
        private final int mGlowColor;
        private final long mStart = android.os.SystemClock.uptimeMillis();
        private int mAlpha = 255;

        BlurOrbDrawable(@Nullable String name) {
            String key = name != null ? name.trim() : "";
            float hue = Math.abs(key.hashCode() % 360);
            mCoreColor = android.graphics.Color.HSVToColor(235, new float[] {hue, 0.58f, 0.88f});
            mEdgeColor = android.graphics.Color.HSVToColor(190, new float[] {(hue + 45f) % 360f, 0.52f, 0.45f});
            mGlowColor = android.graphics.Color.HSVToColor(185, new float[] {(hue + 70f) % 360f, 0.48f, 0.96f});
            mRim.setStyle(Paint.Style.STROKE);
        }

        BlurOrbDrawable(int primaryRgb, int secondaryRgb) {
            // Keep the real avatar's hue/tone while ensuring enough luminance so dark avatars still show a soft blur.
            mCoreColor = tuneBlurColor(primaryRgb, 240, 0.30f, 0.92f);
            mEdgeColor = tuneBlurColor(secondaryRgb, 210, 0.22f, 0.65f);
            mGlowColor = tuneBlurColor(secondaryRgb, 195, 0.36f, 0.98f);
            mRim.setStyle(Paint.Style.STROKE);
        }

        private static int tuneBlurColor(int rgb, int alpha, float minV, float maxV) {
            float[] hsv = new float[3];
            android.graphics.Color.colorToHSV(rgb, hsv);
            if (hsv[2] < minV) {
                hsv[2] = minV;
            } else if (hsv[2] > maxV) {
                hsv[2] = maxV;
            }
            return android.graphics.Color.HSVToColor(alpha, hsv);
        }

        @Override
        protected void onBoundsChange(@NonNull Rect b) {
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) / 2f;
            if (r <= 0f) {
                return;
            }
            mClip.reset();
            mClip.addCircle(cx, cy, r, android.graphics.Path.Direction.CW);
            mBase.setColor(mEdgeColor);
            // Soft multi-layer radial blur mimicking an out-of-focus avatar photo.
            mBlob1.setShader(new android.graphics.RadialGradient(
                    cx - r * 0.28f, cy + r * 0.22f, r * 1.25f,
                    mCoreColor, mEdgeColor, android.graphics.Shader.TileMode.CLAMP));
            mBlob2.setShader(new android.graphics.RadialGradient(
                    cx + r * 0.36f, cy - r * 0.22f, r * 0.92f,
                    mGlowColor, 0x00000000, android.graphics.Shader.TileMode.CLAMP));
            mShine.setShader(new android.graphics.RadialGradient(
                    cx - r * 0.34f, cy - r * 0.42f, r * 0.72f,
                    0x55FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
            mRim.setStrokeWidth(Math.max(1f, r * 0.055f));
            mRim.setColor(0x33FFFFFF);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) / 2f;
            if (r <= 0f) {
                return;
            }
            long age = android.os.SystemClock.uptimeMillis() - mStart;
            float breath = age < PULSE_MS
                    ? 0.78f + 0.22f * (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * age / PERIOD_MS))
                    : 1f;
            int alpha = Math.round(mAlpha * breath);
            mBase.setAlpha(alpha);
            mBlob1.setAlpha(alpha);
            mBlob2.setAlpha(alpha);
            mShine.setAlpha(alpha);
            mRim.setAlpha(Math.round(0x33 * breath * mAlpha / 255f));

            canvas.drawCircle(cx, cy, r, mBase);
            canvas.save();
            canvas.clipPath(mClip);
            canvas.drawCircle(cx, cy, r, mBlob1);
            canvas.drawCircle(cx, cy, r, mBlob2);
            canvas.drawCircle(cx, cy, r, mShine);
            canvas.restore();
            canvas.drawCircle(cx, cy, r - mRim.getStrokeWidth() / 2f, mRim);

            if (age < PULSE_MS && getCallback() != null) {
                invalidateSelf();
            }
        }

        @Override
        public void setAlpha(int alpha) {
            mAlpha = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            mBase.setColorFilter(colorFilter);
            mBlob1.setColorFilter(colorFilter);
            mBlob2.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
