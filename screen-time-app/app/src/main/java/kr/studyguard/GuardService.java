package kr.studyguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.util.HashMap;
import java.util.Map;

/**
 * 1초마다 '지금 화면에 열린 앱'을 확인하고(사용 기록 접근 권한 사용),
 * 잠글 시간이면 잠금 화면을 띄웁니다. 접근성 권한은 쓰지 않습니다.
 * 안드로이드가 이 서비스를 끄지 않도록 알림창에 '작동 중' 알림이 표시됩니다.
 */
public class GuardService extends Service {
    private static final String CHANNEL = "guard";
    private static final long TICK_MS = 1000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private UsageStatsManager usm;
    private PowerManager pm;
    private String currentPkg = null;
    private long lastQuery = 0;
    private long lastBlockAt = 0;
    private long lastPipAt = 0;
    /** 앱별 마지막 상태: 1 = 화면 맨 앞, 2 = 멈췄지만 아직 보임(작은 화면·분할 화면), 3 = 안 보임 */
    private final Map<String, Integer> state = new HashMap<>();
    private final Map<String, Long> pausedSince = new HashMap<>();

    /** 조건이 맞으면 서비스를 켭니다. (권한이 없으면 아무것도 하지 않음) */
    static void startIfReady(Context c) {
        if (!Usage.granted(c) || !Settings.canDrawOverlays(c)) return;
        Intent i = new Intent(c, GuardService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception ignored) { }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            lastTickAt = System.currentTimeMillis();
            try { check(); } catch (Exception ignored) { }
            handler.postDelayed(this, TICK_MS);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        ensureAnchor();
        if (cover == null) cover = new Cover(this);
        if (intent != null && ACTION_TEST.equals(intent.getAction())) {
            note("5초 뒤 시험 잠금 예정");
            handler.postDelayed(() -> showBlock(getPackageName() + ".test"), 5000);
        }
        if (lastQuery == 0) lastQuery = System.currentTimeMillis() - 10 * 60_000L;
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "공부시간 지킴이 작동 중",
                    NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("공부시간 지킴이 작동 중")
                .setContentText("사용 가능 시간: " + new Prefs(this).windowText())
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    private long lastVpnCheck = 0;

    private void check() {
        if (!pm.isInteractive()) return;            // 화면이 꺼져 있으면 쉬기
        // 사이트 잠금이 꺼져 있으면(알림창에서 끊은 경우 등) 5초 안에 다시 켜기
        if (System.currentTimeMillis() - lastVpnCheck > 5000) {
            lastVpnCheck = System.currentTimeMillis();
            SiteVpn.startIfReady(this);
        }
        long now = System.currentTimeMillis();
        UsageEvents ev = usm.queryEvents(lastQuery, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            String p = e.getPackageName();
            int t = e.getEventType();
            if (t == UsageEvents.Event.ACTIVITY_RESUMED) {
                currentPkg = p;
                state.put(p, 1);
                pausedSince.remove(p);
            } else if (t == UsageEvents.Event.ACTIVITY_PAUSED) {
                state.put(p, 2);
                pausedSince.put(p, e.getTimeStamp());
            } else if (t == UsageEvents.Event.ACTIVITY_STOPPED) {
                state.put(p, 3);
                pausedSince.remove(p);
            }
        }
        lastQuery = now;
        if (currentPkg != null) lastSeen = currentPkg;

        Prefs p = new Prefs(this);
        // 덮개 화면은 잠근 앱에서 벗어나면 치우기
        if (cover != null && cover.showing()
                && (currentPkg == null || !p.shouldBlock(currentPkg))) cover.hide();
        if (!p.enabled()) return;

        // 1) 잠근 앱이 화면 맨 앞에 열려 있으면 잠금 화면
        if (currentPkg != null && !currentPkg.equals(getPackageName())
                && p.shouldBlock(currentPkg) && now - lastBlockAt > 1500
                && (cover == null || !cover.showing())) {
            lastBlockAt = now;
            showBlock(currentPkg);
            return;
        }

        // 2) 잠근 앱이 작은 화면(PIP)으로 2초 넘게 떠 있으면: 영상·소리를 멈추고 잠금 화면
        if (now - lastPipAt < 3000) return;
        for (String pkg : p.blocked()) {
            if (!p.shouldBlock(pkg)) continue;
            Long since = pausedSince.get(pkg);
            Integer st = state.get(pkg);
            if (st != null && st == 2 && since != null && now - since > 2000) {
                lastPipAt = now;
                stopOtherMedia();
                // 잠금 화면이 이미 떠 있으면 다시 띄우지 않음 (보던 카드가 처음으로 돌아가지 않게)
                if (!getPackageName().equals(currentPkg)) showBlock(pkg);
                return;
            }
        }
    }

    /**
     * 잠금 화면을 띄웁니다. 홈 버튼을 누른 것처럼 하지 않고 바로 덮습니다.
     * (홈으로 보내면 유튜브 등이 저절로 작은 화면으로 바뀌기 때문입니다)
     */
    private View anchor;
    /** 서비스가 지금 살아 있는지 (설정 화면 안내용) */
    static volatile long lastTickAt = 0;
    /** 작동 점검용: 마지막으로 본 앱, 마지막 일 */
    static volatile String lastSeen = "";
    static volatile String lastNote = "아직 없음";
    static volatile long lastNoteAt = 0;
    static final String ACTION_TEST = "kr.studyguard.TEST";

    static void note(String s) { lastNote = s; lastNoteAt = System.currentTimeMillis(); }

    private Cover cover;

    /**
     * 안드로이드 15부터는 '다른 앱 위에 표시' 권한이 있어도, 실제로 화면 위에 떠 있는 창이 있어야
     * 뒤에서 잠금 화면을 띄울 수 있습니다. 그래서 눈에 안 보이는 1픽셀짜리 창을 하나 띄워 둡니다.
     * (터치도 받지 않아서 휴대폰 사용에는 아무 영향이 없습니다)
     */
    private void ensureAnchor() {
        if (anchor != null && anchor.isAttachedToWindow()) return;
        if (!Settings.canDrawOverlays(this)) return;
        try {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(1, 1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            View v = new View(this);
            wm.addView(v, lp);
            anchor = v;
        } catch (Exception ignored) {
            anchor = null;
        }
    }

    private void showBlock(String pkg) {
        ensureAnchor();
        note("잠금 화면 띄우는 중…");
        handler.postDelayed(() -> {
            if (BlockActivity.visible) return;
            // 안드로이드가 막아서 잠금 화면이 안 떴으면 덮개 화면으로 직접 덮기
            note("잠금 화면이 막혀서 덮개 화면 사용");
            if (cover == null) cover = new Cover(this);
            cover.show(pkg);
        }, 1200);
        Intent block = new Intent(this, BlockActivity.class);
        block.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        block.putExtra(BlockActivity.EXTRA_PKG, pkg);
        try { startActivity(block); } catch (Exception ex) { note("잠금 화면 오류: " + ex.getClass().getSimpleName()); }
    }

    /** '소리 주도권'을 가져와서 다른 앱의 영상·음악 재생을 멈춥니다. */
    private void stopOtherMedia() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setOnAudioFocusChangeListener(f -> { })
                    .build();
            am.requestAudioFocus(req);
            handler.postDelayed(() -> { try { am.abandonAudioFocusRequest(req); } catch (Exception ignored) { } }, 1500);
        } catch (Exception ignored) { }
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        try { if (anchor != null) ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(anchor); } catch (Exception ignored) { }
        anchor = null;
        if (cover != null) cover.hide();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
