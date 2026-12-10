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
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;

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

    private void check() {
        if (!pm.isInteractive()) return;            // 화면이 꺼져 있으면 쉬기
        long now = System.currentTimeMillis();
        UsageEvents ev = usm.queryEvents(lastQuery, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) currentPkg = e.getPackageName();
        }
        lastQuery = now;

        if (currentPkg == null || currentPkg.equals(getPackageName())) return;
        Prefs p = new Prefs(this);
        if (!p.shouldBlock(currentPkg)) return;
        if (now - lastBlockAt < 1500) return;      // 너무 자주 띄우지 않기
        lastBlockAt = now;

        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent block = new Intent(this, BlockActivity.class);
        block.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        block.putExtra(BlockActivity.EXTRA_PKG, currentPkg);
        try {
            startActivity(home);
            startActivity(block);
        } catch (Exception ignored) { }
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
