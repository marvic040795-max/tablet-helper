package com.tablethelper.app;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/** Окно «Осталось N %» поверх того, что открыто. */
public class AlertActivity extends Activity {
    private static WeakReference<AlertActivity> open = new WeakReference<>(null);

    static void closeIfOpen() {
        AlertActivity a = open.get();
        if (a != null) a.finish();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        open = new WeakReference<>(this);
        setContentView(R.layout.alert);
        findViewById(R.id.ok).setOnClickListener(v -> finish());
        show(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        show(i);
    }

    @Override protected void onResume() {
        super.onResume();
        getSystemService(NotificationManager.class).cancel(HelperService.ALERT_ID);
    }

    private void show(Intent i) {
        ((TextView) findViewById(R.id.title)).setText(
                getString(R.string.left, i.getIntExtra(HelperService.LEVEL, 0)));
    }
}
