package kr.studyguard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** 설정값(잠글 앱, 사용 가능 시간, 켜짐 여부)을 휴대폰 안에만 저장합니다. */
final class Prefs {
    private static final String NAME = "guard";
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    boolean enabled() { return sp.getBoolean("enabled", false); }
    void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).apply(); }

    /** 하루 중 분 단위 (예: 20:30 → 1230). 기본값: 오후 8시 ~ 오후 10시 */
    int startMin() { return sp.getInt("start", 20 * 60); }
    int endMin() { return sp.getInt("end", 22 * 60); }
    void setStart(int m) { sp.edit().putInt("start", m).apply(); }
    void setEnd(int m) { sp.edit().putInt("end", m).apply(); }

    Set<String> blocked() { return new HashSet<>(sp.getStringSet("blocked", new HashSet<>())); }
    void setBlocked(Set<String> s) { sp.edit().putStringSet("blocked", new HashSet<>(s)).apply(); }

    /** 지금이 사용 가능한 시간인지 확인합니다. 밤을 넘기는 시간(예: 22:00~01:00)도 됩니다. */
    boolean allowedNow() {
        Calendar c = Calendar.getInstance();
        int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int s = startMin(), e = endMin();
        if (s == e) return true;               // 시작과 끝이 같으면 잠그지 않습니다
        if (s < e) return now >= s && now < e;
        return now >= s || now < e;            // 자정을 넘기는 경우
    }

    /** 지금 이 앱을 막아야 하는지 */
    boolean shouldBlock(String pkg) {
        return enabled() && !allowedNow() && blocked().contains(pkg);
    }

    /** 잠금이 지금 작동 중인지 (설정을 함부로 못 바꾸게 할 때 사용) */
    boolean lockingNow() {
        return enabled() && !allowedNow() && !blocked().isEmpty();
    }

    static String fmt(int m) {
        return String.format(Locale.KOREA, "%02d:%02d", m / 60, m % 60);
    }

    String windowText() {
        return fmt(startMin()) + " ~ " + fmt(endMin());
    }
}
