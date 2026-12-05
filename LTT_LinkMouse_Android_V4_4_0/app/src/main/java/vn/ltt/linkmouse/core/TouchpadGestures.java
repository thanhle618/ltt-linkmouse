package vn.ltt.linkmouse.core;

import java.util.HashMap;
import java.util.Map;

/** Chuyển thao tác chạm thành thao tác chuột cảm ứng kiểu laptop. Không phụ thuộc Android để kiểm thử được. */
public final class TouchpadGestures {
    public interface Out {
        void move(int dx, int dy);
        void button(int code, boolean down);
        void wheel(int code, int delta);
    }

    private static final long TAP_MS = 220, DOUBLE_TAP_MS = 280;

    private final Out out;
    private final float slop;
    private final float notch;
    public volatile float sensitivity = 1.5f;
    public volatile boolean naturalScroll;

    private final Map<Integer, float[]> pointers = new HashMap<>();
    private int maxPointers;
    private long startTime, lastTapUp = -100000;
    private float moved;
    private boolean suppressMove, dragArmed, dragging;
    private float remX, remY, scrollX, scrollY;

    /** density: số điểm ảnh trên mỗi dp. */
    public TouchpadGestures(Out out, float density) {
        this.out = out;
        this.slop = 8 * density;
        this.notch = 22 * density;
    }

    public void down(int id, float x, float y, long t) {
        if (pointers.isEmpty()) {
            startTime = t; moved = 0; maxPointers = 0; suppressMove = false; remX = remY = scrollX = scrollY = 0;
            dragArmed = t - lastTapUp < DOUBLE_TAP_MS; dragging = false;
        } else {
            dragArmed = false;
            suppressMove = true;
        }
        pointers.put(id, new float[]{x, y});
        maxPointers = Math.max(maxPointers, pointers.size());
    }

    public void move(int id, float x, float y, long t) {
        float[] p = pointers.get(id);
        if (p == null) return;
        float dx = x - p[0], dy = y - p[1];
        p[0] = x; p[1] = y;
        moved += Math.abs(dx) + Math.abs(dy);
        int n = pointers.size();
        if (n == 1 && !suppressMove) {
            if (dragArmed && !dragging) {
                if (moved < slop) return;
                dragging = true; out.button(1, true);
            }
            if (!dragArmed && moved < 2) return;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float speedBoost = 1f + Math.min(d / (6f * (slop / 8f)), 15f) / 15f;
            float k = sensitivity * speedBoost;
            remX += dx * k; remY += dy * k;
            int ix = (int) remX, iy = (int) remY;
            remX -= ix; remY -= iy;
            if (ix != 0 || iy != 0) out.move(ix, iy);
        } else if (n == 2) {
            scrollX += dx / 2f; scrollY += dy / 2f;
            int vy = (int) (scrollY * 120f / notch);
            if (Math.abs(vy) >= 12) { scrollY -= vy * notch / 120f; out.wheel(4, naturalScroll ? vy : -vy); }
            int vx = (int) (scrollX * 120f / notch);
            if (Math.abs(vx) >= 12) { scrollX -= vx * notch / 120f; out.wheel(7, naturalScroll ? -vx : vx); }
        }
    }

    public void up(int id, long t) {
        if (pointers.remove(id) == null) return;
        if (!pointers.isEmpty()) return;
        if (dragging) { out.button(1, false); dragging = false; lastTapUp = -100000; return; }
        boolean tap = t - startTime < TAP_MS && moved < slop;
        if (!tap) return;
        if (maxPointers == 1) { click(1); lastTapUp = t; }
        else if (maxPointers == 2) click(2);
        else if (maxPointers >= 3) click(3);
    }

    public void cancel() {
        if (dragging) out.button(1, false);
        dragging = false; pointers.clear();
    }

    private void click(int code) { out.button(code, true); out.button(code, false); }
}
