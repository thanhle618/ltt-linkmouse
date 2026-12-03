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

    boolean wantRunning() { return sp.getBoolean("run", false); }
    void wantRunning(boolean v) { sp.edit().putBoolean("run", v).apply(); }
}
