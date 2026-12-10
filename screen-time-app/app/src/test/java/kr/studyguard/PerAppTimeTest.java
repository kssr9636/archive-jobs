package kr.studyguard;

import static org.junit.Assert.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PerAppTimeTest {
    private static int m(int x) { return ((x % 1440) + 1440) % 1440; }

    @Test public void ownTimeOverridesDefault() {
        Prefs p = new Prefs(RuntimeEnvironment.getApplication());
        int now = Prefs.nowMinutes();
        p.setEnabled(true);
        p.setWeekendFree(false);
        // 기본 '사용 가능 시간'이 지금을 포함 → 기본 앱은 열림
        p.setStart1(m(now - 30)); p.setEnd1(m(now + 30));
        Set<String> b = new HashSet<>();
        b.add("yt"); b.add("insta");
        p.setBlocked(b);
        assertFalse(p.shouldBlock("insta"));
        assertFalse(p.lockingNow());

        // 유튜브만 '지금' 잠그는 시간으로 따로 정함 → 유튜브만 잠김
        p.setOwnLock("yt", m(now - 10), m(now + 10));
        assertTrue(p.shouldBlock("yt"));
        assertFalse(p.shouldBlock("insta"));
        assertTrue(p.lockingNow());
        assertTrue(p.lockText("yt").contains("에만 잠금"));

        // 잠그는 시간이 아직 안 됨 → 기본 시간이 집중 시간이어도 유튜브는 열림
        p.setStart1(m(now + 60)); p.setEnd1(m(now + 90));
        p.setOwnLock("yt", m(now + 120), m(now + 300));
        assertFalse(p.shouldBlock("yt"));
        assertTrue(p.shouldBlock("insta"));

        // 기본 시간으로 되돌리기
        p.clearOwnLock("yt");
        assertTrue(p.shouldBlock("yt"));
        assertNull(p.ownLock("yt"));
    }
}
