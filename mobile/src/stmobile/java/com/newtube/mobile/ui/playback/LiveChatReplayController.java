package com.newtube.mobile.ui.playback;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * YouTube-original Live Chat Replay controller for recorded livestream VODs.
 *
 * <p>Uses a plain anonymous OkHttp client (never TV OAuth) against YouTube's WEB Innertube
 * {@code /next} and {@code /live_chat/get_live_chat_replay} endpoints. Syncs incoming messages
 * to the player's playback offset, supports scrubbing forward/backward via
 * {@code playerSeekContinuationData}, and switches between Top chat replay and All messages.</p>
 */
public final class LiveChatReplayController {
    private static final String TAG = "LiveChatReplay";
    private static final String URL_NEXT = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false";
    private static final String URL_REPLAY = "https://www.youtube.com/youtubei/v1/live_chat/get_live_chat_replay?prettyPrint=false";
    private static final String WEB_CLIENT_VERSION = "2.20260401.01.00";
    private static final String WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");

    private static final long TICK_MS = 350L;
    private static final long SEEK_BACK_THRESHOLD_MS = 2_500L;
    private static final long SEEK_FORWARD_GAP_MS = 18_000L;
    private static final long PREFETCH_AHEAD_MS = 6_000L;
    private static final int INITIAL_BACKLOG_LIMIT = 24;

    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor();
    private static volatile OkHttpClient sHttp;

    private static OkHttpClient http() {
        if (sHttp == null) {
            synchronized (LiveChatReplayController.class) {
                if (sHttp == null) {
                    sHttp = new OkHttpClient.Builder()
                            .connectTimeout(10, TimeUnit.SECONDS)
                            .readTimeout(12, TimeUnit.SECONDS)
                            .build();
                }
            }
        }
        return sHttp;
    }

    public interface PositionSupplier {
        long getPositionMs();
    }

    public interface ProbeCallback {
        void onResult(String videoId, boolean available);
    }

    public interface Listener {
        void onReplayItem(ChatItem item);
        void onReplayReset(List<ChatItem> items);
        void onReplayModeChanged(boolean hasToggle, boolean allMessages);
    }

    /** ChatItem enriched with YouTube replay timestamp, offset, and Super Chat metadata. */
    public static final class ReplayChatItem implements ChatItem {
        private final String mId;
        private final String mAuthorName;
        private final String mAuthorPhoto;
        private final String mMessage;
        @Nullable private final String mTimestampText;
        private final long mOffsetMs;
        @Nullable private final String mAmountText;
        private final int mAccentColor;

        ReplayChatItem(String id, String authorName, String authorPhoto, String message,
                       @Nullable String timestampText, long offsetMs,
                       @Nullable String amountText, int accentColor) {
            mId = id;
            mAuthorName = authorName;
            mAuthorPhoto = authorPhoto;
            mMessage = message;
            mTimestampText = timestampText;
            mOffsetMs = offsetMs;
            mAmountText = amountText;
            mAccentColor = accentColor;
        }

        @Override public String getId() { return mId; }
        @Override public String getAuthorName() { return mAuthorName; }
        @Override public String getAuthorPhoto() { return mAuthorPhoto; }
        @Override public String getMessage() { return mMessage; }

        @Nullable public String getTimestampText() { return mTimestampText; }
        public long getOffsetMs() { return mOffsetMs; }
        @Nullable public String getAmountText() { return mAmountText; }
        public int getAccentColor() { return mAccentColor; }
    }

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private int mGeneration;

    @Nullable private String mVideoId;
    @Nullable private String mTopContinuation;
    @Nullable private String mAllContinuation;
    @Nullable private String mNextContinuation;
    @Nullable private String mSeekContinuation;
    private boolean mAllMessages;
    private boolean mRunning;
    private boolean mFetching;

    @Nullable private PositionSupplier mPositionSupplier;
    @Nullable private Listener mListener;
    @Nullable private Call mActiveCall;

