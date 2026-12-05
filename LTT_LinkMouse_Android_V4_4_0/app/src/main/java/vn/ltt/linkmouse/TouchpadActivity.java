package vn.ltt.linkmouse;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Canvas;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import vn.ltt.linkmouse.core.LinkClient;
import vn.ltt.linkmouse.core.PcFinder;
import vn.ltt.linkmouse.core.TouchpadGestures;

/** Chế độ chuột cảm ứng: điện thoại là bàn di chuột điều khiển máy tính. */
public class TouchpadActivity extends Activity {
    private static final int PAD_LINE = Color.rgb(34, 40, 48), PAD_TEXT = Color.rgb(52, 60, 70);

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, String> found = new LinkedHashMap<>();
    private Prefs prefs;
    private FrameLayout root;
    private ScrollView setup;
    private LinearLayout pcList;
    private EditText host, pin;
    private TextView status, sensLabel;
    private SeekBar sens;
    private CheckBox natural;
    private Button connect;
    private View pad;
    private PcFinder finder;
    private LinkClient client;
    private TouchpadGestures gestures;
    private boolean connecting;
    private WifiManager.MulticastLock multicast;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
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

        col.addView(Ui.text(this, "CHUỘT CẢM ỨNG", 22, Ui.CYAN, true));
        TextView hint = Ui.text(this, "Chọn máy tính trong mạng, nhập mã bảo mật (nếu máy tính có đặt) rồi bấm KẾT NỐI. Máy tính cần mở LTT LinkMouse và cho phép bị điều khiển.", 13, Ui.MUTED, false);
        hint.setPadding(0, Ui.dp(this, 4), 0, 0);
        col.addView(hint);

        col.addView(Ui.label(this, "MÁY TÍNH TRONG MẠNG"));
        pcList = new LinearLayout(this);
        pcList.setOrientation(LinearLayout.VERTICAL);
        col.addView(pcList);
        renderList();

