package kr.studyguard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;

/** 실제 휴대폰 없이 화면 모양을 PNG로 저장해 보는 미리보기 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
public class ScreenshotTest {

    private void setup() {
        Context c = RuntimeEnvironment.getApplication();
        Prefs p = new Prefs(c);
        p.setEnabled(true);
        p.setWindow2On(true);
        p.setWeekendFree(true);
        Set<String> b = new HashSet<>();
        b.add("com.google.android.youtube");
        b.add("com.twitter.android");
        p.setBlocked(b);
        p.setLastSubject("kormarc");
        p.setMyCards("archive = 기록 보존소");
        p.setMyLinks("NCS 문제은행 = https://claude.ai/artifact/JNegV7jVudWNBrekyhePDw");
        p.setSiteBlock(true);
        p.setOwnLock("com.google.android.youtube", 23 * 60, 7 * 60);
        addApp(c, "com.google.android.youtube", "YouTube");
        addApp(c, "com.twitter.android", "X");
        addApp(c, "com.instagram.android", "Instagram");
    }

    /** 미리보기용 가짜 앱을 앱 목록에 넣기 */
    private void addApp(Context c, String pkg, String label) {
        android.content.pm.ResolveInfo ri = new android.content.pm.ResolveInfo();
        android.content.pm.ActivityInfo ai = new android.content.pm.ActivityInfo();
        ai.packageName = pkg;
        ai.name = pkg + ".Main";
        ai.nonLocalizedLabel = label;
        ai.applicationInfo = new android.content.pm.ApplicationInfo();
        ai.applicationInfo.packageName = pkg;
        ri.activityInfo = ai;
        ri.nonLocalizedLabel = label;
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        org.robolectric.Shadows.shadowOf(c.getPackageManager()).addResolveInfoForIntent(i, ri);
    }

    private void save(Activity a, String name) throws Exception {
        View v = a.getWindow().getDecorView().getRootView();
        int w = 1233; // 411dp * 3
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = Math.max(v.getMeasuredHeight(), 2673);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        android.view.ViewGroup content = a.findViewById(android.R.id.content);
        View inner = content.getChildAt(0);
        if (inner instanceof android.widget.ScrollView) {
            View child = ((android.widget.ScrollView) inner).getChildAt(0);
            child.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int ch = Math.max(child.getMeasuredHeight(), h);
            child.layout(0, 0, w, ch);
            Bitmap bmp = Bitmap.createBitmap(w, ch, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            inner.getBackground().setBounds(0, 0, w, ch);
            inner.getBackground().draw(cv);
            child.draw(cv);
            write(bmp, name);
            return;
        }
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bmp));
        write(bmp, name);
    }

    private void write(Bitmap bmp, String name) throws Exception {
        File out = new File(System.getProperty("shotDir", "build/shots"), name);
        out.getParentFile().mkdirs();
        try (FileOutputStream f = new FileOutputStream(out)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, f); }
    }

    @Test public void settings() throws Exception {
        setup();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "settings.png");
    }

    @Test public void lockScreen() throws Exception {
        setup();
        Intent i = new Intent(RuntimeEnvironment.getApplication(), BlockActivity.class);
        i.putExtra(BlockActivity.EXTRA_PKG, "com.google.android.youtube");
        Activity a = Robolectric.buildActivity(BlockActivity.class, i).setup().get();
        save(a, "lock.png");
    }
}
