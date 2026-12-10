package kr.studyguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 휴대폰을 다시 켜거나 앱을 업데이트한 뒤에도 자동으로 다시 작동하게 합니다. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        SiteVpn.startIfReady(c);
        GuardService.startIfReady(c);
    }
}
