package kr.studyguard;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/** 오늘(자정부터 지금까지) 앱별로 화면에 띄워 둔 시간을 계산합니다. */
final class Usage {

    /** '사용 기록 접근' 권한이 켜져 있는지 */
    @SuppressWarnings("deprecation")
    static boolean granted(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** 앱 이름(패키지) → 오늘 사용한 분. 권한이 없으면 빈 목록 */
    static Map<String, Long> todayMinutes(Context c) {
        Map<String, Long> ms = new HashMap<>();
        if (!granted(c)) return ms;
        UsageStatsManager um = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long start = cal.getTimeInMillis(), now = System.currentTimeMillis();

        UsageEvents events = um.queryEvents(start, now);
        UsageEvents.Event e = new UsageEvents.Event();
        Map<String, Long> openedAt = new HashMap<>();
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            String p = e.getPackageName();
            int t = e.getEventType();
            if (t == UsageEvents.Event.ACTIVITY_RESUMED) {
                if (!openedAt.containsKey(p)) openedAt.put(p, e.getTimeStamp());
            } else if (t == UsageEvents.Event.ACTIVITY_PAUSED || t == UsageEvents.Event.ACTIVITY_STOPPED) {
                Long s = openedAt.remove(p);
                if (s != null) ms.put(p, ms.getOrDefault(p, 0L) + (e.getTimeStamp() - s));
            }
        }
        // 지금도 열려 있는 앱
        for (Map.Entry<String, Long> o : openedAt.entrySet()) {
            ms.put(o.getKey(), ms.getOrDefault(o.getKey(), 0L) + (now - o.getValue()));
        }
        Map<String, Long> min = new HashMap<>();
        for (Map.Entry<String, Long> m : ms.entrySet()) min.put(m.getKey(), m.getValue() / 60000);
        return min;
    }

    static String fmt(long minutes) {
        if (minutes < 60) return minutes + "분";
        long h = minutes / 60, m = minutes % 60;
        return m == 0 ? h + "시간" : h + "시간 " + m + "분";
    }
}