    private final Deque<ReplayChatItem> mPending = new ArrayDeque<>();
    private final Set<String> mDeliveredIds = new HashSet<>();
    private long mLastPositionMs = -1L;
    private long mBufferedEndMs = -1L;

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            if (!mRunning) {
                return;
            }
            stepSync();
            if (mRunning) {
                mMain.postDelayed(this, TICK_MS);
            }
        }
    };

    public boolean isAvailableFor(@Nullable String videoId) {
        return videoId != null && videoId.equals(mVideoId)
                && (mTopContinuation != null || mAllContinuation != null);
    }

    public boolean isRunning() {
        return mRunning;
    }

    public boolean hasModeToggle() {
        return mTopContinuation != null && mAllContinuation != null
                && !mTopContinuation.equals(mAllContinuation);
    }

    public boolean isAllMessages() {
        return mAllMessages;
    }

    /** Probe WEB /next for a VOD's liveChatRenderer replay continuation tokens. */
    public void probe(@NonNull String videoId, @NonNull ProbeCallback callback) {
        reset();
        mVideoId = videoId;
        final int gen = mGeneration;

        sExecutor.execute(() -> {
            ProbeResult result = fetchNextReplayTokens(videoId);
            mMain.post(() -> {
                if (gen != mGeneration || !videoId.equals(mVideoId)) {
                    return;
                }
                if (result != null && result.initialContinuation != null) {
                    mTopContinuation = result.topContinuation != null
                            ? result.topContinuation : result.initialContinuation;
                    mAllContinuation = result.allContinuation;
                    mSeekContinuation = result.initialContinuation;
                    callback.onResult(videoId, true);
                } else {
                    callback.onResult(videoId, false);
                }
            });
        });
    }

    /** Start streaming replay chat synced to {@code positionSupplier}. */
    public void start(@NonNull PositionSupplier positionSupplier, @NonNull Listener listener) {
        if (mVideoId == null || (mTopContinuation == null && mAllContinuation == null)) {
            return;
        }
        stop();
        mPositionSupplier = positionSupplier;
        mListener = listener;
        mRunning = true;
        mPending.clear();
        mDeliveredIds.clear();
        mLastPositionMs = -1L;
        mBufferedEndMs = -1L;
        mNextContinuation = null;

        listener.onReplayModeChanged(hasModeToggle(), mAllMessages);
        long startPos = Math.max(0L, positionSupplier.getPositionMs());
        mLastPositionMs = startPos;
        fetchChunk(activeRootContinuation(), startPos, true);
        mMain.postDelayed(mTick, TICK_MS);
    }

    /** Switch between Top chat replay and All messages replay, preserving current playback position. */
    public void toggleMode() {
        if (!hasModeToggle()) {
            return;
        }
        mAllMessages = !mAllMessages;
        if (mListener != null) {
            mListener.onReplayModeChanged(hasModeToggle(), mAllMessages);
        }
        if (mRunning && mPositionSupplier != null) {
            cancelActiveCall();
            mFetching = false;
            mPending.clear();
            mDeliveredIds.clear();
            mNextContinuation = null;
            mSeekContinuation = null;
            mBufferedEndMs = -1L;
            long pos = Math.max(0L, mPositionSupplier.getPositionMs());
            mLastPositionMs = pos;
            if (mListener != null) {
                mListener.onReplayReset(Collections.emptyList());
            }
            fetchChunk(activeRootContinuation(), pos, true);
        }
    }

    /** Stop polling/syncing while keeping the probed video's tokens ready for reopening the sheet. */
    public void stop() {
        mRunning = false;
        mFetching = false;
        mMain.removeCallbacks(mTick);
        cancelActiveCall();
        mPending.clear();
        mDeliveredIds.clear();
        mPositionSupplier = null;
        mListener = null;
    }

    /** Full reset for a new video or teardown. */
    public void reset() {
        mGeneration++;
        stop();
        mVideoId = null;
        mTopContinuation = null;
        mAllContinuation = null;
        mNextContinuation = null;
        mSeekContinuation = null;
        mAllMessages = false;
        mLastPositionMs = -1L;
        mBufferedEndMs = -1L;
    }

    @Nullable
    private String activeRootContinuation() {
        if (mAllMessages && mAllContinuation != null) {
            return mAllContinuation;
        }
        return mTopContinuation != null ? mTopContinuation : mAllContinuation;
    }

    private void cancelActiveCall() {
        Call call = mActiveCall;
        mActiveCall = null;
        if (call != null) {
            call.cancel();
        }
    }

    private void stepSync() {
        if (!mRunning || mPositionSupplier == null || mListener == null) {
            return;
        }
        long posMs = Math.max(0L, mPositionSupplier.getPositionMs());

        // Detect backward seek or big forward scrub outside our buffered range.
        boolean soughtBack = mLastPositionMs >= 0 && posMs < mLastPositionMs - SEEK_BACK_THRESHOLD_MS;
        boolean soughtFarForward = mLastPositionMs >= 0 && posMs > mLastPositionMs + SEEK_FORWARD_GAP_MS
                && (mBufferedEndMs < 0 || posMs > mBufferedEndMs + SEEK_FORWARD_GAP_MS);
        mLastPositionMs = posMs;

        if (soughtBack || soughtFarForward) {
            cancelActiveCall();
            mFetching = false;
            mPending.clear();
            mDeliveredIds.clear();
            mNextContinuation = null;
            mBufferedEndMs = -1L;
            String seekToken = mSeekContinuation != null ? mSeekContinuation : activeRootContinuation();
            if (seekToken != null) {
                fetchChunk(seekToken, posMs, true);
            }
            return;
        }

        // Emit all buffered replay messages whose timestamp has been reached.
        while (!mPending.isEmpty() && mPending.peekFirst().getOffsetMs() <= posMs) {
            ReplayChatItem item = mPending.pollFirst();
            if (item != null && markDelivered(item)) {
                mListener.onReplayItem(item);
            }
        }

        // Prefetch the next chunk before the buffer runs dry.
        boolean needsMore = mPending.size() <= 8
                || (mBufferedEndMs >= 0 && posMs >= mBufferedEndMs - PREFETCH_AHEAD_MS);
        if (needsMore && !mFetching && mNextContinuation != null) {
            fetchChunk(mNextContinuation, posMs, false);
        }
    }

    private boolean markDelivered(ReplayChatItem item) {
        String id = item.getId();
        if (TextUtils.isEmpty(id)) {
            return true;
        }
        if (mDeliveredIds.size() > 2000) {
            mDeliveredIds.clear();
        }
        return mDeliveredIds.add(id);
    }

    private void fetchChunk(@Nullable String continuation, long playerOffsetMs, boolean isSeekOrReset) {
        if (continuation == null || !mRunning) {
            return;
        }
        mFetching = true;
        final int gen = mGeneration;
        final boolean modeAll = mAllMessages;

        sExecutor.execute(() -> {
            ChunkResult chunk = fetchReplayChunk(continuation, playerOffsetMs);
            mMain.post(() -> {
                if (gen != mGeneration || !mRunning || modeAll != mAllMessages) {
                    return;
                }
                mFetching = false;
                if (chunk == null) {
                    return;
                }
                if (chunk.nextContinuation != null) {
                    mNextContinuation = chunk.nextContinuation;
                } else {
                    mNextContinuation = null;
                }
                if (chunk.seekContinuation != null) {
                    mSeekContinuation = chunk.seekContinuation;
                }
                boolean modeChanged = false;
                if (chunk.topContinuation != null && !chunk.topContinuation.equals(mTopContinuation)) {
                    mTopContinuation = chunk.topContinuation;
                    modeChanged = true;
                }
                if (chunk.allContinuation != null && !chunk.allContinuation.equals(mAllContinuation)) {
                    mAllContinuation = chunk.allContinuation;
                    modeChanged = true;
                }
                if (modeChanged && mListener != null) {
                    mListener.onReplayModeChanged(hasModeToggle(), mAllMessages);
                }

                long nowPos = mPositionSupplier != null ? Math.max(0L, mPositionSupplier.getPositionMs()) : playerOffsetMs;
                if (isSeekOrReset) {
                    mPending.clear();
                    mDeliveredIds.clear();
                    List<ChatItem> past = new ArrayList<>();
                    for (ReplayChatItem item : chunk.items) {
                        if (item.getOffsetMs() <= nowPos + 500L) {
                            past.add(item);
                        } else {
                            mPending.addLast(item);
                        }
                        if (item.getOffsetMs() > mBufferedEndMs) {
                            mBufferedEndMs = item.getOffsetMs();
                        }
                    }
                    // Keep the most recent backlog items so opening mid-video immediately shows active chat.
                    if (past.size() > INITIAL_BACKLOG_LIMIT) {
                        past = new ArrayList<>(past.subList(past.size() - INITIAL_BACKLOG_LIMIT, past.size()));
                    }
                    for (ChatItem c : past) {
                        if (c instanceof ReplayChatItem) {
                            markDelivered((ReplayChatItem) c);
                        }
                    }
                    if (mListener != null) {
                        mListener.onReplayReset(past);
                    }
                } else {
                    for (ReplayChatItem item : chunk.items) {
                        if (item.getOffsetMs() <= nowPos) {
                            if (markDelivered(item) && mListener != null) {
                                mListener.onReplayItem(item);
                            }
                        } else {
                            mPending.addLast(item);
                        }
                        if (item.getOffsetMs() > mBufferedEndMs) {
                            mBufferedEndMs = item.getOffsetMs();
                        }
                    }
                }
            });
        });
    }

    // ---------------------------------------------------------------------------------
    // Innertube WEB JSON requests & parsing (background thread)
    // ---------------------------------------------------------------------------------

    private static final class ProbeResult {
        @Nullable String initialContinuation;
        @Nullable String topContinuation;
        @Nullable String allContinuation;
    }

    private static final class ChunkResult {
        final List<ReplayChatItem> items = new ArrayList<>();
        @Nullable String nextContinuation;
        @Nullable String seekContinuation;
        @Nullable String topContinuation;
        @Nullable String allContinuation;
    }

    @Nullable
    private ProbeResult fetchNextReplayTokens(String videoId) {
        try {
            JSONObject body = new JSONObject();
            body.put("context", buildWebContext());
            body.put("videoId", videoId);

            JSONObject json = postJson(URL_NEXT, body);
            if (json == null) {
                return null;
            }
            JSONObject contents = json.optJSONObject("contents");
            if (contents == null) return null;
            JSONObject twoCol = contents.optJSONObject("twoColumnWatchNextResults");
            if (twoCol == null) return null;
            JSONObject convBar = twoCol.optJSONObject("conversationBar");
            if (convBar == null) return null;
            JSONObject liveChat = convBar.optJSONObject("liveChatRenderer");
            if (liveChat == null) return null;
            if (!liveChat.optBoolean("isReplay", false)) {
                return null;
            }

            ProbeResult res = new ProbeResult();
            JSONArray continuations = liveChat.optJSONArray("continuations");
            if (continuations != null) {
                for (int i = 0; i < continuations.length(); i++) {
                    JSONObject c = continuations.optJSONObject(i);
                    if (c == null) continue;
                    JSONObject reload = c.optJSONObject("reloadContinuationData");
                    if (reload != null) {
                        String token = reload.optString("continuation", "");
                        if (!token.isEmpty()) {
                            res.initialContinuation = token;
                            break;
                        }
                    }
                }
            }
            // Only adopt view-selector tokens if they look like full continuations (longer than 40 chars).
            parseViewSelectorTokens(liveChat.optJSONObject("header"), res);
            return res.initialContinuation != null ? res : null;
        } catch (Exception e) {
            Log.d(TAG, "probe failed for " + videoId + ": " + e.getMessage());
            return null;
        }
    }

    @Nullable
    private ChunkResult fetchReplayChunk(String continuation, long playerOffsetMs) {
        try {
            JSONObject body = new JSONObject();
            body.put("context", buildWebContext());
            body.put("continuation", continuation);
            JSONObject playerState = new JSONObject();
            playerState.put("playerOffsetMs", String.valueOf(Math.max(0L, playerOffsetMs)));
            body.put("currentPlayerState", playerState);

            JSONObject json = postJson(URL_REPLAY, body);
            if (json == null) {
                return null;
            }
            JSONObject contContents = json.optJSONObject("continuationContents");
            if (contContents == null) return null;
            JSONObject liveCont = contContents.optJSONObject("liveChatContinuation");
            if (liveCont == null) return null;

            ChunkResult chunk = new ChunkResult();

            // Extract view-selector tokens (Top chat replay vs All chat replay) from the replay header.
            ProbeResult modes = new ProbeResult();
            parseViewSelectorTokens(liveCont.optJSONObject("header"), modes);
            chunk.topContinuation = modes.topContinuation;
            chunk.allContinuation = modes.allContinuation;

            // Extract next chronological continuation & seek continuation.
            JSONArray continuations = liveCont.optJSONArray("continuations");
            if (continuations != null) {
                for (int i = 0; i < continuations.length(); i++) {
                    JSONObject c = continuations.optJSONObject(i);
                    if (c == null) continue;
                    JSONObject replayCont = c.optJSONObject("liveChatReplayContinuationData");
                    if (replayCont != null) {
                        String token = replayCont.optString("continuation", "");
                        if (!token.isEmpty()) {
                            chunk.nextContinuation = token;
                        }
                    }
                    JSONObject seekCont = c.optJSONObject("playerSeekContinuationData");
                    if (seekCont != null) {
                        String token = seekCont.optString("continuation", "");
                        if (!token.isEmpty()) {
                            chunk.seekContinuation = token;
                        }
                    }
                }
            }

            // Extract replayChatItemAction messages.
            JSONArray actions = liveCont.optJSONArray("actions");
            if (actions != null) {
                for (int i = 0; i < actions.length(); i++) {
                    JSONObject action = actions.optJSONObject(i);
                    if (action == null) continue;
                    JSONObject replayAction = action.optJSONObject("replayChatItemAction");
                    if (replayAction == null) continue;
                    long offsetMs = parseLongSafe(replayAction.optString("videoOffsetTimeMsec", "0"), 0L);
                    JSONArray innerActions = replayAction.optJSONArray("actions");
                    if (innerActions == null) continue;
                    for (int j = 0; j < innerActions.length(); j++) {
                        JSONObject inner = innerActions.optJSONObject(j);
                        if (inner == null) continue;
                        JSONObject addAction = inner.optJSONObject("addChatItemAction");
                        if (addAction == null) continue;
                        JSONObject itemObj = addAction.optJSONObject("item");
                        if (itemObj == null) continue;
                        ReplayChatItem parsed = parseChatItem(itemObj, offsetMs);
                        if (parsed != null) {
                            chunk.items.add(parsed);
                        }
                    }
                }
            }

            Collections.sort(chunk.items, Comparator.comparingLong(ReplayChatItem::getOffsetMs));
            return chunk;
        } catch (Exception e) {
            Log.d(TAG, "fetchReplayChunk failed: " + e.getMessage());
            return null;
        }
    }

    private static void parseViewSelectorTokens(@Nullable JSONObject header, ProbeResult out) {
        if (header == null) return;
        JSONObject lch = header.optJSONObject("liveChatHeaderRenderer");
        if (lch == null) return;
        JSONObject viewSelector = lch.optJSONObject("viewSelector");
        if (viewSelector == null) return;
        JSONObject menu = viewSelector.optJSONObject("sortFilterSubMenuRenderer");
        if (menu == null) return;
        JSONArray items = menu.optJSONArray("subMenuItems");
        if (items == null || items.length() < 2) return;

        // First item is Top chat replay; second item is All chat / Live chat replay.
        String t0 = extractReloadContinuation(items.optJSONObject(0));
        String t1 = extractReloadContinuation(items.optJSONObject(1));
        if (t0 != null && t0.length() > 48) {
            out.topContinuation = t0;
        }
        if (t1 != null && t1.length() > 48) {
            out.allContinuation = t1;
        }
    }

    @Nullable
    private static String extractReloadContinuation(@Nullable JSONObject menuItem) {
        if (menuItem == null) return null;
        JSONObject cont = menuItem.optJSONObject("continuation");
        if (cont == null) return null;
        JSONObject reload = cont.optJSONObject("reloadContinuationData");
        if (reload == null) return null;
        String token = reload.optString("continuation", "");
        return token.isEmpty() ? null : token;
    }

    @Nullable
    private static ReplayChatItem parseChatItem(JSONObject itemObj, long offsetMs) {
        JSONObject textMsg = itemObj.optJSONObject("liveChatTextMessageRenderer");
        if (textMsg != null) {
            String id = textMsg.optString("id", "");
            String author = extractText(textMsg.optJSONObject("authorName"));
            String photo = extractThumbnailUrl(textMsg.optJSONObject("authorPhoto"));
            String message = extractText(textMsg.optJSONObject("message"));
            String ts = extractTimestamp(textMsg.optJSONObject("timestampText"), offsetMs);
            if (TextUtils.isEmpty(message) && TextUtils.isEmpty(author)) {
                return null;
            }
            return new ReplayChatItem(id, author, photo, message, ts, offsetMs, null, 0);
        }

        JSONObject paidMsg = itemObj.optJSONObject("liveChatPaidMessageRenderer");
        if (paidMsg != null) {
            String id = paidMsg.optString("id", "");
            String author = extractText(paidMsg.optJSONObject("authorName"));
            String photo = extractThumbnailUrl(paidMsg.optJSONObject("authorPhoto"));
            String message = extractText(paidMsg.optJSONObject("message"));
            String amount = extractText(paidMsg.optJSONObject("purchaseAmountText"));
            String ts = extractTimestamp(paidMsg.optJSONObject("timestampText"), offsetMs);
            int color = (int) paidMsg.optLong("headerBackgroundColor", 0xFF1E88E5L);
            return new ReplayChatItem(id, author, photo, message, ts, offsetMs,
                    TextUtils.isEmpty(amount) ? "Super Chat" : amount, color);
        }

        JSONObject memberMsg = itemObj.optJSONObject("liveChatMembershipItemRenderer");
        if (memberMsg != null) {
            String id = memberMsg.optString("id", "");
            String author = extractText(memberMsg.optJSONObject("authorName"));
            String photo = extractThumbnailUrl(memberMsg.optJSONObject("authorPhoto"));
            String sub = extractText(memberMsg.optJSONObject("headerSubtext"));
            String msg = extractText(memberMsg.optJSONObject("message"));
            String combined = !TextUtils.isEmpty(sub) && !TextUtils.isEmpty(msg)
                    ? sub + " — " + msg : (!TextUtils.isEmpty(msg) ? msg : sub);
            String ts = extractTimestamp(memberMsg.optJSONObject("timestampText"), offsetMs);
            if (TextUtils.isEmpty(combined) && TextUtils.isEmpty(author)) {
                return null;
            }
            return new ReplayChatItem(id, author, photo, combined, ts, offsetMs, "Member", 0xFF0F9D58);
        }

        return null;
    }

    private static String extractText(@Nullable JSONObject obj) {
        if (obj == null) return "";
        String simple = obj.optString("simpleText", "");
        if (!simple.isEmpty()) {
            return simple;
        }
        JSONArray runs = obj.optJSONArray("runs");
        if (runs == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            JSONObject run = runs.optJSONObject(i);
            if (run == null) continue;
            if (run.has("text")) {
                sb.append(run.optString("text", ""));
            } else if (run.has("emoji")) {
                JSONObject emoji = run.optJSONObject("emoji");
                if (emoji != null) {
                    if (emoji.optBoolean("isCustomEmoji", false)) {
                        JSONArray shortcuts = emoji.optJSONArray("shortcuts");
                        if (shortcuts != null && shortcuts.length() > 0) {
                            sb.append(shortcuts.optString(0, ""));
                        }
                    } else {
                        String emojiId = emoji.optString("emojiId", "");
                        if (!emojiId.isEmpty()) {
                            sb.append(emojiId);
                        }
                    }
                }
            }
        }
        return sb.toString();
    }

    @Nullable
    private static String extractThumbnailUrl(@Nullable JSONObject photo) {
        if (photo == null) return null;
        JSONArray thumbs = photo.optJSONArray("thumbnails");
        if (thumbs == null || thumbs.length() == 0) return null;
        JSONObject first = thumbs.optJSONObject(0);
        if (first == null) return null;
        String url = first.optString("url", "");
        return url.isEmpty() ? null : url;
    }

    private static String extractTimestamp(@Nullable JSONObject tsObj, long offsetMs) {
        String text = extractText(tsObj);
        if (!TextUtils.isEmpty(text)) {
            return text;
        }
        if (offsetMs <= 0L) {
            return "0:00";
        }
        long totalSec = offsetMs / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    private static long parseLongSafe(String s, long fallback) {
        try {
            return Long.parseLong(s);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static JSONObject buildWebContext() throws Exception {
        JSONObject client = new JSONObject();
        client.put("clientName", "WEB");
        client.put("clientVersion", WEB_CLIENT_VERSION);
        String lang = Locale.getDefault().getLanguage();
        client.put("hl", TextUtils.isEmpty(lang) ? "en" : lang);
        JSONObject ctx = new JSONObject();
        ctx.put("client", client);
        return ctx;
    }

    @Nullable
    private JSONObject postJson(String url, JSONObject body) throws Exception {
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", WEB_USER_AGENT)
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .post(RequestBody.create(JSON_MEDIA, body.toString()))
                .build();
        Call call = http().newCall(req);
        mActiveCall = call;
        try (Response resp = call.execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                return null;
            }
            return new JSONObject(resp.body().string());
        } finally {
            if (mActiveCall == call) {
                mActiveCall = null;
            }
        }
    }
}
