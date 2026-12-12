package kr.studyguard;

import java.util.ArrayList;
import java.util.List;

/** 잠금 화면의 과목별 공부 아티팩트 바로가기 */
final class Links {
    static final class Link {
        final String name, url;
        Link(String name, String url) { this.name = name; this.url = url; }
    }

    private static final String A = "https://claude.ai/artifact/";

    static List<Link> forSubject(String id) {
        List<Link> l = new ArrayList<>();
        if ("toeic".equals(id)) {
            l.add(new Link("📖 매일 토익 보카", A + "Tf3aQxdaMQ9YDB6pRPgEzN"));
            l.add(new Link("🎧 토익 공부방", A + "VZi3bbVU3bxQeeiut1xjdm"));
        } else if ("comp".equals(id)) {
            l.add(new Link("📘 개념 노트", A + "XwE5ErHUs9KMvNhMVQwyPc"));
            l.add(new Link("✏️ 문제 풀이", A + "XFrAjBifdzMAzKGUAZjKWd"));
            l.add(new Link("🧪 함수 실험실", A + "83fwmVgg7Ezcf9Qq4AXGNM"));
            l.add(new Link("💻 컴퓨터 일반", A + "GDaCYA9XJaPUhvZeyaS5gB"));
            l.add(new Link("🗂️ 데이터베이스", A + "R4usvCdxmzcoTFBpejnspF"));
        } else if ("kormarc".equals(id)) {
            l.add(new Link("🏷️ 정보조직론 기말 총정리", A + "MH2VCUXqnZEtxxgPUjenQz"));
        } else if ("korlit".equals(id)) {
            l.add(new Link("📜 국문학개론 공부노트", A + "RRhMZXVrURhSENzBgJL4oL"));
        }
        return l;
    }

    /** 설정의 '내 바로가기'에 적은 줄: "이름 = 주소" */
    static List<Link> mine(Prefs p) {
        List<Link> l = new ArrayList<>();
        for (String line : p.myLinks().split("\n")) {
            int i = line.lastIndexOf('=');
            if (i <= 0) continue;
            String name = line.substring(0, i).trim(), url = line.substring(i + 1).trim();
            if (name.isEmpty() || url.isEmpty()) continue;
            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
            l.add(new Link("⭐ " + name, url));
        }
        return l;
    }
}
