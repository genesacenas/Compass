package com.bainamigo.compass;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** The few settings we remember between runs (stored with SharedPreferences). */
final class Prefs {

    static final int THEME_SYSTEM = 0, THEME_LIGHT = 1, THEME_DARK = 2;
    static final int MODE_AUTO = 0, MODE_DIAL = 1, MODE_SIGHTING = 2;

    private Prefs() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("compass_prefs", Context.MODE_PRIVATE);
    }

    static int theme(Context c) { return sp(c).getInt("theme", THEME_SYSTEM); }
    static void setTheme(Context c, int v) { sp(c).edit().putInt("theme", v).apply(); }

    static boolean haptics(Context c) { return sp(c).getBoolean("haptics", true); }
    static void setHaptics(Context c, boolean v) { sp(c).edit().putBoolean("haptics", v).apply(); }

    static boolean trueNorth(Context c) { return sp(c).getBoolean("true_north", false); }
    static void setTrueNorth(Context c, boolean v) { sp(c).edit().putBoolean("true_north", v).apply(); }

    static int mode(Context c) { return sp(c).getInt("mode", MODE_AUTO); }
    static void setMode(Context c, int v) { sp(c).edit().putInt("mode", v).apply(); }

    /** Should we use the dark theme right now? */
    static boolean isDark(Context c) {
        switch (theme(c)) {
            case THEME_LIGHT: return false;
            case THEME_DARK:  return true;
            default:
                int night = c.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK;
                return night == Configuration.UI_MODE_NIGHT_YES;
        }
    }
}
