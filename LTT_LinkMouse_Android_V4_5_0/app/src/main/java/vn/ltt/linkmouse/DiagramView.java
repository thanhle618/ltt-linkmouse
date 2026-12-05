package vn.ltt.linkmouse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Hình minh họa cử chỉ vẽ bằng mã, không cần ảnh. */
final class DiagramView extends View {
    static final int SWIPE = 0, TAP1 = 1, TAP2 = 2, TAP3 = 3, SCROLL = 4, DRAG = 5, EDGE = 6, BUTTONS = 7, STEP = 8, PHONES = 9;

    private final int type, number;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);

    DiagramView(Context c, int type, int number) {
        super(c);
        this.type = type; this.number = number;
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(Ui.dp(c, 2)); stroke.setStrokeCap(Paint.Cap.ROUND); stroke.setStrokeJoin(Paint.Join.ROUND);
        text.setTextAlign(Paint.Align.CENTER); text.setFakeBoldText(true);
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(Ui.dp(getContext(), 92), Ui.dp(getContext(), 70)); }

    private void finger(Canvas c, float x, float y, boolean ripple) {
        float r = Ui.dp(getContext(), 7);
        fill.setStyle(Paint.Style.FILL); fill.setColor(Color.argb(210, 103, 232, 249));
        c.drawCircle(x, y, r, fill);
        if (ripple) {
            stroke.setColor(Color.argb(150, 103, 232, 249));
            c.drawCircle(x, y, r * 1.9f, stroke);
            c.drawCircle(x, y, r * 2.8f, stroke);
        }
    }

    private void arrow(Canvas c, float x1, float y1, float x2, float y2) {
        stroke.setColor(Color.rgb(255, 196, 86));
        c.drawLine(x1, y1, x2, y2, stroke);
        double a = Math.atan2(y2 - y1, x2 - x1);
        float h = Ui.dp(getContext(), 6);
        Path p = new Path();
        p.moveTo(x2, y2);
        p.lineTo((float) (x2 - h * Math.cos(a - 0.5)), (float) (y2 - h * Math.sin(a - 0.5)));
        p.moveTo(x2, y2);
        p.lineTo((float) (x2 - h * Math.cos(a + 0.5)), (float) (y2 - h * Math.sin(a + 0.5)));
        c.drawPath(p, stroke);
    }

    @Override protected void onDraw(Canvas c) {
        Context ctx = getContext();
        float w = getWidth(), h = getHeight(), pad = Ui.dp(ctx, 2);
        if (type == STEP) {
            fill.setStyle(Paint.Style.FILL); fill.setColor(Ui.BLUE);
            c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2 - pad - Ui.dp(ctx, 8), fill);
            text.setColor(Color.WHITE); text.setTextSize(Ui.dp(ctx, 24));
            c.drawText(String.valueOf(number), w / 2, h / 2 + Ui.dp(ctx, 8), text);
            return;
        }
        if (type == PHONES) {
            drawPhone(c, w * 0.12f, h * 0.2f, w * 0.38f, h * 0.9f, Ui.CYAN);
            drawPhone(c, w * 0.58f, h * 0.2f, w * 0.88f, h * 0.9f, Ui.GREEN);
            arrow(c, w * 0.42f, h * 0.55f, w * 0.55f, h * 0.55f);
            return;
        }
        RectF pad0 = new RectF(pad, pad, w - pad, h - pad);
        float btnH = type == BUTTONS ? h * 0.26f : 0;
        RectF area = new RectF(pad0.left, pad0.top, pad0.right, pad0.bottom - btnH - (btnH > 0 ? Ui.dp(ctx, 4) : 0));
        fill.setStyle(Paint.Style.FILL); fill.setColor(Color.rgb(6, 10, 16));
        stroke.setColor(Ui.LINE);
        c.drawRoundRect(area, Ui.dp(ctx, 10), Ui.dp(ctx, 10), fill);
        c.drawRoundRect(area, Ui.dp(ctx, 10), Ui.dp(ctx, 10), stroke);
        float cx = area.centerX(), cy = area.centerY();
        switch (type) {
            case SWIPE:
                arrow(c, area.left + area.width() * 0.28f, area.bottom - area.height() * 0.28f, area.right - area.width() * 0.26f, area.top + area.height() * 0.3f);
                finger(c, area.left + area.width() * 0.28f, area.bottom - area.height() * 0.28f, false);
                break;
            case TAP1: finger(c, cx, cy, true); break;
            case TAP2: finger(c, cx - area.width() * 0.17f, cy, true); finger(c, cx + area.width() * 0.17f, cy, true); break;
            case TAP3: finger(c, cx - area.width() * 0.25f, cy, true); finger(c, cx, cy, true); finger(c, cx + area.width() * 0.25f, cy, true); break;
            case SCROLL:
                arrow(c, cx, cy + area.height() * 0.1f, cx, area.top + area.height() * 0.12f);
                arrow(c, cx, cy - area.height() * 0.1f, cx, area.bottom - area.height() * 0.12f);
                finger(c, cx - area.width() * 0.12f, cy, false); finger(c, cx + area.width() * 0.12f, cy, false);
                break;
            case DRAG:
                finger(c, area.left + area.width() * 0.25f, cy, true);
                arrow(c, area.left + area.width() * 0.4f, cy, area.right - area.width() * 0.15f, cy);
                text.setColor(Ui.MUTED); text.setTextSize(Ui.dp(ctx, 10));
                c.drawText("2×", area.left + area.width() * 0.25f, area.top + area.height() * 0.28f, text);
                break;
            case EDGE: {
                float sx = area.right - area.width() * 0.2f;
                fill.setColor(Color.argb(60, 103, 232, 249));
                c.drawRoundRect(new RectF(sx, area.top + Ui.dp(ctx, 4), area.right - Ui.dp(ctx, 4), area.bottom - Ui.dp(ctx, 4)), Ui.dp(ctx, 6), Ui.dp(ctx, 6), fill);
                float fx = (sx + area.right) / 2;
                arrow(c, fx, cy + area.height() * 0.05f, fx, area.top + area.height() * 0.18f);
                finger(c, fx, cy + area.height() * 0.12f, false);
                break;
            }
            case BUTTONS: {
                fill.setColor(Color.rgb(6, 10, 16)); stroke.setColor(Ui.LINE);
                float top = area.bottom + Ui.dp(ctx, 4), mid = pad0.centerX();
                RectF l = new RectF(pad0.left, top, mid - Ui.dp(ctx, 2), pad0.bottom), r = new RectF(mid + Ui.dp(ctx, 2), top, pad0.right, pad0.bottom);
                c.drawRoundRect(l, Ui.dp(ctx, 6), Ui.dp(ctx, 6), fill); c.drawRoundRect(l, Ui.dp(ctx, 6), Ui.dp(ctx, 6), stroke);
                c.drawRoundRect(r, Ui.dp(ctx, 6), Ui.dp(ctx, 6), fill); c.drawRoundRect(r, Ui.dp(ctx, 6), Ui.dp(ctx, 6), stroke);
                text.setColor(Ui.MUTED); text.setTextSize(Ui.dp(ctx, 9));
                c.drawText("TRÁI", l.centerX(), l.centerY() + Ui.dp(ctx, 3), text);
                c.drawText("PHẢI", r.centerX(), r.centerY() + Ui.dp(ctx, 3), text);
                finger(c, cx, area.centerY(), false);
                break;
            }
            default: break;
        }
    }

    private void drawPhone(Canvas c, float l, float t, float r, float b, int color) {
        stroke.setColor(color);
        fill.setStyle(Paint.Style.FILL); fill.setColor(Color.rgb(10, 16, 26));
        RectF rect = new RectF(l, t - Ui.dp(getContext(), 4), r, b - Ui.dp(getContext(), 4));
        c.drawRoundRect(rect, Ui.dp(getContext(), 8), Ui.dp(getContext(), 8), fill);
        c.drawRoundRect(rect, Ui.dp(getContext(), 8), Ui.dp(getContext(), 8), stroke);
    }
}
