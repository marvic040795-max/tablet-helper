package com.tablethelper.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.widget.RemoteViews;

/** Держит панель громкости в шторке и следит за зарядом. */
public class HelperService extends Service {
    private static final String TAG = "TabletHelper";
    static final String SET = "set", UP = "up", DOWN = "down", MUTE = "mute", TEST = "test";
    static final String EXTRA = "segment";
    static final String LEVEL = "level";
    static final int PANEL_ID = 1, ALERT_ID = 2;
    private static final String CH_PANEL = "panel", CH_ALERT = "alert";
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final int[] SEG = {R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5,
            R.id.s6, R.id.s7, R.id.s8, R.id.s9, R.id.s10};

    static volatile boolean running;

    private AudioManager audio;
    private NotificationManager nm;
    private Prefs prefs;
    private int level = -1;
    private boolean charging;
    private int shownSegment = -1, shownLevel = -1;
    private boolean shownCharging;
    private MediaPlayer player;

    static void start(Context c) {
        try {
            c.startForegroundService(new Intent(c, HelperService.class));
        } catch (RuntimeException e) {
            Log.w(TAG, "Система не дала запустить службу", e);
        }
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) onBattery(i);
            refresh(false);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        nm = getSystemService(NotificationManager.class);
        prefs = new Prefs(this);
        prefs.rememberShutdown(bootCount());

        NotificationChannel panel = new NotificationChannel(CH_PANEL,
                getString(R.string.channel_panel), NotificationManager.IMPORTANCE_DEFAULT);
        panel.setSound(null, null);
        panel.enableVibration(false);
        panel.setShowBadge(false);
        panel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(panel);

        NotificationChannel alert = new NotificationChannel(CH_ALERT,
                getString(R.string.channel_alert), NotificationManager.IMPORTANCE_HIGH);
        alert.setSound(null, null);
        alert.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(alert);

        startForeground(PANEL_ID, panel());
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(VOLUME_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
        running = true;
        scheduleWatchdog();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        int now = segment();
        if (SET.equals(a)) setSegment(i.getIntExtra(EXTRA, now));
        else if (UP.equals(a)) setSegment(now + 1);
        else if (DOWN.equals(a)) setSegment(now - 1);
        else if (MUTE.equals(a)) {
            if (now > 0) {
                prefs.beforeMute(now);
                setSegment(0);
            } else setSegment(Math.max(1, prefs.beforeMute()));
        } else if (TEST.equals(a)) warn(level < 0 ? prefs.first() : level);
        refresh(true);
        return START_STICKY;
    }

    private int segment() {
        return Logic.toSegment(audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    private void setSegment(int s) {
        int target = Logic.toIndex(s, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
            // В наушниках система может спросить о громком звуке: показываем её окно.
            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) < target)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI);
        } catch (SecurityException e) {
            Log.w(TAG, "Громкость сейчас менять нельзя", e);
        }
    }

    private void onBattery(Intent i) {
        int raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (raw < 0 || scale <= 0) return;
        level = raw * 100 / scale;
        charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        prefs.lastLevel(level, charging, bootCount());

        int was = prefs.fired();
        int now = Logic.nextFired(level, charging, prefs.first(), prefs.second(), was);
        if (now != was) prefs.fired(now);
        if (now > was) warn(level);
        if (charging) {
            nm.cancel(ALERT_ID);
            AlertActivity.closeIfOpen();
        }
    }

    private int bootCount() {
        return Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    private void warn(int percent) {
        Intent open = new Intent(this, AlertActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(LEVEL, percent);
        PendingIntent pi = PendingIntent.getActivity(this, 100, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(ALERT_ID, new Notification.Builder(this, CH_ALERT)
                .setSmallIcon(R.drawable.ic_battery_low)
                .setColor(getColor(R.color.danger))
                .setContentTitle(getString(R.string.left, percent))
                .setContentText(getString(R.string.plug_in))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setAutoCancel(true)
                .build());
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                startActivity(open);
            } catch (RuntimeException e) {
                Log.w(TAG, "Окно не открылось, осталось уведомление", e);
            }
        }
        if (prefs.sound()) playSound();
    }

    private void playSound() {
        releasePlayer();
        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        if (uri == null) return;
        MediaPlayer mp = new MediaPlayer();
        try {
            // Громкость будильника: предупреждение слышно, даже если видео приглушено.
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(this, uri);
            mp.setOnPreparedListener(MediaPlayer::start);
            mp.setOnCompletionListener(m -> releasePlayer());
            mp.setOnErrorListener((m, w, e) -> { releasePlayer(); return true; });
            mp.prepareAsync();
            player = mp;
        } catch (Exception e) {
            mp.release();
            Log.w(TAG, "Звук не проигрался", e);
        }
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private void refresh(boolean force) {
        int s = segment();
        if (!force && s == shownSegment && level == shownLevel && charging == shownCharging) return;
        shownSegment = s;
        shownLevel = level;
        shownCharging = charging;
        nm.notify(PANEL_ID, panel());
    }

    private Notification panel() {
        Notification.Builder b = new Notification.Builder(this, CH_PANEL)
                .setSmallIcon(R.drawable.ic_volume)
                .setColor(getColor(R.color.accent))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(PendingIntent.getActivity(this, 50, new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setCustomContentView(views())
                .setCustomBigContentView(views());
        return b.build();
    }

    private RemoteViews views() {
        RemoteViews v = new RemoteViews(getPackageName(), R.layout.panel);
        int s = segment();
        for (int i = 0; i < SEG.length; i++) {
            v.setImageViewResource(SEG[i], i < s ? R.drawable.seg_on : R.drawable.seg_off);
            v.setContentDescription(SEG[i], getString(R.string.set_volume, (i + 1) * 10));
            v.setOnClickPendingIntent(SEG[i], action(SET, i + 1));
        }
        v.setOnClickPendingIntent(R.id.mute, action(MUTE, 0));
        v.setOnClickPendingIntent(R.id.down, action(DOWN, 0));
        v.setOnClickPendingIntent(R.id.up, action(UP, 0));
        v.setImageViewResource(R.id.mute, s == 0 ? R.drawable.ic_volume : R.drawable.ic_mute);
        v.setContentDescription(R.id.mute, getString(s == 0 ? R.string.unmute : R.string.mute));
        v.setTextViewText(R.id.volume, s == 0 ? getString(R.string.silent) : getString(R.string.volume, s * 10));
        v.setTextViewText(R.id.battery, level < 0 ? ""
                : getString(charging ? R.string.battery_charging : R.string.battery, level));
        return v;
    }

    private PendingIntent action(String a, int segment) {
        Intent i = new Intent(this, HelperService.class).setAction(a).putExtra(EXTRA, segment);
        return PendingIntent.getForegroundService(this, segment, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void scheduleWatchdog() {
        JobScheduler js = getSystemService(JobScheduler.class);
        if (js.getPendingJob(1) != null) return;
        js.schedule(new JobInfo.Builder(1, new ComponentName(this, WatchdogJob.class))
                .setPeriodic(15 * 60 * 1000L).setPersisted(true).build());
    }

    @Override public void onDestroy() {
        running = false;
        unregisterReceiver(receiver);
        releasePlayer();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
