package kr.studyguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 설정 화면: 상태, 사용 가능 시간, 잠글 앱, 공부 카드 */
public class MainActivity extends Activity {
    /** 잠금 시간에 설정을 바꾸려면 이 문장을 그대로 입력해야 합니다. */
    static final String CONFIRM_SENTENCE = "지금 바꾸는 것이 정말 필요한지 생각했습니다";

    private Prefs prefs;
    private Ui ui;
    private boolean editUnlocked = false;
    private LinearLayout appList;
    private List<AppItem> apps;
    private Map<String, Long> used;
    private String query = "";
    private int scrollY = 0;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        ui = new Ui(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | (android.os.Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    private static final int REQ_VPN = 7;

    /** 사이트 잠금 켜기: 처음이면 안드로이드의 'VPN 연결 허용' 창을 띄움 */
    private void turnOnSites() {
        Intent ask = android.net.VpnService.prepare(this);
        if (ask != null) {
            try { startActivityForResult(ask, REQ_VPN); }
            catch (Exception e) { Toast.makeText(this, "이 휴대폰에서는 사이트 잠금을 켤 수 없어요.", Toast.LENGTH_LONG).show(); build(); }
            return;
        }
        prefs.setSiteBlock(true);
        SiteVpn.startIfReady(this);
        scroll.postDelayed(this::build, 600);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_VPN) return;
        if (res == RESULT_OK) {
            prefs.setSiteBlock(true);
            SiteVpn.startIfReady(this);
            Toast.makeText(this, "사이트 잠금을 켰어요.", Toast.LENGTH_SHORT).show();
        } else {
            prefs.setSiteBlock(false);
            Toast.makeText(this, "허용하지 않아서 사이트 잠금이 꺼져 있어요.", Toast.LENGTH_LONG).show();
        }
        scroll.postDelayed(this::build, 600);
    }

    @Override protected void onResume() {
        super.onResume();
        apps = loadApps();
        used = Usage.todayMinutes(this);
        build();
    }

    private boolean canEdit() { return editUnlocked || !prefs.lockingNow(); }

    private void build() {
        if (scroll != null) scrollY = scroll.getScrollY();
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        LinearLayout root = ui.column();
        root.setPadding(ui.dp(18), ui.dp(26), ui.dp(18), ui.dp(40));
        // 태블릿에서는 가운데 정렬 + 너무 넓어지지 않게
        LinearLayout outer = ui.column();
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.addView(root, new LinearLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels, ui.dp(640)),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        scroll.addView(outer);

        boolean editable = canEdit();
        boolean usageOk = Usage.granted(this), overlayOk = Settings.canDrawOverlays(this);
        boolean ready = usageOk && overlayOk;
        if (ready) GuardService.startIfReady(this);

        /* ---------- 머리말 ---------- */
        root.addView(ui.text("공부시간 지킴이", 26, Ui.FG, true));
        TextView hello = ui.text("오늘도 한 걸음씩, 충분히 잘하고 있어요 🌱", 14, Ui.MUTED, false);
        hello.setPadding(0, ui.dp(2), 0, 0);
        root.addView(hello);

        /* ---------- 상태 배너 ---------- */
        LinearLayout banner = ui.row();
        banner.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        boolean working = ready && prefs.enabled();
        int bfg, bbg; String btxt, bsub;
        if (!ready) { bfg = Ui.BAD; bbg = Ui.BAD_WEAK; btxt = "아직 준비가 덜 됐어요"; bsub = "아래 '처음 설정'의 권한 2개를 켜 주세요"; }
        else if (!prefs.enabled()) { bfg = Ui.MUTED; bbg = Ui.ACCENT_WEAK; btxt = "잠금이 꺼져 있어요"; bsub = "'잠금 사용'을 켜면 시작돼요"; }
        else if (prefs.allowedNow()) { bfg = Ui.GOOD; bbg = Ui.GOOD_WEAK; btxt = "지금은 쉬는 시간이에요"; bsub = "사용 가능: " + prefs.windowText(); }
        else { bfg = Ui.ACCENT_DEEP; bbg = Ui.ACCENT_WEAK; btxt = "지금은 집중 시간이에요 🔒"; bsub = "사용 가능: " + prefs.windowText(); }
        if (working && System.currentTimeMillis() - GuardService.lastTickAt > 5000) {
            // 화면을 막 연 순간엔 서비스가 켜지는 중일 수 있으니 잠시 뒤 다시 확인
            scroll.postDelayed(() -> { if (System.currentTimeMillis() - GuardService.lastTickAt > 5000) {
                Toast.makeText(this, "지킴이가 꺼져 있었어요. 다시 켰어요. 배터리 설정을 '제한 없음'으로 해 주세요.", Toast.LENGTH_LONG).show();
                GuardService.startIfReady(this); } }, 3000);
        }
        if (working) {
            int ownLocked = 0;
            for (String pk : prefs.blocked()) if (prefs.ownLock(pk) != null && prefs.shouldBlock(pk)) ownLocked++;
            if (ownLocked > 0) bsub += "\n🌙 따로 정한 시간이라 지금 잠긴 앱 " + ownLocked + "개";
        }
        banner.setBackground(Ui.round(bbg, ui.dp(18)));
        LinearLayout bt = ui.column();
        bt.addView(ui.text(btxt, 16, bfg, true));
        bt.addView(ui.text(bsub, 13, Ui.MUTED, false));
        banner.addView(bt, Ui.weight(1));
        root.addView(banner, ui.top(Ui.fill(), 18));

        /* ---------- 처음 설정 (권한) ---------- */
        if (!ready) {
            LinearLayout k = ui.card("처음 설정", "두 가지만 허용하면 끝나요. 접근성 권한은 쓰지 않아요.");
            k.addView(stepRow("1", "사용 기록 접근", "어떤 앱이 열렸는지, 오늘 몇 분 썼는지 확인", usageOk,
                    v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))));
            k.addView(ui.divider());
            k.addView(stepRow("2", "다른 앱 위에 표시", "잠금 화면을 띄우는 데 필요", overlayOk,
                    v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())))));
            root.addView(k, ui.top(Ui.fill(), 14));
        }

        /* ---------- 작동 점검 ---------- */
        if (ready) {
            LinearLayout dk = ui.card("작동 점검", "잠금이 안 될 때 여기를 사진으로 찍어 보내 주세요");
            long ago = (System.currentTimeMillis() - GuardService.lastTickAt) / 1000;
            boolean alive = GuardService.lastTickAt > 0 && ago < 5;
            PowerManager pwr = (PowerManager) getSystemService(POWER_SERVICE);
            boolean battOk = pwr.isIgnoringBatteryOptimizations(getPackageName());
            dk.addView(diagLine("지킴이", alive ? "작동 중 ✓" : "꺼져 있음 ✗", alive));
            dk.addView(diagLine("배터리 제한", battOk ? "제한 없음 ✓" : "제한됨 ✗ (꺼질 수 있어요)", battOk));
            String seen = GuardService.lastSeen.isEmpty() ? "-" : appLabel(GuardService.lastSeen);
            dk.addView(diagLine("마지막으로 본 앱", seen, true));
            String noteAgo = GuardService.lastNoteAt == 0 ? "" :
                    " (" + Math.max(0, (System.currentTimeMillis() - GuardService.lastNoteAt) / 1000) + "초 전)";
            dk.addView(diagLine("최근 기록", GuardService.lastNote + noteAgo, true));
            dk.addView(diagLine("안드로이드 버전", Build.VERSION.RELEASE + " (" + Build.VERSION.SDK_INT + ")", true));
            LinearLayout btns = ui.row();
            if (!battOk) {
                TextView bb = ui.pill("배터리 제한 풀기", true);
                bb.setOnClickListener(v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    }
                });
                LinearLayout.LayoutParams lpb = Ui.wrap();
                lpb.rightMargin = ui.dp(8);
                btns.addView(bb, lpb);
            }
            TextView test = ui.pill("잠금 시험하기", false);
            test.setOnClickListener(v -> {
                GuardService.startIfReady(this);
                Intent t = new Intent(this, GuardService.class).setAction(GuardService.ACTION_TEST);
                try { startForegroundService(t); } catch (Exception ignored) { }
                Toast.makeText(this, "홈 화면으로 나가서 5초만 기다려 보세요. 잠금 화면이 떠야 정상이에요.", Toast.LENGTH_LONG).show();
            });
            btns.addView(test);
            dk.addView(btns, ui.top(Ui.fill(), 12));
            root.addView(dk, ui.top(Ui.fill(), 14));
        }

        /* ---------- 잠금 시간에 설정 보호 ---------- */
        if (!editable) {
            LinearLayout k = ui.card("설정이 잠겨 있어요", "집중 시간에는 설정을 바로 바꿀 수 없어요. 꼭 필요할 때만 풀어 주세요.");
            TextView b = ui.pill("그래도 설정 바꾸기", false);
            k.addView(b, ui.top(Ui.wrap(), 10));
            b.setOnClickListener(v -> askSentence());
            root.addView(k, ui.top(Ui.fill(), 14));
        }

        /* ---------- 잠금 & 시간 ---------- */
        LinearLayout time = ui.card("사용 가능 시간", "이 시간에만 고른 앱을 열 수 있어요");
        time.addView(ui.switchRow("잠금 사용", null, prefs.enabled(), editable,
                (v, c) -> { prefs.setEnabled(c); build(); }));
        time.addView(ui.divider());
        time.addView(timeRow("시간 1", prefs.start1(), prefs.end1(), editable, prefs::setStart1, prefs::setEnd1));
        time.addView(ui.divider());
        time.addView(ui.switchRow("시간 2 쓰기", "예: 점심시간 12:00 ~ 13:00", prefs.window2On(), editable,
                (v, c) -> { prefs.setWindow2On(c); build(); }));
        if (prefs.window2On()) {
            time.addView(timeRow("시간 2", prefs.start2(), prefs.end2(), editable, prefs::setStart2, prefs::setEnd2));
        }
        time.addView(ui.divider());
        time.addView(ui.switchRow("주말에는 잠그지 않기", "토요일·일요일은 하루 종일 자유", prefs.weekendFree(), editable,
                (v, c) -> { prefs.setWeekendFree(c); build(); }));
        root.addView(time, ui.top(Ui.fill(), 14));

        /* ---------- 잠글 앱 ---------- */
        Set<String> blocked = prefs.blocked();
        LinearLayout ak = ui.card("잠글 앱", blocked.isEmpty() ? "아직 고른 앱이 없어요"
                : blocked.size() + "개 선택됨" + (usageOk ? " · 오른쪽은 오늘 쓴 시간" : ""));
        EditText search = new EditText(this);
        search.setHint("🔍  앱 이름 찾기");
        search.setText(query);
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setBackground(Ui.round(Ui.BG, ui.dp(14)));
        search.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { query = s.toString().trim(); fillApps(); }
        });
        ak.addView(search, ui.top(Ui.fill(), 8));
        appList = ui.column();
        ak.addView(appList, ui.top(Ui.fill(), 6));
        fillApps();
        root.addView(ak, ui.top(Ui.fill(), 14));

        /* ---------- 잠글 사이트 ---------- */
        LinearLayout siteCard = ui.card("잠글 사이트",
                "브라우저로 들어가도 집중 시간에는 안 열려요. 공부 바로가기(claude.ai)는 그대로 열려요.");
        boolean vpnOk = android.net.VpnService.prepare(this) == null;
        siteCard.addView(ui.switchRow("사이트도 잠그기",
                prefs.siteBlock() ? (vpnOk && SiteVpn.running ? "작동 중이에요 🔑" : "켜는 중이에요. 허용 창이 뜨면 '확인'을 눌러 주세요")
                        : "처음 켤 때 'VPN 연결 허용' 창이 떠요",
                prefs.siteBlock(), editable, (v, c) -> {
                    if (c) turnOnSites(); else { prefs.setSiteBlock(false); SiteVpn.stop(this); build(); }
                }));
        EditText sites = new EditText(this);
        sites.setText(prefs.sites());
        sites.setMinLines(3);
        sites.setTextSize(15);
        sites.setGravity(Gravity.TOP | Gravity.START);
        sites.setHint("x.com\nyoutube.com\ninstagram.com");
        sites.setBackground(Ui.round(Ui.BG, ui.dp(14)));
        sites.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        sites.setEnabled(editable);
        siteCard.addView(sites, ui.top(Ui.fill(), 8));
        siteCard.addView(ui.text("한 줄에 하나씩 주소를 적어요. 'x.com'만 적어도 m.x.com, api.x.com까지 함께 막혀요."
                + (editable ? "" : "\n집중 시간에는 바꿀 수 없어요."), 12, Ui.MUTED, false), ui.top(Ui.fill(), 6));
        if (editable) {
            TextView saveS = ui.pill("저장하기", true);
            saveS.setOnClickListener(v -> {
                prefs.setSites(sites.getText().toString());
                Toast.makeText(this, "사이트 " + prefs.siteSet().size() + "곳을 저장했어요.", Toast.LENGTH_SHORT).show();
                build();
            });
            LinearLayout saveSRow = ui.row();
            saveSRow.setGravity(Gravity.END);
            saveSRow.addView(saveS);
            siteCard.addView(saveSRow, ui.top(Ui.fill(), 10));
        }
        root.addView(siteCard, ui.top(Ui.fill(), 14));

        /* ---------- 공부 카드 ---------- */
        LinearLayout ck = ui.card("잠금 화면 공부 카드", "누르면 켜고 끌 수 있어요 (집중 시간에도 바꿀 수 있어요)");
        LinearLayout chips = ui.row();
        chips.setPadding(0, ui.dp(8), 0, ui.dp(4));
        Set<String> subs = prefs.subjects();
        for (int i = 0; i < Cards.IDS.length; i++) {
            String id = Cards.IDS[i];
            boolean on = subs.contains(id);
            int n = Cards.load(this, id).size();
            TextView chip = ui.text(Cards.NAMES[i] + " " + n, 14, on ? android.graphics.Color.WHITE : Ui.MUTED, true);
            chip.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
            ui.pressable(chip, on ? Ui.ACCENT : Ui.BG, 999);
            chip.setOnClickListener(v -> {
                Set<String> st = prefs.subjects();
                if (st.contains(id)) st.remove(id); else st.add(id);
                prefs.setSubjects(st);
                build();
            });
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.rightMargin = ui.dp(6);
            chips.addView(chip, lp);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        ck.addView(hs);
        root.addView(ck, ui.top(Ui.fill(), 14));

        /* ---------- 내 카드 ---------- */
        LinearLayout mk = ui.card("내 카드 만들기", "한 줄에 하나씩 '앞면 = 뒷면'");
        EditText mine = new EditText(this);
        mine.setText(prefs.myCards());
        mine.setMinLines(4);
        mine.setTextSize(15);
        mine.setGravity(Gravity.TOP | Gravity.START);
        mine.setHint("archive = 기록 보존소\nappraisal = 평가\n정읍사 = 백제, 유일한 국문 백제 가요");
        mine.setBackground(Ui.round(Ui.BG, ui.dp(14)));
        mine.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        mk.addView(mine, ui.top(Ui.fill(), 8));
        TextView save = ui.pill("저장하기", true);
        save.setOnClickListener(v -> {
            prefs.setMyCards(mine.getText().toString());
            Toast.makeText(this, "저장했어요.", Toast.LENGTH_SHORT).show();
            build();
        });
        LinearLayout saveRow = ui.row();
        saveRow.setGravity(Gravity.END);
        saveRow.addView(save);
        mk.addView(saveRow, ui.top(Ui.fill(), 10));
        root.addView(mk, ui.top(Ui.fill(), 14));

        /* ---------- 내 바로가기 ---------- */
        LinearLayout lk = ui.card("내 바로가기 만들기",
                "잠금 화면에 공부 페이지 버튼을 더 놓아요. 한 줄에 '이름 = 주소'");
        EditText links = new EditText(this);
        links.setText(prefs.myLinks());
        links.setMinLines(3);
        links.setTextSize(15);
        links.setGravity(Gravity.TOP | Gravity.START);
        links.setHint("NCS 문제은행 = https://claude.ai/artifact/...\n채용공고 = https://claude.ai/artifact/...");
        links.setBackground(Ui.round(Ui.BG, ui.dp(14)));
        links.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        links.setEnabled(editable);
        lk.addView(links, ui.top(Ui.fill(), 8));
        TextView lkTip = ui.text(editable
                ? "아티팩트 화면의 '공유 → 링크 복사'로 주소를 가져올 수 있어요."
                : "집중 시간에는 바로가기를 바꿀 수 없어요. 위쪽 '그래도 설정 바꾸기'를 누르면 바꿀 수 있어요.",
                12, Ui.MUTED, false);
        lk.addView(lkTip, ui.top(Ui.fill(), 6));
        if (editable) {
            TextView saveL = ui.pill("저장하기", true);
            saveL.setOnClickListener(v -> {
                prefs.setMyLinks(links.getText().toString());
                Toast.makeText(this, "바로가기를 저장했어요.", Toast.LENGTH_SHORT).show();
                build();
            });
            LinearLayout saveLRow = ui.row();
            saveLRow.setGravity(Gravity.END);
            saveLRow.addView(saveL);
            lk.addView(saveLRow, ui.top(Ui.fill(), 10));
        }
        root.addView(lk, ui.top(Ui.fill(), 14));

        TextView foot = ui.text("사용 기록과 설정은 휴대폰 안에만 저장돼요. 인터넷은 사이트 잠금의 주소 확인에만 써요.", 12, Ui.MUTED, false);
        foot.setGravity(Gravity.CENTER);
        root.addView(foot, ui.top(Ui.fill(), 20));

        Ui.avoidSystemBars(scroll);
        setContentView(scroll);
        final int y = scrollY;
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    /** 권한 단계 한 줄 */
    private LinearLayout stepRow(String num, String title, String sub, boolean done, View.OnClickListener go) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(12), 0, ui.dp(12));
        TextView n = ui.text(done ? "✓" : num, 14, done ? android.graphics.Color.WHITE : Ui.ACCENT, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(Ui.round(done ? Ui.GOOD : Ui.ACCENT_WEAK, ui.dp(999)));
        r.addView(n, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
        LinearLayout t = ui.column();
        t.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        t.addView(ui.text(title, 15, Ui.FG, true));
        t.addView(ui.text(sub, 12, Ui.MUTED, false));
        r.addView(t, Ui.weight(1));
        if (done) r.addView(ui.tag("완료", Ui.GOOD, Ui.GOOD_WEAK));
        else {
            TextView b = ui.pill("허용하기", true);
            b.setTextSize(13);
            b.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
            b.setOnClickListener(go);
            r.addView(b);
        }
        return r;
    }

    /** "시간 1   [20:00] ~ [22:00]" */
    private LinearLayout timeRow(String name, int s0, int e0, boolean editable, IntSink setS, IntSink setE) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(10), 0, ui.dp(10));
        r.addView(ui.text(name, 15, Ui.FG, false), Ui.weight(1));
        r.addView(timeChip(s0, editable, setS));
        TextView t = ui.text("~", 16, Ui.MUTED, false);
        t.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        r.addView(t);
        r.addView(timeChip(e0, editable, setE));
        return r;
    }

    private TextView timeChip(int m, boolean editable, IntSink sink) {
        TextView c = ui.text(Prefs.fmt(m), 18, editable ? Ui.ACCENT_DEEP : Ui.MUTED, true);
        c.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
        ui.pressable(c, Ui.ACCENT_WEAK, 12);
        c.setEnabled(editable);
        c.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, mi) -> { sink.put(h * 60 + mi); build(); },
                m / 60, m % 60, false).show());
        return c;
    }

    /** 앱 목록 채우기 (검색어 반영) */
    private void fillApps() {
        appList.removeAllViews();
        Set<String> blocked = prefs.blocked();
        boolean editable = canEdit();
        List<AppItem> list = new ArrayList<>(apps);
        Collections.sort(list, (x, y) -> {
            int bx = blocked.contains(x.pkg) ? 0 : 1, by = blocked.contains(y.pkg) ? 0 : 1;
            if (bx != by) return bx - by;
            long ux = minutes(x.pkg), uy = minutes(y.pkg);
            if (ux != uy) return Long.compare(uy, ux);
            return x.label.compareToIgnoreCase(y.label);
        });
        int shown = 0;
        for (AppItem a : list) {
            if (!query.isEmpty() && !a.label.toLowerCase().contains(query.toLowerCase())) continue;
            if (shown > 0) appList.addView(ui.divider());
            appList.addView(appRow(a, blocked.contains(a.pkg), editable));
            shown++;
        }
        if (shown == 0) appList.addView(ui.text("찾는 앱이 없어요", 14, Ui.MUTED, false));
    }

    private long minutes(String pkg) {
        Long m = used.get(pkg);
        return m == null ? 0 : m;
    }

    private LinearLayout appRow(AppItem a, boolean on, boolean editable) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(9), 0, ui.dp(9));
        ImageView icon = new ImageView(this);
        if (a.icon != null) icon.setImageDrawable(a.icon);
        r.addView(icon, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        LinearLayout nameCol = ui.column();
        nameCol.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        TextView name = ui.text(a.label, 15, Ui.FG, on);
        name.setSingleLine(true);
        nameCol.addView(name);
        if (on) {
            // 잠근 앱은 '언제 잠글지'를 앱마다 따로 정할 수 있음
            int[] own = prefs.ownLock(a.pkg);
            String when = own == null ? "⏰ 기본 시간 따름" + (editable ? " · 바꾸기" : "")
                    : "🌙 " + (own[0] == own[1] ? "하루 종일 잠금" : Prefs.fmt(own[0]) + "~" + Prefs.fmt(own[1]) + "에만 잠금")
                      + (editable ? " · 바꾸기" : "");
            TextView w = ui.tag(when, own == null ? Ui.MUTED : Ui.ACCENT_DEEP, own == null ? Ui.BG : Ui.ACCENT_WEAK);
            if (editable) w.setOnClickListener(v -> askOwnTime(a));
            nameCol.addView(w, ui.top(Ui.wrap(), 4));
        }
        r.addView(nameCol, Ui.weight(1));
        long m = minutes(a.pkg);
        if (m > 0) {
            TextView u = ui.tag("오늘 " + Usage.fmt(m), m >= 60 ? Ui.STUDY : Ui.MUTED, m >= 60 ? Ui.STUDY_WEAK : Ui.BG);
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.rightMargin = ui.dp(10);
            r.addView(u, lp);
        }
        r.addView(ui.checkDot(on));
        if (editable) {
            r.setOnClickListener(v -> {
                Set<String> st = prefs.blocked();
                if (st.contains(a.pkg)) st.remove(a.pkg); else st.add(a.pkg);
                prefs.setBlocked(st);
                build();
            });
        } else {
            r.setAlpha(0.6f);
        }
        return r;
    }

    private LinearLayout diagLine(String k, String v, boolean good) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(6), 0, ui.dp(6));
        r.addView(ui.text(k, 14, Ui.MUTED, false), Ui.weight(1));
        TextView t = ui.text(v, 14, good ? Ui.FG : Ui.BAD, true);
        t.setGravity(Gravity.END);
        r.addView(t, Ui.weight(1.4f));
        return r;
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) { return pkg; }
    }

    /** 앱마다 잠그는 시간 정하기: 기본 시간 / 이 앱만 따로 */
    private void askOwnTime(AppItem a) {
        String[] items = {"기본 시간 따르기 (" + prefs.windowText() + "에만 열림)", "이 앱만 잠글 시간 따로 정하기"};
        new AlertDialog.Builder(this)
                .setTitle(a.label + " 잠글 시간")
                .setItems(items, (d, which) -> {
                    if (which == 0) { prefs.clearOwnLock(a.pkg); build(); return; }
                    int[] cur = prefs.ownLock(a.pkg);
                    int s0 = cur == null ? 23 * 60 : cur[0], e0 = cur == null ? 7 * 60 : cur[1];
                    TimePickerDialog start = new TimePickerDialog(this, (tp, h, mi) -> {
                        int s = h * 60 + mi;
                        TimePickerDialog end = new TimePickerDialog(this, (tp2, h2, mi2) -> {
                            prefs.setOwnLock(a.pkg, s, h2 * 60 + mi2);
                            Toast.makeText(this, a.label + "은(는) " + Prefs.fmt(s) + "~" + Prefs.fmt(h2 * 60 + mi2)
                                    + "에만 잠겨요.", Toast.LENGTH_LONG).show();
                            build();
                        }, e0 / 60, e0 % 60, false);
                        end.setTitle("잠금이 끝나는 시간");
                        end.show();
                    }, s0 / 60, s0 % 60, false);
                    start.setTitle("잠그기 시작할 시간");
                    start.show();
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    private void askSentence() {
        EditText in = new EditText(this);
        new AlertDialog.Builder(this)
                .setTitle("잠깐만요")
                .setMessage("정말 바꾸시려면 아래 문장을 똑같이 입력해 주세요.\n\n" + CONFIRM_SENTENCE)
                .setView(in)
                .setPositiveButton("확인", (d, w) -> {
                    if (CONFIRM_SENTENCE.equals(in.getText().toString().trim())) {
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

    static final class AppItem {
        String pkg, label;
        Drawable icon;
    }

    private List<AppItem> loadApps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppItem> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            AppItem a = new AppItem();
            a.pkg = pkg;
            a.label = r.loadLabel(pm).toString();
            try { a.icon = r.loadIcon(pm); } catch (Exception ignored) { }
            out.add(a);
        }
        return out;
    }
}
