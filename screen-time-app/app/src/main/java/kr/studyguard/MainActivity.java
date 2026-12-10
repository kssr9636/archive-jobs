package kr.studyguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 설정 화면: 사용 가능 시간, 잠글 앱, 켜기/끄기 */
public class MainActivity extends Activity {
    /** 잠금 시간에 설정을 바꾸려면 이 문장을 그대로 입력해야 합니다. */
    static final String CONFIRM_SENTENCE = "지금 바꾸는 것이 정말 필요한지 생각했습니다";

    private Prefs prefs;
    private boolean editUnlocked = false;
    private LinearLayout root;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
    }

    @Override protected void onResume() {
        super.onResume();
        build();
    }

    private boolean canEdit() {
        return editUnlocked || !prefs.lockingNow();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("공부시간 지킴이");
        title.setTextSize(26);
        title.setTextColor(Color.rgb(0x1F, 0x3A, 0x5F));
        root.addView(title);

        // 1) 접근성 권한 상태
        boolean on = serviceOn();
        TextView perm = label(on
                ? "✅ 잠금 기능이 작동 중입니다."
                : "⚠️ 아직 잠금 기능이 꺼져 있습니다. 아래 버튼을 눌러 '공부시간 지킴이'를 켜 주세요.");
        perm.setTextColor(on ? Color.rgb(0x2E, 0x7D, 0x32) : Color.rgb(0xC6, 0x28, 0x28));
        root.addView(perm);
        if (!on) {
            Button go = new Button(this);
            go.setText("접근성 설정 열기");
            go.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            root.addView(go);
        }

        // 2) 잠금 시간 중이면 설정 변경을 어렵게
        boolean editable = canEdit();
        if (!editable) {
            TextView warn = label("지금은 잠금 시간이라 설정을 바꿀 수 없습니다.\n사용 가능 시간: " + prefs.windowText());
            warn.setTextColor(Color.rgb(0xC6, 0x28, 0x28));
            root.addView(warn);
            Button unlock = new Button(this);
            unlock.setText("그래도 설정 바꾸기");
            unlock.setOnClickListener(v -> askSentence());
            root.addView(unlock);
        }

        // 3) 켜기/끄기
        root.addView(header("잠금 사용"));
        Switch sw = new Switch(this);
        sw.setText("선택한 앱을 정해진 시간에만 쓰기");
        sw.setChecked(prefs.enabled());
        sw.setEnabled(editable);
        sw.setOnCheckedChangeListener((v, c) -> { prefs.setEnabled(c); build(); });
        root.addView(sw);

        // 4) 사용 가능 시간
        root.addView(header("사용 가능 시간 (이 시간에만 열 수 있어요)"));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Button start = new Button(this);
        start.setText(Prefs.fmt(prefs.startMin()));
        start.setEnabled(editable);
        start.setOnClickListener(v -> pickTime(prefs.startMin(), m -> prefs.setStart(m)));
        TextView tilde = label("  ~  ");
        Button end = new Button(this);
        end.setText(Prefs.fmt(prefs.endMin()));
        end.setEnabled(editable);
        end.setOnClickListener(v -> pickTime(prefs.endMin(), m -> prefs.setEnd(m)));
        row.addView(start);
        row.addView(tilde);
        row.addView(end);
        root.addView(row);
        root.addView(small("예) 20:00 ~ 22:00 으로 정하면 저녁 8시부터 10시까지만 열 수 있어요. "
                + "22:00 ~ 01:00 처럼 자정을 넘겨도 됩니다."));

        // 5) 잠글 앱 목록
        root.addView(header("잠글 앱 고르기"));
        Set<String> blocked = prefs.blocked();
        for (AppItem a : loadApps()) {
            CheckBox cb = new CheckBox(this);
            cb.setText("  " + a.label);
            cb.setChecked(blocked.contains(a.pkg));
            cb.setEnabled(editable);
            if (a.icon != null) {
                a.icon.setBounds(0, 0, dp(32), dp(32));
                cb.setCompoundDrawables(null, null, a.icon, null);
            }
            cb.setPadding(0, dp(6), 0, dp(6));
            cb.setOnCheckedChangeListener((v, c) -> {
                Set<String> s = prefs.blocked();
                if (c) s.add(a.pkg); else s.remove(a.pkg);
                prefs.setBlocked(s);
            });
            root.addView(cb);
        }

        setContentView(scroll);
    }

    private void askSentence() {
        EditText in = new EditText(this);
        new AlertDialog.Builder(this)
                .setTitle("잠깐만요")
                .setMessage("정말 바꾸시려면 아래 문장을 똑같이 입력해 주세요.\n\n" + CONFIRM_SENTENCE)
                .setView(in)
                .setPositiveButton("확인", (d, w) -> {
                    String typed = in.getText().toString().trim();
                    if (CONFIRM_SENTENCE.equals(typed)) {
                        editUnlocked = true;
                        build();
                    } else {
                        Toast.makeText(this, "문장이 달라요. 다시 시도해 주세요.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("그만두기", null)
                .show();
    }

    interface IntSink { void put(int v); }

    private void pickTime(int current, IntSink sink) {
        new TimePickerDialog(this, (v, h, m) -> { sink.put(h * 60 + m); build(); },
                current / 60, current % 60, false).show();
    }

    private boolean serviceOn() {
        String list = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(list)) return false;
        ComponentName me = new ComponentName(this, BlockService.class);
        for (String s : list.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (me.equals(c)) return true;
        }
        return false;
    }

    static final class AppItem {
        String pkg, label;
        Drawable icon;
    }

    private List<AppItem> loadApps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppItem> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            AppItem a = new AppItem();
            a.pkg = pkg;
            a.label = r.loadLabel(pm).toString();
            try { a.icon = r.loadIcon(pm); } catch (Exception ignored) { }
            out.add(a);
        }
        Collections.sort(out, (x, y) -> x.label.compareToIgnoreCase(y.label));
        return out;
    }

    private TextView header(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setTextColor(Color.BLACK);
        t.setPadding(0, dp(24), 0, dp(8));
        return t;
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setPadding(0, dp(8), 0, dp(8));
        return t;
    }

    private TextView small(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(Color.GRAY);
        return t;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
