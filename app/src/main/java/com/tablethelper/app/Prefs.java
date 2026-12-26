package com.tablethelper.app;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private final SharedPreferences p;

    Prefs(Context c) { p = c.getSharedPreferences("settings", Context.MODE_PRIVATE); }

    int first() { return p.getInt("first", 20); }
    int second() { return p.getInt("second", 10); }
    void thresholds(int first, int second) {
        p.edit().putInt("first", first).putInt("second", second).putInt("fired", 0).apply();
    }

    boolean sound() { return p.getBoolean("sound", true); }
    void sound(boolean v) { p.edit().putBoolean("sound", v).apply(); }

    int fired() { return p.getInt("fired", 0); }
    void fired(int v) { p.edit().putInt("fired", v).apply(); }

    int beforeMute() { return p.getInt("beforeMute", 4); }
    void beforeMute(int v) { p.edit().putInt("beforeMute", v).apply(); }

    boolean launchDone() { return p.getBoolean("launchDone", false); }
    void launchDone(boolean v) { p.edit().putBoolean("launchDone", v).apply(); }

    /** Запоминаем заряд сразу на диск: питание может пропасть в любой момент. */
    void lastLevel(int level, boolean charging, int boot) {
        if (level == p.getInt("lastLevel", -1) && charging == p.getBoolean("lastCharging", false)
                && boot == p.getInt("lastBoot", -1)) return;
        p.edit().putInt("lastLevel", level).putBoolean("lastCharging", charging).putInt("lastBoot", boot).commit();
    }

    /** После перезагрузки последний записанный заряд становится «зарядом при выключении». */
    void rememberShutdown(int boot) {
        int last = p.getInt("lastBoot", -1);
        if (last < 0 || last == boot) return;
        int level = p.getBoolean("lastCharging", false) ? -1 : p.getInt("lastLevel", -1);
        p.edit().putInt("offLevel", level).putInt("lastBoot", boot).commit();
    }

    int offLevel() { return p.getInt("offLevel", -1); }
}
