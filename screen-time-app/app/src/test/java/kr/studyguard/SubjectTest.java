package kr.studyguard;

import static org.junit.Assert.*;

import android.content.Context;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SubjectTest {
    @Test public void kormarcCardsLoad() {
        Context c = RuntimeEnvironment.getApplication();
        assertEquals(63, Cards.load(c, "kormarc").size());
        assertEquals("KORMARC", Cards.name("kormarc"));
    }

    @Test public void newSubjectAppearsOnceThenStaysOff() {
        Context c = RuntimeEnvironment.getApplication();
        // 예전 버전에서 저장된 설정 흉내: 과목 목록만 있고 knownSubjects 없음
        c.getSharedPreferences("guard", Context.MODE_PRIVATE).edit()
                .putStringSet("subjects", new HashSet<>(java.util.Arrays.asList("toeic", "comp"))).commit();
        Prefs p = new Prefs(c);
        Set<String> s = p.subjects();
        assertTrue(s.contains("kormarc"));      // 업데이트 후 새 과목이 켜져서 보임
        assertTrue(s.contains("toeic"));
        assertFalse(s.contains("korlit"));      // 전에 끈 과목은 그대로 꺼짐
        s.remove("kormarc");
        p.setSubjects(s);                        // 사용자가 끄면
        assertFalse(p.subjects().contains("kormarc"));  // 계속 꺼져 있음
    }
}
