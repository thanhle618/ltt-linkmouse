package vn.ltt.linkmouse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import vn.ltt.linkmouse.core.LinkClient;
import vn.ltt.linkmouse.core.PcFinder;
import vn.ltt.linkmouse.core.TouchpadGestures;

/** Chế độ chuột cảm ứng: điện thoại là bàn di chuột điều khiển máy tính hoặc điện thoại khác. */
public class TouchpadActivity extends Activity {
    private static final int PAD_LINE = Color.rgb(34, 40, 48), PAD_TEXT = Color.rgb(58, 66, 78), STALE_MS = 9000;

    private static final class Device {
        String name, ip; boolean phone; long seen;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, Device> found = new LinkedHashMap<>();
    private Prefs prefs;
    private PadSettings ps;
    private FrameLayout root;
    private ScrollView setup;
    private LinearLayout pcList, padPanel;
    private android.widget.EditText host;
    private SecretField pin;
    private TextView status;
    private Button connect;
    private PadView pad;
    private PcFinder finder;
    private LinkClient client;
    private TouchpadGestures gestures;
    private boolean connecting, reconnecting, backHintShown;
    private String lastIp = "", lastPin = "";
    private WifiManager.MulticastLock multicast;

    private final Runnable sweep = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            boolean changed = false;
            for (Iterator<Device> it = found.values().iterator(); it.hasNext(); ) {
                if (now - it.next().seen > STALE_MS) { it.remove(); changed = true; }
            }
            if (changed) renderList();
            ui.postDelayed(this, 2000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        ps = new PadSettings(prefs);
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        buildSetup();
        setContentView(root);
    }

    // ---------- Màn hình kết nối ----------

