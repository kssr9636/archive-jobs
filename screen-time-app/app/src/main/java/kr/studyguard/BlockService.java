package kr.studyguard;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * 앱 화면이 바뀔 때마다 어떤 앱이 열렸는지 확인하고,
 * 사용 가능 시간이 아니면 홈 화면으로 보낸 뒤 잠금 화면을 띄웁니다.
 */
public class BlockService extends AccessibilityService {
    private static final long CHECK_EVERY_MS = 20_000;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // 앱을 켜 둔 채로 잠금 시간이 시작돼도 막히도록 20초마다 한 번 더 확인합니다.
    private final Runnable periodic = new Runnable() {
        @Override public void run() {
            try {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null && root.getPackageName() != null) {
                    check(root.getPackageName().toString());
                }
            } catch (Exception ignored) { }
            handler.postDelayed(this, CHECK_EVERY_MS);
        }
    };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        handler.removeCallbacks(periodic);
        handler.postDelayed(periodic, CHECK_EVERY_MS);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (e.getPackageName() == null) return;
        check(e.getPackageName().toString());
    }

    private void check(String pkg) {
        if (pkg.equals(getPackageName())) return;
        Prefs p = new Prefs(this);
        if (!p.shouldBlock(pkg)) return;

        performGlobalAction(GLOBAL_ACTION_HOME);
        Intent i = new Intent(this, BlockActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        i.putExtra(BlockActivity.EXTRA_PKG, pkg);
        startActivity(i);
    }

    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        handler.removeCallbacks(periodic);
        super.onDestroy();
    }
}
