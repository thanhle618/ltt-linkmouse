package vn.ltt.linkmouse;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

import vn.ltt.linkmouse.core.Crypto;

/** Chế độ Bị điều khiển: cho máy khác điều khiển thiết bị này. */
public class ControlledActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private EditText name, port;
    private SecretField pin;
    private TextView status, accessState, notice, log;
    private Button toggle, accessButton;
    private ScrollView logScroll;

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 1000); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(24));
        scroll.addView(root);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.text(this, "BỊ ĐIỀU KHIỂN", 22, Ui.CYAN, true));
        titles.addView(Ui.text(this, "Cho máy khác điều khiển thiết bị này.", 13, Ui.MUTED, false));
        head.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView help = Ui.text(this, "Hướng dẫn", 13, Ui.CYAN, true);
        help.setPadding(dp(14), dp(8), dp(14), dp(8));
        help.setBackground(Ui.pressable(this, Ui.round(this, Ui.PANEL, 18, Ui.LINE)));
        help.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(ControlledActivity.this, HelpActivity.class)); } });
        head.addView(help);
        root.addView(head);

        root.addView(Ui.label(this, "TÊN THIẾT BỊ"));
        name = Ui.field(this, prefs.name(), InputType.TYPE_CLASS_TEXT);
        root.addView(name);

        root.addView(Ui.label(this, "MÃ BẢO MẬT (tối thiểu " + Crypto.MIN_PIN + " ký tự)"));
        pin = new SecretField(this, prefs.pin());
        root.addView(pin);
        TextView gen = Ui.text(this, "Tạo mã ngẫu nhiên", 13, Ui.CYAN, true);
        gen.setPadding(dp(2), dp(10), dp(2), dp(4));
        gen.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pin.setText(Crypto.randomPin()); pin.setShown(true); } });
        root.addView(gen);

        root.addView(Ui.label(this, "CỔNG"));
        port = Ui.field(this, String.valueOf(prefs.port()), InputType.TYPE_CLASS_NUMBER);
        root.addView(port);

        LinearLayout access = new LinearLayout(this);
        access.setOrientation(LinearLayout.VERTICAL);
        access.setPadding(dp(14), dp(12), dp(14), dp(14));
        access.setBackground(Ui.round(this, Ui.PANEL, 14, Ui.LINE));
        accessState = Ui.text(this, "", 14, Color.WHITE, true);
        access.addView(accessState);
        TextView why = Ui.text(this, "Trợ năng cho phép ứng dụng thực hiện chạm, vuốt và gõ phím theo máy kia.", 12, Ui.MUTED, false);
        why.setPadding(0, dp(2), 0, 0);
        access.addView(why);
        accessButton = Ui.button(this, "MỞ CÀI ĐẶT TRỢ NĂNG", Ui.BLUE);
        accessButton.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openAccessibility(); } });
        access.addView(accessButton);
        LinearLayout.LayoutParams lpAccess = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpAccess.topMargin = dp(18);
        root.addView(access, lpAccess);

        toggle = Ui.button(this, "BẬT KẾT NỐI", Ui.GREEN);
        toggle.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { toggleService(); } });
        root.addView(toggle);

        notice = Ui.text(this, "", 13, Ui.ERR, true);
        notice.setVisibility(View.GONE);
        notice.setPadding(dp(2), dp(10), dp(2), 0);
        root.addView(notice);

        TextView battery = Ui.text(this, "Tắt tối ưu pin cho ứng dụng này", 13, Ui.CYAN, true);
        battery.setPadding(dp(2), dp(16), dp(2), dp(4));
        battery.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                catch (RuntimeException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }
        });
        root.addView(battery);

        root.addView(Ui.label(this, "TRẠNG THÁI"));
        status = Ui.text(this, "", 14, Color.WHITE, false);
        status.setBackground(Ui.round(this, Ui.PANEL, 12, Ui.LINE));
        status.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(status);

        root.addView(Ui.label(this, "NHẬT KÝ HOẠT ĐỘNG"));
        logScroll = new ScrollView(this);
        logScroll.setBackground(Ui.round(this, Color.rgb(5, 11, 22), 12, Ui.CYAN));
        logScroll.setPadding(dp(12), dp(10), dp(12), dp(10));
        log = Ui.text(this, "", 12, Ui.MUTED, false);
        log.setTypeface(Typeface.MONOSPACE);
        logScroll.addView(log);
        root.addView(logScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170)));
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() { super.onResume(); ui.post(tick); }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }

    private boolean accessEnabled() { return PhoneInputService.instance != null; }

    private void openAccessibility() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch (RuntimeException e) { showNotice("Không mở được cài đặt. Hãy vào Cài đặt > Hỗ trợ tiếp cận.", true); }
    }

    private void showNotice(String s, boolean error) {
        notice.setText(s);
        notice.setTextColor(error ? Ui.ERR : Ui.OK);
        notice.setVisibility(View.VISIBLE);
    }

    private void toggleService() {
        if (LinkService.running) {
            prefs.wantRunning(false);
            startService(new Intent(this, LinkService.class).setAction("STOP"));
            notice.setVisibility(View.GONE);
            return;
        }
        if (!accessEnabled()) {
            showNotice("Cần bật Trợ năng trước khi bật kết nối.", true);
            new AlertDialog.Builder(this)
                    .setTitle("Cần bật Trợ năng")
                    .setMessage("Vào Cài đặt, chọn LTT LinkMouse rồi bật công tắc. Sau đó quay lại đây.")
                    .setPositiveButton("Mở cài đặt", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { openAccessibility(); } })
                    .setNegativeButton("Để sau", null).show();
            return;
        }
        String p = pin.getText().trim();
        if (p.length() < Crypto.MIN_PIN) { showNotice("Mã bảo mật cần ít nhất " + Crypto.MIN_PIN + " ký tự.", true); return; }
        int portNumber;
        try { portNumber = Integer.parseInt(port.getText().toString().trim()); } catch (NumberFormatException e) { portNumber = 0; }
        if (portNumber < 1024 || portNumber > 65534) { showNotice("Cổng phải từ 1024 đến 65534.", true); return; }
        notice.setVisibility(View.GONE);
        prefs.pin(p); prefs.port(portNumber); prefs.name(name.getText().toString());
        prefs.wantRunning(true);
        Intent i = new Intent(this, LinkService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }

    private void refresh() {
        boolean run = LinkService.running;
        boolean access = accessEnabled();
        accessState.setText(access ? "✔ Trợ năng đã bật" : "✘ Trợ năng chưa bật");
        accessState.setTextColor(access ? Ui.OK : Ui.ERR);
        accessButton.setVisibility(access ? View.GONE : View.VISIBLE);
        if (run) { toggle.setText("TẮT KẾT NỐI"); Ui.recolor(toggle, Ui.RED); }
        else if (!access) { toggle.setText("BẬT TRỢ NĂNG TRƯỚC"); Ui.recolor(toggle, Ui.SLATE); }
        else { toggle.setText("BẬT KẾT NỐI"); Ui.recolor(toggle, Ui.GREEN); }

        StringBuilder sb = new StringBuilder();
        sb.append(run ? "● Đang chạy" : "○ Đang tắt");
        String ip = localIp();
        if (run) sb.append("  •  ").append(ip == null ? "chưa có Wi-Fi" : ip + ":" + prefs.port());
        String m = LinkService.connectedMachine;
        if (m != null) sb.append("\n⇄ Đang bị điều khiển bởi ").append(m);
        status.setText(sb.toString());
        status.setTextColor(run && ip == null ? Ui.WARN : Color.WHITE);

        SpannableStringBuilder l = new SpannableStringBuilder();
        java.util.List<String> lines = LinkService.logLines();
        if (lines.isEmpty()) l.append("Chưa có hoạt động.");
        for (String s : lines) {
            int start = l.length();
            boolean err = s.contains("  !");
            l.append(err ? s.replace("  !", "  ") : s).append('\n');
            if (err) l.setSpan(new ForegroundColorSpan(Ui.ERR), start, l.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        String before = log.getText().toString();
        log.setText(l);
        if (!before.equals(log.getText().toString())) logScroll.post(new Runnable() { public void run() { logScroll.fullScroll(View.FOCUS_DOWN); } });
        if (LinkService.error != null) showNotice(LinkService.error, true);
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

    private int dp(int v) { return Ui.dp(this, v); }
}
