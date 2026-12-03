package vn.ltt.linkmouse;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

import vn.ltt.linkmouse.core.Crypto;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(10, 20, 36), CYAN = Color.rgb(103, 232, 249), MUTED = Color.rgb(139, 160, 183);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private EditText pin, name, port;
    private TextView status, log;
    private Button toggle;

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 1000); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(28), pad, pad);
        scroll.addView(root);

        root.addView(text("LTT LINK MOUSE", 22, CYAN, true));
        root.addView(text("Điện thoại Android — được điều khiển từ máy tính bằng chuột và bàn phím qua Wi-Fi cùng mạng.", 13, MUTED, false));

        root.addView(label("TÊN THIẾT BỊ"));
        name = field(prefs.name(), InputType.TYPE_CLASS_TEXT);
        root.addView(name);

        root.addView(label("MÃ GHÉP ĐÔI (tối thiểu " + Crypto.MIN_PIN + " ký tự, nhập giống hệt ở mục BẢO MẬT trên máy tính)"));
        pin = field(prefs.pin(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        root.addView(pin);
        Button gen = button("TẠO MÃ NGẪU NHIÊN", Color.rgb(35, 59, 86));
        gen.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pin.setText(Crypto.randomPin()); } });
        root.addView(gen);

        root.addView(label("CỔNG (phải trùng cổng đặt trên máy tính, mặc định 51000)"));
        port = field(String.valueOf(prefs.port()), InputType.TYPE_CLASS_NUMBER);
        root.addView(port);

        toggle = button("BẬT KẾT NỐI", Color.rgb(22, 128, 89));
        toggle.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { toggleService(); } });
        root.addView(toggle);

        Button access = button("BẬT QUYỀN TRỢ NĂNG (bắt buộc để điều khiển)", Color.rgb(32, 96, 160));
        access.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } });
        root.addView(access);

        Button battery = button("KHÔNG TỐI ƯU PIN CHO ỨNG DỤNG NÀY", Color.rgb(35, 59, 86));
        battery.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                catch (RuntimeException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }
        });
        root.addView(battery);

        status = text("", 14, Color.WHITE, false);
        status.setPadding(0, dp(16), 0, dp(8));
        root.addView(status);
        log = text("", 12, MUTED, false);
        log.setTypeface(Typeface.MONOSPACE);
        root.addView(log);

        root.addView(text("Chuột: nhấp = chạm, giữ = nhấn giữ, kéo = vuốt, con lăn = cuộn, chuột phải = Quay lại, chuột giữa = Màn hình chính, nút bên = Quay lại / Đa nhiệm. Bàn phím: gõ vào ô nhập đang chọn, Esc = Quay lại, phím Windows = Màn hình chính, Ctrl+A/C/V/X.", 12, MUTED, false));
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() { super.onResume(); ui.post(tick); }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }

    private void toggleService() {
        if (LinkService.running) {
            prefs.wantRunning(false);
            startService(new Intent(this, LinkService.class).setAction("STOP"));
            return;
        }
        String p = pin.getText().toString().trim();
        if (p.length() < Crypto.MIN_PIN) { Toast.makeText(this, "Mã ghép đôi cần ít nhất " + Crypto.MIN_PIN + " ký tự.", Toast.LENGTH_LONG).show(); return; }
        int portNumber;
        try { portNumber = Integer.parseInt(port.getText().toString().trim()); } catch (NumberFormatException e) { portNumber = 0; }
        if (portNumber < 1024 || portNumber > 65534) { Toast.makeText(this, "Cổng phải từ 1024 đến 65534.", Toast.LENGTH_LONG).show(); return; }
        prefs.pin(p); prefs.port(portNumber); prefs.name(name.getText().toString());
        prefs.wantRunning(true);
        Intent i = new Intent(this, LinkService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }

    private void refresh() {
        boolean run = LinkService.running;
        boolean access = PhoneInputService.instance != null;
        toggle.setText(run ? "TẮT KẾT NỐI" : "BẬT KẾT NỐI");
        toggle.setBackgroundColor(run ? Color.rgb(153, 45, 55) : Color.rgb(22, 128, 89));
        StringBuilder sb = new StringBuilder();
        sb.append(run ? "● Đang chạy" : "○ Đang tắt");
        String ip = localIp();
        if (run) sb.append("  •  ").append(ip == null ? "chưa có Wi-Fi" : ip + ":" + prefs.port());
        sb.append('\n').append(access ? "✔ Quyền Trợ năng: đã bật" : "✘ Quyền Trợ năng: chưa bật");
        String m = LinkService.connectedMachine;
        if (m != null) sb.append("\n⇄ Đang được điều khiển bởi ").append(m);
        if (LinkService.error != null) sb.append("\n! ").append(LinkService.error);
        status.setText(sb.toString());
        StringBuilder l = new StringBuilder();
        for (String s : LinkService.logLines()) l.append(s).append('\n');
        log.setText(l.toString());
    }

    private static String localIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 11, Color.rgb(135, 206, 250), false);
        t.setPadding(0, dp(14), 0, dp(2));
        return t;
    }

    private EditText field(String value, int inputType) {
        EditText e = new EditText(this);
        e.setText(value); e.setInputType(inputType); e.setSingleLine(true);
        e.setTextColor(Color.WHITE); e.setBackgroundColor(Color.rgb(15, 28, 48)); e.setPadding(dp(10), dp(10), dp(10), dp(10));
        return e;
    }

    private Button button(String s, int color) {
        Button b = new Button(this);
        b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundColor(color); b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }
}
