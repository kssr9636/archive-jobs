package kr.studyguard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** 설정값을 휴대폰 안에만 저장합니다. (인터넷으로 보내지 않습니다) */
final class Prefs {
    private static final String NAME = "guard";
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    boolean enabled() { return sp.getBoolean("enabled", false); }
    void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).apply(); }

    /* ---------- 사용 가능 시간 (분 단위, 예: 20:30 → 1230) ---------- */
    int start1() { return sp.getInt("start", 20 * 60); }
    int end1() { return sp.getInt("end", 22 * 60); }
    int start2() { return sp.getInt("start2", 12 * 60); }
    int end2() { return sp.getInt("end2", 13 * 60); }
    boolean window2On() { return sp.getBoolean("win2", false); }
    void setStart1(int m) { sp.edit().putInt("start", m).apply(); }
    void setEnd1(int m) { sp.edit().putInt("end", m).apply(); }
    void setStart2(int m) { sp.edit().putInt("start2", m).apply(); }
    void setEnd2(int m) { sp.edit().putInt("end2", m).apply(); }
    void setWindow2On(boolean v) { sp.edit().putBoolean("win2", v).apply(); }

    /** 토·일요일에는 잠그지 않기 */
    boolean weekendFree() { return sp.getBoolean("weekendFree", false); }
    void setWeekendFree(boolean v) { sp.edit().putBoolean("weekendFree", v).apply(); }

    Set<String> blocked() { return new HashSet<>(sp.getStringSet("blocked", new HashSet<>())); }
    void setBlocked(Set<String> s) { sp.edit().putStringSet("blocked", new HashSet<>(s)).apply(); }

    static boolean inWindow(int now, int s, int e) {
        if (s == e) return true;               // 시작과 끝이 같으면 하루 종일 허용
        if (s < e) return now >= s && now < e;
        return now >= s || now < e;            // 자정을 넘기는 경우 (예: 22:00~01:00)
    }

    boolean isWeekendToday() {
        int d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY;
    }

    /** 지금이 사용 가능한 시간인지 */
    boolean allowedNow() {
        if (weekendFree() && isWeekendToday()) return true;
        Calendar c = Calendar.getInstance();
        int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (inWindow(now, start1(), end1())) return true;
        return window2On() && inWindow(now, start2(), end2());
    }

    /* ---------- 앱마다 따로 정한 '잠그는 시간' (예: 유튜브는 23:00~07:00에만 잠금) ---------- */
    /** 따로 정했으면 {시작, 끝}(분), 아니면 null = 기본 시간을 따름 */
    int[] ownLock(String pkg) {
        String v = sp.getString("own_" + pkg, null);
        if (v == null) return null;
        try {
            String[] a = v.split(",");
            return new int[]{Integer.parseInt(a[0]), Integer.parseInt(a[1])};
        } catch (Exception e) { return null; }
    }
    void setOwnLock(String pkg, int s, int e) { sp.edit().putString("own_" + pkg, s + "," + e).apply(); }
    void clearOwnLock(String pkg) { sp.edit().remove("own_" + pkg).apply(); }

    static int nowMinutes() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    boolean shouldBlock(String pkg) {
        if (!enabled() || !blocked().contains(pkg)) return false;
        int[] own = ownLock(pkg);
        if (own == null) return !allowedNow();
        if (weekendFree() && isWeekendToday()) return false;
        if (own[0] == own[1]) return true;     // 시작과 끝이 같으면 하루 종일 잠금
        return inWindow(nowMinutes(), own[0], own[1]);
    }

    /** 잠긴 화면에 보여 줄 '언제 열 수 있는지' 안내 */
    String lockText(String pkg) {
        int[] own = pkg == null ? null : ownLock(pkg);
        if (own == null) return "⏰ " + windowText();
        String t = own[0] == own[1] ? "하루 종일 잠금" : fmt(own[0]) + "~" + fmt(own[1]) + "에만 잠금";
        return "🌙 " + t + (weekendFree() ? " (주말은 자유)" : "");
    }

    /** 잠금이 지금 작동 중인지 (설정을 함부로 못 바꾸게 할 때 사용) */
    boolean lockingNow() {
        if (sitesLockedNow()) return true;
        for (String pkg : blocked()) if (shouldBlock(pkg)) return true;
        return false;
    }

    static String fmt(int m) {
        return String.format(Locale.KOREA, "%02d:%02d", m / 60, m % 60);
    }

    String windowText() {
        String s = fmt(start1()) + "~" + fmt(end1());
        if (window2On()) s += ", " + fmt(start2()) + "~" + fmt(end2());
        if (weekendFree()) s += " (주말은 자유)";
        return s;
    }

    /* ---------- 공부 카드 ---------- */
    /** 잠금 화면에 보일 과목 (toeic, comp, korlit, mine) */
    Set<String> subjects() {
        Set<String> def = new HashSet<>();
        for (String id : Cards.IDS) def.add(id);
        if (!sp.contains("subjects")) return def;
        Set<String> on = new HashSet<>(sp.getStringSet("subjects", def));
        // 업데이트로 새 과목이 생기면 한 번은 켜서 보여 주기 (끄면 계속 꺼진 채로 둠)
        // 1.8까지 있던 과목 (이 목록 밖의 과목은 '새 과목'으로 봄)
        Set<String> legacy = new HashSet<>(java.util.Arrays.asList("toeic", "comp", "korlit", "mine"));
        Set<String> known = new HashSet<>(sp.getStringSet("knownSubjects", legacy));
        boolean changed = false;
        for (String id : Cards.IDS) if (known.add(id)) { on.add(id); changed = true; }
        if (changed) sp.edit().putStringSet("subjects", new HashSet<>(on))
                .putStringSet("knownSubjects", known).apply();
        return on;
    }
    void setSubjects(Set<String> s) {
        Set<String> known = new HashSet<>();
        for (String id : Cards.IDS) known.add(id);
        sp.edit().putStringSet("subjects", new HashSet<>(s)).putStringSet("knownSubjects", known).apply();
    }

    String lastSubject() { return sp.getString("lastSubject", "toeic"); }
    void setLastSubject(String s) { sp.edit().putString("lastSubject", s).apply(); }

    int cardPos(String subject) { return sp.getInt("pos_" + subject, 0); }
    void setCardPos(String subject, int p) { sp.edit().putInt("pos_" + subject, p).apply(); }

    /** 직접 만든 카드: 한 줄에 하나, "앞면 = 뒷면" */
    String myCards() { return sp.getString("myCards", ""); }
    void setMyCards(String s) { sp.edit().putString("myCards", s).apply(); }

    /** 내 바로가기: 한 줄에 "이름 = 주소" */
    String myLinks() { return sp.getString("myLinks", ""); }
    void setMyLinks(String s) { sp.edit().putString("myLinks", s).apply(); }

    /* ---------- 사이트 잠금 ---------- */
    static final String DEFAULT_SITES = "x.com\ntwitter.com\ntwimg.com\nt.co";
    boolean siteBlock() { return sp.getBoolean("siteBlock", false); }
    void setSiteBlock(boolean v) { sp.edit().putBoolean("siteBlock", v).apply(); }
    String sites() { return sp.getString("sites", DEFAULT_SITES); }
    void setSites(String s) { sp.edit().putString("sites", s).apply(); }

    /** "https://www.X.com/home" 처럼 적어도 "x.com"으로 정리 */
    static String cleanSite(String line) {
        String h = line.trim().toLowerCase(Locale.ROOT);
        int i = h.indexOf("://");
        if (i >= 0) h = h.substring(i + 3);
        for (char c : new char[]{'/', '?', '#', ':', ' '}) {
            int j = h.indexOf(c);
            if (j >= 0) h = h.substring(0, j);
        }
        if (h.startsWith("www.")) h = h.substring(4);
        while (h.startsWith(".")) h = h.substring(1);
        while (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return h.contains(".") ? h : "";
    }

    /** 지금 사이트를 막아야 하는지 */
    boolean sitesLockedNow() { return enabled() && siteBlock() && !allowedNow(); }

    Set<String> siteSet() {
        Set<String> out = new HashSet<>();
        for (String line : sites().split("\n")) {
            String h = cleanSite(line);
            if (!h.isEmpty()) out.add(h);
        }
        return out;
    }
}
