package vn.ltt.linkmouse;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import vn.ltt.linkmouse.core.InputSink;
import vn.ltt.linkmouse.core.KeyMap;
import vn.ltt.linkmouse.core.PointerLogic;

/** Thực hiện chuột/phím từ máy tính thành chạm, vuốt, cuộn và gõ chữ trên điện thoại. */
public class PhoneInputService extends AccessibilityService implements InputSink {
    static volatile PhoneInputService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Integer> held = new HashSet<>();
    private WindowManager wm;
    private CursorOverlay overlay;
    private PointerLogic logic;
    private int screenW, screenH;
    private boolean caps;
    private boolean gestureBusy;
    private PointerLogic.Cmd pendingScroll;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        rebuildLogic();
    }

    @Override public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        main.post(new Runnable() { public void run() { hideOverlay(); } });
        return super.onUnbind(intent);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    int[] screenSize() {
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager w = wm != null ? wm : (WindowManager) getSystemService(WINDOW_SERVICE);
        w.getDefaultDisplay().getRealMetrics(dm);
        return new int[]{dm.widthPixels, dm.heightPixels};
    }

    private void rebuildLogic() {
        int[] s = screenSize();
        screenW = s[0]; screenH = s[1];
        logic = new PointerLogic(screenW, screenH);
    }

    private void showOverlay() {
        if (overlay != null || wm == null) return;
        try {
            overlay = new CursorOverlay(this);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            wm.addView(overlay, lp);
        } catch (RuntimeException e) {
            overlay = null;
        }
    }

    private void hideOverlay() {
        if (overlay == null || wm == null) return;
        try { wm.removeView(overlay); } catch (RuntimeException ignored) { }
        overlay = null;
    }

    // ---- InputSink (gọi từ luồng mạng, chuyển sang luồng chính) ----

    @Override public void onConnected(String machine, String ip) {
        main.post(new Runnable() { public void run() { rebuildLogic(); showOverlay(); if (overlay != null) overlay.moveTo(logic.x(), logic.y()); } });
    }

    @Override public void onDisconnected() {
        main.post(new Runnable() { public void run() { hideOverlay(); held.clear(); pendingScroll = null; } });
    }

    @Override public void onReset() {
        main.post(new Runnable() { public void run() { if (logic != null) logic.reset(); held.clear(); } });
    }

    @Override public void onClipboard(String text) { }

    private final java.util.concurrent.atomic.AtomicReference<int[]> latestMove = new java.util.concurrent.atomic.AtomicReference<>();
    private long lastSizeCheck;

    private void applyMouse(int x, int y, int code, boolean down, int w, int h, int wheel, long now) {
        if (now - lastSizeCheck > 1000 || logic == null) {
            lastSizeCheck = now;
            int[] s = screenSize();
            if (logic == null || s[0] != screenW || s[1] != screenH) rebuildLogic();
        }
        List<PointerLogic.Cmd> cmds = logic.mouse(x, y, code, down, w, h, wheel, now);
        if (overlay != null) overlay.moveTo(logic.x(), logic.y());
        for (PointerLogic.Cmd c : cmds) execute(c);
    }

    private final java.util.concurrent.atomic.AtomicInteger relX = new java.util.concurrent.atomic.AtomicInteger(), relY = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicBoolean relScheduled = new java.util.concurrent.atomic.AtomicBoolean();

    private void applyRelative(int dx, int dy, int code, boolean down, int wheel) {
        long now = android.os.SystemClock.uptimeMillis();
        if (logic == null) rebuildLogic();
        int x = Math.max(0, Math.min(screenW - 1, logic.x() + dx)), y = Math.max(0, Math.min(screenH - 1, logic.y() + dy));
        applyMouse(x, y, code, down, screenW, screenH, wheel, now);
    }

    /** Thiết bị khác điều khiển như chuột cảm ứng: gộp các độ dời, giữ đúng thứ tự với nhấp và cuộn. */
    @Override public void onRelative(final int dx, final int dy, final int code, final boolean down, final int wheel) {
        if (code == 0 && !down && wheel == 0) {
            relX.addAndGet(dx); relY.addAndGet(dy);
            if (relScheduled.compareAndSet(false, true)) {
                main.post(new Runnable() {
                    public void run() {
                        relScheduled.set(false);
                        int mx = relX.getAndSet(0), my = relY.getAndSet(0);
                        if (mx != 0 || my != 0) applyRelative(mx, my, 0, false, 0);
                    }
                });
            }
            return;
        }
        main.post(new Runnable() {
            public void run() {
                int mx = relX.getAndSet(0), my = relY.getAndSet(0);
                if (mx != 0 || my != 0) applyRelative(mx, my, 0, false, 0);
                applyRelative(dx, dy, code, down, wheel);
            }
        });
    }

    /** Di chuyển được gộp: chỉ giữ vị trí mới nhất, mỗi lần vẽ một lần, tránh dồn hàng đợi gây giật. */
    @Override public void onMouse(final int x, final int y, final int code, final boolean down, final int w, final int h, final int wheel) {
        if (code == 0 && !down && wheel == 0) {
            boolean idle = latestMove.getAndSet(new int[]{x, y, w, h}) == null;
            if (idle) {
                main.post(new Runnable() {
                    public void run() {
                        int[] m = latestMove.getAndSet(null);
                        if (m != null) applyMouse(m[0], m[1], 0, false, m[2], m[3], 0, android.os.SystemClock.uptimeMillis());
                    }
                });
            }
            return;
        }
        final long now = android.os.SystemClock.uptimeMillis();
        main.post(new Runnable() {
            public void run() {
                int[] m = latestMove.getAndSet(null);
                if (m != null) applyMouse(m[0], m[1], 0, false, m[2], m[3], 0, now);
                applyMouse(x, y, code, down, w, h, wheel, now);
            }
        });
    }

    @Override public void onKey(final int vk, final boolean down) {
        main.post(new Runnable() { public void run() { handleKey(vk, down); } });
    }

    // ---- Thực thi lệnh ----

    private void execute(PointerLogic.Cmd c) {
        switch (c.kind) {
            case BACK: performGlobalAction(GLOBAL_ACTION_BACK); break;
            case HOME: performGlobalAction(GLOBAL_ACTION_HOME); break;
            case RECENTS: performGlobalAction(GLOBAL_ACTION_RECENTS); break;
            case SCROLL:
                if (gestureBusy) { pendingScroll = c; return; }
                dispatch(c);
                break;
            default: dispatch(c);
        }
    }

    private void dispatch(PointerLogic.Cmd c) {
        try {
            Path p = new Path();
            p.moveTo(c.xs[0], c.ys[0]);
            for (int i = 1; i < c.xs.length; i++) p.lineTo(c.xs[i], c.ys[i]);
            GestureDescription g = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, Math.max(1, c.durationMs)))
                    .build();
            gestureBusy = true;
            boolean ok = dispatchGesture(g, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription d) { finished(); }
                @Override public void onCancelled(GestureDescription d) { finished(); }
            }, main);
            if (!ok) gestureBusy = false;
        } catch (RuntimeException e) {
            gestureBusy = false;
        }
    }

    private void finished() {
        gestureBusy = false;
        PointerLogic.Cmd next = pendingScroll;
        pendingScroll = null;
        if (next != null) dispatch(next);
    }

    // ---- Bàn phím ----

    private boolean shift() { return held.contains(0x10) || held.contains(0xA0) || held.contains(0xA1); }
    private boolean ctrl() { return held.contains(0x11) || held.contains(0xA2) || held.contains(0xA3); }
    private boolean alt() { return held.contains(0x12) || held.contains(0xA4) || held.contains(0xA5); }

    private void handleKey(int vk, boolean down) {
        if (!down) { held.remove(vk); return; }
        boolean repeat = !held.add(vk);
        if (KeyMap.isShift(vk) || KeyMap.isCtrl(vk) || KeyMap.isAlt(vk)) return;
        if (vk == KeyMap.CAPS) { if (!repeat) caps = !caps; return; }
        if (vk == KeyMap.LWIN || vk == KeyMap.RWIN) { if (!repeat) performGlobalAction(GLOBAL_ACTION_HOME); return; }
        if (vk == KeyMap.ESC) { if (!repeat) performGlobalAction(GLOBAL_ACTION_BACK); return; }
        if (alt() && vk == KeyMap.LEFT) { if (!repeat) performGlobalAction(GLOBAL_ACTION_BACK); return; }
        if (vk == KeyMap.HOME && !alt()) { if (!repeat) performGlobalAction(GLOBAL_ACTION_HOME); return; }
        if (ctrl()) { if (!repeat) shortcut(vk); return; }

        AccessibilityNodeInfo field = focusedInput();
        if (field != null) {
            try { if (editText(field, vk)) return; } finally { recycle(field); }
        }
        if (logic == null) return;
        switch (vk) {
            case KeyMap.PGUP: execute(logic.scrollFraction(0, 0.6)); break;
            case KeyMap.PGDN: case KeyMap.SPACE: execute(logic.scrollFraction(0, -0.6)); break;
            case KeyMap.UP: execute(logic.scrollFraction(0, 0.2)); break;
            case KeyMap.DOWN: execute(logic.scrollFraction(0, -0.2)); break;
            case KeyMap.LEFT: execute(logic.scrollFraction(0.3, 0)); break;
            case KeyMap.RIGHT: execute(logic.scrollFraction(-0.3, 0)); break;
            default: break;
        }
    }

    private AccessibilityNodeInfo focusedInput() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        recycle(root);
        if (f != null && !f.isEditable()) { recycle(f); return null; }
        return f;
    }

    @SuppressWarnings("deprecation")
    private static void recycle(AccessibilityNodeInfo n) {
        if (n != null && Build.VERSION.SDK_INT < 33) n.recycle();
    }

    private boolean editText(AccessibilityNodeInfo n, int vk) {
        CharSequence raw = n.getText();
        boolean hint = Build.VERSION.SDK_INT >= 26 && n.isShowingHintText();
        String cur = (raw == null || hint) ? "" : raw.toString();
        int st = n.getTextSelectionStart(), en = n.getTextSelectionEnd();
        if (st < 0 || en < 0 || hint) { st = cur.length(); en = st; }
        if (st > en) { int t = st; st = en; en = t; }
        st = Math.min(st, cur.length()); en = Math.min(en, cur.length());

        if (vk == KeyMap.ENTER) {
            if (Build.VERSION.SDK_INT >= 30 && n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) return true;
            return replace(n, cur, st, en, "\n");
        }
        if (vk == KeyMap.BACK) {
            if (st == en) { if (st == 0) return true; st--; }
            return replace(n, cur, st, en, "");
        }
        if (vk == KeyMap.DELETE) {
            if (st == en) { if (en >= cur.length()) return true; en++; }
            return replace(n, cur, st, en, "");
        }
        if (vk == KeyMap.LEFT || vk == KeyMap.RIGHT || vk == KeyMap.HOME || vk == KeyMap.END) {
            int pos = vk == KeyMap.LEFT ? Math.max(0, st - 1) : vk == KeyMap.RIGHT ? Math.min(cur.length(), en + 1) : vk == KeyMap.HOME ? 0 : cur.length();
            select(n, pos, pos);
            return true;
        }
        String ch = KeyMap.charFor(vk, shift(), caps);
        if (ch == null) return false;
        return replace(n, cur, st, en, ch);
    }

    private boolean replace(AccessibilityNodeInfo n, String cur, int st, int en, String insert) {
        String next = cur.substring(0, st) + insert + cur.substring(en);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next);
        boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (ok) select(n, st + insert.length(), st + insert.length());
        return true;
    }

    private void select(AccessibilityNodeInfo n, int start, int end) {
        Bundle sel = new Bundle();
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start);
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end);
        n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
    }

    private void shortcut(int vk) {
        AccessibilityNodeInfo n = focusedInput();
        if (n == null) return;
        try {
            switch (vk) {
                case 0x41: {
                    CharSequence t = n.getText();
                    select(n, 0, t == null ? 0 : t.length());
                    break;
                }
                case 0x43: n.performAction(AccessibilityNodeInfo.ACTION_COPY); break;
                case 0x56: n.performAction(AccessibilityNodeInfo.ACTION_PASTE); break;
                case 0x58: n.performAction(AccessibilityNodeInfo.ACTION_CUT); break;
                default: break;
            }
        } finally { recycle(n); }
    }
}
