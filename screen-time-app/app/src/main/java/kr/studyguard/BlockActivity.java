package kr.studyguard;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 잠긴 앱을 열었을 때 보이는 화면: 안내 + 오늘 사용 시간 + 공부 카드 + 하루 서고 버튼 */
public class BlockActivity extends Activity {
    static final String EXTRA_PKG = "pkg";
    static final String HARU_URL = "https://claude.ai/artifact/JshZj61vi3qhyFxoCKRCBC";

    private static final int TOP = Color.parseColor("#8B7BDB");
    private static final int BOTTOM = Color.parseColor("#4F4496");
    private static final int SOFT = Color.parseColor("#E4DEFF");

    private Prefs prefs;
    private Ui ui;
    private String subject;
    private List<Cards.Card> cards = new ArrayList<>();
    private int pos;
    private boolean revealed;

    private LinearLayout tabs, linkBox;
    private TextView cardTag, cardCount, cardFront, cardBack, revealBtn, speakBtn, exampleBtn;
    /** 영어 읽어 주기 (휴대폰에 들어 있는 음성 엔진 사용, 인터넷 필요 없음) */
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady = false;
    private String sayWord = null, sayExample = null;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        ui = new Ui(this);
        getWindow().setStatusBarColor(TOP);
        getWindow().setNavigationBarColor(BOTTOM);
        String pkg = getIntent().getStringExtra(EXTRA_PKG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{TOP, BOTTOM}));
        LinearLayout outer = ui.column();
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(ui.dp(20), ui.dp(34), ui.dp(20), ui.dp(28));
        outer.addView(box, new LinearLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels, ui.dp(560)),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        scroll.addView(outer);

        /* ---------- 위쪽 안내 ---------- */
        TextView lock = ui.text("🔒", 30, Color.WHITE, false);
        lock.setGravity(Gravity.CENTER);
        lock.setBackground(Ui.round(0x33FFFFFF, ui.dp(999)));
        box.addView(lock, new LinearLayout.LayoutParams(ui.dp(64), ui.dp(64)));

        TextView title = ui.text("지금은 집중 시간이에요", 23, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, ui.top(Ui.wrap(), 14));

        TextView info = ui.text("'" + label(pkg) + (prefs.ownLock(pkg) != null ? "'은(는) 지금 잠겨 있어요" : "'은(는) 아래 시간에 열 수 있어요"), 14, SOFT, false);
        info.setGravity(Gravity.CENTER);
        box.addView(info, ui.top(Ui.wrap(), 4));

        LinearLayout tagsRow = ui.row();
        tagsRow.setGravity(Gravity.CENTER);
        tagsRow.addView(ui.tag(prefs.lockText(pkg), Color.WHITE, 0x33FFFFFF));
        if (Usage.granted(this) && pkg != null) {
            Map<String, Long> used = Usage.todayMinutes(this);
            Long m = used.get(pkg);
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.leftMargin = ui.dp(6);
            tagsRow.addView(ui.tag("오늘 " + Usage.fmt(m == null ? 0 : m) + " 사용", Color.WHITE, 0x33FFFFFF), lp);
        }
        box.addView(tagsRow, ui.top(Ui.wrap(), 12));

        /* ---------- 과목 버튼 ---------- */
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabs = ui.row();
        hs.addView(tabs);
        box.addView(hs, ui.top(Ui.wrap(), 26));

        /* ---------- 공부 카드 ---------- */
        LinearLayout card = ui.column();
        card.setBackground(Ui.round(Color.WHITE, ui.dp(24)));
        card.setElevation(ui.dp(8));
        card.setPadding(ui.dp(22), ui.dp(18), ui.dp(22), ui.dp(22));
        card.setMinimumHeight(ui.dp(230));
        LinearLayout head = ui.row();
        cardTag = ui.tag("", Ui.ACCENT, Ui.ACCENT_WEAK);
        head.addView(cardTag);
        head.addView(new android.view.View(this), Ui.weight(1));
        cardCount = ui.text("", 12, Ui.MUTED, false);
        head.addView(cardCount);
        speakBtn = ui.text("🔊", 18, Ui.ACCENT_DEEP, false);
        speakBtn.setGravity(Gravity.CENTER);
        ui.pressable(speakBtn, Ui.ACCENT_WEAK, 999);
        speakBtn.setOnClickListener(v -> speak(sayWord));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
        sp.leftMargin = ui.dp(10);
        head.addView(speakBtn, sp);
        card.addView(head);
        cardFront = ui.text("", 22, Ui.FG, true);
        card.addView(cardFront, ui.top(Ui.fill(), 16));
        LinearLayout line = ui.column();
        line.setBackgroundColor(Ui.LINE);
        card.addView(line, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(3)) {{ topMargin = ui.dp(14); }});
        cardBack = ui.text("", 16, Ui.FG, false);
        cardBack.setLineSpacing(0, 1.35f);
        card.addView(cardBack, ui.top(Ui.fill(), 14));
        exampleBtn = ui.tag("🔊 예문 듣기", Ui.ACCENT_DEEP, Ui.ACCENT_WEAK);
        exampleBtn.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        exampleBtn.setOnClickListener(v -> speak(sayExample));
        card.addView(exampleBtn, ui.top(Ui.wrap(), 12));
        card.setOnClickListener(v -> toggleReveal());
        box.addView(card, ui.top(Ui.fill(), 12));

        /* ---------- 이전 / 뜻 보기 / 다음 ---------- */
        LinearLayout nav = ui.row();
        nav.setGravity(Gravity.CENTER);
        TextView prev = roundBtn("‹");
        prev.setOnClickListener(v -> move(-1));
        revealBtn = ui.text("뜻 보기", 16, Ui.ACCENT_DEEP, true);
        revealBtn.setGravity(Gravity.CENTER);
        revealBtn.setPadding(0, ui.dp(14), 0, ui.dp(14));
        ui.pressable(revealBtn, Color.WHITE, 999);
        revealBtn.setOnClickListener(v -> toggleReveal());
        TextView next = roundBtn("›");
        next.setOnClickListener(v -> move(1));
        nav.addView(prev, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        LinearLayout.LayoutParams mid = Ui.weight(1);
        mid.leftMargin = ui.dp(10);
        mid.rightMargin = ui.dp(10);
        nav.addView(revealBtn, mid);
        nav.addView(next, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        box.addView(nav, ui.top(Ui.fill(), 14));

        /* ---------- 과목 바로가기 ---------- */
        linkBox = ui.column();
        box.addView(linkBox, ui.top(Ui.fill(), 22));

        /* ---------- 하루 서고 / 홈 ---------- */
        TextView haru = ui.text("📋  하루 서고에서 할 일 보기", 15, Color.WHITE, true);
        haru.setGravity(Gravity.CENTER);
        haru.setPadding(0, ui.dp(14), 0, ui.dp(14));
        ui.pressable(haru, 0x33FFFFFF, 999);
        haru.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(HARU_URL))); } catch (Exception ignored) { }
        });
        box.addView(haru, ui.top(Ui.fill(), 18));

        TextView home = ui.text("홈 화면으로", 14, SOFT, false);
        home.setGravity(Gravity.CENTER);
        home.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(12));
        home.setOnClickListener(v -> goHome());
        box.addView(home, ui.top(Ui.wrap(), 6));

        TextView cheer = ui.text("조금만 더 힘내세요. 충분히 잘하고 계세요.", 13, SOFT, false);
        cheer.setGravity(Gravity.CENTER);
        box.addView(cheer, ui.top(Ui.wrap(), 10));

        Ui.avoidSystemBars(scroll);
        setContentView(scroll);

        List<String> shown = shownSubjects();
        subject = shown.contains(prefs.lastSubject()) ? prefs.lastSubject() : (shown.isEmpty() ? null : shown.get(0));
        initTts();
        buildTabs();
        loadSubject();
    }

    private TextView roundBtn(String s) {
        TextView t = ui.text(s, 26, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, ui.dp(3));
        ui.pressable(t, 0x33FFFFFF, 999);
        return t;
    }

    private List<String> shownSubjects() {
        Set<String> on = prefs.subjects();
        List<String> out = new ArrayList<>();
        for (String id : Cards.IDS) if (on.contains(id)) out.add(id);
        return out;
    }

    private void buildTabs() {
        tabs.removeAllViews();
        for (String id : shownSubjects()) {
            boolean sel = id.equals(subject);
            TextView t = ui.text(Cards.name(id), 14, sel ? Ui.ACCENT_DEEP : Color.WHITE, true);
            t.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
            ui.pressable(t, sel ? Color.WHITE : 0x26FFFFFF, 999);
            t.setOnClickListener(v -> { subject = id; prefs.setLastSubject(id); buildTabs(); loadSubject(); });
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.leftMargin = ui.dp(3);
            lp.rightMargin = ui.dp(3);
            tabs.addView(t, lp);
        }
    }

    private void loadSubject() {
        cards = subject == null ? new ArrayList<>() : Cards.load(this, subject);
        pos = subject == null ? 0 : prefs.cardPos(subject);
        if (pos >= cards.size()) pos = 0;
        revealed = false;
        show();
        buildLinks();
    }

    /** 지금 고른 과목의 공부 아티팩트 + 내 바로가기를 두 칸씩 버튼으로 */
    private void buildLinks() {
        linkBox.removeAllViews();
        List<Links.Link> all = new ArrayList<>(Links.forSubject(subject));
        all.addAll(Links.mine(prefs));
        if (all.isEmpty()) return;
        String head = subject != null && !Links.forSubject(subject).isEmpty()
                ? Cards.name(subject) + " 공부하러 가기" : "공부하러 가기";
        TextView h = ui.text(head, 13, SOFT, true);
        linkBox.addView(h, ui.top(Ui.wrap(), 0));
        LinearLayout row = null;
        for (int i = 0; i < all.size(); i++) {
            Links.Link l = all.get(i);
            if (i % 2 == 0) {
                row = ui.row();
                linkBox.addView(row, ui.top(Ui.fill(), 8));
            }
            TextView b = ui.text(l.name, 14, Ui.ACCENT_DEEP, true);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.setPadding(ui.dp(10), ui.dp(12), ui.dp(10), ui.dp(12));
            ui.pressable(b, 0xEEFFFFFF, 16);
            b.setOnClickListener(v -> open(l.url));
            LinearLayout.LayoutParams lp = Ui.weight(1);
            if (i % 2 == 1) lp.leftMargin = ui.dp(8);
            row.addView(b, lp);
        }
        // 홀수 개면 마지막 줄 오른쪽 빈칸 채우기
        if (all.size() % 2 == 1) {
            LinearLayout.LayoutParams lp = Ui.weight(1);
            lp.leftMargin = ui.dp(8);
            row.addView(new android.view.View(this), lp);
        }
    }

    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
    }

    private void move(int d) {
        if (cards.isEmpty()) return;
        pos = (pos + d + cards.size()) % cards.size();
        prefs.setCardPos(subject, pos);
        revealed = false;
        show();
    }

    private void toggleReveal() {
        revealed = !revealed;
        show();
    }

    private void show() {
        if (cards.isEmpty()) {
            cardTag.setText(subject == null ? "공부 카드" : Cards.name(subject));
            cardCount.setText("");
            cardFront.setText(subject == null ? "보여 줄 과목이 없어요" : "아직 카드가 없어요");
            cardBack.setText("mine".equals(subject)
                    ? "'공부시간 지킴이' 설정의 '내 카드 만들기'에 적어 주세요."
                    : "설정에서 보여 줄 과목을 골라 주세요.");
            cardBack.setTextColor(Ui.MUTED);
            revealBtn.setText("뜻 보기");
            speakBtn.setVisibility(android.view.View.GONE);
            exampleBtn.setVisibility(android.view.View.GONE);
            return;
        }
        Cards.Card c = cards.get(pos);
        String front = c.front, tag = Cards.name(subject);
        // "[스프레드시트] VLOOKUP" 처럼 앞에 붙은 분류는 꼬리표로 옮기기
        if (front.startsWith("[") && front.indexOf(']') > 0) {
            tag = tag + " · " + front.substring(1, front.indexOf(']'));
            front = front.substring(front.indexOf(']') + 1).trim();
        }
        cardTag.setText(tag);
        cardCount.setText((pos + 1) + " / " + cards.size());
        cardFront.setText(front);
        cardBack.setText(revealed ? c.back : "먼저 떠올려 보고, 카드를 눌러 확인해요 🙂");
        cardBack.setTextColor(revealed ? Ui.FG : Ui.MUTED);
        revealBtn.setText(revealed ? "가리기" : "뜻 보기");

        // 토익·내 카드에서 앞면이 영어면 🔊 버튼, 뜻을 펼쳤을 때 영어 예문이 있으면 '예문 듣기'
        boolean canSay = ("toeic".equals(subject) || "mine".equals(subject)) && isEnglish(front);
        sayWord = canSay ? front : null;
        sayExample = null;
        if (canSay) for (String line : c.back.split("\n")) if (isEnglish(line)) { sayExample = line.trim(); break; }
        speakBtn.setVisibility(canSay ? android.view.View.VISIBLE : android.view.View.GONE);
        exampleBtn.setVisibility(revealed && sayExample != null ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    /** 한글이 없고 알파벳이 들어 있으면 영어로 봄 */
    static boolean isEnglish(String t) {
        if (t == null) return false;
        boolean letter = false;
        for (char ch : t.toCharArray()) {
            if (ch >= 0xAC00 && ch <= 0xD7A3 || ch >= 0x3131 && ch <= 0x318E) return false;
            if (ch >= 'A' && ch <= 'Z' || ch >= 'a' && ch <= 'z') letter = true;
        }
        return letter;
    }

    private void speak(String text) {
        if (text == null) return;
        if (tts == null) {
            Toast.makeText(this, "음성을 준비하고 있어요. 잠시 후 다시 눌러 주세요.", Toast.LENGTH_SHORT).show();
            initTts();
            return;
        }
        if (!ttsReady) {
            Toast.makeText(this, "음성을 준비하고 있어요. 잠시 후 다시 눌러 주세요.", Toast.LENGTH_SHORT).show();
            return;
        }
        tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "card");
    }

    private void initTts() {
        tts = new android.speech.tts.TextToSpeech(this, status -> {
            if (status != android.speech.tts.TextToSpeech.SUCCESS) {
                runOnUiThread(() -> Toast.makeText(this, "이 휴대폰의 음성 엔진을 쓸 수 없어요.", Toast.LENGTH_LONG).show());
                return;
            }
            int r = tts.setLanguage(java.util.Locale.US);
            if (r == android.speech.tts.TextToSpeech.LANG_MISSING_DATA || r == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "영어 음성 데이터를 먼저 내려받아 주세요.", Toast.LENGTH_LONG).show();
                    try {
                        startActivity(new Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA));
                    } catch (Exception ignored) { }
                });
                return;
            }
            tts.setSpeechRate(0.9f);
            ttsReady = true;
        });
    }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return "이 앱";
        }
    }

    private void goHome() {
        Intent h = new Intent(Intent.ACTION_MAIN);
        h.addCategory(Intent.CATEGORY_HOME);
        h.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(h);
        finish();
    }

    /** 잠금 화면이 실제로 떴는지 지킴이가 확인할 때 씀 */
    static volatile boolean visible = false;

    @Override protected void onDestroy() {
        if (tts != null) { try { tts.stop(); tts.shutdown(); } catch (Exception ignored) { } }
        super.onDestroy();
    }

    @Override protected void onResume() { super.onResume(); visible = true; GuardService.note("잠금 화면이 떴어요"); }
    @Override protected void onPause() { visible = false; super.onPause(); }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goHome(); }
}
