package kr.studyguard;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class SiteFilterTest {
    /** "api.x.com" A 질문 (EDNS 추가 레코드 포함) */
    private static byte[] query(String name) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x12); o.write(0x34); o.write(0x01); o.write(0x00);
        o.write(0); o.write(1); o.write(0); o.write(0); o.write(0); o.write(0); o.write(0); o.write(1);
        for (String l : name.split("\\.")) { o.write(l.length()); o.write(l.getBytes(), 0, l.length()); }
        o.write(0); o.write(0); o.write(1); o.write(0); o.write(1);
        byte[] opt = {0, 0, 41, 0x10, 0, 0, 0, 0, 0, 0, 0};
        o.write(opt, 0, opt.length);
        return o.toByteArray();
    }

    @Test public void readsName() {
        assertEquals("api.x.com", SiteVpn.qname(query("api.x.com")));
    }

    @Test public void matchesSubdomainsOnly() {
        Set<String> s = new HashSet<>();
        s.add("x.com"); s.add("t.co");
        assertTrue(SiteVpn.matches("x.com", s));
        assertTrue(SiteVpn.matches("API.X.com.", s));
        assertTrue(SiteVpn.matches("pbs.twimg.com".replace("twimg", "x"), s));
        assertFalse(SiteVpn.matches("dropbox.com", s));     // "...x.com"으로 끝나도 다른 사이트는 안 막음
        assertFalse(SiteVpn.matches("claude.ai", s));
        assertFalse(SiteVpn.matches("t.com", s));
    }

    @Test public void cleansTypedAddresses() {
        assertEquals("x.com", Prefs.cleanSite("  https://www.X.com/home?lang=ko "));
        assertEquals("youtube.com", Prefs.cleanSite("youtube.com/"));
        assertEquals("", Prefs.cleanSite("유튜브"));
    }

    @Test public void blockedAnswerIsNxdomain() {
        byte[] q = query("x.com");
        byte[] r = SiteVpn.blockedAnswer(q);
        assertEquals(0x12, r[0] & 0xFF);
        assertEquals(0x34, r[1] & 0xFF);
        assertTrue((r[2] & 0x80) != 0);       // 답변
        assertEquals(3, r[3] & 0x0F);         // NXDOMAIN
        assertEquals(1, r[5]);                // 질문 1개 유지
        assertEquals(0, r[11]);               // 추가 레코드 없음
        assertEquals(12 + 7 + 4, r.length);   // 머리 + "x.com" + 형식·종류
    }
}
