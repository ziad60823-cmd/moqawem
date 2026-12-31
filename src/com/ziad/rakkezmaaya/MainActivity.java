package com.ziad.rakkezmaaya;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.app.ActivityManager;
import android.app.NotificationManager;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.content.pm.PackageManager;
import java.util.Calendar;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.JsResult;
import android.webkit.JsPromptResult;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.widget.Toast;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.ScrollView;
import android.view.Gravity;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.text.Editable;
import android.text.TextWatcher;
import org.json.JSONObject;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.content.res.AssetFileDescriptor;
import android.os.PowerManager;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.util.Base64;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.security.MessageDigest;
import android.content.ContentValues;
import android.os.Environment;
import android.provider.MediaStore;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;
import org.json.JSONArray;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;


public class MainActivity extends Activity {
    private static final int REQ_FILE = 1001;
    private static final int REQ_GOOGLE = 1002;
    private static final int REQ_GALLERY = 1003;
    private Intent pendingGalleryIntent;
    // القيمة الحقيقية بتتحقن وقت البناء من متغير البيئة GOOGLE_WEB_CLIENT_ID (مش في الريبو)
    private static final String GOOGLE_WEB_CLIENT_ID = "__GOOGLE_WEB_CLIENT_ID__";
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private volatile boolean chooserIsStudyFile = false;
    private volatile boolean sessionActive = false;
    private volatile boolean leftDuringSession = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // إبقاء الشاشة مضيئة أثناء الجلسة بس (SessionBridge)
        webView = new WebView(this);
        webView.setBackgroundColor(0xFF0D2A36);
        // منع انعكاس محتوى الـWebView (صفحة الـPDF) في بيئة عربية RTL
        webView.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setContentView(webView);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        // الصفحة بتتخدم من أصل https داخلي (appassets) والملف المحفوظ
        // من نفس الأصل، فمش محتاجين وصول لملفات الجهاز من الصفحة.
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                // الشاشة الرئيسية ما تتنقلش بره التطبيق أبدًا، عشان جسور
                // أندرويد ما توصلش لأي صفحة خارجية.
                Uri u = request == null ? null : request.getUrl();
                boolean ok = u != null && "https".equals(u.getScheme())
                        && "appassets.androidplatform.net".equals(u.getHost());
                return !ok;
            }
            @Override public void onReceivedError(WebView view,
                    android.webkit.WebResourceRequest request,
                    android.webkit.WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    recordNonFatal("webview_main_error_"
                            + (error == null ? 0 : error.getErrorCode()), null);
                }
            }
            @Override public boolean onRenderProcessGone(WebView view,
                    android.webkit.RenderProcessGoneDetail detail) {
                recordNonFatal("webview_render_gone", null);
                // ما نقفلش التطبيق كله: نعيد إنشاء الأكتيفيتي والجلسة
                // المحفوظة ترجع من التخزين.
                try { view.destroy(); } catch (Exception ignored) {}
                runOnUiThread(() -> { try { recreate(); } catch (Exception ignored) {} });
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                try {
                    Uri u = request.getUrl();
                    // حارس POST/redirect: الإطار الرئيسي ما يخرجش بره أصل
                    // التطبيق أبدًا عشان الجسور ما توصلش لصفحة خارجية.
                    String dest = request.getRequestHeaders() == null ? null
                        : request.getRequestHeaders().get("Sec-Fetch-Dest");
                    if (!request.isForMainFrame() && dest != null
                            && (dest.equals("iframe") || dest.equals("frame"))
                            && (u == null || !"appassets.androidplatform.net".equals(u.getHost()))) {
                        return new WebResourceResponse("text/plain", "utf-8", 403,
                            "Forbidden", null, new java.io.ByteArrayInputStream(new byte[0]));
                    }
                    if (request.isForMainFrame() && (u == null
                            || !"https".equals(u.getScheme())
                            || !"appassets.androidplatform.net".equals(u.getHost()))) {
                        return new WebResourceResponse("text/plain", "utf-8", 403,
                            "Forbidden", null, new java.io.ByteArrayInputStream(new byte[0]));
                    }
                    if (u != null && "https".equals(u.getScheme())
                            && "appassets.androidplatform.net".equals(u.getHost())) {
                        String path = u.getPath() == null ? "" : u.getPath();
                        if (path.startsWith("/assets/")) return serveAsset(path.substring(8));
                        if (path.startsWith("/files/")) {
                            String range = request.getRequestHeaders() == null ? null
                                : request.getRequestHeaders().get("Range");
                            return serveStoredFile(range);
                        }
                    }
                } catch (Exception e) { recordNonFatal("webview_intercept", e); }
                return super.shouldInterceptRequest(view, request);
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            // شبكة أمان أخيرة (personal.33): الواجهة نفسها ما بقتش تستخدم
            // نوافذ النظام، فده بس لو مكتبة أو كود قديم ناداها، عشان ما
            // يظهرش سطر رابط الصفحة فوق النافذة أبدًا.
            @Override public boolean onJsAlert(WebView v, String url,
                    String message, JsResult result) {
                result.confirm();
                try {
                    v.evaluateJavascript("window.showAlert&&showAlert("
                        + jsQuote(message) + ")", null);
                } catch (Exception ignored) {}
                return true;
            }
            @Override public boolean onJsConfirm(WebView v, String url,
                    String message, JsResult result) {
                try {
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle(tr("Anti-distraction", "Anti-distraction"))
                        .setMessage(message)
                        .setPositiveButton(tr("حسنًا", "OK"),
                            (d, w) -> result.confirm())
                        .setNegativeButton(tr("إلغاء", "Cancel"),
                            (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                } catch (Exception e) { result.cancel(); }
                return true;
            }
            @Override public boolean onJsPrompt(WebView v, String url,
                    String message, String defaultValue, JsPromptResult result) {
                result.cancel();
                return true;
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i;
                try { i = p.createIntent(); }
                catch (Exception e) { i = new Intent(Intent.ACTION_OPEN_DOCUMENT); }
                i.setAction(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                boolean wantJson = false, wantPhoto = false, wantAudio = false;
                try {
                    String[] types = p.getAcceptTypes();
                    boolean any = false, allImage = true, allAudio = true, anyJson = false;
                    if (types != null) for (String ty : types) {
                        if (ty == null || ty.trim().isEmpty()) continue;
                        String t = ty.toLowerCase();
                        any = true;
                        if (t.contains("json")) anyJson = true;
                        if (!t.contains("image")) allImage = false;
                        if (!(t.contains("audio") || t.contains("mp3")
                                || t.contains("ogg") || t.contains("m4a"))) allAudio = false;
                    }
                    // ملف المذاكرة فيه image/* ضمن قائمة مستندات، فالصورة
                    // بس لما كل الأنواع صور، والصوت بس لما كلها صوت.
                    wantJson = anyJson && !allImage && !allAudio
                            && types != null && types.length <= 2;
                    wantPhoto = any && allImage;
                    wantAudio = any && allAudio;
                } catch (Exception ignored) {}
                chooserIsStudyFile = !wantJson && !wantPhoto && !wantAudio;
                if (wantJson) {
                    i.setType("*/*");
                    i.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"application/json", "text/plain"});
                } else if (wantAudio) {
                    i.setType("audio/*");
                    i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "audio/mpeg", "audio/ogg", "audio/mp4", "audio/x-m4a", "audio/*"});
                } else if (wantPhoto) {
                    i.setType("image/*");
                } else {
                    i.setType("*/*");
                    i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "image/*", "video/*"});
                }
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                // صورة الحساب من المعرض: نطلب إذن المعرض الأول قبل فتحه
                // زي ما طلب زياد، ولو اترفض ما بنفتحش حاجة.
                if (wantPhoto && !hasGalleryPermission()) {
                    pendingGalleryIntent = i;
                    try {
                        requestPermissions(new String[]{galleryPermission()}, REQ_GALLERY);
                    } catch (Exception e) {
                        pendingGalleryIntent = null;
                        if (fileCallback != null) fileCallback.onReceiveValue(null);
                        fileCallback = null;
                    }
                    return true;
                }
                launchFileChooser(i, wantJson, wantAudio, wantPhoto);
                return true;
            }
        });
        webView.addJavascriptInterface(new DndBridge(), "AndroidDND");
        webView.addJavascriptInterface(new StoreBridge(), "AndroidStore");
        webView.addJavascriptInterface(new PdfBridge(), "AndroidPdf");
        webView.addJavascriptInterface(new FileBridge(), "AndroidFile");
        webView.addJavascriptInterface(new SessionBridge(), "AndroidSession");
        webView.addJavascriptInterface(new UpdateBridge(), "AndroidUpdate");
        // لو التطبيق اتقفل فجأة وهو في جلسة، عدم الإزعاج ممكن يفضل شغال.
        // أول ما يفتح: لو مفيش جلسة نشطة محفوظة، اقفل عدم الإزعاج اللي التطبيق شغّله.
        try {
            String active = getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                    .getString("active", "");
            SharedPreferences prefs0 = getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE);
            if ((active == null || active.isEmpty()) && prefs0.getBoolean("dndOurs", false)) {
                NotificationManager nm = (NotificationManager)
                        getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                    int prev = prefs0.getInt("dndPrev", NotificationManager.INTERRUPTION_FILTER_ALL);
                    nm.setInterruptionFilter(prev > 0 ? prev
                            : NotificationManager.INTERRUPTION_FILTER_ALL);
                }
                prefs0.edit().putBoolean("dndOurs", false).apply();
            }
        } catch (Exception ignored) {}
        webView.addJavascriptInterface(new BackupBridge(), "AndroidBackup");
        webView.addJavascriptInterface(new GoogleBridge(), "AndroidGoogle");
        webView.addJavascriptInterface(new ShareBridge(), "AndroidShare");
        webView.addJavascriptInterface(new NotifyBridge(), "AndroidNotify");
        webView.addJavascriptInterface(new SoundBridge(), "AndroidSound");
        webView.addJavascriptInterface(new AudioBridge(), "AndroidAudio");
        webView.addJavascriptInterface(new PlatformBridge(), "AndroidPlatform");
        webView.addJavascriptInterface(new LessonBridge(), "AndroidLesson");
        NotifyHelper.ensureChannel(this);
        try {
            String active0 = getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                    .getString("active", "");
            sessionActive = active0 != null && !active0.isEmpty();
        } catch (Exception ignored) {}
        android.webkit.WebBackForwardList restored = null;
        if (b != null) { try { restored = webView.restoreState(b); } catch (Exception ignored) {} }
        if (restored == null) webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }


    // ===== إشعارات تحفيزية: يومي 7 مساءً + تذكير بعد الخروج الطارئ =====

    // ===== مؤثرات صوتية محلية من assets/sounds =====
    private MediaPlayer ambientPlayer;
    private PowerManager.WakeLock ambientWakeLock;
    private String galleryPermission() {
        return Build.VERSION.SDK_INT >= 33
            ? "android.permission.READ_MEDIA_IMAGES"
            : "android.permission.READ_EXTERNAL_STORAGE";
    }
    private boolean hasGalleryPermission() {
        try {
            return checkSelfPermission(galleryPermission())
                == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) { return false; }
    }
    private void launchFileChooser(Intent i, boolean wantJson,
            boolean wantAudio, boolean wantPhoto) {
        try {
            startActivityForResult(Intent.createChooser(i,
                wantJson ? tr("اختار ملف النسخة الاحتياطية", "Choose the backup file")
                : wantAudio ? tr("اختار ملف صوتي", "Choose an audio file")
                : wantPhoto ? tr("اختار صورة من المعرض", "Choose a photo from the gallery")
                : tr("اختار ملف المذاكرة", "Choose a study file")), REQ_FILE);
        } catch (Exception e) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = null;
            Toast.makeText(MainActivity.this,
                tr("مفيش تطبيق لاختيار الملفات", "No app available to pick files"),
                Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onRequestPermissionsResult(int req,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(req, permissions, grantResults);
        if (req != REQ_GALLERY) return;
        Intent i = pendingGalleryIntent;
        pendingGalleryIntent = null;
        boolean granted = grantResults != null && grantResults.length > 0
            && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted && i != null) {
            launchFileChooser(i, false, false, true);
        } else {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = null;
            Toast.makeText(MainActivity.this,
                tr("من غير إذن المعرض مش هنقدر نختار صورة. الصورة ما اتغيرتش.",
                   "Without gallery permission we cannot choose a photo. Your photo is unchanged."),
                Toast.LENGTH_LONG).show();
        }
    }
    private MediaPlayer playAsset(String name, boolean loop, float vol) {
        try {
            AssetFileDescriptor afd = getAssets().openFd("sounds/" + name + ".ogg");
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            try { mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()); } catch (Exception ignored) {}
            mp.setLooping(loop);
            mp.setVolume(vol, vol);
            mp.prepare();
            mp.start();
            return mp;
        } catch (Exception e) { return null; }
    }
    public class SoundBridge {
        @JavascriptInterface public void playEffect(final String name) {
            runOnUiThread(() -> {
                if (!("click".equals(name) || "start".equals(name) || "end".equals(name))) return;
                final MediaPlayer mp = playAsset(name, false, 0.8f);
                if (mp != null) mp.setOnCompletionListener(m -> { try { m.release(); } catch (Exception ignored) {} });
            });
        }
        @JavascriptInterface public void playAmbient(final String name) {
            runOnUiThread(() -> {
                stopAmbientInternal();
                String asset = "sea".equals(name) ? "ocean" : name;
                if (!("rain".equals(asset) || "ocean".equals(asset))) return;
                ambientPlayer = playAsset(asset, true, 0f);
                fadeAmbientTo(0.5f);
                if (ambientPlayer != null) {
                    try {
                        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                        if (pm != null) {
                            ambientWakeLock = pm.newWakeLock(
                                PowerManager.PARTIAL_WAKE_LOCK, "Anti-distraction:ambient");
                            ambientWakeLock.acquire(4 * 60 * 60 * 1000L);
                        }
                    } catch (Exception ignored) {}
                }
            });
        }
        @JavascriptInterface public void stopAmbient() {
            runOnUiThread(() -> stopAmbientInternal());
        }
        @JavascriptInterface public void stopAll() {
            runOnUiThread(() -> stopAmbientInternal());
        }
    }
    private final android.os.Handler fadeHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable fadeRunnable;
    private float ambientVol = 0f;
    private void fadeAmbientTo(final float target) {
        if (fadeRunnable != null) fadeHandler.removeCallbacks(fadeRunnable);
        final long t0 = System.currentTimeMillis();
        final float from = ambientVol;
        fadeRunnable = new Runnable() {
            @Override public void run() {
                float k = Math.min(1f, (System.currentTimeMillis() - t0) / 300f);
                ambientVol = from + (target - from) * k;
                if (ambientPlayer != null) {
                    try { ambientPlayer.setVolume(ambientVol, ambientVol); } catch (Exception ignored) {}
                }
                if (k < 1f) fadeHandler.postDelayed(this, 30);
            }
        };
        fadeHandler.post(fadeRunnable);
    }
    private void stopAmbientInternal() {
        if (ambientPlayer != null) {
            final MediaPlayer mp = ambientPlayer;
            ambientPlayer = null;
            fadeAmbientTo(0f);
            fadeHandler.postDelayed(() -> {
                try { mp.stop(); } catch (Exception ignored) {}
                try { mp.release(); } catch (Exception ignored) {}
            }, 320);
        }
        if (ambientWakeLock != null) {
            try { if (ambientWakeLock.isHeld()) ambientWakeLock.release(); } catch (Exception ignored) {}
            ambientWakeLock = null;
        }
    }

    // ===== أصوات مضافة من المستخدم في filesDir/custom_sounds =====
    private File customSoundsDir() {
        File d = new File(getFilesDir(), "custom_sounds");
        if (!d.exists()) d.mkdirs();
        return d;
    }
    private String safeSoundId(String id) {
        return id == null ? "" : id.replaceAll("[^A-Za-z0-9_-]", "");
    }
    private File customSoundFile(String id) {
        String safe = safeSoundId(id);
        if (safe.isEmpty()) return null;
        File[] files = customSoundsDir().listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            if (dot > 0 && n.substring(0, dot).equals(safe)) return f;
        }
        return null;
    }
    private boolean playCustomSoundInternal(String id) {
        File f = customSoundFile(id);
        if (f == null || !f.exists() || f.length() == 0) return false;
        try {
            stopAmbientInternal();
            MediaPlayer mp = new MediaPlayer();
            try { mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()); } catch (Exception ignored) {}
            mp.setDataSource(f.getAbsolutePath());
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            mp.prepare();
            mp.start();
            ambientPlayer = mp;
            fadeAmbientTo(0.5f);
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    ambientWakeLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "Anti-distraction:ambient");
                    ambientWakeLock.acquire(4 * 60 * 60 * 1000L);
                }
            } catch (Exception ignored) {}
            return true;
        } catch (Exception e) { return false; }
    }
    public class AudioBridge {
        @JavascriptInterface public String saveCustomSound(String base64, String name) {
            JSONObject o = new JSONObject();
            try {
                String n = name == null ? "" : name;
                String lower = n.toLowerCase(java.util.Locale.US);
                String ext = lower.endsWith(".mp3") ? "mp3"
                        : lower.endsWith(".ogg") ? "ogg"
                        : lower.endsWith(".m4a") ? "m4a" : "";
                if (ext.isEmpty()) { o.put("ok", false); o.put("error", "type"); return o.toString(); }
                File[] existing = customSoundsDir().listFiles();
                if (existing != null && existing.length >= 5) {
                    o.put("ok", false); o.put("error", "count"); return o.toString();
                }
                byte[] data = Base64.decode(base64 == null ? "" : base64, Base64.DEFAULT);
                if (data.length == 0) { o.put("ok", false); o.put("error", "empty"); return o.toString(); }
                if (data.length > 20L * 1024 * 1024) {
                    o.put("ok", false); o.put("error", "size"); return o.toString();
                }
                String id = "cs" + System.currentTimeMillis();
                File dest = new File(customSoundsDir(), id + "." + ext);
                try (FileOutputStream out = new FileOutputStream(dest)) { out.write(data); }
                o.put("ok", true); o.put("id", id); o.put("name", n);
                o.put("path", dest.getAbsolutePath()); o.put("size", dest.length());
                return o.toString();
            } catch (Exception e) {
                try { o.put("ok", false); o.put("error", "io"); } catch (Exception ignored) {}
                return o.toString();
            }
        }
        @JavascriptInterface public String listCustomSounds() {
            JSONArray arr = new JSONArray();
            try {
                File[] files = customSoundsDir().listFiles();
                if (files != null) {
                    java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                    for (File f : files) {
                        String n = f.getName(); int dot = n.lastIndexOf('.');
                        JSONObject o = new JSONObject();
                        o.put("id", dot > 0 ? n.substring(0, dot) : n);
                        o.put("name", n);
                        o.put("path", f.getAbsolutePath());
                        o.put("size", f.length());
                        arr.put(o);
                    }
                }
            } catch (Exception ignored) {}
            return arr.toString();
        }
        @JavascriptInterface public boolean deleteCustomSound(String id) {
            File f = customSoundFile(id);
            if (f == null) return false;
            stopAmbientInternal();
            try { return f.delete(); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean playCustomSound(final String id) {
            final boolean[] ok = {false};
            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            runOnUiThread(() -> { ok[0] = playCustomSoundInternal(id); latch.countDown(); });
            try { latch.await(3, java.util.concurrent.TimeUnit.SECONDS); } catch (Exception ignored) {}
            return ok[0];
        }
    }

    public class NotifyBridge {
        @JavascriptInterface public void requestPermission() {
            // JS بيخزّن علم «اتطلب» قبل النداء، فالطلب بيظهر مرة واحدة بس أبدًا
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                            != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(
                        new String[]{"android.permission.POST_NOTIFICATIONS"}, 2001);
                }
            });
        }
        @JavascriptInterface public void scheduleDaily(String lang) {
            NotifyHelper.saveLang(MainActivity.this, lang);
            NotifyHelper.scheduleDaily(MainActivity.this);
        }
        @JavascriptInterface public void schedule(int hour, int minute, String daysCsv) {
            NotifyHelper.schedule(MainActivity.this, hour, minute, daysCsv);
        }
        @JavascriptInterface public void cancelAll() {
            NotifyHelper.cancelAll(MainActivity.this);
        }
        @JavascriptInterface public boolean isAllowed() {
            return Build.VERSION.SDK_INT < 33
                || checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        @JavascriptInterface public void scheduleEmergency(String subject, String lang) {
            NotifyHelper.saveLang(MainActivity.this, lang);
            NotifyHelper.scheduleEmergency(MainActivity.this, subject);
        }
        @JavascriptInterface public void cancelEmergency() {
            NotifyHelper.cancelEmergency(MainActivity.this);
        }
    }

    public static class NotifyHelper {
        static final String CHANNEL = "moqawem_reminders";
        static final int ID_DAILY = 7001, ID_EMERGENCY = 7002;
        static final String[] AR = {
            "يلا يا بطل، جلسة تركيز واحدة النهاردة تقرّبك من هدفك",
            "الموبايل بيستناك تسرح، وانت أقوى منه. افتح وابدأ جلسة",
            "خمسة وعشرين دقيقة تركيز بس، وبعدها ارتاح وانت فخور",
            "سلسلة أيامك مستنياك تكملها النهاردة",
            "اللي ذاكرته امبارح بيتنسى لو ما كملتش النهاردة",
            "ابدأ صغير: جولة واحدة بس، والباقي هييجي لوحده",
            "هدفك اليومي لسه ما خلصش، لسه فيه وقت تكمله"};
        static final String[] EN = {
            "One focus session today brings you closer to your goal, champion",
            "Your phone is waiting for you to drift, and you are stronger. Open and start",
            "Just 25 minutes of focus, then rest proud",
            "Your day streak is waiting for you to extend it today",
            "What you studied yesterday fades if you skip today",
            "Start small: one round only, the rest follows",
            "Your daily goal is not done yet, there is still time"};

        static void saveLang(Context c, String lang) {
            c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE).edit()
                .putString("notifyLang", "en".equals(lang) ? "en" : "ar").apply();
        }
        static boolean english(Context c) {
            SharedPreferences p = c.getSharedPreferences("rakkez_stats",
                Context.MODE_PRIVATE);
            String lang = p.getString("lang", "");
            if (lang == null || lang.isEmpty()) lang = p.getString("notifyLang", "ar");
            return "en".equals(lang);
        }
        static boolean sessionRunning(Context c) {
            String a = c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                .getString("active", "");
            return a != null && !a.isEmpty();
        }
        static void ensureChannel(Context c) {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager)
                    c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                    nm.createNotificationChannel(new NotificationChannel(
                        CHANNEL, "Anti-distraction", NotificationManager.IMPORTANCE_DEFAULT));
                }
            }
        }
        static PendingIntent alarmPi(Context c, int id, String kind, String subject) {
            Intent i = new Intent(c, ReminderReceiver.class);
            i.putExtra("kind", kind);
            if (subject != null) i.putExtra("subject", subject);
            return PendingIntent.getBroadcast(c, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        static void setAlarm(Context c, long at, PendingIntent pi) {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            try {
                boolean exactOk = Build.VERSION.SDK_INT < 31
                    || am.canScheduleExactAlarms();
                if (exactOk && Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                    return;
                }
            } catch (Exception ignored) {}
            // fallback تقريبي لو صلاحية المنبهات الدقيقة مش متاحة (أندرويد 14+)
            if (Build.VERSION.SDK_INT >= 23)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.set(AlarmManager.RTC_WAKEUP, at, pi);
        }
        static final int ID_STUDY_BASE = 7100;
        static java.util.List<String> savedSchedule(Context c) {
            String raw = c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                .getString("notifySchedule", "");
            java.util.List<String> out = new ArrayList<>();
            if (raw != null && !raw.isEmpty())
                for (String e : raw.split(";")) if (!e.isEmpty() && !"off".equals(e)) out.add(e);
            return out;
        }
        static void persistSchedule(Context c, java.util.List<String> list) {
            StringBuilder sb = new StringBuilder();
            for (String e : list) { if (sb.length() > 0) sb.append(';'); sb.append(e); }
            c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE).edit()
                .putString("notifySchedule", sb.toString()).apply();
        }
        static long nextOccurrence(int hour, int minute, java.util.Set<Integer> days) {
            Calendar now = Calendar.getInstance();
            for (int add = 0; add <= 7; add++) {
                Calendar cal = Calendar.getInstance();
                cal.add(Calendar.DAY_OF_YEAR, add);
                cal.set(Calendar.HOUR_OF_DAY, hour);
                cal.set(Calendar.MINUTE, minute);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                if (cal.getTimeInMillis() > now.getTimeInMillis()
                        && days.contains(cal.get(Calendar.DAY_OF_WEEK)))
                    return cal.getTimeInMillis();
            }
            return 0;
        }
        static java.util.Set<Integer> parseDays(String daysCsv) {
            java.util.Set<Integer> days = new java.util.HashSet<>();
            if (daysCsv != null) for (String d : daysCsv.split(",")) {
                try { int v = Integer.parseInt(d.trim());
                    if (v >= 1 && v <= 7) days.add(v); } catch (Exception ignored) {}
            }
            if (days.isEmpty()) for (int i = 1; i <= 7; i++) days.add(i);
            return days;
        }
        static void armEntry(Context c, int idx, String entry) {
            String[] parts = entry.split(":", 3);
            if (parts.length < 3) return;
            int h, m;
            try { h = Math.max(0, Math.min(23, Integer.parseInt(parts[0])));
                  m = Math.max(0, Math.min(59, Integer.parseInt(parts[1]))); }
            catch (Exception e) { return; }
            long at = nextOccurrence(h, m, parseDays(parts[2]));
            if (at <= 0) return;
            Intent i = new Intent(c, ReminderReceiver.class);
            i.putExtra("kind", "study");
            i.putExtra("entry", entry);
            PendingIntent pi = PendingIntent.getBroadcast(c, ID_STUDY_BASE + idx, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            setAlarm(c, at, pi);
        }
        static void schedule(Context c, int hour, int minute, String daysCsv) {
            ensureChannel(c);
            hour = Math.max(0, Math.min(23, hour));
            minute = Math.max(0, Math.min(59, minute));
            String cleanDays = "";
            if (daysCsv != null) {
                java.util.Set<Integer> ds = parseDays(daysCsv);
                StringBuilder db = new StringBuilder();
                for (int d = 1; d <= 7; d++) if (ds.contains(d)) {
                    if (db.length() > 0) db.append(','); db.append(d);
                }
                cleanDays = db.toString();
            }
            String entry = hour + ":" + minute + ":" + cleanDays;
            java.util.List<String> list = savedSchedule(c);
            final String prefix = hour + ":" + minute + ":";
            list.removeIf(e -> e.startsWith(prefix));
            if (list.size() >= 50) list.remove(0);
            list.add(entry);
            persistSchedule(c, list);
            armEntry(c, list.indexOf(entry), entry);
        }
        static void cancelAll(Context c) {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(alarmPi(c, ID_DAILY, "daily", null));
            if (am != null) for (int i = 0; i < 50; i++) {
                Intent in = new Intent(c, ReminderReceiver.class);
                PendingIntent pi = PendingIntent.getBroadcast(c, ID_STUDY_BASE + i, in,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.cancel(pi);
            }
            // إشعار الخروج الطارئ مش بيتلغي هنا؛ "off" علامة إيقاف صريح
            c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE).edit()
                .putString("notifySchedule", "off").apply();
        }
        static void rescheduleAll(Context c) {
            String raw = c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                .getString("notifySchedule", "");
            if ("off".equals(raw)) return; // المستخدم قفل التذكير بنفسه
            java.util.List<String> list = savedSchedule(c);
            if (list.isEmpty()) { scheduleDaily(c); return; }
            for (int i = 0; i < list.size(); i++) armEntry(c, i, list.get(i));
        }
        static void scheduleDaily(Context c) {
            ensureChannel(c);
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 19);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= System.currentTimeMillis())
                cal.add(Calendar.DAY_OF_YEAR, 1);
            setAlarm(c, cal.getTimeInMillis(), alarmPi(c, ID_DAILY, "daily", null));
        }
        static void scheduleEmergency(Context c, String subject) {
            ensureChannel(c);
            setAlarm(c, System.currentTimeMillis() + 30L * 60L * 1000L,
                alarmPi(c, ID_EMERGENCY, "emergency", subject));
        }
        static void cancelEmergency(Context c) {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(alarmPi(c, ID_EMERGENCY, "emergency", null));
        }
        static void show(Context c, int id, String title, String text) {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) return;
            ensureChannel(c);
            Intent open = new Intent(c, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL)
                : new Notification.Builder(c);
            int icon = c.getResources().getIdentifier("ic_launcher", "mipmap", c.getPackageName());
            Notification n = b.setSmallIcon(icon != 0 ? icon
                    : android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).build();
            NotificationManager nm = (NotificationManager)
                c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, n);
        }
    }

    public static class ReminderReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            String kind = i.getStringExtra("kind");
            boolean en = NotifyHelper.english(c);
            if ("emergency".equals(kind)) {
                if (NotifyHelper.sessionRunning(c)) return; // رجع يذاكر، مفيش إزعاج
                String subject = i.getStringExtra("subject");
                String text = en
                    ? "You cut a session short half an hour ago. Come back and finish"
                        + (subject != null && !subject.isEmpty() ? " " + subject : " it")
                    : "قطعت جلسة من نص ساعة. ارجع وكمّل"
                        + (subject != null && !subject.isEmpty() ? " " + subject : " اللي بدأته");
                NotifyHelper.show(c, NotifyHelper.ID_EMERGENCY,
                    en ? "Anti-distraction" : "Anti-distraction", text);
            } else if ("study".equals(kind) || "daily".equals(kind)) {
                String raw = c.getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                        .getString("notifySchedule", "");
                if ("off".equals(raw)) return;
                // تذكير مذاكرة بمعاد مختار (أو اليومي القديم): لو جلسة شغالة ما يزعجش
                if (!NotifyHelper.sessionRunning(c)) {
                    int day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
                    String[] texts = en ? NotifyHelper.EN : NotifyHelper.AR;
                    NotifyHelper.show(c, NotifyHelper.ID_DAILY,
                        en ? "Anti-distraction" : "Anti-distraction", texts[day % texts.length]);
                }
                if ("study".equals(kind)) {
                    String entry = i.getStringExtra("entry");
                    java.util.List<String> list = NotifyHelper.savedSchedule(c);
                    int idx = entry == null ? -1 : list.indexOf(entry);
                    if (idx >= 0) NotifyHelper.armEntry(c, idx, entry);
                } else if ("daily".equals(kind)) NotifyHelper.scheduleDaily(c);
            }
        }
    }

    public static class BootReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            String act = i.getAction();
            if (Intent.ACTION_BOOT_COMPLETED.equals(act)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)
                    || Intent.ACTION_TIME_CHANGED.equals(act)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(act))
                NotifyHelper.rescheduleAll(c);
        }
    }


    // ===== personal.30: متصفح تعليمي مقفول على نطاق المنصة =====
    private FrameLayout platformOverlay;
    private WebView platformView;
    private TextView platformTimer;
    private Handler platformHandler;
    private long platformStartedAt;
    private int platformSeconds;
    private String platformHost = "";
    private String platformMode = "platform";
    private Button platformDoneBtn;
    private boolean platformError = false;
    // وضع تركيز المنصة (personal.34): الخروج بكتابة السبب بس أو لما الوقت يخلص
    private LinearLayout platformExitPanel;
    private EditText platformReasonInput;
    private Button platformExitConfirm;
    private TextView platformExitCount;
    private TextView platformExitInfo;
    private Handler platformExitHandler;
    private boolean platformExitReady = false;
    private TextView platformPercent;
    private ScrollView platformScroll;
    private ScrollView platformExitScroll;
    private double ytMaxPct = 0;
    private String ytCurVid = "";

    private boolean platformHostAllowed(String host) {
        if (host == null) return false;
        String h = host.toLowerCase();
        if (h.equals(platformHost) || h.endsWith("." + platformHost)) return true;
        // نطاقات تسجيل دخول معروفة بس، عشان دخول المنصة ما يقعش
        String[] auth = {"accounts.google.com", "login.microsoftonline.com",
            "appleid.apple.com"};
        for (String a : auth) if (h.equals(a)) return true;
        return false;
    }

    private void closePlatform() { closePlatform("", false, true); }

    private void closePlatform(String reason, boolean done, boolean notify) {
        if (platformHandler != null) platformHandler.removeCallbacksAndMessages(null);
        if (platformExitHandler != null) platformExitHandler.removeCallbacksAndMessages(null);
        int sec = platformStartedAt > 0
            ? (int) Math.min(platformSeconds, (android.os.SystemClock.elapsedRealtime() - platformStartedAt) / 1000) : 0;
        if (platformOverlay != null) {
            android.view.ViewParent p = platformOverlay.getParent();
            if (p instanceof android.view.ViewGroup)
                ((android.view.ViewGroup) p).removeView(platformOverlay);
            platformOverlay = null;
        }
        if (platformView != null) {
            try {
                platformView.stopLoading();
                android.view.ViewParent vp = platformView.getParent();
                if (vp instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) vp).removeView(platformView);
                platformView.destroy();
            } catch (Exception ignored) {}
            platformView = null;
        }
        try { CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false); }
        catch (Exception ignored) {}
        platformExitPanel = null; platformReasonInput = null;
        platformPercent = null; platformScroll = null; platformExitScroll = null; platformExitInfo = null; ytMaxPct = 0; ytCurVid = "";
        platformExitConfirm = null; platformExitCount = null;
        platformExitReady = false;
        platformStartedAt = 0;
        String mode = platformMode; platformMode = "platform"; platformHost = "";
        platformDoneBtn = null; platformError = false;
        if (notify && "youtube".equals(mode)) {
            jsCall("window.onYouTubeClosed30&&onYouTubeClosed30(" + sec + ","
                + JSONObject.quote(reason == null ? "" : reason) + "," + (done ? "true" : "false") + ")");
        } else if (notify) jsCall("window.onPlatformClosed30&&onPlatformClosed30(" + sec + ","
            + JSONObject.quote(reason == null ? "" : reason) + "," + (done ? "true" : "false") + ")");
    }


    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
    private GradientDrawable roundedBg(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }
    private void styleBarButton(Button b, int fill, int textColor) {
        b.setBackground(roundedBg(fill, 0, 12));
        b.setTextColor(textColor);
        b.setTextSize(16);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setMinHeight(0); b.setMinimumHeight(0);
        b.setPadding(dp(16), dp(11), dp(16), dp(11));
        b.setAllCaps(false);
    }
    // لوحة سبب الخروج بنفس شكل personal.34 بالظبط (كارت أحمر مدوّر،
    // عنوان في النص، رجّعني للتركيز، سبب الخروج، تأكيد الخروج)
    private LinearLayout buildExitPanel(String titleAr, String titleEn) {
        platformExitPanel = new LinearLayout(MainActivity.this);
        platformExitPanel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bg.setGradientCenter(0.5f, 0f);
        bg.setGradientRadius(dp(420));
        bg.setColors(new int[]{0xFF5A2430, 0xFF0B2430});
        bg.setCornerRadius(dp(16));
        bg.setStroke(Math.max(1, dp(1)), 0xFFAA3333);
        platformExitPanel.setBackground(bg);
        platformExitPanel.setPadding(dp(12), dp(10), dp(12), dp(10));
        platformExitPanel.setVisibility(View.GONE);
        TextView exitTitle = new TextView(MainActivity.this);
        exitTitle.setText(tr(titleAr, titleEn));
        exitTitle.setTextColor(0xFFFFD7DE);
        exitTitle.setTextSize(16);
        exitTitle.setTypeface(Typeface.DEFAULT_BOLD);
        exitTitle.setGravity(Gravity.CENTER);
        platformExitPanel.addView(exitTitle);
        platformExitInfo = new TextView(MainActivity.this);
        platformExitInfo.setTextColor(0xFF8FE3F5);
        platformExitInfo.setTextSize(15);
        platformExitInfo.setTypeface(Typeface.DEFAULT_BOLD);
        platformExitInfo.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        infoLp.topMargin = dp(2);
        platformExitPanel.addView(platformExitInfo, infoLp);
        syncExitInfo();
        platformExitCount = new TextView(MainActivity.this);
        platformExitCount.setTextColor(0xFFF3C6CD);
        platformExitCount.setTextSize(13);
        platformExitCount.setGravity(Gravity.CENTER);
        platformExitCount.setVisibility(View.GONE);
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        countLp.topMargin = dp(4);
        platformExitPanel.addView(platformExitCount, countLp);
        Button backToFocus = new Button(MainActivity.this);
        backToFocus.setText(tr("رجّعني للتركيز", "Back to focus"));
        backToFocus.setBackground(roundedBg(0xFF35B6D9, 0, 14));
        backToFocus.setTextColor(0xFF04222E);
        backToFocus.setTextSize(15);
        backToFocus.setTypeface(Typeface.DEFAULT_BOLD);
        backToFocus.setAllCaps(false);
        backToFocus.setPadding(dp(10), dp(10), dp(10), dp(10));
        backToFocus.setOnClickListener(v -> hidePlatformExit());
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        backLp.rightMargin = dp(6);
        TextView reasonLabel = new TextView(MainActivity.this);
        reasonLabel.setText(tr("سبب الخروج", "Reason for leaving"));
        reasonLabel.setTextColor(0xFFF3C6CD);
        reasonLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = dp(2);
        reasonLabel.setVisibility(View.GONE);
        platformReasonInput = new EditText(MainActivity.this);
        platformReasonInput.setHint(tr("اكتب السبب", "Write the reason"));
        platformReasonInput.setTextColor(Color.WHITE);
        platformReasonInput.setHintTextColor(0xFFBFEAF5);
        platformReasonInput.setTextSize(16);
        platformReasonInput.setSingleLine(true);
        platformReasonInput.setBackground(roundedBg(0xFF0B2430, 0xFF2C637A, 12));
        platformReasonInput.setPadding(dp(11), dp(9), dp(11), dp(9));
        platformReasonInput.setFilters(new android.text.InputFilter[]{
            new android.text.InputFilter.LengthFilter(200)});
        platformReasonInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) { checkPlatformExit(); }
        });
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = dp(6);
        platformExitPanel.addView(platformReasonInput, inputLp);
        platformExitConfirm = new Button(MainActivity.this);
        platformExitConfirm.setText(tr("تأكيد الخروج", "Confirm exit"));
        platformExitConfirm.setTextSize(15);
        platformExitConfirm.setAllCaps(false);
        platformExitConfirm.setPadding(dp(10), dp(10), dp(10), dp(10));
        platformExitConfirm.setEnabled(false);
        platformExitConfirm.setAlpha(0.45f);
        platformExitConfirm.setOnClickListener(v -> {
            String r = platformReasonInput == null ? ""
                : platformReasonInput.getText().toString().trim();
            if (!platformExitReady || r.isEmpty()) return;
            closePlatform(r, false, true);
        });
        LinearLayout.LayoutParams confirmLp = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        confirmLp.leftMargin = dp(6);
        LinearLayout btnRow = new LinearLayout(MainActivity.this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.addView(backToFocus, backLp);
        btnRow.addView(platformExitConfirm, confirmLp);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(8);
        platformExitPanel.addView(btnRow, rowLp);
        checkPlatformExit();
        return platformExitPanel;
    }
    private LinearLayout.LayoutParams exitPanelLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10); lp.bottomMargin = dp(10);
        return lp;
    }

    private void syncExitInfo() {
        if (platformExitInfo == null) return;
        String timer = platformTimer == null ? "" : String.valueOf(platformTimer.getText());
        String pct = platformPercent == null ? "" : String.valueOf(platformPercent.getText());
        String info = (timer + " " + pct).trim();
        platformExitInfo.setText(info);
        platformExitInfo.setVisibility(info.isEmpty() ? View.GONE : View.VISIBLE);
    }
    private void checkPlatformExit() {
        if (platformExitConfirm == null) return;
        String r = platformReasonInput == null ? ""
            : platformReasonInput.getText().toString().trim();
        boolean ready = !r.isEmpty();
        platformExitConfirm.setEnabled(platformExitReady && ready);
        platformExitConfirm.setAlpha(platformExitReady && ready ? 1f : 0.45f);
        if (ready) {
            platformExitConfirm.setBackground(roundedBg(0xFFFF4D5E, 0xFFFF8A94, 14));
            platformExitConfirm.setTextColor(Color.WHITE);
        } else {
            platformExitConfirm.setBackground(roundedBg(0x00000000, 0xFF2C637A, 14));
            platformExitConfirm.setTextColor(0xFFBFEAF5);
        }
    }

    // زرار الخروج وزر الرجوع في وضع التركيز يودّوا لكتابة السبب، مش قفل صامت.
    // المخرج دايمًا موجود وشغال: سبب مكتوب + تأكيد بعد عدّاد تحذير، من غير باسورد.
    private void showPlatformExit() {
        if (platformOverlay == null || platformExitPanel == null) return;
        platformExitPanel.setVisibility(View.VISIBLE);
        syncExitInfo();
        if (platformExitScroll != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)
                platformExitScroll.getLayoutParams();
            lp.height = FrameLayout.LayoutParams.WRAP_CONTENT;
            platformExitScroll.setLayoutParams(lp);
            platformExitScroll.setVisibility(View.VISIBLE);
            if (platformScroll != null) platformScroll.scrollTo(0, 0);
            platformExitScroll.post(() -> {
                if (platformExitScroll != null) platformExitScroll.scrollTo(0, 0);
            });
        }
        platformExitReady = false;
        checkPlatformExit();
        if (platformExitHandler != null) platformExitHandler.removeCallbacksAndMessages(null);
        platformExitHandler = new Handler(Looper.getMainLooper());
        final int[] left = {5};
        Runnable tick = new Runnable() {
            @Override public void run() {
                if (platformExitPanel == null
                        || platformExitPanel.getVisibility() != View.VISIBLE) return;
                if (platformExitCount != null) {
                    platformExitCount.setVisibility(left[0] > 0 ? View.VISIBLE : View.GONE);
                    platformExitCount.setText(left[0] > 0
                        ? tr("استنى " + (char) ('\u0660' + left[0]) + " ثواني وفكّر قبل ما تأكد الخروج",
                             "Wait " + left[0] + " seconds and think before confirming")
                        : "");
                }
                if (left[0] <= 0) { platformExitReady = true; checkPlatformExit(); return; }
                left[0]--;
                platformExitHandler.postDelayed(this, 1000);
            }
        };
        platformExitHandler.post(tick);
        if (platformExitScroll == null && platformScroll != null
                && platformExitPanel != null) {
            platformScroll.post(() -> {
                if (platformScroll != null && platformExitPanel != null)
                    platformScroll.smoothScrollTo(0,
                        Math.max(0, platformExitPanel.getTop() - dp(14)));
            });
        }
        if (platformReasonInput != null) platformReasonInput.requestFocus();
    }

    private void hidePlatformExit() {
        if (platformExitHandler != null) platformExitHandler.removeCallbacksAndMessages(null);
        platformExitReady = false;
        if (platformExitPanel != null) platformExitPanel.setVisibility(View.GONE);
        if (platformExitScroll != null) platformExitScroll.setVisibility(View.GONE);
        checkPlatformExit();
    }

    public class PlatformBridge {
        @JavascriptInterface public void open(final String url, final String host,
                final int seconds, final String lang) {
            runOnUiThread(() -> {
                try {
                    Uri u = Uri.parse(url == null ? "" : url);
                    if (!"https".equals(u.getScheme()) || u.getHost() == null) return;
                    // النطاق المسموح بييجي من الرابط نفسه، مش من باراميتر
                    if (platformOverlay != null) closePlatform("", false, false);
                    platformHost = u.getHost().toLowerCase();
                    platformSeconds = Math.max(60, Math.min(4 * 3600, seconds));

                    platformOverlay = new FrameLayout(MainActivity.this);
                    platformOverlay.setBackgroundColor(0xFF0D2A36);
                    LinearLayout col = new LinearLayout(MainActivity.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout bar = new LinearLayout(MainActivity.this);
                    bar.setOrientation(LinearLayout.HORIZONTAL);
                    bar.setBackgroundColor(0xFF14394A);
                    int pad = (int) (10 * getResources().getDisplayMetrics().density);
                    bar.setPadding(pad, pad, pad, pad);
                    platformTimer = new TextView(MainActivity.this);
                    platformTimer.setTextColor(Color.WHITE);
                    platformTimer.setTextSize(20);
                    platformTimer.setText("--:--");
                    TextView title = new TextView(MainActivity.this);
                    title.setText(platformHost);
                    title.setTextColor(0xFFBFEAF5);
                    title.setPadding(pad, 0, pad, 0);
                    title.setMaxLines(1);
                    title.setEllipsize(TextUtils.TruncateAt.END);
                    Button close = new Button(MainActivity.this);
                    close.setText(tr("خروج طارئ", "Emergency exit"));
                    styleBarButton(close, 0xFF5A2430, 0xFFFFD7DE);
                    close.setOnClickListener(v -> showPlatformExit());
                    bar.addView(platformTimer);
                    bar.addView(title, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    bar.addView(close);
                    col.addView(bar);

                    platformView = new WebView(MainActivity.this);
                    WebSettings ps = platformView.getSettings();
                    ps.setJavaScriptEnabled(true);
                    ps.setDomStorageEnabled(true);
                    ps.setDatabaseEnabled(true);
                    ps.setMediaPlaybackRequiresUserGesture(false);
                    ps.setAllowFileAccess(false);
                    ps.setAllowContentAccess(false);
                    ps.setSupportZoom(true);
                    ps.setBuiltInZoomControls(true);
                    ps.setDisplayZoomControls(false);
                    ps.setLoadWithOverviewMode(true);
                    ps.setUseWideViewPort(true);
                    try { CookieManager.getInstance().setAcceptCookie(true);
                          CookieManager.getInstance().setAcceptThirdPartyCookies(platformView, true);
                    } catch (Exception ignored) {}
                    platformView.setWebChromeClient(new WebChromeClient() {
                        @Override public boolean onCreateWindow(WebView v, boolean isDialog,
                                boolean isUserGesture, android.os.Message resultMsg) {
                            // روابط _blank تتفتح في نفس العرض المقفول لو مسموحة
                            WebView.HitTestResult hit = v.getHitTestResult();
                            String extra = hit == null ? null : hit.getExtra();
                            if (extra != null) {
                                Uri t = Uri.parse(extra);
                                if ("https".equals(t.getScheme()) && platformHostAllowed(t.getHost())) {
                                    v.loadUrl(extra);
                                    return false;
                                }
                            }
                            Toast.makeText(MainActivity.this,
                                tr("اللينك ده بره المنصة ومقفول", "That link is outside the platform and blocked"),
                                Toast.LENGTH_LONG).show();
                            return false;
                        }
                    });
                    platformView.setDownloadListener((u2, ua, cd, mime, len) ->
                        Toast.makeText(MainActivity.this,
                            tr("التنزيل مقفول في المتصفح التعليمي", "Downloads are blocked in the study browser"),
                            Toast.LENGTH_LONG).show());
                    platformView.setWebViewClient(new WebViewClient() {
                        @Override public WebResourceResponse shouldInterceptRequest(
                                WebView v, WebResourceRequest req) {
                            // حارس redirect/POST للإطار الرئيسي
                            try {
                                if (req != null && req.isForMainFrame()) {
                                    Uri t = req.getUrl();
                                    String th = t == null || t.getHost() == null ? ""
                                        : t.getHost().toLowerCase();
                                    String tp = t == null || t.getPath() == null ? "" : t.getPath();
                                    boolean fbLogin = (th.equals("www.facebook.com")
                                            || th.equals("m.facebook.com"))
                                        && (tp.startsWith("/login") || tp.startsWith("/dialog"));
                                    if (t == null || !"https".equals(t.getScheme())
                                            || (!platformHostAllowed(t.getHost()) && !fbLogin)) {
                                        return new WebResourceResponse("text/plain", "utf-8", 403,
                                            "Forbidden", null,
                                            new java.io.ByteArrayInputStream(new byte[0]));
                                    }
                                }
                            } catch (Exception ignored) {}
                            return super.shouldInterceptRequest(v, req);
                        }
                        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                            Uri t = req.getUrl();
                            String sch = t == null ? "" : t.getScheme();
                            if (!"https".equals(sch)) return true;
                            if (platformHostAllowed(t.getHost())) return false;
                            // فيسبوك لصفحات الدخول بس، مش تصفح الفييد
                            String th = t.getHost() == null ? "" : t.getHost().toLowerCase();
                            String tp = t.getPath() == null ? "" : t.getPath();
                            if ((th.equals("www.facebook.com") || th.equals("m.facebook.com"))
                                    && (tp.startsWith("/login") || tp.startsWith("/dialog")
                                        || tp.contains("/dialog/oauth"))) return false;
                            Toast.makeText(MainActivity.this,
                                tr("اللينك ده بره المنصة ومقفول", "That link is outside the platform and blocked"),
                                Toast.LENGTH_LONG).show();
                            return true;
                        }
                    });
                    // لوحة كتابة سبب الخروج (مخفية لحد ما يدوس خروج أو رجوع)
                    col.addView(buildExitPanel("هتخرج قبل ما وقت الجلسة يخلص؟",
                        "Leaving before the session time is up?"), exitPanelLp());
                    col.addView(platformView, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
                    platformOverlay.addView(col, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                    addContentView(platformOverlay, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                    platformStartedAt = android.os.SystemClock.elapsedRealtime();
                    platformView.loadUrl(url);
                    platformHandler = new Handler(Looper.getMainLooper());
                    Runnable tick = new Runnable() {
                        @Override public void run() {
                            if (platformOverlay == null) return;
                            long left = platformSeconds
                                - (android.os.SystemClock.elapsedRealtime() - platformStartedAt) / 1000;
                            if (left <= 0) {
                                Toast.makeText(MainActivity.this,
                                    tr("خلص وقت الجلسة", "Session time is up"), Toast.LENGTH_LONG).show();
                                closePlatform("", true, true); return;
                            }
                            if (platformTimer != null)
                                platformTimer.setText(String.format(java.util.Locale.US,
                                    "%02d:%02d", left / 60, left % 60));
                            syncExitInfo();
                            platformHandler.postDelayed(this, 500);
                        }
                    };
                    platformHandler.post(tick);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                        tr("المنصة ما فتحتش جوه التطبيق", "The platform did not open inside the app"),
                        Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    // ===== يوتيوب في WebView منفصلة من غير جسور التطبيق =====
    // الصفحة دي فيها جسر صغير واحد بس (نسبة/حالة الفيديو)، فكود يوتيوب
    // ما يقدرش يوصل لمخزن التطبيق ولا أي جسر تاني.
    public class LessonPlayerBridge {
        @JavascriptInterface public void progress(final double pos, final double dur,
                final int state, final String vid) {
            if (vid != null && !vid.isEmpty() && !vid.equals(ytCurVid)) {
                ytCurVid = vid; ytMaxPct = 0;
            }
            if (Double.isFinite(pos) && Double.isFinite(dur) && dur > 0 && pos > 0)
                ytMaxPct = Math.max(ytMaxPct,
                    Math.min(100, Math.min(pos, dur) / dur * 100));
            final int pct = ytMaxPct >= 99 ? 100 : (int) Math.floor(ytMaxPct);
            runOnUiThread(() -> {
                if (platformPercent != null) {
                    String num = String.valueOf(pct);
                    if (!NotifyHelper.english(MainActivity.this)) {
                        StringBuilder b = new StringBuilder();
                        for (char c : num.toCharArray())
                            b.append(c >= '0' && c <= '9'
                                ? (char) ('\u0660' + (c - '0')) : c);
                        num = b.toString();
                    }
                    platformPercent.setText(tr("— وصلت " + num + "٪",
                        "— Reached " + pct + "%"));
                    syncExitInfo();
                }
            });
            jsCall("window.onYouTubeProgress30&&onYouTubeProgress30(" + pos + "," + dur
                + "," + state + "," + JSONObject.quote(vid == null ? "" : vid) + ")");
        }
        @JavascriptInterface public void ended() {
            jsCall("window.onYouTubeEnded30&&onYouTubeEnded30()");
        }
        @JavascriptInterface public void error(final int code) {
            jsCall("window.onYouTubeError30&&onYouTubeError30(" + code + ")");
        }
    }

    public class LessonBridge {
        @JavascriptInterface public void setErrorVisible() {
            runOnUiThread(() -> {
                platformError = true;
                if (platformDoneBtn != null) {
                    platformDoneBtn.setText(tr("اخرج من الجلسة", "Leave the session"));
                    platformDoneBtn.setVisibility(View.VISIBLE);
                }
            });
        }
        @JavascriptInterface public void setDoneVisible(final boolean visible) {
            runOnUiThread(() -> {
                boolean ok = visible && (!"youtube".equals(platformMode)
                    || ytMaxPct >= 99 || platformError);
                if (platformDoneBtn != null)
                    platformDoneBtn.setVisibility(ok ? View.VISIBLE : View.GONE);
                if (ok) hidePlatformExit();
            });
        }
        @JavascriptInterface public void openYouTube(final String videoId, final String list,
                final int startSec, final String title) {
            runOnUiThread(() -> {
                try {
                    String vid = videoId == null ? "" : videoId.trim();
                    String lst = list == null ? "" : list.trim();
                    if (!vid.matches("[A-Za-z0-9_-]{6,20}")) vid = "";
                    if (!lst.matches("[A-Za-z0-9_-]{10,60}")) lst = "";
                    if (vid.isEmpty() && lst.isEmpty()) return;
                    if (platformOverlay != null) closePlatform("", false, false);
                    platformMode = "youtube";
                    platformHost = "youtube.com";
                    platformSeconds = 4 * 3600;
                    platformOverlay = new FrameLayout(MainActivity.this);
                    platformOverlay.setBackgroundColor(0xFF0D2A36);
                    platformScroll = new ScrollView(MainActivity.this);
                    platformScroll.setFillViewport(true);
                    ytMaxPct = 0; ytCurVid = vid;
                    LinearLayout col = new LinearLayout(MainActivity.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setPadding(dp(14), dp(14), dp(14), dp(14));
                    TextView titleView = new TextView(MainActivity.this);
                    titleView.setText(title == null ? "YouTube" : title);
                    titleView.setTextColor(0xFF8FE3F5);
                    titleView.setTextSize(19);
                    titleView.setTypeface(Typeface.DEFAULT_BOLD);
                    titleView.setMaxLines(2);
                    titleView.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(titleView);
                    LinearLayout bar = new LinearLayout(MainActivity.this);
                    bar.setOrientation(LinearLayout.HORIZONTAL);
                    bar.setGravity(Gravity.CENTER_VERTICAL);
                    bar.setBackground(roundedBg(0xFF0B2430, 0xFF35B6D9, 14));
                    bar.setPadding(dp(12), dp(10), dp(12), dp(10));
                    TextView focusText = new TextView(MainActivity.this);
                    focusText.setText(tr(
                        "وضع تركيز: ما تخرجش غير لما الفيديو يخلص أو تكتب سبب الخروج.",
                        "Focus mode: do not leave until the video ends or you write the reason."));
                    focusText.setTextColor(0xFFBFEAF5);
                    focusText.setTextSize(14);
                    focusText.setMaxLines(2);
                    focusText.setEllipsize(TextUtils.TruncateAt.END);
                    focusText.setPadding(0, 0, dp(8), 0);
                    bar.addView(focusText, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    platformTimer = new TextView(MainActivity.this);
                    platformTimer.setTextColor(Color.WHITE);
                    platformTimer.setTextSize(18);
                    platformTimer.setTypeface(Typeface.DEFAULT_BOLD);
                    platformTimer.setText("00:00");
                    bar.addView(platformTimer);
                    platformPercent = new TextView(MainActivity.this);
                    platformPercent.setTextColor(0xFF8FE3F5);
                    platformPercent.setTextSize(16);
                    platformPercent.setTypeface(Typeface.DEFAULT_BOLD);
                    platformPercent.setPadding(dp(6), 0, dp(8), 0);
                    platformPercent.setText(tr("— وصلت ٠٪", "— Reached 0%"));
                    bar.addView(platformPercent);
                    platformDoneBtn = new Button(MainActivity.this);
                    platformDoneBtn.setText(tr("الفيديو خلص، اخرج", "Video finished, leave"));
                    styleBarButton(platformDoneBtn, 0xFF35B6D9, 0xFF04222E);
                    platformDoneBtn.setVisibility(View.GONE);
                    platformDoneBtn.setOnClickListener(v -> {
                        if (platformError) {
                            if (platformReasonInput != null)
                                platformReasonInput.setText(tr("الفيديو مش متاح", "Video unavailable"));
                            showPlatformExit();
                        } else closePlatform("", true, true);
                    });
                    bar.addView(platformDoneBtn);
                    Button close = new Button(MainActivity.this);
                    close.setText(tr("خروج طارئ", "Emergency exit"));
                    styleBarButton(close, 0xFF5A2430, 0xFFFFD7DE);
                    close.setOnClickListener(v -> showPlatformExit());
                    bar.addView(close);
                    LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    barLp.topMargin = dp(10); barLp.bottomMargin = dp(10);
                    col.addView(bar, barLp);
                    platformView = new WebView(MainActivity.this);
                    WebSettings ps = platformView.getSettings();
                    ps.setJavaScriptEnabled(true);
                    ps.setDomStorageEnabled(true);
                    ps.setMediaPlaybackRequiresUserGesture(false);
                    ps.setAllowFileAccess(false);
                    ps.setAllowContentAccess(false);
                    ps.setLoadWithOverviewMode(true);
                    ps.setUseWideViewPort(true);
                    platformView.addJavascriptInterface(new LessonPlayerBridge(), "LessonPlayer");
                    platformView.setWebChromeClient(new WebChromeClient());
                    platformView.setWebViewClient(new WebViewClient() {
                        @Override public boolean shouldOverrideUrlLoading(WebView v,
                                WebResourceRequest req) {
                            Uri t = req == null ? null : req.getUrl();
                            String h = t == null || t.getHost() == null ? ""
                                : t.getHost().toLowerCase();
                            boolean ok = t != null && "https".equals(t.getScheme())
                                && (h.equals("youtube.com") || h.endsWith(".youtube.com")
                                    || h.equals("youtube-nocookie.com")
                                    || h.endsWith(".youtube-nocookie.com")
                                    || h.equals("youtu.be"));
                            return !ok;
                        }
                    });
                    int playerW = getResources().getDisplayMetrics().widthPixels - dp(28);
                    int playerH = Math.max(dp(180), playerW * 9 / 16);
                    platformView.setBackgroundColor(0xFF000000);
                    platformView.setClipToOutline(true);
                    platformView.setOutlineProvider(new android.view.ViewOutlineProvider() {
                        @Override public void getOutline(View view, android.graphics.Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
                        }
                    });
                    col.addView(platformView, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, playerH));
                    platformScroll.addView(col, new ScrollView.LayoutParams(
                        ScrollView.LayoutParams.MATCH_PARENT,
                        ScrollView.LayoutParams.WRAP_CONTENT));
                    platformOverlay.addView(platformScroll, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                    // لوحة سبب الخروج: كارت صغير فوق زي أول نسخة، ما بيغطيش
                    // الفيديو، والوقت والنسبة باينين جواه والفيديو تحته
                    platformExitScroll = new ScrollView(MainActivity.this);
                    platformExitScroll.setVisibility(View.GONE);
                    platformExitScroll.addView(buildExitPanel(
                        "هتخرج قبل ما الفيديو يخلص؟",
                        "Leaving before the video ends?"),
                        new ScrollView.LayoutParams(
                            ScrollView.LayoutParams.MATCH_PARENT,
                            ScrollView.LayoutParams.WRAP_CONTENT));
                    FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
                    sheetLp.gravity = Gravity.TOP;
                    sheetLp.leftMargin = dp(14); sheetLp.rightMargin = dp(14);
                    sheetLp.topMargin = dp(10);
                    platformOverlay.addView(platformExitScroll, sheetLp);
                    addContentView(platformOverlay, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                    platformStartedAt = android.os.SystemClock.elapsedRealtime();
                    String html = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                        + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                        + "<style>html,body{margin:0;background:#000;height:100%}"
                        + "#p{width:100%;height:100%}iframe{width:100%;height:100%;border:0}</style>"
                        + "</head><body><div id='p'></div>"
                        + "<script src='https://www.youtube.com/iframe_api'></script>"
                        + "<script>var player,state=-1;"
                        + "function onYouTubeIframeAPIReady(){player=new YT.Player('p',{"
                        + "host:'https://www.youtube-nocookie.com',"
                        + (vid.isEmpty() ? "" : "videoId:'" + vid + "',")
                        + "playerVars:{rel:0,modestbranding:1,playsinline:1,autoplay:1,mute:0,start:"
                        + Math.max(0, startSec)
                        + (lst.isEmpty() ? "" : ",listType:'playlist',list:'" + lst + "'")
                        + "},events:{onReady:function(e){try{e.target.unMute();e.target.setVolume(100);}catch(x){}},"
                        + "onStateChange:function(e){state=e.data;"
                        + "if(e.data===YT.PlayerState.PLAYING){try{player.unMute();player.setVolume(100);}catch(x){}}"
                        + "if(e.data===YT.PlayerState.ENDED){var last=true;"
                        + "try{var pl=player.getPlaylist()||[];var idx=player.getPlaylistIndex();"
                        + "if(pl.length&&idx>=0&&idx<pl.length-1)last=false;}catch(x){}"
                        + "if(last)LessonPlayer.ended();}},"
                        + "onError:function(e){LessonPlayer.error(e.data||0);}}});"
                        + "setInterval(function(){try{if(!player||!player.getCurrentTime)return;"
                        + "var vd=player.getVideoData?player.getVideoData():{};"
                        + "LessonPlayer.progress(player.getCurrentTime()||0,"
                        + "player.getDuration()||0,state,(vd&&vd.video_id)||'');}catch(x){}},1000);}"
                        + "</script></body></html>";
                    platformView.loadDataWithBaseURL(
                        "https://www.youtube-nocookie.com/", html, "text/html", "utf-8", null);
                    platformHandler = new Handler(Looper.getMainLooper());
                    Runnable tick = new Runnable() {
                        @Override public void run() {
                            if (platformOverlay == null || !"youtube".equals(platformMode)) return;
                            long el = (android.os.SystemClock.elapsedRealtime()
                                - platformStartedAt) / 1000;
                            if (platformTimer != null)
                                platformTimer.setText(String.format(java.util.Locale.US,
                                    "%02d:%02d", el / 60, el % 60));
                            syncExitInfo();
                            platformHandler.postDelayed(this, 500);
                        }
                    };
                    platformHandler.post(tick);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                        tr("الفيديو ما فتحش جوه التطبيق", "The video did not open inside the app"),
                        Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    public class ShareBridge {
        @JavascriptInterface public void shareText(final String text) {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_SUBJECT, tr("Anti-distraction", "Anti-distraction"));
                    i.putExtra(Intent.EXTRA_TEXT, text == null ? "" : text);
                    startActivity(Intent.createChooser(i, tr("شارك جلستك", "Share your session")));
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, tr("مفيش تطبيق للمشاركة", "No app available for sharing"),
                            Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    public class StoreBridge {
        private SharedPreferences prefs() {
            return getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE);
        }
        private boolean reserved(String key) {
            return key == null || key.length() > 100
                || key.equals("dndOurs") || key.equals("dndPrev")
                || key.equals("notifySchedule") || key.startsWith("notify_");
        }
        @JavascriptInterface public String get(String key) {
            if (reserved(key)) return "";
            try { String v = prefs().getString(key, ""); return v == null ? "" : v; }
            catch (ClassCastException e) { return ""; }
        }
        @JavascriptInterface public void set(String key, String value) {
            if (reserved(key) || value == null || value.length() > 2000000) return;
            prefs().edit().putString(key, value).apply();
        }
    }


    // ===== مخزن ملفات عام: أي نوع ملف مذاكرة يتحفظ في filesDir =====
    // الملف نفسه في current.bin والاسم والـmime في current.meta.json جنبه،
    // فبيرجع بعد قفل التطبيق وفتحه. ملفات النسخ القديمة (current.pdf أو
    // current.bin مع pdfFileName في الـprefs) بتترحّل عند أول قراءة.
    private File storedFile() {
        File f = new File(getFilesDir(), "current.bin");
        if (!f.exists() || f.length() == 0) {
            File legacy = new File(getFilesDir(), "current.pdf");
            if (legacy.exists() && legacy.length() > 0) return legacy;
        }
        return f;
    }
    private File metaFile() { return new File(getFilesDir(), "current.meta.json"); }
    private JSONObject readMeta() {
        try {
            File m = metaFile();
            if (m.exists() && m.length() > 0) {
                byte[] data = new byte[(int) m.length()];
                try (FileInputStream in = new FileInputStream(m)) {
                    int off = 0, n;
                    while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
                }
                return new JSONObject(new String(data, "UTF-8"));
            }
        } catch (Exception ignored) {}
        // ترحيل من الآلية القديمة: الاسم كان في الـprefs والملف current.pdf/bin
        JSONObject o = new JSONObject();
        try {
            String name = getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE)
                    .getString("pdfFileName", "");
            o.put("name", name == null ? "" : name);
            o.put("mime", guessMime(name));
            if (storedFile().exists() && storedFile().length() > 0) writeMeta(o);
        } catch (Exception ignored) {}
        return o;
    }
    private void writeMeta(JSONObject o) {
        try (FileOutputStream out = new FileOutputStream(metaFile())) {
            out.write(o.toString().getBytes("UTF-8"));
        } catch (Exception ignored) {}
        try {
            getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE).edit()
                    .putString("pdfFileName", o.optString("name", ""))
                    .putString("fileMime", o.optString("mime", "")).apply();
        } catch (Exception ignored) {}
    }
    private String guessMime(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.US);
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (n.endsWith(".doc")) return "application/msword";
        if (n.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if (n.endsWith(".ppt")) return "application/vnd.ms-powerpoint";
        if (n.endsWith(".xlsx")) return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (n.endsWith(".xls")) return "application/vnd.ms-excel";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".mkv")) return "video/x-matroska";
        if (n.endsWith(".3gp")) return "video/3gpp";
        if (n.endsWith(".m4v")) return "video/mp4";
        if (n.endsWith(".avi")) return "video/x-msvideo";
        return "application/octet-stream";
    }
    private String normMime(String mime, String name) {
        String g = guessMime(name);
        if (mime == null || mime.isEmpty() || "application/octet-stream".equals(mime)) return g;
        String m = mime.toLowerCase();
        // قائمة سماح: HTML/SVG بسكربت ما يتقدمش على أصل التطبيق أبدًا
        boolean allowed = m.equals("application/pdf")
            || m.startsWith("application/vnd.openxmlformats-officedocument")
            || m.equals("application/msword") || m.equals("application/vnd.ms-powerpoint")
            || m.equals("application/vnd.ms-excel")
            || (m.startsWith("image/") && !m.contains("svg"))
            || m.startsWith("video/") || m.startsWith("audio/");
        if (!allowed) return g;
        if (!"application/octet-stream".equals(g) && !m.startsWith(g.split("/")[0] + "/")) return g;
        return m;
    }
    private String storedFileUrl() {
        String name = readMeta().optString("name", "");
        return "https://appassets.androidplatform.net/files/"
                + (name == null || name.isEmpty() ? "current" : Uri.encode(name));
    }
    private boolean hasStoredFile() {
        File f = storedFile(); return f.exists() && f.length() > 0;
    }
    private void clearStoredFile() {
        try { new File(getFilesDir(), "current.bin").delete(); } catch (Exception ignored) {}
        try { new File(getFilesDir(), "current.pdf").delete(); } catch (Exception ignored) {}
        try { metaFile().delete(); } catch (Exception ignored) {}
        getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE).edit()
                .remove("pdfFileName").remove("fileMime").apply();
    }
    // نسخ مباشر من URI المنتقي لملف في filesDir، من غير base64 في الذاكرة،
    // فالفيديو الكبير ما يتقلش على الذاكرة.
    private void savePickedFile(Uri u, String mime) {
        File tmp = new File(getFilesDir(), "current.tmp");
        try (InputStream in = getContentResolver().openInputStream(u);
             FileOutputStream out = new FileOutputStream(tmp)) {
            if (in == null) return;
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } catch (Exception e) { try { tmp.delete(); } catch (Exception ignored) {} return; }
        String name = "";
        try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) name = c.getString(i);
            }
        } catch (Exception ignored) {}
        File dest = new File(getFilesDir(), "current.bin");
        File bak = new File(getFilesDir(), "current.bak");
        try { bak.delete(); } catch (Exception ignored) {}
        boolean hadOld = dest.exists() && dest.renameTo(bak);
        if (!tmp.renameTo(dest)) {
            try { tmp.delete(); } catch (Exception ignored) {}
            if (hadOld) { try { bak.renameTo(dest); } catch (Exception ignored) {} }
            return;
        }
        try { bak.delete(); } catch (Exception ignored) {}
        try { new File(getFilesDir(), "current.pdf").delete(); } catch (Exception ignored) {}
        JSONObject o = new JSONObject();
        try {
            o.put("name", name == null ? "" : name);
            o.put("mime", normMime(mime, name));
        } catch (Exception ignored) {}
        writeMeta(o);
    }
    public class FileBridge {
        @JavascriptInterface public boolean saveFile(String base64, String name, String mime) {
            try {
                if (base64 == null || base64.length() > 45_000_000) return false;
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                File tmp = new File(getFilesDir(), "current.tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(data); }
                File dest = new File(getFilesDir(), "current.bin");
                File bak = new File(getFilesDir(), "current.bak");
                try { bak.delete(); } catch (Exception ignored) {}
                boolean hadOld = dest.exists() && dest.renameTo(bak);
                if (!tmp.renameTo(dest)) {
                    try { tmp.delete(); } catch (Exception ignored) {}
                    if (hadOld) { try { bak.renameTo(dest); } catch (Exception ignored) {} }
                    return false;
                }
                try { bak.delete(); } catch (Exception ignored) {}
                try { new File(getFilesDir(), "current.pdf").delete(); } catch (Exception ignored) {}
                JSONObject o = new JSONObject();
                o.put("name", name == null ? "" : name);
                o.put("mime", normMime(mime, name));
                writeMeta(o);
                return true;
            } catch (Exception e) { return false; }
        }
        @JavascriptInterface public String getFile() {
            try {
                JSONObject meta = readMeta();
                JSONObject o = new JSONObject();
                File f = storedFile();
                boolean has = f.exists() && f.length() > 0;
                o.put("has", has);
                o.put("name", meta.optString("name", ""));
                o.put("mime", normMime(meta.optString("mime", ""), meta.optString("name", "")));
                o.put("size", has ? f.length() : 0);
                o.put("url", storedFileUrl());
                // الفيديو والملفات الكبيرة ما تعديش base64؛ بتتعرض باللينك المحلي
                boolean big = has && (f.length() > 30L * 1024 * 1024
                        || o.optString("mime", "").startsWith("video/"));
                if (has && !big) {
                    byte[] data = new byte[(int) f.length()];
                    try (FileInputStream in = new FileInputStream(f)) {
                        int off = 0, n;
                        while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
                    }
                    o.put("base64", Base64.encodeToString(data, Base64.NO_WRAP));
                } else o.put("base64", "");
                return o.toString();
            } catch (Exception e) { return "{\"has\":false,\"name\":\"\",\"mime\":\"\",\"base64\":\"\",\"size\":0}"; }
        }
        @JavascriptInterface public void clearFile() { clearStoredFile(); }
        @JavascriptInterface public boolean hasFile() { return hasStoredFile(); }
        @JavascriptInterface public String fileName() { return readMeta().optString("name", ""); }
        @JavascriptInterface public String fileMime() {
            JSONObject m = readMeta();
            return m.optString("mime", guessMime(m.optString("name", "")));
        }
        @JavascriptInterface public long fileSize() {
            try { return storedFile().length(); } catch (Exception e) { return 0; }
        }
        @JavascriptInterface public String fileUrl() { return storedFileUrl(); }
    }
    // AndroidPdf يفضل للتوافق، وبيشتغل على نفس المخزن العام
    public class PdfBridge {
        @JavascriptInterface public boolean hasPdf() { return hasStoredFile(); }
        @JavascriptInterface public String pdfName() { return readMeta().optString("name", ""); }
        @JavascriptInterface public String getPdfBase64() {
            try {
                File f = storedFile();
                if (!f.exists() || f.length() == 0 || f.length() > 30L * 1024 * 1024) return "";
                byte[] data = new byte[(int) f.length()];
                try (FileInputStream in = new FileInputStream(f)) {
                    int off = 0, n;
                    while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
                }
                return Base64.encodeToString(data, Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }
        @JavascriptInterface public long fileSize() {
            try { return storedFile().length(); } catch (Exception e) { return 0; }
        }
        @JavascriptInterface public void removePdf() { clearStoredFile(); }
    }

    // ===== خدمة الملفات المحلية على دومين appassets (بديل WebViewAssetLoader
    // من غير مكتبة androidx.webkit) مع دعم Range عشان تقديم الفيديو يشتغل =====
    private WebResourceResponse serveAsset(String name) {
        try {
            String safe = name.replaceAll("[^A-Za-z0-9._/-]", "");
            if (safe.isEmpty() || safe.contains("..") || safe.startsWith("/")
                    || safe.contains("//")) return null;
            InputStream in = getAssets().open(safe);
            String mime = safe.endsWith(".html") ? "text/html"
                    : safe.endsWith(".js") ? "application/javascript"
                    : safe.endsWith(".ogg") ? "audio/ogg"
                    : safe.endsWith(".png") ? "image/png" : guessMime(safe);
            java.util.Map<String, String> h = new java.util.HashMap<>();
            h.put("Cache-Control", "no-store");
            return new WebResourceResponse(mime, "UTF-8", 200, "OK", h, in);
        } catch (Exception e) { recordNonFatal("serve_asset", e); return null; }
    }
    private static class BoundedInputStream extends InputStream {
        private final InputStream in; private long remaining;
        BoundedInputStream(InputStream in, long length) { this.in = in; this.remaining = length; }
        @Override public int read() throws java.io.IOException {
            if (remaining <= 0) return -1;
            int r = in.read(); if (r >= 0) remaining--; return r;
        }
        @Override public int read(byte[] b, int off, int len) throws java.io.IOException {
            if (remaining <= 0) return -1;
            int r = in.read(b, off, (int) Math.min(len, remaining));
            if (r > 0) remaining -= r; return r;
        }
        @Override public int available() throws java.io.IOException {
            return (int) Math.min(remaining, in.available());
        }
        @Override public void close() throws java.io.IOException { in.close(); }
    }
    private WebResourceResponse serveStoredFile(String range) {
        try {
            File f = storedFile();
            if (!f.exists() || f.length() == 0)
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                        new java.util.HashMap<String, String>(),
                        new java.io.ByteArrayInputStream(new byte[0]));
            JSONObject meta = readMeta();
            String mime = normMime(meta.optString("mime", ""), meta.optString("name", ""));
            long total = f.length(), start = 0, end = total - 1;
            boolean partial = false;
            if (range != null && range.startsWith("bytes=")) {
                String spec = range.substring(6).trim();
                if (spec.contains(",")) spec = spec.substring(0, spec.indexOf(',')).trim();
                int dash = spec.indexOf('-');
                if (dash >= 0) {
                    String a = spec.substring(0, dash).trim(), b = spec.substring(dash + 1).trim();
                    if (a.isEmpty() && !b.isEmpty()) {
                        long suffix = Long.parseLong(b);
                        start = Math.max(0, total - suffix);
                    } else {
                        if (!a.isEmpty()) start = Long.parseLong(a);
                        if (!b.isEmpty()) end = Math.min(end, Long.parseLong(b));
                    }
                    partial = true;
                }
            }
            if (start > end || start >= total)
                return new WebResourceResponse("text/plain", "UTF-8", 416, "Range Not Satisfiable",
                        new java.util.HashMap<String, String>(),
                        new java.io.ByteArrayInputStream(new byte[0]));
            FileInputStream fis = new FileInputStream(f);
            long skipped = 0;
            while (skipped < start) {
                long n = fis.skip(start - skipped);
                if (n <= 0) { if (fis.read() < 0) break; n = 1; }
                skipped += n;
            }
            long len = end - start + 1;
            java.util.Map<String, String> h = new java.util.HashMap<>();
            h.put("Accept-Ranges", "bytes");
            h.put("Content-Length", String.valueOf(len));
            h.put("Cache-Control", "no-store");
            h.put("Content-Disposition", "inline");
            h.put("Content-Security-Policy", "sandbox");
            h.put("X-Content-Type-Options", "nosniff");
            if (partial) h.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
            return new WebResourceResponse(mime, null, partial ? 206 : 200,
                    partial ? "Partial Content" : "OK", h, new BoundedInputStream(fis, len));
        } catch (Exception e) { recordNonFatal("serve_stored_file", e); return null; }
    }

    private boolean isPinned() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            return am != null && am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
        } catch (Exception e) { return false; }
    }

    private void showExitPrompt() {
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                    "if(window.showExitPrompt)window.showExitPrompt();", null);
            }
        });
    }

    // أثناء الجلسة: تثبيت الشاشة (Screen Pinning) عشان الهوم والتطبيقات
    // الأخيرة ما يخرّجوش زياد على طول. أول مرة أندرويد بيطلب تأكيده بنفسه،
    // ولو رفض التثبيت مش هنقدر نمنع الهوم، فبنطلّع طلب كتابة سبب الخروج أول ما يرجع.
    public class SessionBridge {
        @JavascriptInterface public void setActive(boolean active) {
            sessionActive = active;
            runOnUiThread(() -> {
                try {
                    if (active) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } catch (Exception ignored) {}
                // الجلسة بالعرض (landscape) عشان الـPDF يبان كبير،
                // وبره الجلسة التطبيق طولي زي ما هو
                try {
                    setRequestedOrientation(active
                        ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                } catch (Exception ignored) {}
                try {
                    if (active) {
                        if (!isPinned()) startLockTask();
                    } else if (isPinned()) {
                        stopLockTask();
                    }
                } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public boolean isPinnedJs() { return isPinned(); }
        @JavascriptInterface public void setOrientation(final String mode) {
            runOnUiThread(() -> {
                try {
                    if ("portrait".equals(mode)) {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                    } else if ("landscape".equals(mode)) {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                    }
                } catch (Exception ignored) {}
            });
        }
    }

    public class DndBridge {
        private int prevFilter = -1;
        @JavascriptInterface public boolean isGranted() {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.isNotificationPolicyAccessGranted();
        }
        // يُستدعى فقط لما زياد يدوس زرار السماح بنفسه، مش مع كل بدء جلسة
        @JavascriptInterface public void request() {
            runOnUiThread(() -> {
                if (isGranted()) return;
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public boolean enable() {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null || !nm.isNotificationPolicyAccessGranted()) return false;
            SharedPreferences prefs = getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE);
            if (!prefs.getBoolean("dndOurs", false)) {
                prevFilter = nm.getCurrentInterruptionFilter();
                prefs.edit().putBoolean("dndOurs", true)
                        .putInt("dndPrev", prevFilter).apply();
            }
            // أولوية بس: الإشعارات تتكتم وصوت الفيديو يفضل شغال (الصمت الكلي كان بيكتم الفيديو)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            return true;
        }
        @JavascriptInterface public void disable() {
            runOnUiThread(() -> {
                SharedPreferences prefs = getSharedPreferences("rakkez_stats", Context.MODE_PRIVATE);
                if (!prefs.getBoolean("dndOurs", false)) return;
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                    int prev = prevFilter > 0 ? prevFilter
                            : prefs.getInt("dndPrev", NotificationManager.INTERRUPTION_FILTER_ALL);
                    nm.setInterruptionFilter(prev > 0 ? prev
                            : NotificationManager.INTERRUPTION_FILTER_ALL);
                }
                prefs.edit().putBoolean("dndOurs", false).apply();
                prevFilter = -1;
            });
        }
    }



    // ===== تسجيل جوجل بس (Google Sign-In لوحده، من غير Firebase) =====
    // مفيش تقارير أعطال بتتبعت لبره (personal.38 شال Firebase خالص).
    static void recordNonFatal(String area, Throwable t) {}
    private GoogleSignInClient googleClient() {
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(
                GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail().requestProfile()
            .requestIdToken(GOOGLE_WEB_CLIENT_ID)
            .build();
        return GoogleSignIn.getClient(this, gso);
    }
    public class GoogleBridge {
        @JavascriptInterface public void signIn() {
            runOnUiThread(() -> {
                try {
                    GoogleSignInAccount last = GoogleSignIn.getLastSignedInAccount(MainActivity.this);
                    if (last != null && last.getIdToken() != null) { finishGoogle(last); return; }
                    startActivityForResult(googleClient().getSignInIntent(), REQ_GOOGLE);
                } catch (Exception e) {
                    recordNonFatal("google_signin_start", e);
                    jsCall("if(window.onGoogleError)window.onGoogleError(" + jsQuote("start") + ");");
                }
            });
        }
        @JavascriptInterface public void signOut() {
            runOnUiThread(() -> {
                try { googleClient().signOut(); } catch (Exception ignored) {}
            });
        }
    }
    private void finishGoogle(GoogleSignInAccount acct) {
        final JSONObject o = new JSONObject();
        try {
            o.put("name", acct.getDisplayName() == null ? "" : acct.getDisplayName());
            o.put("email", acct.getEmail() == null ? "" : acct.getEmail());
            o.put("photo", acct.getPhotoUrl() == null ? "" : acct.getPhotoUrl().toString());
            o.put("id", acct.getId() == null ? "" : acct.getId());
        } catch (Exception ignored) {}
        try { o.put("idToken", acct.getIdToken() == null ? "" : acct.getIdToken()); }
        catch (Exception ignored) {}
        jsCall("if(window.onGoogleSignIn)window.onGoogleSignIn("
            + jsQuote(o.toString()) + ");");
    }
    private void handleGoogleResult(Intent data) {
        try {
            Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
            GoogleSignInAccount acct = task.getResult(ApiException.class);
            if (acct == null) throw new Exception("no account");
            finishGoogle(acct);
        } catch (ApiException e) {
            jsCall("if(window.onGoogleError)window.onGoogleError("
                + jsQuote(String.valueOf(e.getStatusCode())) + ");");
        } catch (Exception e) {
            jsCall("if(window.onGoogleError)window.onGoogleError(" + jsQuote("result") + ");");
        }
    }

    // ===== تصدير نسخة احتياطية للإحصائيات =====
    public class BackupBridge {
        @JavascriptInterface public void exportBackup(final String json) {
            new Thread(() -> {
                String name = "anti-distraction-backup-"
                    + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
                        .format(new java.util.Date()) + ".json";
                if (json == null || json.length() > 20_000_000) {
                    jsCall("if(window.onBackupExported)window.onBackupExported("
                        + jsQuote(tr("النسخة الاحتياطية كبيرة قوي", "Backup is too large")) + ");");
                    return;
                }
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                        cv.put(MediaStore.Downloads.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS);
                        cv.put(MediaStore.Downloads.IS_PENDING, 1);
                        Uri uri = getContentResolver().insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (uri == null) throw new Exception("no uri");
                        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                            out.write(json.getBytes("UTF-8"));
                        }
                        ContentValues done = new ContentValues();
                        done.put(MediaStore.Downloads.IS_PENDING, 0);
                        getContentResolver().update(uri, done, null, null);
                    } else {
                        File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                        if (dir == null) dir = getFilesDir();
                        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
                            out.write(json.getBytes("UTF-8"));
                        }
                    }
                    jsCall("if(window.onBackupExported)window.onBackupExported("
                        + jsQuote(tr("اتحفظت النسخة الاحتياطية في التنزيلات: ", "Backup saved to Downloads: ") + name) + ");");
                } catch (Exception e) {
                    recordNonFatal("backup_export", e);
                    jsCall("if(window.onBackupExported)window.onBackupExported("
                        + jsQuote(tr("تصدير النسخة الاحتياطية ما كملش، جرّب تاني", "Backup export did not finish, try again")) + ");");
                }
            }).start();
        }
    }

    // ===== التحديث من جوه التطبيق =====
    // ملف النسخة على Google Drive بتاع زياد، بيتبدل محتواه مع كل إصدار
    // جديد ويفضل نفس اللينك، فالتطبيق دايمًا يلاقي أحدث نسخة هنا.
    private static final String UPDATE_MANIFEST_URL =
        "https://drive.google.com/uc?export=download&id=1BZyBWZfDnH8YWhkAjqsUkD1E4aRTQXfV";
    private BroadcastReceiver installReceiver;
    private static volatile BroadcastReceiver installStatusListener;
    public static class InstallStatusReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent i) {
            BroadcastReceiver l = installStatusListener;
            if (l != null) l.onReceive(ctx, i);
        }
    }
    private volatile boolean updateBusy = false;

    private void jsCall(final String js) {
        runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript(js, null); });
    }
    private String jsQuote(String s) { return JSONObject.quote(s == null ? "" : s); }
    // نصوص ظاهرة للمستخدم بلغة التطبيق المختارة (JS بيحفظها مع scheduleDaily)
    private String tr(String ar, String en) {
        return NotifyHelper.english(this) ? en : ar;
    }

    // اتصال بيتبع إعادة التوجيه يدويًا (لحد 10 مرات) وبيحافظ على كوكيز
    // نفس الطلب، عشان لينكات Drive اللي بتعدّي على أكتر من دومين تشتغل.
    private HttpURLConnection openFollowingRedirects(String url) throws Exception {
        String current = url;
        java.util.Map<String, String> cookies = new java.util.HashMap<>();
        for (int hop = 0; hop < 10; hop++) {
            URL cur = new URL(current);
            String host = cur.getHost() == null ? "" : cur.getHost().toLowerCase();
            boolean hostOk = host.equals("drive.google.com")
                || host.equals("drive.usercontent.google.com")
                || host.endsWith(".googleusercontent.com")
                || host.endsWith(".google.com");
            if (!"https".equals(cur.getProtocol()) || !hostOk)
                throw new Exception("blocked update host");
            HttpURLConnection c = (HttpURLConnection) cur.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000); c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent", "AntiDistraction/2.24");
            c.setRequestProperty("Accept", "*/*");
            if (!cookies.isEmpty()) {
                StringBuilder ck = new StringBuilder();
                for (java.util.Map.Entry<String, String> e : cookies.entrySet()) {
                    if (ck.length() > 0) ck.append("; ");
                    ck.append(e.getKey()).append("=").append(e.getValue());
                }
                c.setRequestProperty("Cookie", ck.toString());
            }
            int code = c.getResponseCode();
            java.util.List<String> setCookies = c.getHeaderFields().get("Set-Cookie");
            if (setCookies != null) for (String sc : setCookies) {
                String pair = sc.split(";", 2)[0];
                int eq = pair.indexOf('=');
                if (eq > 0) cookies.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
            }
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || loc.isEmpty()) throw new Exception("redirect without location");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return c;
        }
        throw new Exception("too many redirects");
    }

    private String httpGetText(String url) throws Exception {
        HttpURLConnection c = openFollowingRedirects(url);
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            String line; while ((line = r.readLine()) != null) { sb.append(line);
                if (sb.length() > 1_000_000) throw new Exception("too large"); }
        }
        return sb.toString();
    }

    // لو Drive رجّع صفحة تحذير الفيروسات بدل الملف، الصفحة فيها فورم
    // «Download anyway» بتوكن uuid. نطلع اللينك منها ونعيد التنزيل بيه.
    private String extractDriveConfirmUrl(String html) {
        try {
            java.util.regex.Matcher form = java.util.regex.Pattern.compile(
                "action=\"(https://drive\\.usercontent\\.google\\.com/download)\"").matcher(html);
            if (!form.find()) return null;
            StringBuilder u = new StringBuilder(form.group(1)).append("?");
            java.util.regex.Matcher inputs = java.util.regex.Pattern.compile(
                "name=\"(id|export|confirm|uuid)\" value=\"([^\"]+)\"").matcher(html);
            boolean first = true, hasId = false;
            while (inputs.find()) {
                if (!first) u.append("&");
                first = false;
                if (inputs.group(1).equals("id")) hasId = true;
                u.append(inputs.group(1)).append("=")
                 .append(java.net.URLEncoder.encode(inputs.group(2), "UTF-8"));
            }
            return hasId ? u.toString() : null;
        } catch (Exception e) { return null; }
    }

    // ينزّل ملف من لينك واحد. بيرجع null لو نجح، أو وصف الخطأ لو فشل.
    private String downloadOnce(String dlUrl, File out) { return downloadOnce(dlUrl, out, 0); }
    private String downloadOnce(String dlUrl, File out, int depth) {
        try {
            HttpURLConnection c = openFollowingRedirects(dlUrl);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return "HTTP " + code;
            String type = c.getContentType();
            long total = c.getContentLengthLong();
            if (type != null && type.contains("text/html")) {
                // صفحة تحذير Drive مش الملف نفسه: اقراها وطلع لينك التأكيد
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line; while ((line = r.readLine()) != null) { sb.append(line);
                        if (sb.length() > 2_000_000) break; }
                }
                String confirmUrl = extractDriveConfirmUrl(sb.toString());
                if (confirmUrl == null || depth >= 1) return "drive warning page";
                return downloadOnce(confirmUrl, out, depth + 1);
            }
            long got = 0; int lastPct = -1;
            try (InputStream in = c.getInputStream();
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) {
                    fos.write(buf, 0, n); got += n;
                    if (got > 200L * 1024 * 1024) return "too large";
                    if (total > 0) {
                        int pct = (int) (got * 100 / total);
                        if (pct != lastPct) { lastPct = pct;
                            jsCall("if(window.onUpdateProgress)window.onUpdateProgress("
                                + jsQuote(tr("بينزّل التحديث… ", "Downloading update… ") + pct + "%") + ");");
                        }
                    }
                }
            }
            if (total > 0 && got < total) return "incomplete " + got + "/" + total;
            if (out.length() < 100000) return "small file " + out.length();
            try (FileInputStream chk = new FileInputStream(out)) {
                if (chk.read() != 'P' || chk.read() != 'K') return "not an apk";
            }
            return null;
        } catch (Exception e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    public class UpdateBridge {
        @JavascriptInterface public int currentVersionCode() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            } catch (Exception e) { return 75; }
        }
        @JavascriptInterface public String currentVersionName() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) { return "2.24-personal.37"; }
        }
        // يبص على أحدث نسخة ويرجع النتيجة للصفحة
        @JavascriptInterface public void check() {
            new Thread(() -> {
                try {
                    String body = httpGetText(UPDATE_MANIFEST_URL);
                    JSONObject o = new JSONObject(body);
                    jsCall("if(window.onUpdateCheck)window.onUpdateCheck(" + jsQuote(o.toString()) + ");");
                } catch (Exception e) {
                    jsCall("if(window.onUpdateError)window.onUpdateError("
                        + jsQuote(tr("ما قدرناش نوصل لملف التحديث. اتأكد إن النت شغال وجرّب تاني.", "Could not reach the update file. Check your connection and try again.")) + ");");
                }
            }).start();
        }
        // ينزّل الـAPK الجديد ويطلب تثبيته فوق النسخة الحالية
        @JavascriptInterface public void downloadAndInstall(final String apkUrl, final String expectedSha256, final String fallbackUrl) {
            if (updateBusy) return;
            updateBusy = true;
            if (Build.VERSION.SDK_INT >= 26
                    && !getPackageManager().canRequestPackageInstalls()) {
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this,
                        tr("اسمح للتطبيق بتثبيت التحديثات مرة واحدة، وبعدين دوس تحديث تاني", "Allow the app to install updates once, then tap Update again"),
                        Toast.LENGTH_LONG).show();
                    try {
                        startActivity(new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                });
                updateBusy = false;
                jsCall("if(window.onUpdateError)window.onUpdateError("
                    + jsQuote(tr("محتاج تسمح مرة واحدة بتثبيت التحديثات من التطبيق، وبعدين دوس «تحديث» تاني.", "You need to allow installing updates from the app once, then tap Update again.")) + ");");
                return;
            }
            new Thread(() -> {
                File out = new File(getCacheDir(), "update.apk");
                try {
                    jsCall("if(window.onUpdateProgress)window.onUpdateProgress(" + jsQuote(tr("بينزّل التحديث…", "Downloading update…")) + ");");
                    // لينكات مرشحة بالترتيب: الأساسي، وبعده الاحتياطي من ملف
                    // النسخة، ولو الأساسي لينك Drive نجرّب صيغه المباشرة كمان.
                    java.util.List<String> candidates = new java.util.ArrayList<>();
                    if (apkUrl != null && !apkUrl.trim().isEmpty()) candidates.add(apkUrl.trim());
                    if (fallbackUrl != null && !fallbackUrl.trim().isEmpty()
                            && !candidates.contains(fallbackUrl.trim()))
                        candidates.add(fallbackUrl.trim());
                    String fid = null;
                    for (String u : new java.util.ArrayList<>(candidates)) {
                        if (u.contains("id=")) {
                            fid = u.substring(u.indexOf("id=") + 3);
                            int amp = fid.indexOf('&'); if (amp >= 0) fid = fid.substring(0, amp);
                            break;
                        }
                    }
                    if (fid != null) {
                        String direct = "https://drive.usercontent.google.com/download?id=" + fid
                            + "&export=download&confirm=t";
                        if (!candidates.contains(direct)) candidates.add(direct);
                    }
                    String lastError = "no url";
                    boolean downloaded = false;
                    for (int attempt = 0; attempt < 3 && !downloaded; attempt++) {
                        for (String u : candidates) {
                            String err = downloadOnce(u, out);
                            if (err == null) { downloaded = true; break; }
                            lastError = err;
                        }
                        if (!downloaded && attempt < 2) {
                            jsCall("if(window.onUpdateProgress)window.onUpdateProgress("
                                + jsQuote(tr("التنزيل وقف، بيحاول تاني…", "Download stalled, retrying…")) + ");");
                            try { Thread.sleep(2000L * (attempt + 1)); } catch (Exception ignored) {}
                        }
                    }
                    if (!downloaded) {
                        updateBusy = false;
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("تنزيل التحديث ما كملش (", "Update download did not finish (") + lastError
                                + tr("). اتأكد إن النت شغال وجرّب تاني، أو نزّل الملف من اللينك المباشر وثبّته بنفسك.", "). Check your connection and try again, or download the file from the direct link and install it yourself.")) + ");");
                        return;
                    }
                    // تحقق SHA-256 قبل التثبيت: البصمة جاية من ملف النسخة،
                    // ولو مش مطابقة أو مش موجودة نرفض التثبيت خالص.
                    if (expectedSha256 == null || expectedSha256.trim().isEmpty()) {
                        out.delete(); updateBusy = false;
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التحديث اترفض: مفيش بصمة أمان SHA-256 في ملف النسخة، فمش هنثبّت حاجة مش متأكدين منها.", "Update rejected: no SHA-256 fingerprint in the version file, so nothing unverified will be installed.")) + ");");
                        return;
                    }
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    try (InputStream hin = new FileInputStream(out)) {
                        byte[] hb = new byte[65536]; int hn;
                        while ((hn = hin.read(hb)) > 0) md.update(hb, 0, hn);
                    }
                    StringBuilder hex = new StringBuilder();
                    for (byte bb : md.digest()) hex.append(String.format("%02x", bb));
                    if (!hex.toString().equalsIgnoreCase(expectedSha256.trim())) {
                        out.delete(); updateBusy = false;
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التحديث اترفض: بصمة الأمان SHA-256 مش مطابقة، فالملف اللي نزل مش هو اللي المفروض ينزل. ما اتثبتش حاجة.", "Update rejected: SHA-256 fingerprint mismatch, so the downloaded file is not the right one. Nothing was installed.")) + ");");
                        return;
                    }
                    // وكمان نتأكد إن الـAPK بتاع التطبيق نفسه ونسخته أحدث
                    android.content.pm.PackageInfo pi = getPackageManager()
                        .getPackageArchiveInfo(out.getAbsolutePath(), 0);
                    if (pi == null || !getPackageName().equals(pi.packageName)) {
                        out.delete(); updateBusy = false;
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التحديث اترفض: الملف اللي نزل مش بتاع Anti-distraction. ما اتثبتش حاجة.", "Update rejected: the downloaded file is not Anti-distraction. Nothing was installed.")) + ");");
                        return;
                    }
                    int curCode = getPackageManager()
                        .getPackageInfo(getPackageName(), 0).versionCode;
                    if (pi.versionCode <= curCode) {
                        out.delete(); updateBusy = false;
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التحديث اترفض: النسخة اللي نزلت مش أحدث من اللي عندك. ما اتثبتش حاجة.", "Update rejected: the downloaded version is not newer than yours. Nothing was installed.")) + ");");
                        return;
                    }
                    try (FileInputStream chk = new FileInputStream(out)) {
                        if (chk.read() != 'P' || chk.read() != 'K')
                            throw new Exception("not an apk");
                    }
                    jsCall("if(window.onUpdateProgress)window.onUpdateProgress(" + jsQuote(tr("خلص التنزيل، هيطلب منك تأكيد التثبيت…", "Download finished, install confirmation is coming…")) + ");");
                    try {
                        installApk(out);
                    } catch (Exception e) {
                        updateBusy = false;
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التنزيل خلص، بس التثبيت ما بدأش (", "Download finished, but installation did not start (")
                                + e.getClass().getSimpleName() + ": " + e.getMessage()
                                + tr("). جرّب تاني أو نزّل الملف من اللينك المباشر وثبّته بنفسك.", "). Try again or download the file from the direct link and install it yourself.")) + ");");
                    }
                } catch (Exception e) {
                    updateBusy = false;
                    jsCall("if(window.onUpdateError)window.onUpdateError("
                        + jsQuote(tr("التحديث ما كملش (", "Update did not finish (")
                            + e.getClass().getSimpleName() + ": " + e.getMessage()
                            + tr("). جرّب تاني.", "). Try again.")) + ");");
                }
            }).start();
        }
    }

    private void unregisterInstallReceiver() {
        installStatusListener = null;
        installReceiver = null;
    }

    private void installApk(File apk) throws Exception {
        PackageInstaller installer = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(getPackageName());
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(sessionId);
        boolean committed = false;
        try {
            // الترتيب مهم: نكتب الـAPK جوه الـsession ونقفل الـstream
            // تمامًا قبل commit، وإلا أندرويد بيرمي
            // SecurityException: Files still open والتثبيت ما يبدأش.
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("qawem-update", 0, apk.length())) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
            // هنا الـInputStream والـOutputStream اتقفلوا خلاص
            // (try-with-resources)، ومفيش أي stream مفتوح وقت الـcommit.
            Intent intent = new Intent(this, InstallStatusReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(this, sessionId, intent, flags);
            unregisterInstallReceiver();
            installReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, Intent i) {
                    int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
                    String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        Intent confirm = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
                        if (confirm != null) {
                            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            try { startActivity(confirm); } catch (Exception ignored) {}
                        }
                        // دي مش نتيجة نهائية، فالـreceiver يفضل مسجل
                        // لحد ما توصل نتيجة التثبيت الحقيقية.
                        return;
                    }
                    unregisterInstallReceiver();
                    updateBusy = false;
                    if (status == PackageInstaller.STATUS_SUCCESS) {
                        try { new File(getCacheDir(), "update.apk").delete(); } catch (Exception ignored) {}
                        jsCall("if(window.onUpdateProgress)window.onUpdateProgress(" + jsQuote(tr("اتثبت التحديث بنجاح، اقفل التطبيق وافتحه تاني", "Update installed successfully, close and reopen the app")) + ");");
                    } else if (status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التثبيت فشل (حالة ", "Install failed (status ") + status
                                + tr("): توقيع النسخة الجديدة مختلف عن النسخة المثبتة، فمش هتتثبت فوقها", "): the new version signature differs from the installed one, so it cannot install over it")
                                + (msg == null ? "" : " — " + msg) + ".") + ");");
                    } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التثبيت اتلغى (حالة ", "Install cancelled (status ") + status + ")"
                                + (msg == null ? "" : ": " + msg)
                                + tr(". دوس «تحديث التطبيق» لما تحب تحاول تاني.", ". Tap Update the app when you want to try again.")) + ");");
                    } else {
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التثبيت ما كملش (حالة ", "Install did not finish (status ") + status + ")"
                                + (msg == null ? "" : ": " + msg)
                                + tr(". جرّب تاني أو نزّل الملف من اللينك المباشر وثبّته بنفسك.", ". Try again or download the file from the direct link and install it yourself.")) + ");");
                    }
                }
            };
            installStatusListener = installReceiver;
            session.commit(pi.getIntentSender());
            committed = true;
        } finally {
            if (!committed) {
                try { session.abandon(); } catch (Exception ignored) {}
                unregisterInstallReceiver();
            }
            session.close();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_GOOGLE) { handleGoogleResult(data); return; }
        if (req != REQ_FILE || fileCallback == null) return;
        Uri[] result = null;
        if (res == RESULT_OK && data != null) {
            List<Uri> uris = new ArrayList<>();
            if (data.getData() != null) uris.add(data.getData());
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int k = 0; k < clip.getItemCount(); k++) {
                    Uri u = clip.getItemAt(k).getUri();
                    if (u != null && !uris.contains(u)) uris.add(u);
                }
            }
            for (Uri u : uris) {
                String mime = null;
                try { mime = getContentResolver().getType(u); } catch (Exception ignored) {}
                if (chooserIsStudyFile && (mime == null || mime.contains("pdf") || mime.contains("word")
                        || mime.contains("presentation") || mime.contains("powerpoint")
                        || mime.contains("spreadsheet") || mime.contains("excel")
                        || mime.startsWith("image/") || mime.startsWith("video/")
                        || mime.equals("application/msword")
                        || mime.equals("application/octet-stream"))) savePickedFile(u, mime);
                if (chooserIsStudyFile) {
                    try {
                        for (android.content.UriPermission perm
                                : getContentResolver().getPersistedUriPermissions()) {
                            if (!perm.getUri().equals(u)) {
                                try { getContentResolver().releasePersistableUriPermission(
                                    perm.getUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                                catch (Exception ignored) {}
                            }
                        }
                        getContentResolver().takePersistableUriPermission(u,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {}
                }
            }
            if (!uris.isEmpty()) result = uris.toArray(new Uri[0]);
        }
        fileCallback.onReceiveValue(result);
        fileCallback = null;
    }

    @Override public void onBackPressed() {
        // لو صفحة تنبيه مفتوحة جوه التطبيق، الرجوع يقفلها بس
        // (إلغاء للتأكيد) بدل الخروج أو طلب سبب الخروج.
        if (platformOverlay == null && webView != null) {
            webView.evaluateJavascript(
                "(window.__appDlgBack&&window.__appDlgBack())||(window.__lessonBack&&window.__lessonBack())?true:false",
                value -> { if (!"true".equals(value)) handleBack(); });
            return;
        }
        handleBack();
    }

    private void handleBack() {
        if (platformOverlay != null) {
            if (platformExitPanel != null
                    && platformExitPanel.getVisibility() == View.VISIBLE) hidePlatformExit();
            else showPlatformExit();
        } else if (sessionActive) {
            // أي محاولة خروج أثناء الجلسة: طلب كتابة سبب الخروج الأول
            showExitPrompt();
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (sessionActive && !isPinned()) {
            leftDuringSession = true;
            Toast.makeText(this,
                tr("الجلسة لسه شغالة. ارجع واكتب سبب الخروج لو عايز تخرج", "The session is still running. Go back and write the reason if you want to leave"),
                Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        if (webView != null) webView.saveState(o);
    }
    @Override protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
        if (platformView != null) platformView.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        if (platformView != null) platformView.onResume();
        if (sessionActive && leftDuringSession) {
            leftDuringSession = false;
            // رجع بعد ما حاول يخرج: طلب كتابة سبب الخروج الأول، وإعادة تثبيت الشاشة
            showExitPrompt();
            try { if (!isPinned()) startLockTask(); } catch (Exception ignored) {}
        }
    }
    @Override protected void onDestroy() {
        if (platformHandler != null) platformHandler.removeCallbacksAndMessages(null);
        if (platformExitHandler != null) platformExitHandler.removeCallbacksAndMessages(null);
        try { closePlatform("", false, false); } catch (Exception ignored) {}
        if (fileCallback != null) {
            try { fileCallback.onReceiveValue(null); } catch (Exception ignored) {}
            fileCallback = null;
        }
        stopAmbientInternal();
        unregisterInstallReceiver();
        if (webView != null) {
            try {
                android.view.ViewParent p = webView.getParent();
                if (p instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) p).removeView(webView);
            } catch (Exception ignored) {}
            webView.destroy(); webView = null;
        }
        super.onDestroy();
    }
}
