package kr.studyguard;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 공부 카드 불러오기. 기본 카드는 assets 폴더의 txt 파일, '내 카드'는 설정에 저장한 글입니다. */
final class Cards {
    static final String[] IDS = {"toeic", "comp", "korlit", "kormarc", "mine"};
    static final String[] NAMES = {"토익", "컴활", "국문학", "KORMARC", "내 카드"};

    static String name(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return id;
    }

    static final class Card {
        final String front, back;
        Card(String f, String b) { front = f.trim(); back = b.trim(); }
    }

    static List<Card> load(Context c, String id) {
        List<Card> out = new ArrayList<>();
        if ("mine".equals(id)) {
            for (String line : new Prefs(c).myCards().split("\n")) {
                String l = line.trim();
                if (l.isEmpty()) continue;
                int i = l.indexOf('=');
                if (i > 0) out.add(new Card(l.substring(0, i), l.substring(i + 1)));
                else out.add(new Card(l, ""));
            }
            return out;
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                c.getAssets().open(id + ".txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                int i = line.indexOf('|');
                if (i < 0) continue;
                out.add(new Card(line.substring(0, i), line.substring(i + 1).replace("\\n", "\n")));
            }
        } catch (Exception ignored) { }
        return out;
    }
}
