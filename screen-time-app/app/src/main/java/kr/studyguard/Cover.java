package kr.studyguard;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 대비책: 안드로이드가 잠금 화면(앱 화면) 띄우기를 막을 때,
 * '다른 앱 위에 표시' 권한으로 잠긴 앱 위를 직접 덮습니다.
 */
final class Cover {
    private static final int TOP = Color.parseColor("#8B7BDB");
    private static final int BOTTOM = Color.parseColor("#4F4496");

    private final Context c;
    private final WindowManager wm;
    private View view;

    Cover(Context c) {
        this.c = c;
        this.wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    boolean showing() { return view != null; }

    void show(String pkg) {
        if (view != null) return;
        try {
            Ui ui = new Ui(c);
            Prefs prefs = new Prefs(c);
            LinearLayout box = ui.column();
            box.setGravity(Gravity.CENTER);
            box.setPadding(ui.dp(28), ui.dp(40), ui.dp(28), ui.dp(40));
            box.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{TOP, BOTTOM}));
            box.setClickable(true);   // 뒤의 앱이 눌리지 않게

            TextView lock = ui.text("🔒", 40, Color.WHITE, false);
            lock.setGravity(Gravity.CENTER);
            box.addView(lock);
            TextView title = ui.text("지금은 집중 시간이에요", 24, Color.WHITE, true);
            title.setGravity(Gravity.CENTER);
            box.addView(title, ui.top(Ui.wrap(), 14));
            TextView when = ui.text(prefs.lockText(pkg), 14, Color.parseColor("#E4DEFF"), false);
            when.setGravity(Gravity.CENTER);
            box.addView(when, ui.top(Ui.wrap(), 8));

            TextView study = ui.text("📚  공부 카드 보기", 16, BOTTOM, true);
            study.setGravity(Gravity.CENTER);
            study.setPadding(0, ui.dp(15), 0, ui.dp(15));
            ui.pressable(study, Color.WHITE, 999);
            study.setOnClickListener(v -> {
                Intent i = new Intent(c, BlockActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                i.putExtra(BlockActivity.EXTRA_PKG, pkg);
                try { c.startActivity(i); } catch (Exception ignored) { }
                hide();
            });
            box.addView(study, ui.top(Ui.fill(), 34));

            TextView home = ui.text("홈 화면으로", 15, Color.WHITE, true);
            home.setGravity(Gravity.CENTER);
            home.setPadding(0, ui.dp(15), 0, ui.dp(15));
            ui.pressable(home, 0x33FFFFFF, 999);
            home.setOnClickListener(v -> { goHome(); hide(); });
            box.addView(home, ui.top(Ui.fill(), 12));

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.OPAQUE);
            lp.gravity = Gravity.CENTER;
            wm.addView(box, lp);
            view = box;
            GuardService.note("덮개 화면으로 막았어요");
        } catch (Exception e) {
            view = null;
            GuardService.note("덮개 화면도 실패: " + e.getClass().getSimpleName());
        }
    }

    void hide() {
        if (view == null) return;
        try { wm.removeView(view); } catch (Exception ignored) { }
        view = null;
    }

    private void goHome() {
        Intent h = new Intent(Intent.ACTION_MAIN);
        h.addCategory(Intent.CATEGORY_HOME);
        h.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(h); } catch (Exception ignored) { }
    }
}
