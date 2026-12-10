package kr.studyguard;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 잠긴 앱을 열었을 때 보이는 화면입니다. */
public class BlockActivity extends Activity {
    static final String EXTRA_PKG = "pkg";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs p = new Prefs(this);

        String pkg = getIntent().getStringExtra(EXTRA_PKG);
        String appName = pkg;
        try {
            PackageManager pm = getPackageManager();
            appName = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception ignored) { }

        int pad = dp(28);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundColor(Color.rgb(0x1F, 0x3A, 0x5F));

        TextView lock = text("🔒", 64);
        TextView title = text("지금은 쉬는 시간이 아니에요", 24);
        TextView body = text("'" + appName + "' 은(는)\n" + p.windowText() + " 에만 사용할 수 있어요.\n\n"
                + "조금만 더 힘내세요. 충분히 잘하고 계세요.", 17);
        body.setPadding(0, dp(16), 0, dp(32));

        Button home = new Button(this);
        home.setText("홈 화면으로");
        home.setOnClickListener(v -> goHome());

        box.addView(lock);
        box.addView(title);
        box.addView(body);
        box.addView(home);
        setContentView(box);
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        return t;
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