    private void buildSetup() {
        setup = new ScrollView(this);
        setup.setBackgroundColor(Ui.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 28), Ui.dp(this, 20), Ui.dp(this, 24));
        setup.addView(col);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.text(this, "CHUỘT CẢM ỨNG", 22, Ui.CYAN, true));
        titles.addView(Ui.text(this, "Chọn thiết bị cần điều khiển.", 13, Ui.MUTED, false));
        head.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(chip("Cài đặt", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(TouchpadActivity.this, PadSettingsActivity.class)); } }));
        View gap = new View(this);
        head.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        head.addView(chip("Hướng dẫn", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(TouchpadActivity.this, HelpActivity.class)); } }));
        col.addView(head);

        col.addView(Ui.label(this, "THIẾT BỊ TRONG MẠNG"));
        pcList = new LinearLayout(this);
        pcList.setOrientation(LinearLayout.VERTICAL);
        col.addView(pcList);
        renderList();

        col.addView(Ui.label(this, "ĐỊA CHỈ IP"));
        host = Ui.field(this, prefs.lastHost(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        host.setHint("Ví dụ 192.168.1.20");
        host.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) { renderList(); }
        });
        col.addView(host);

        col.addView(Ui.label(this, "MÃ BẢO MẬT (nếu máy kia có đặt)"));
        pin = new SecretField(this, prefs.padPin());
        col.addView(pin);

        connect = Ui.button(this, "KẾT NỐI", Ui.GREEN);
        connect.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startConnect(); } });
        col.addView(connect);

        status = Ui.text(this, "", 14, Color.WHITE, true);
        status.setPadding(Ui.dp(this, 2), Ui.dp(this, 14), 0, 0);
        status.setVisibility(View.GONE);
        col.addView(status);

        root.addView(setup, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private TextView chip(String s, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 13, Ui.CYAN, true);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        t.setBackground(Ui.pressable(this, Ui.round(this, Ui.PANEL, 18, Ui.LINE)));
        t.setOnClickListener(l);
        return t;
    }

    private void renderList() {
        if (pcList == null) return;
        pcList.removeAllViews();
        if (found.isEmpty()) {
            TextView none = Ui.text(this, "Đang tìm thiết bị... Nếu không thấy, hãy nhập địa chỉ IP.", 13, Ui.MUTED, false);
            none.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            pcList.addView(none);
            return;
        }
        String selected = host == null ? "" : host.getText().toString().trim();
        List<Device> list = new ArrayList<>(found.values());
        Collections.sort(list, new java.util.Comparator<Device>() { public int compare(Device a, Device b) { return a.name.compareToIgnoreCase(b.name); } });
        for (final Device d : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            boolean sel = d.ip.equals(selected);
            row.setBackground(Ui.pressable(this, Ui.round(this, sel ? Color.rgb(24, 52, 84) : Ui.CARD, 12, sel ? Ui.CYAN : Ui.LINE)));
            row.addView(Ui.text(this, d.name, 15, Color.WHITE, true));
            row.addView(Ui.text(this, (d.phone ? "Điện thoại" : "Máy tính") + "  •  " + d.ip, 12, Ui.MUTED, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 6);
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { host.setText(d.ip); } });
            pcList.addView(row);
        }
    }

    private void startFinder() {
        stopFinder();
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) { multicast = wm.createMulticastLock("ltt-pad"); multicast.setReferenceCounted(false); multicast.acquire(); }
        } catch (RuntimeException ignored) { }
        try {
            finder = new PcFinder(prefs.port(), prefs.name(), new PcFinder.Listener() {
                public void onFound(final String name, final String ip, final boolean phone) {
                    ui.post(new Runnable() { public void run() {
                        Device d = found.get(ip);
                        boolean changed = d == null || !d.name.equals(name) || d.phone != phone;
                        if (d == null) { d = new Device(); d.ip = ip; found.put(ip, d); }
                        d.name = name; d.phone = phone; d.seen = SystemClock.elapsedRealtime();
                        if (changed) renderList();
                    } });
                }
            });
            finder.start();
        } catch (IOException e) { finder = null; }
    }

    private void stopFinder() {
        if (finder != null) { finder.stop(); finder = null; }
        try { if (multicast != null && multicast.isHeld()) multicast.release(); } catch (RuntimeException ignored) { }
        multicast = null;
    }

    @Override protected void onResume() {
        super.onResume();
        if (pad == null) { startFinder(); ui.removeCallbacks(sweep); ui.postDelayed(sweep, 2000); }
        else { buildPad(); applySettings(); }
    }

    @Override protected void onPause() { super.onPause(); stopFinder(); ui.removeCallbacks(sweep); }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (client != null) client.close();
    }

    // ---------- Kết nối ----------

    private void setStatus(String s, int color) {
        status.setText(s); status.setTextColor(color); status.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void startConnect() {
        if (connecting) return;
        final String ip = host.getText().toString().trim();
        if (ip.isEmpty()) { setStatus("Hãy chọn thiết bị hoặc nhập địa chỉ IP.", Ui.ERR); return; }
        final String secret = pin.getText();
        prefs.lastHost(ip); prefs.padPin(secret);
        lastIp = ip; lastPin = secret;
        connecting = true;
        connect.setEnabled(false);
        setStatus("Đang kết nối tới " + ip + "...", Ui.CYAN);
        new Thread(new Runnable() {
            public void run() {
                try {
                    final LinkClient c = openClient(ip, secret);
                    ui.post(new Runnable() { public void run() { connecting = false; showPad(c); } });
                } catch (final IOException e) {
                    ui.post(new Runnable() { public void run() {
                        connecting = false; connect.setEnabled(true);
                        setStatus(e.getMessage(), Ui.ERR);
                    } });
                }
            }
        }, "ltt-connect").start();
    }

    private LinkClient openClient(String ip, String secret) throws IOException {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        LinkClient c = new LinkClient();
        c.connect(ip, prefs.port(), secret, prefs.name(), dm.widthPixels, dm.heightPixels, new LinkClient.Listener() {
            public void onClosed(final String reason) { ui.post(new Runnable() { public void run() { onLost(reason); } }); }
        });
        return c;
    }

    private void onLost(String reason) {
        if (pad == null || reconnecting) return;
        if (ps.reconnect()) { startReconnect(reason); return; }
        leavePad();
        setStatus(reason, Ui.ERR);
    }

    private void startReconnect(final String reason) {
        reconnecting = true;
        if (pad != null) pad.banner = "Mất kết nối, đang kết nối lại...";
        if (pad != null) pad.invalidate();
        new Thread(new Runnable() {
            public void run() {
                for (int i = 0; i < 6; i++) {
                    try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                    if (pad == null) { reconnecting = false; return; }
                    try {
                        final LinkClient c = openClient(lastIp, lastPin);
                        ui.post(new Runnable() { public void run() {
                            reconnecting = false;
                            if (pad == null) { c.close(); return; }
                            client = c;
                            pad.banner = null; pad.invalidate();
                        } });
                        return;
                    } catch (IOException ignored) { }
                }
                ui.post(new Runnable() { public void run() { reconnecting = false; if (pad != null) { leavePad(); setStatus(reason + " Không kết nối lại được.", Ui.ERR); } } });
            }
        }, "ltt-reconnect").start();
    }

    // ---------- Bàn di chuột ----------

    private void showPad(LinkClient c) {
        stopFinder();
        ui.removeCallbacks(sweep);
        client = c;
        gestures = new TouchpadGestures(new TouchpadGestures.Out() {
            public void move(int dx, int dy) { LinkClient l = client; if (l != null) l.move(dx, dy); }
            public void button(int code, boolean down) { LinkClient l = client; if (l != null) l.button(code, down); }
            public void wheel(int code, int delta) { LinkClient l = client; if (l != null) l.wheel(code, delta); }
            public void clicked() { buzz(); }
        }, getResources().getDisplayMetrics().density);
        buildPad();
        setup.setVisibility(View.GONE);
        applySettings();
    }

    private void buzz() {
        if (ps.haptic() && pad != null) pad.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void buildPad() {
        if (padPanel != null) root.removeView(padPanel);
        padPanel = new LinearLayout(this);
        padPanel.setOrientation(LinearLayout.VERTICAL);
        padPanel.setBackgroundColor(Color.BLACK);

        String title = (client == null ? "" : client.machine()) + (client != null && client.encrypted() ? "  •  mã hóa" : "");
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 2));
        if (ps.topBar()) {
            top.addView(Ui.text(this, "● " + title, 12, PAD_TEXT, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(dim("CÀI ĐẶT", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(TouchpadActivity.this, PadSettingsActivity.class)); } }));
            top.addView(dim("−", new View.OnClickListener() { public void onClick(View v) { adjustSens(-1); } }));
            top.addView(dim("+", new View.OnClickListener() { public void onClick(View v) { adjustSens(1); } }));
            top.addView(dim("THOÁT", new View.OnClickListener() { public void onClick(View v) { quit(); } }));
        } else {
            top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            top.addView(dim("⋯", new View.OnClickListener() { public void onClick(View v) { showMenu(); } }));
        }

        pad = new PadView(this);
        View strip = ps.showButtons() ? buttonStrip() : null;
        boolean stripTop = ps.buttonPos() == 1;
        padPanel.addView(top);
        if (strip != null && stripTop) padPanel.addView(strip);
        padPanel.addView(pad, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        if (strip != null && !stripTop) padPanel.addView(strip);
        root.addView(padPanel, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private View buttonStrip() {
        int[] heights = {48, 64, 88};
        int h = Ui.dp(this, heights[Math.max(0, Math.min(2, ps.buttonSize()))]);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 10));
        boolean swap = ps.swap();
        List<View> buttons = new ArrayList<>();
        buttons.add(mouseButton(swap ? "PHẢI" : "TRÁI", swap ? 2 : 1));
        if (ps.middle()) buttons.add(mouseButton("GIỮA", 3));
        buttons.add(mouseButton(swap ? "TRÁI" : "PHẢI", swap ? 1 : 2));
        for (int i = 0; i < buttons.size(); i++) {
            if (i > 0) row.addView(new View(this), new LinearLayout.LayoutParams(Ui.dp(this, 10), 1));
            row.addView(buttons.get(i), new LinearLayout.LayoutParams(0, h, 1f));
        }
        return row;
    }

    private TextView dim(String s, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 12, PAD_TEXT, true);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        t.setOnClickListener(l);
        return t;
    }

    private void showMenu() {
        new AlertDialog.Builder(this).setItems(new String[]{"Cài đặt", "Thoát"}, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) startActivity(new Intent(TouchpadActivity.this, PadSettingsActivity.class)); else quit();
            }
        }).show();
    }

    private void adjustSens(int step) {
        int v = Math.max(5, Math.min(50, ps.sensitivity() + step * 2));
        prefs.padSensitivity(v);
        if (gestures != null) gestures.sensitivity = v / 10f;
        Toast.makeText(this, "Tốc độ " + (v / 10f) + "×", Toast.LENGTH_SHORT).show();
    }

    private View mouseButton(String label, final int code) {
        final TextView t = Ui.text(this, label, 12, PAD_TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(this, Color.BLACK, 14, PAD_LINE));
        t.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    LinkClient l = client; if (l != null) l.button(code, true);
                    v.setBackground(Ui.round(TouchpadActivity.this, Color.rgb(18, 22, 30), 14, PAD_LINE));
                    buzz();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    LinkClient l = client; if (l != null) l.button(code, false);
                    v.setBackground(Ui.round(TouchpadActivity.this, Color.BLACK, 14, PAD_LINE));
                }
                return true;
            }
        });
        return t;
    }

    /** Áp dụng toàn bộ cài đặt màn hình và cử chỉ. */
    private void applySettings() {
        if (gestures != null) {
            gestures.sensitivity = ps.sensitivity() / 10f;
            gestures.accel = ps.accel() / 10f;
            gestures.scrollSpeed = ps.scrollSpeed() / 10f;
            gestures.naturalScroll = ps.natural();
            gestures.tapToClick = ps.tapClick();
            gestures.twoFingerTap = ps.twoTap();
            gestures.tapDrag = ps.tapDrag();
            gestures.twoFingerScroll = ps.twoScroll();
            gestures.edgeScroll = ps.edgeScroll();
        }
        int[] orient = {ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE};
        setRequestedOrientation(orient[Math.max(0, Math.min(2, ps.orient()))]);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = ps.brightLow() ? Math.max(0.01f, ps.bright() / 100f) : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        if (ps.keepOn()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyBars();
        try { if (ps.pinScreen()) startLockTask(); else stopLockTask(); } catch (RuntimeException ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void applyBars() {
        if (pad == null) return;
        getWindow().getDecorView().setSystemUiVisibility(ps.immersive()
                ? View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                : View.SYSTEM_UI_FLAG_VISIBLE);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && pad != null) applyBars();
    }

    private void leavePad() {
        LinkClient c = client;
        client = null;
        if (c != null) c.close();
        gestures = null;
        if (padPanel != null) { root.removeView(padPanel); padPanel = null; }
        pad = null;
        try { stopLockTask(); } catch (RuntimeException ignored) { }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        setup.setVisibility(View.VISIBLE);
        connect.setEnabled(true);
        startFinder();
        ui.removeCallbacks(sweep);
        ui.postDelayed(sweep, 2000);
    }

    private void quit() {
        if (!ps.confirmExit()) { doQuit(); return; }
        new AlertDialog.Builder(this).setTitle("Thoát chuột cảm ứng?")
                .setPositiveButton("Thoát", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { doQuit(); } })
                .setNegativeButton("Ở lại", null).show();
    }

    private void doQuit() {
        leavePad();
        setStatus("Đã ngắt kết nối.", Ui.MUTED);
    }

    @Override public void onBackPressed() {
        if (pad == null) { super.onBackPressed(); return; }
        if (ps.ignoreBack()) {
            if (!backHintShown) { backHintShown = true; Toast.makeText(this, "Dùng nút THOÁT để rời bàn di chuột.", Toast.LENGTH_SHORT).show(); }
            return;
        }
        quit();
    }

    /** Vùng cảm ứng: viền và gợi ý rất tối để giữ nền đen. */
    private final class PadView extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG), strip = new Paint(Paint.ANTI_ALIAS_FLAG);
        String banner;

        PadView(Context c) {
            super(c);
            line.setColor(PAD_LINE); line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(Ui.dp(c, 1));
            txt.setColor(PAD_TEXT); txt.setTextSize(Ui.dp(c, 12)); txt.setTextAlign(Paint.Align.CENTER);
            strip.setColor(Color.rgb(12, 16, 22)); strip.setStyle(Paint.Style.FILL);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (gestures != null) gestures.setPadWidth(w);
            if (Build.VERSION.SDK_INT >= 29) {
                setSystemGestureExclusionRects(ps.edgeBlock() ? Collections.singletonList(new Rect(0, 0, w, h)) : Collections.<Rect>emptyList());
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            Context c = getContext();
            float m = Ui.dp(c, 10);
            if (ps.border()) canvas.drawRoundRect(m, m / 2, getWidth() - m, getHeight() - m / 2, Ui.dp(c, 18), Ui.dp(c, 18), line);
            if (ps.edgeScroll()) canvas.drawRoundRect(getWidth() - m - Ui.dp(c, 34), m, getWidth() - m, getHeight() - m, Ui.dp(c, 10), Ui.dp(c, 10), strip);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            if (banner != null) { txt.setColor(Ui.WARN); canvas.drawText(banner, cx, cy, txt); txt.setColor(PAD_TEXT); return; }
            if (ps.hints()) {
                canvas.drawText("1 ngón: di chuyển  •  chạm: nhấp trái", cx, cy - Ui.dp(c, 8), txt);
                canvas.drawText("2 ngón: chạm = nhấp phải  •  vuốt = cuộn", cx, cy + Ui.dp(c, 12), txt);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            TouchpadGestures g = gestures;
            if (g == null) return false;
            int a = e.getActionMasked();
            long t = e.getEventTime();
            switch (a) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    int i = e.getActionIndex();
                    g.down(e.getPointerId(i), e.getX(i), e.getY(i), t);
                    break;
                }
                case MotionEvent.ACTION_MOVE:
                    for (int i = 0; i < e.getPointerCount(); i++) g.move(e.getPointerId(i), e.getX(i), e.getY(i), t);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                    g.up(e.getPointerId(e.getActionIndex()), t);
                    break;
                case MotionEvent.ACTION_CANCEL:
                    g.cancel();
                    break;
                default: break;
            }
            return true;
        }
    }
}
