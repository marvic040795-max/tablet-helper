package com.tablethelper.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Единственный экран: состояние, пороги, звук. */
public class MainActivity extends Activity {
    private static final int STEP = 5;
    private Prefs prefs;
    private SeekBar first, second;
    private boolean huawei;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.main);
        prefs = new Prefs(this);
        String maker = Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT);
        huawei = maker.contains("huawei") || maker.contains("honor")
                || getIntent().getBooleanExtra("huawei", false);

        first = findViewById(R.id.first);
        second = findViewById(R.id.second);
        first.setMax((50 - 10) / STEP);
        second.setMax((45 - 5) / STEP);
        first.setProgress((prefs.first() - 10) / STEP);
        second.setProgress((prefs.second() - 5) / STEP);
        SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                // Второй порог всегда ниже первого.
                if (user && secondValue() >= firstValue()) {
                    if (s == first) second.setProgress((firstValue() - STEP - 5) / STEP);
                    else first.setProgress((secondValue() + STEP - 10) / STEP);
                }
                labels();
                if (user && !s.isPressed()) save();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { save(); }
        };
        first.setOnSeekBarChangeListener(l);
        second.setOnSeekBarChangeListener(l);

        Switch sound = findViewById(R.id.sound);
        sound.setChecked(prefs.sound());
        sound.setOnCheckedChangeListener((v, on) -> prefs.sound(on));

        findViewById(R.id.test).setOnClickListener(v ->
                startForegroundService(new Intent(this, HelperService.class).setAction(HelperService.TEST)));
        labels();
        HelperService.start(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    private int firstValue() { return 10 + first.getProgress() * STEP; }
    private int secondValue() { return 5 + second.getProgress() * STEP; }

    private void save() {
        if (firstValue() != prefs.first() || secondValue() != prefs.second())
            prefs.thresholds(firstValue(), secondValue());
        shutdownInfo();
    }

    private void labels() {
        ((TextView) findViewById(R.id.first_value)).setText(getString(R.string.percent, firstValue()));
        ((TextView) findViewById(R.id.second_value)).setText(getString(R.string.percent, secondValue()));
    }

    @Override protected void onResume() {
        super.onResume();
        status();
        shutdownInfo();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        HelperService.start(this);
        status();
    }

    /** Показываем только один следующий шаг, чтобы не разбираться в списке. */
    private void status() {
        PowerManager pm = getSystemService(PowerManager.class);
        boolean notes = getSystemService(NotificationManager.class).areNotificationsEnabled();
        boolean free = pm.isIgnoringBatteryOptimizations(getPackageName());
        if (!notes) {
            state(false, R.string.need_notes, R.string.need_notes_text, R.string.allow, v ->
                    open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())), false);
        } else if (!free) {
            state(false, R.string.need_battery, R.string.need_battery_text, R.string.allow, v -> askBattery(), false);
        } else if (huawei && !prefs.launchDone()) {
            state(false, R.string.need_launch, R.string.need_launch_text, R.string.open_settings,
                    v -> openLaunchManager(), true);
        } else {
            state(true, R.string.works, R.string.works_text, 0, null, false);
        }
    }

    private void state(boolean ok, int title, int text, int button, View.OnClickListener action, boolean done) {
        findViewById(R.id.status).setBackgroundResource(ok ? R.drawable.card_ok : R.drawable.card_warn);
        TextView t = findViewById(R.id.status_title);
        t.setText(title);
        t.setTextColor(getColor(ok ? R.color.ok_text : R.color.warn_text));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(ok ? R.drawable.ic_ok : R.drawable.ic_warn, 0, 0, 0);
        ((TextView) findViewById(R.id.status_text)).setText(text);
        Button b = findViewById(R.id.status_button);
        b.setVisibility(action == null ? View.GONE : View.VISIBLE);
        if (action != null) {
            b.setText(button);
            b.setOnClickListener(action);
        }
        Button d = findViewById(R.id.status_done);
        d.setVisibility(done ? View.VISIBLE : View.GONE);
        d.setOnClickListener(v -> { prefs.launchDone(true); status(); });
    }

    @SuppressLint("BatteryLife")
    private void askBattery() {
        if (!open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName()))))
            open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    private void openLaunchManager() {
        String[] screens = {
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity",
                "com.huawei.systemmanager.optimize.process.ProtectActivity"};
        for (String s : screens)
            if (open(new Intent().setClassName("com.huawei.systemmanager", s))) return;
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private boolean open(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void shutdownInfo() {
        TextView t = findViewById(R.id.shutdown);
        Button b = findViewById(R.id.suggest);
        int off = prefs.offLevel();
        int s = Logic.suggestedFirst(off, prefs.first());
        t.setText(off < 0 ? getString(R.string.shutdown_none)
                : getString(s > 0 ? R.string.shutdown_advice : R.string.shutdown_level, off));
        b.setVisibility(s > 0 ? View.VISIBLE : View.GONE);
        b.setText(getString(R.string.set_threshold, s));
        b.setOnClickListener(v -> {
            first.setProgress((s - 10) / STEP);
            save();
        });
    }
}