        col.addView(Ui.label(this, "ĐỊA CHỈ IP MÁY TÍNH"));
        host = Ui.field(this, prefs.lastHost(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        host.setHint("Ví dụ 192.168.1.20");
        col.addView(host);

        col.addView(Ui.label(this, "MÃ BẢO MẬT CỦA MÁY TÍNH (để trống nếu không đặt)"));
        pin = Ui.field(this, prefs.padPin(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        col.addView(pin);

        sensLabel = Ui.label(this, "");
        col.addView(sensLabel);
        sens = new SeekBar(this);
        sens.setMax(45);
        sens.setProgress(Math.max(0, Math.min(45, prefs.padSensitivity() - 5)));
        sens.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { updateSensLabel(); if (gestures != null) gestures.sensitivity = (p + 5) / 10f; }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { prefs.padSensitivity(s.getProgress() + 5); }
        });
        col.addView(sens);
        updateSensLabel();

        natural = new CheckBox(this);
        natural.setText("Cuộn tự nhiên (vuốt lên để kéo nội dung lên)");
        natural.setTextColor(Color.WHITE);
        natural.setChecked(prefs.naturalScroll());
        natural.setPadding(0, Ui.dp(this, 10), 0, 0);
        col.addView(natural);

        connect = Ui.button(this, "KẾT NỐI", Ui.GREEN);
        connect.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startConnect(); } });
        col.addView(connect);

        status = Ui.text(this, "", 13, Color.WHITE, false);
        status.setPadding(0, Ui.dp(this, 14), 0, 0);
        col.addView(status);

        TextView tips = Ui.text(this, "Cách dùng: 1 ngón di chuyển = di chuột • chạm 1 lần = nhấp trái • chạm 2 ngón = nhấp phải • chạm 3 ngón = nhấp giữa • 2 ngón vuốt = cuộn • chạm rồi chạm lại và kéo = kéo thả. Hai nút phía dưới là chuột trái và phải.", 12, Ui.MUTED, false);
        tips.setPadding(0, Ui.dp(this, 18), 0, 0);
        col.addView(tips);

        root.addView(setup, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void updateSensLabel() { sensLabel.setText("TỐC ĐỘ CON TRỎ: " + ((sens.getProgress() + 5) * 10) + "%"); }

    private void renderList() {
        pcList.removeAllViews();
        if (found.isEmpty()) {
            TextView none = Ui.text(this, "Đang tìm máy tính... Nếu không thấy, nhập địa chỉ IP bên dưới.", 12, Ui.MUTED, false);
            none.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            pcList.addView(none);
            return;
        }
        for (final Map.Entry<String, String> e : found.entrySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            row.setBackground(Ui.pressable(this, Ui.round(this, Ui.CARD, 12, Ui.LINE)));
            row.addView(Ui.text(this, e.getValue(), 15, Color.WHITE, true));
            row.addView(Ui.text(this, e.getKey(), 12, Ui.MUTED, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 6);
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { host.setText(e.getKey()); } });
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
            finder = new PcFinder(prefsPort(), prefs.name(), new PcFinder.Listener() {
                public void onFound(final String name, final String ip) {
                    ui.post(new Runnable() { public void run() {
                        if (!name.equals(found.get(ip))) { found.put(ip, name); renderList(); }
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

    private int prefsPort() { return prefs.port(); }

    @Override protected void onResume() { super.onResume(); if (pad == null) startFinder(); }

    @Override protected void onPause() { super.onPause(); stopFinder(); }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (client != null) client.close();
    }

    // ---------- Kết nối ----------

    private void startConnect() {
        if (connecting) return;
        final String ip = host.getText().toString().trim();
        if (ip.isEmpty()) { setStatus("Hãy chọn máy tính hoặc nhập địa chỉ IP.", Ui.RED); return; }
        prefs.lastHost(ip); prefs.padPin(pin.getText().toString()); prefs.naturalScroll(natural.isChecked()); prefs.padSensitivity(sens.getProgress() + 5);
        final String secret = pin.getText().toString();
        connecting = true;
        connect.setEnabled(false);
        setStatus("Đang kết nối tới " + ip + "...", Ui.CYAN);
        final DisplayMetrics dm = getResources().getDisplayMetrics();
        new Thread(new Runnable() {
            public void run() {
                final LinkClient c = new LinkClient();
                try {
                    c.connect(ip, prefsPort(), secret, prefs.name(), dm.widthPixels, dm.heightPixels, new LinkClient.Listener() {
                        public void onClosed(final String reason) { ui.post(new Runnable() { public void run() { onLost(reason); } }); }
                    });
                    ui.post(new Runnable() { public void run() { connecting = false; showPad(c); } });
                } catch (final IOException e) {
                    ui.post(new Runnable() { public void run() {
                        connecting = false; connect.setEnabled(true);
                        setStatus("Không kết nối được: " + e.getMessage(), Ui.RED);
                    } });
                }
            }
        }, "ltt-connect").start();
    }

    private void setStatus(String s, int color) { status.setText(s); status.setTextColor(color); }

    private void onLost(String reason) {
        if (client == null) return;
        leavePad();
        setStatus(reason, Ui.RED);
    }

    // ---------- Bàn di chuột ----------

    private void showPad(LinkClient c) {
        stopFinder();
        client = c;
        final LinkClient link = c;
        gestures = new TouchpadGestures(new TouchpadGestures.Out() {
            public void move(int dx, int dy) { link.move(dx, dy); }
            public void button(int code, boolean down) { link.button(code, down); }
            public void wheel(int code, int delta) { link.wheel(code, delta); }
        }, getResources().getDisplayMetrics().density);
        gestures.sensitivity = (sens.getProgress() + 5) / 10f;
        gestures.naturalScroll = natural.isChecked();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Color.BLACK);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4));
        TextView name = Ui.text(this, "● " + c.machine() + (c.encrypted() ? "  •  đã mã hóa" : ""), 12, PAD_TEXT, false);
        top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(dim("−", new View.OnClickListener() { public void onClick(View v) { adjustSens(-1); } }));
        top.addView(dim("+", new View.OnClickListener() { public void onClick(View v) { adjustSens(1); } }));
        top.addView(dim("THOÁT", new View.OnClickListener() { public void onClick(View v) { quit(); } }));
        col.addView(top);

        pad = new PadView(this);
        col.addView(pad, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 10));
        buttons.addView(mouseButton("TRÁI", 1), new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f));
        View gap = new View(this);
        buttons.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 10), 1));
        buttons.addView(mouseButton("PHẢI", 2), new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1f));
        col.addView(buttons);

        root.addView(col, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setup.setVisibility(View.GONE);
        enterBatterySaver();
    }

    private TextView dim(String s, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 12, PAD_TEXT, true);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        t.setOnClickListener(l);
        return t;
    }

    private void adjustSens(int step) {
        int p = Math.max(0, Math.min(45, sens.getProgress() + step * 2));
        sens.setProgress(p);
        prefs.padSensitivity(p + 5);
        gestures.sensitivity = (p + 5) / 10f;
    }

    private View mouseButton(String label, final int code) {
        final TextView t = Ui.text(this, label, 12, PAD_TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(this, Color.BLACK, 14, PAD_LINE));
        t.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) { if (client != null) client.button(code, true); v.setBackground(Ui.round(TouchpadActivity.this, Color.rgb(16, 20, 26), 14, PAD_LINE)); return true; }
                if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { if (client != null) client.button(code, false); v.setBackground(Ui.round(TouchpadActivity.this, Color.BLACK, 14, PAD_LINE)); return true; }
                return true;
            }
        });
        return t;
    }

    /** Nền đen, độ sáng thấp nhất, giữ màn hình luôn bật: màn hình OLED tắt điểm ảnh đen nên rất tiết kiệm pin. */
    private void enterBatterySaver() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 0.01f;
        getWindow().setAttributes(lp);
        hideSystemBars();
    }

    private void leaveBatterySaver() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && pad != null) hideSystemBars();
    }

    private void leavePad() {
        LinkClient c = client;
        client = null;
        if (c != null) c.close();
        gestures = null;
        if (pad != null) {
            View parent = (View) pad.getParent();
            root.removeView(parent);
            pad = null;
        }
        leaveBatterySaver();
        setup.setVisibility(View.VISIBLE);
        connect.setEnabled(true);
        startFinder();
    }

    private void quit() {
        leavePad();
        setStatus("Đã ngắt kết nối.", Ui.MUTED);
    }

    @Override public void onBackPressed() {
        if (pad != null) quit(); else super.onBackPressed();
    }

    /** Vùng cảm ứng: chỉ vẽ viền mờ và hướng dẫn rất tối để giữ nền đen. */
    private final class PadView extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);

        PadView(Context c) {
            super(c);
            line.setColor(PAD_LINE); line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(Ui.dp(c, 1));
            txt.setColor(PAD_TEXT); txt.setTextSize(Ui.dp(c, 12)); txt.setTextAlign(Paint.Align.CENTER);
        }

        @Override protected void onDraw(Canvas canvas) {
            float m = Ui.dp(getContext(), 10);
            canvas.drawRoundRect(m, m / 2, getWidth() - m, getHeight() - m / 2, Ui.dp(getContext(), 18), Ui.dp(getContext(), 18), line);
            canvas.drawText("1 ngón: di chuyển / chạm = nhấp   •   2 ngón: chạm = chuột phải, vuốt = cuộn", getWidth() / 2f, getHeight() / 2f, txt);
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
