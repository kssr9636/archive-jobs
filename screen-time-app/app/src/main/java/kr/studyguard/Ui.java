package kr.studyguard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** 화면 디자인 모음: '하루 서고'와 같은 연보라 파스텔 색 */
final class Ui {
    static final int BG = Color.parseColor("#F8F7FC");
    static final int SURFACE = Color.WHITE;
    static final int FG = Color.parseColor("#2F2B3A");
    static final int MUTED = Color.parseColor("#777189");
    static final int LINE = Color.parseColor("#E7E3F0");
    static final int ACCENT = Color.parseColor("#7666C8");
    static final int ACCENT_WEAK = Color.parseColor("#ECE8FB");
    static final int ACCENT_DEEP = Color.parseColor("#4F4496");
    static final int STUDY = Color.parseColor("#B86A35");
    static final int STUDY_WEAK = Color.parseColor("#FDEADF");
    static final int GOOD = Color.parseColor("#3A8A69");
    static final int GOOD_WEAK = Color.parseColor("#DDF4EA");
    static final int BAD = Color.parseColor("#BE4F66");
    static final int BAD_WEAK = Color.parseColor("#FCE4EA");

    private final Context c;
    Ui(Context c) { this.c = c; }

    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** 누르면 물결이 퍼지는 둥근 배경 */
    View pressable(View v, int color, float radiusDp) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),
                round(color, dp(radiusDp)), round(Color.WHITE, dp(radiusDp))));
        v.setClickable(true);
        return v;
    }

    TextView text(CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.2f);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    LinearLayout.LayoutParams top(LinearLayout.LayoutParams lp, float dpTop) {
        lp.topMargin = dp(dpTop);
        return lp;
    }

    /** 흰색 둥근 카드 + 제목 */
    LinearLayout card(String title, String sub) {
        LinearLayout k = column();
        GradientDrawable g = round(SURFACE, dp(20));
        g.setStroke(dp(1), LINE);
        k.setBackground(g);
        k.setPadding(dp(18), dp(16), dp(18), dp(16));
        k.setElevation(dp(1));
        if (title != null) k.addView(text(title, 17, FG, true));
        if (sub != null) {
            TextView s = text(sub, 13, MUTED, false);
            s.setPadding(0, dp(2), 0, dp(4));
            k.addView(s);
        }
        return k;
    }

    /** 둥근 알약 모양 버튼 */
    TextView pill(String s, boolean primary) {
        TextView t = text(s, 15, primary ? Color.WHITE : ACCENT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(12), dp(18), dp(12));
        pressable(t, primary ? ACCENT : ACCENT_WEAK, 999);
        return t;
    }

    /** 작은 꼬리표 */
    TextView tag(String s, int fg, int bg) {
        TextView t = text(s, 12, fg, true);
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        t.setBackground(round(bg, dp(999)));
        return t;
    }

    /** 왼쪽 글 + 오른쪽 스위치 한 줄 */
    LinearLayout switchRow(String title, String sub, boolean on, boolean enabled, Switch.OnCheckedChangeListener l) {
        LinearLayout r = row();
        r.setPadding(0, dp(10), 0, dp(10));
        LinearLayout txt = column();
        txt.addView(text(title, 15, enabled ? FG : MUTED, false));
        if (sub != null) txt.addView(text(sub, 12, MUTED, false));
        r.addView(txt, weight(1));
        Switch sw = new Switch(c);
        sw.setChecked(on);
        sw.setEnabled(enabled);
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{ACCENT, Color.parseColor("#FAFAFC")}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{Color.parseColor("#B9AEEA"), LINE}));
        sw.setOnCheckedChangeListener(l);
        r.addView(sw);
        return r;
    }

    View divider() {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2 + 1)));
        return v;
    }

    /** 체크 표시 동그라미 (선택된 앱, 과목 등) */
    TextView checkDot(boolean on) {
        TextView t = text(on ? "✓" : "", 14, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = round(on ? ACCENT : SURFACE, dp(999));
        if (!on) g.setStroke(dp(2), LINE);
        t.setBackground(g);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(26)));
        return t;
    }

    /** 상단 상태바·하단 홈키(내비게이션 바)·키보드와 겹치지 않도록 여백을 줌 (안드로이드 15의 전체 화면 대비) */
    static void avoidSystemBars(View v) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        if (v instanceof ViewGroup) ((ViewGroup) v).setClipToPadding(false);
        v.setOnApplyWindowInsetsListener((view, in) -> {
            int il, it, ir, ib;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = in.getInsets(android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout());
                android.graphics.Insets k = in.getInsets(android.view.WindowInsets.Type.ime());
                il = s.left; it = s.top; ir = s.right; ib = Math.max(s.bottom, k.bottom);
            } else {
                il = in.getSystemWindowInsetLeft(); it = in.getSystemWindowInsetTop();
                ir = in.getSystemWindowInsetRight(); ib = in.getSystemWindowInsetBottom();
            }
            view.setPadding(l + il, t + it, r + ir, b + ib);
            return in;
        });
        v.requestApplyInsets();
    }
}
