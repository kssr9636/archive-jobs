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
        root.addView(timeRow("시간 1", prefs.start1(), prefs.end1(), editable,
                m -> prefs.setStart1(m), m -> prefs.setEnd1(m)));
        Switch w2 = new Switch(this);
        w2.setText("시간 2도 쓰기 (예: 점심시간)");
        w2.setChecked(prefs.window2On());
        w2.setEnabled(editable);
        w2.setOnCheckedChangeListener((v, c) -> { prefs.setWindow2On(c); build(); });
        root.addView(w2);
        if (prefs.window2On()) {
            root.addView(timeRow("시간 2", prefs.start2(), prefs.end2(), editable,
                    m -> prefs.setStart2(m), m -> prefs.setEnd2(m)));
        }
        Switch we = new Switch(this);
        we.setText("토·일요일에는 잠그지 않기");
        we.setChecked(prefs.weekendFree());
        we.setEnabled(editable);
        we.setOnCheckedChangeListener((v, c) -> { prefs.setWeekendFree(c); build(); });
        root.addView(we);
        root.addView(small("예) 시간 1을 20:00 ~ 22:00 으로 정하면 저녁 8시부터 10시까지만 열 수 있어요. "
                + "22:00 ~ 01:00 처럼 자정을 넘겨도 됩니다."));

        // 5) 오늘 사용 시간 권한
        root.addView(header("오늘 사용 시간 보기"));
        if (Usage.granted(this)) {
            root.addView(small("✅ 앱 이름 옆에 오늘 쓴 시간이 표시됩니다. 잠금 화면에도 나옵니다."));
        } else {
            root.addView(small("앱별로 오늘 몇 분 썼는지 보려면 '사용 기록 접근'을 허용해 주세요. "
                    + "목록에서 '공부시간 지킴이'를 찾아 켜면 됩니다."));
            Button ug = new Button(this);
            ug.setText("사용 기록 접근 설정 열기");
            ug.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            root.addView(ug);
        }

        // 6) 잠글 앱 목록
        root.addView(header("잠글 앱 고르기"));
        Set<String> blocked = prefs.blocked();
        java.util.Map<String, Long> used = Usage.todayMinutes(this);
        List<AppItem> apps = loadApps();
        // 잠근 앱을 먼저, 그다음 오늘 많이 쓴 순서
        Collections.sort(apps, (x, y) -> {
            int bx = blocked.contains(x.pkg) ? 0 : 1, by = blocked.contains(y.pkg) ? 0 : 1;
            if (bx != by) return bx - by;
            long ux = used.containsKey(x.pkg) ? used.get(x.pkg) : 0, uy = used.containsKey(y.pkg) ? used.get(y.pkg) : 0;
            if (ux != uy) return Long.compare(uy, ux);
            return x.label.compareToIgnoreCase(y.label);
        });
        for (AppItem a : apps) {
            CheckBox cb = new CheckBox(this);
            long m = used.containsKey(a.pkg) ? used.get(a.pkg) : 0;
            cb.setText("  " + a.label + (m > 0 ? "   · 오늘 " + Usage.fmt(m) : ""));
            cb.setChecked(blocked.contains(a.pkg));
            cb.setEnabled(editable);
            if (a.icon != null) {
                a.icon.setBounds(0, 0, dp(32), dp(32));
                cb.setCompoundDrawables(null, null, a.icon, null);
            }
            cb.setPadding(0, dp(6), 0, dp(6));
            cb.setOnCheckedChangeListener((v, c) -> {
                Set<String> st = prefs.blocked();
                if (c) st.add(a.pkg); else st.remove(a.pkg);
                prefs.setBlocked(st);
            });
            root.addView(cb);
        }

        // 7) 잠금 화면 공부 카드 (잠금 시간에도 바꿀 수 있습니다)
        root.addView(header("잠금 화면에 보일 공부 카드"));
        Set<String> subs = prefs.subjects();
        for (int i = 0; i < Cards.IDS.length; i++) {
            String id = Cards.IDS[i];
            CheckBox sc = new CheckBox(this);
            int n = Cards.load(this, id).size();
            sc.setText(Cards.NAMES[i] + "  (" + n + "장)");
            sc.setChecked(subs.contains(id));
            sc.setOnCheckedChangeListener((v, c) -> {
                Set<String> st = prefs.subjects();
                if (c) st.add(id); else st.remove(id);
                prefs.setSubjects(st);
            });
            root.addView(sc);
        }

        root.addView(header("내 카드 만들기"));
        root.addView(small("한 줄에 하나씩 '앞면 = 뒷면' 으로 적어 주세요.\n예) archive = 기록 보존소, 보관하다"));
        EditText mine = new EditText(this);
        mine.setText(prefs.myCards());
        mine.setMinLines(4);
        mine.setGravity(Gravity.TOP | Gravity.START);
        mine.setHint("archive = 기록 보존소\nappraisal = 평가");
        root.addView(mine);
        Button saveMine = new Button(this);
        saveMine.setText("내 카드 저장");
        saveMine.setOnClickListener(v -> {
            prefs.setMyCards(mine.getText().toString());
            Toast.makeText(this, "저장했습니다.", Toast.LENGTH_SHORT).show();
            build();
        });
        root.addView(saveMine);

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

    private LinearLayout timeRow(String name, int s0, int e0, boolean editable, IntSink setS, IntSink setE) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(label(name + "   "));
        Button start = new Button(this);
        start.setText(Prefs.fmt(s0));
        start.setEnabled(editable);
        start.setOnClickListener(v -> pickTime(s0, setS));
        Button end = new Button(this);
        end.setText(Prefs.fmt(e0));
        end.setEnabled(editable);
        end.setOnClickListener(v -> pickTime(e0, setE));
        row.addView(start);
        row.addView(label("  ~  "));
        row.addView(end);
        return row;
    }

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
