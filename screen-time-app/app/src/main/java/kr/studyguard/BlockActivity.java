package kr.studyguard;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 잠긴 앱을 열었을 때 보이는 화면: 안내 + 오늘 사용 시간 + 공부 카드 + 하루 서고 버튼 */
public class BlockActivity extends Activity {
    static final String EXTRA_PKG = "pkg";
    static final String HARU_URL = "https://claude.ai/artifact/JshZj61vi3qhyFxoCKRCBC";

    private static final int BG = Color.rgb(0x1F, 0x3A, 0x5F);
    private static final int CARD = Color.rgb(0xFF, 0xFD, 0xF6);
    private static final int ACCENT = Color.rgb(0xF3, 0xB9, 0x4A);

    private Prefs prefs;
    private String subject;
    private List<Cards.Card> cards = new ArrayList<>();
    private int pos;
    private boolean revealed;

    private LinearLayout tabs;
    private TextView cardFront, cardBack, cardCount;
    private Button revealBtn;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        String pkg = getIntent().getStringExtra(EXTRA_PKG);
        String appName = label(pkg);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(22);
        box.setPadding(pad, dp(36), pad, pad);
        scroll.addView(box);

        box.addView(text("🔒 지금은 쉬는 시간이 아니에요", 22, Color.WHITE, true));
        TextView info = text("'" + appName + "' 은(는) " + prefs.windowText() + " 에만 열 수 있어요.", 15, Color.WHITE, false);
        info.setPadding(0, dp(8), 0, 0);
        box.addView(info);

        // 오늘 사용 시간
        Map<String, Long> used = Usage.todayMinutes(this);
        if (Usage.granted(this) && pkg != null) {
            long m = used.containsKey(pkg) ? used.get(pkg) : 0;
            TextView u = text("오늘 이 앱을 " + Usage.fmt(m) + " 썼어요", 14, ACCENT, true);
            u.setPadding(0, dp(6), 0, 0);
            box.addView(u);
        }

        // 과목 버튼
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabs = new LinearLayout(this);
        hs.addView(tabs);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsLp.topMargin = dp(22);
        box.addView(hs, hsLp);

        // 카드
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(16));
        card.setBackground(g);
        card.setMinimumHeight(dp(200));
        cardCount = text("", 12, Color.GRAY, false);
        cardCount.setGravity(Gravity.END);
        cardFront = text("", 22, Color.rgb(0x22, 0x22, 0x22), true);
        cardFront.setPadding(0, dp(8), 0, dp(12));
        cardBack = text("", 16, Color.rgb(0x33, 0x33, 0x33), false);
        cardBack.setLineSpacing(0, 1.25f);
        card.addView(cardCount);
        card.addView(cardFront);
        card.addView(cardBack);
        card.setOnClickListener(v -> toggleReveal());
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(12);
        box.addView(card, cardLp);

        // 이전 / 뜻 보기 / 다음
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        Button prev = new Button(this);
        prev.setText("◀ 이전");
        prev.setOnClickListener(v -> move(-1));
        revealBtn = new Button(this);
        revealBtn.setOnClickListener(v -> toggleReveal());
        Button next = new Button(this);
        next.setText("다음 ▶");
        next.setOnClickListener(v -> move(1));
        nav.addView(prev, weight());
        nav.addView(revealBtn, weight());
        nav.addView(next, weight());
        LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        navLp.topMargin = dp(8);
        box.addView(nav, navLp);

        // 하루 서고 / 홈
        Button haru = new Button(this);
        haru.setText("📋 하루 서고 열기 (할 일 보기)");
        haru.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(HARU_URL)));
            } catch (Exception ignored) { }
        });
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = dp(22);
        box.addView(haru, wide);

        Button home = new Button(this);
        home.setText("홈 화면으로");
        home.setOnClickListener(v -> goHome());
        LinearLayout.LayoutParams wide2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide2.topMargin = dp(6);
        box.addView(home, wide2);

        TextView cheer = text("조금만 더 힘내세요. 충분히 잘하고 계세요.", 13, Color.rgb(0xC9, 0xD3, 0xE3), false);
        cheer.setPadding(0, dp(18), 0, 0);
        box.addView(cheer);

        setContentView(scroll);

        List<String> shown = shownSubjects();
        subject = shown.contains(prefs.lastSubject()) ? prefs.lastSubject() : (shown.isEmpty() ? null : shown.get(0));
        buildTabs();
        loadSubject();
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
            TextView t = text(Cards.name(id), 15, id.equals(subject) ? BG : Color.WHITE, true);
            t.setPadding(dp(16), dp(8), dp(16), dp(8));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(20));
            if (id.equals(subject)) g.setColor(ACCENT);
            else g.setStroke(dp(1), Color.WHITE);
            t.setBackground(g);
            t.setOnClickListener(v -> { subject = id; prefs.setLastSubject(id); buildTabs(); loadSubject(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            tabs.addView(t, lp);
        }
    }

    private void loadSubject() {
        cards = subject == null ? new ArrayList<>() : Cards.load(this, subject);
        pos = subject == null ? 0 : prefs.cardPos(subject);
        if (pos >= cards.size()) pos = 0;
        revealed = false;
        show();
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
            cardCount.setText("");
            cardFront.setText(subject == null ? "보여 줄 과목이 없어요" : "아직 카드가 없어요");
            cardBack.setText("mine".equals(subject)
                    ? "'공부시간 지킴이' 앱 설정 화면의 '내 카드'에 단어를 적어 주세요."
                    : "앱 설정에서 보여 줄 과목을 골라 주세요.");
            revealBtn.setText("뜻 보기");
            return;
        }
        Cards.Card c = cards.get(pos);
        cardCount.setText(Cards.name(subject) + "  " + (pos + 1) + " / " + cards.size());
        cardFront.setText(c.front);
        cardBack.setText(revealed ? c.back : "카드를 누르거나 '뜻 보기'를 누르면 답이 나와요.\n먼저 떠올려 보세요 🙂");
        cardBack.setTextColor(revealed ? Color.rgb(0x33, 0x33, 0x33) : Color.GRAY);
        revealBtn.setText(revealed ? "가리기" : "뜻 보기");
    }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg == null ? "이 앱" : pkg;
        }
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private void goHome() {
        Intent h = new Intent(Intent.ACTION_MAIN);
        h.addCategory(Intent.CATEGORY_HOME);
        h.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(h);
        finish();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goHome(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
