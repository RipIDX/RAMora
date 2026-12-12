package com.ramora.browser;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ShortcutPinnedReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        new BrowserAppearance(context).ensureLauncherAvailable();
    }
}
