package com.ziad.rakkezmaaya;
import android.app.Activity;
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
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.widget.Toast;
import android.telephony.SmsManager;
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

public class MainActivity extends Activity {
    private static final int REQ_FILE = 1001;
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private volatile boolean chooserIsStudyFile = false;
    private volatile boolean sessionActive = false;
    private volatile boolean leftDuringSession = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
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
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        // الصفحة محلية من assets وبتحمّل pdf.js worker من نفس المكان؛
        // من غير دول الـworker بيقع بصمت والـPDF ما بيظهرش.
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                try {
                    Uri u = request.getUrl();
                    if (u != null && "appassets.androidplatform.net".equals(u.getHost())) {
                        String path = u.getPath() == null ? "" : u.getPath();
                        if (path.startsWith("/assets/")) return serveAsset(path.substring(8));
                        if (path.startsWith("/files/")) {
                            String range = request.getRequestHeaders() == null ? null
                                : request.getRequestHeaders().get("Range");
                            return serveStoredFile(range);
                        }
                    }
                } catch (Exception ignored) {}
                return super.shouldInterceptRequest(view, request);
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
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
                    if (types != null) for (String ty : types) {
                        if (ty == null) continue;
                        if (ty.contains("json")) wantJson = true;
                        if (ty.contains("image") && !ty.contains("pdf")) wantPhoto = true;
                        if (ty.contains("audio") || ty.contains("mp3") || ty.contains("ogg") || ty.contains("m4a")) wantAudio = true;
                    }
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
                try {
                    startActivityForResult(Intent.createChooser(i, wantJson ? tr("اختار ملف النسخة الاحتياطية", "Choose the backup file") : wantAudio ? tr("اختار ملف صوتي", "Choose an audio file") : tr("اختار ملف المذاكرة", "Choose a study file")), REQ_FILE);
                } catch (Exception e) {
                    fileCallback.onReceiveValue(null);
                    fileCallback = null;
                    Toast.makeText(MainActivity.this, tr("مفيش تطبيق لاختيار الملفات", "No app available to pick files"), Toast.LENGTH_LONG).show();
                }
                return true;
            }
        });
        if (b != null) webView.restoreState(b);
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
            if (active == null || active.isEmpty()) {
                NotificationManager nm = (NotificationManager)
                        getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.isNotificationPolicyAccessGranted()
                        && nm.getCurrentInterruptionFilter()
                            == NotificationManager.INTERRUPTION_FILTER_NONE) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
                }
            }
        } catch (Exception ignored) {}
        webView.addJavascriptInterface(new BackupBridge(), "AndroidBackup");
        webView.addJavascriptInterface(new ShareBridge(), "AndroidShare");
        webView.addJavascriptInterface(new NotifyBridge(), "AndroidNotify");
        webView.addJavascriptInterface(new SmsBridge(), "AndroidSms");
        webView.addJavascriptInterface(new SoundBridge(), "AndroidSound");
        webView.addJavascriptInterface(new AudioBridge(), "AndroidAudio");
        NotifyHelper.ensureChannel(this);
        if (b == null) webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }


    // ===== إشعارات تحفيزية: يومي 7 مساءً + تذكير بعد الخروج الطارئ =====

    // ===== تقرير ولي الأمر: إرسال SMS =====
    public class SmsBridge {
        @JavascriptInterface public boolean isAllowed() {
            return checkSelfPermission("android.permission.SEND_SMS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        @JavascriptInterface public void requestPermission() {
            runOnUiThread(() -> {
                if (checkSelfPermission("android.permission.SEND_SMS")
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(
                        new String[]{"android.permission.SEND_SMS"}, 2002);
                }
            });
        }
        @JavascriptInterface public boolean sendSms(String to, String text) {
            try {
                if (to == null || text == null || text.isEmpty()) return false;
                if (!isAllowed()) { requestPermission(); return false; }
                SmsManager sm = SmsManager.getDefault();
                java.util.ArrayList<String> parts = sm.divideMessage(text);
                if (parts.size() > 1) {
                    sm.sendMultipartTextMessage(to, null, parts, null, null);
                } else {
                    sm.sendTextMessage(to, null, text, null, null);
                }
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }

    // ===== مؤثرات صوتية محلية من assets/sounds =====
    private MediaPlayer ambientPlayer;
    private PowerManager.WakeLock ambientWakeLock;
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
                                PowerManager.PARTIAL_WAKE_LOCK, "Moqawem:ambient");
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
                        PowerManager.PARTIAL_WAKE_LOCK, "Moqawem:ambient");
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
                        CHANNEL, "مُقاوم", NotificationManager.IMPORTANCE_DEFAULT));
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
            try { h = Integer.parseInt(parts[0]); m = Integer.parseInt(parts[1]); }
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
            String entry = hour + ":" + minute + ":" + (daysCsv == null ? "" : daysCsv);
            java.util.List<String> list = savedSchedule(c);
            final String prefix = hour + ":" + minute + ":";
            list.removeIf(e -> e.startsWith(prefix));
            list.add(entry);
            persistSchedule(c, list);
            armEntry(c, list.indexOf(entry), entry);
        }
        static void cancelAll(Context c) {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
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
                .setContentIntent(pi).setAutoCancel(true).build();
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
                    en ? "Moqawem" : "مُقاوم", text);
            } else {
                // تذكير مذاكرة بمعاد مختار (أو اليومي القديم): لو جلسة شغالة ما يزعجش
                if (!NotifyHelper.sessionRunning(c)) {
                    int day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
                    String[] texts = en ? NotifyHelper.EN : NotifyHelper.AR;
                    NotifyHelper.show(c, NotifyHelper.ID_DAILY,
                        en ? "Moqawem" : "مُقاوم", texts[day % texts.length]);
                }
                if ("study".equals(kind)) {
                    String entry = i.getStringExtra("entry");
                    java.util.List<String> list = NotifyHelper.savedSchedule(c);
                    int idx = entry == null ? -1 : list.indexOf(entry);
                    if (idx >= 0) NotifyHelper.armEntry(c, idx, entry);
                } else NotifyHelper.scheduleDaily(c);
            }
        }
    }

    public static class BootReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))
                NotifyHelper.rescheduleAll(c);
        }
    }

    public class ShareBridge {
        @JavascriptInterface public void shareText(final String text) {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_SUBJECT, tr("مُقاوم", "Moqawem"));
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
        @JavascriptInterface public String get(String key) {
            return prefs().getString(key, "");
        }
        @JavascriptInterface public void set(String key, String value) {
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
        // بعض المنتقيات بترجع نوع عام غلط؛ الامتداد المعروف يكسب
        if (!"application/octet-stream".equals(g) && !mime.startsWith(g.split("/")[0] + "/")) return g;
        return mime;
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
        try { dest.delete(); } catch (Exception ignored) {}
        if (!tmp.renameTo(dest)) { try { tmp.delete(); } catch (Exception ignored) {} return; }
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
                byte[] data = Base64.decode(base64 == null ? "" : base64, Base64.DEFAULT);
                try (FileOutputStream out = new FileOutputStream(
                        new File(getFilesDir(), "current.bin"))) { out.write(data); }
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
            String safe = name.replaceAll("[^A-Za-z0-9._-]", "");
            if (safe.isEmpty() || safe.contains("..")) return null;
            InputStream in = getAssets().open(safe);
            String mime = safe.endsWith(".html") ? "text/html"
                    : safe.endsWith(".js") ? "application/javascript"
                    : safe.endsWith(".png") ? "image/png" : guessMime(safe);
            java.util.Map<String, String> h = new java.util.HashMap<>();
            h.put("Cache-Control", "no-store");
            return new WebResourceResponse(mime, "UTF-8", 200, "OK", h, in);
        } catch (Exception e) { return null; }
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
            if (partial) h.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
            return new WebResourceResponse(mime, null, partial ? 206 : 200,
                    partial ? "Partial Content" : "OK", h, new BoundedInputStream(fis, len));
        } catch (Exception e) { return null; }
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
                // الجلسة تبدأ رأسي، والزوم أو الفيديو بس هما اللي
                // يقلبوا أفقي من setOrientation
                try {
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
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
                    setRequestedOrientation("portrait".equals(mode)
                        ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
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
            prevFilter = nm.getCurrentInterruptionFilter();
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
            return true;
        }
        @JavascriptInterface public void disable() {
            runOnUiThread(() -> {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null || !nm.isNotificationPolicyAccessGranted()) return;
                nm.setInterruptionFilter(prevFilter > 0 ? prevFilter
                        : NotificationManager.INTERRUPTION_FILTER_ALL);
                prevFilter = -1;
            });
        }
    }


    // ===== تصدير نسخة احتياطية للإحصائيات =====
    public class BackupBridge {
        @JavascriptInterface public void exportBackup(final String json) {
            new Thread(() -> {
                String name = "qawem-backup-"
                    + new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
                        .format(new java.util.Date()) + ".json";
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                        cv.put(MediaStore.Downloads.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS);
                        Uri uri = getContentResolver().insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (uri == null) throw new Exception("no uri");
                        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                            out.write(json.getBytes("UTF-8"));
                        }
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
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000); c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent", "QawemElTashattot/2.15");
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
            String line; while ((line = r.readLine()) != null) sb.append(line);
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
    private String downloadOnce(String dlUrl, File out) {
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
                    String line; while ((line = r.readLine()) != null) sb.append(line);
                }
                String confirmUrl = extractDriveConfirmUrl(sb.toString());
                if (confirmUrl == null) return "drive warning page";
                return downloadOnce(confirmUrl, out);
            }
            long got = 0; int lastPct = -1;
            try (InputStream in = c.getInputStream();
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) {
                    fos.write(buf, 0, n); got += n;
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
            } catch (Exception e) { return 26; }
        }
        @JavascriptInterface public String currentVersionName() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) { return "2.15"; }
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
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("تنزيل التحديث ما كملش (", "Update download did not finish (") + lastError
                                + tr("). اتأكد إن النت شغال وجرّب تاني، أو نزّل الملف من اللينك المباشر وثبّته بنفسك.", "). Check your connection and try again, or download the file from the direct link and install it yourself.")) + ");");
                        return;
                    }
                    // تحقق SHA-256 قبل التثبيت: البصمة جاية من ملف النسخة،
                    // ولو مش مطابقة أو مش موجودة نرفض التثبيت خالص.
                    if (expectedSha256 == null || expectedSha256.trim().isEmpty()) {
                        out.delete();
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
                        out.delete();
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التحديث اترفض: بصمة الأمان SHA-256 مش مطابقة، فالملف اللي نزل مش هو اللي المفروض ينزل. ما اتثبتش حاجة.", "Update rejected: SHA-256 fingerprint mismatch, so the downloaded file is not the right one. Nothing was installed.")) + ");");
                        return;
                    }
                    // وكمان نتأكد إن الـAPK بتاع التطبيق نفسه ونسخته أحدث
                    android.content.pm.PackageInfo pi = getPackageManager()
                        .getPackageArchiveInfo(out.getAbsolutePath(), 0);
                    if (pi == null || !getPackageName().equals(pi.packageName)) {
                        out.delete();
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التحديث اترفض: الملف اللي نزل مش بتاع مُقاوم. ما اتثبتش حاجة.", "Update rejected: the downloaded file is not Moqawem. Nothing was installed.")) + ");");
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
                        jsCall("if(window.onUpdateError)window.onUpdateError("
                            + jsQuote(tr("التنزيل خلص، بس التثبيت ما بدأش (", "Download finished, but installation did not start (")
                                + e.getClass().getSimpleName() + ": " + e.getMessage()
                                + tr("). جرّب تاني أو نزّل الملف من اللينك المباشر وثبّته بنفسك.", "). Try again or download the file from the direct link and install it yourself.")) + ");");
                    }
                } catch (Exception e) {
                    jsCall("if(window.onUpdateError)window.onUpdateError("
                        + jsQuote(tr("التحديث ما كملش (", "Update did not finish (")
                            + e.getClass().getSimpleName() + ": " + e.getMessage()
                            + tr("). جرّب تاني.", "). Try again.")) + ");");
                }
            }).start();
        }
    }

    private void unregisterInstallReceiver() {
        if (installReceiver != null) {
            try { unregisterReceiver(installReceiver); } catch (Exception ignored) {}
            installReceiver = null;
        }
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
            Intent intent = new Intent("com.ziad.rakkezmaaya.INSTALL_STATUS");
            intent.setPackage(getPackageName());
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
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(installReceiver,
                    new IntentFilter("com.ziad.rakkezmaaya.INSTALL_STATUS"),
                    Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(installReceiver,
                    new IntentFilter("com.ziad.rakkezmaaya.INSTALL_STATUS"));
            }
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
                try {
                    getContentResolver().takePersistableUriPermission(u,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {}
            }
            if (!uris.isEmpty()) result = uris.toArray(new Uri[0]);
        }
        fileCallback.onReceiveValue(result);
        fileCallback = null;
    }

    @Override public void onBackPressed() {
        if (sessionActive) {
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
    @Override protected void onPause() { super.onPause(); if (webView != null) webView.onPause(); }
    @Override protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        if (sessionActive && leftDuringSession) {
            leftDuringSession = false;
            // رجع بعد ما حاول يخرج: طلب كتابة سبب الخروج الأول، وإعادة تثبيت الشاشة
            showExitPrompt();
            try { if (!isPinned()) startLockTask(); } catch (Exception ignored) {}
        }
    }
    @Override protected void onDestroy() {
        stopAmbientInternal();
        unregisterInstallReceiver();
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
