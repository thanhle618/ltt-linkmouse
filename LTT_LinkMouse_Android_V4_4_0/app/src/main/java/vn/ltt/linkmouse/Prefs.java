package vn.ltt.linkmouse;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) { sp = c.getSharedPreferences("ltt_linkmouse", Context.MODE_PRIVATE); }

    String pin() { return sp.getString("pin", ""); }
    void pin(String v) { sp.edit().putString("pin", v).apply(); }

    int port() { return sp.getInt("port", 51000); }
    void port(int v) { sp.edit().putInt("port", v).apply(); }

    String name() {
        String n = sp.getString("name", "");
        if (n.trim().isEmpty()) n = Build.MODEL == null ? "Android" : Build.MODEL;
        return n.replace("|", " ").trim();
    }
    void name(String v) { sp.edit().putString("name", v).apply(); }

    String lastHost() { return sp.getString("lastHost", ""); }
    void lastHost(String v) { sp.edit().putString("lastHost", v).apply(); }

    String padPin() { return sp.getString("padPin", ""); }
    void padPin(String v) { sp.edit().putString("padPin", v).apply(); }

    int padSensitivity() { return sp.getInt("padSens", 15); }
    void padSensitivity(int v) { sp.edit().putInt("padSens", v).apply(); }

    boolean naturalScroll() { return sp.getBoolean("natural", false); }
    void naturalScroll(boolean v) { sp.edit().putBoolean("natural", v).apply(); }

    boolean wantRunning() { return sp.getBoolean("run", false); }
    void wantRunning(boolean v) { sp.edit().putBoolean("run", v).apply(); }
}
