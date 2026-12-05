package vn.ltt.linkmouse;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Hướng dẫn sử dụng, mỗi ý một dòng kèm hình minh họa. */
public class HelpActivity extends Activity {
    private LinearLayout root;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 26), Ui.dp(this, 18), Ui.dp(this, 28));
        scroll.addView(root);
        root.addView(Ui.text(this, "HƯỚNG DẪN", 22, Ui.CYAN, true));

        section("CHUỘT CẢM ỨNG");
        row(DiagramView.SWIPE, 0, "Di chuyển", "Trượt 1 ngón trên bàn di chuột.");
        row(DiagramView.TAP1, 0, "Nhấp trái", "Chạm nhanh 1 ngón.");
        row(DiagramView.TAP2, 0, "Nhấp phải", "Chạm nhanh 2 ngón.");
        row(DiagramView.TAP3, 0, "Nhấp giữa", "Chạm nhanh 3 ngón.");
        row(DiagramView.SCROLL, 0, "Cuộn", "Trượt 2 ngón lên hoặc xuống.");
        row(DiagramView.DRAG, 0, "Kéo thả", "Chạm một lần, chạm lại rồi giữ và trượt.");
        row(DiagramView.EDGE, 0, "Cuộn mép", "Bật trong Cài đặt, trượt 1 ngón dọc mép phải.");
        row(DiagramView.BUTTONS, 0, "Nút TRÁI, PHẢI", "Hai nút ở đáy hoạt động như nút chuột thật.");

        section("ĐIỀU KHIỂN MÁY KHÁC");
        row(DiagramView.STEP, 1, "Cùng Wi-Fi", "Hai thiết bị phải chung một mạng.");
        row(DiagramView.STEP, 2, "Mở sẵn bên kia", "Máy tính: mở LTT LinkMouse.\nĐiện thoại: bật \"Bị điều khiển\".");
        row(DiagramView.STEP, 3, "Chọn thiết bị", "Vào Chuột cảm ứng, chọn thiết bị, nhập mã rồi bấm Kết nối.");
        row(DiagramView.PHONES, 0, "Điện thoại điều khiển điện thoại", "Cài app ở cả hai máy, một máy bật \"Bị điều khiển\", máy kia dùng Chuột cảm ứng.");

        section("MÁY NÀY BỊ ĐIỀU KHIỂN");
        row(DiagramView.STEP, 1, "Bật Trợ năng", "Bắt buộc. Vào Cài đặt, chọn LTT LinkMouse rồi bật.");
        row(DiagramView.STEP, 2, "Đặt mã bảo mật", "Từ 8 ký tự. Máy kia nhập đúng mã này mới điều khiển được.");
        row(DiagramView.STEP, 3, "Bật kết nối", "Giữ ứng dụng mở nền. Thông báo hiện khi đang chạy.");

        section("MẸO");
        tip("Nếu nút Trợ năng bị mờ: Cài đặt > Ứng dụng > LTT LinkMouse > menu ⋮ > Cho phép cài đặt bị hạn chế.");
        tip("Không thấy thiết bị? Nhập địa chỉ IP, hoặc kiểm tra tường lửa và cổng 51000.");
        tip("Khi dùng chuột cảm ứng, bật \"Ghim màn hình\" trong Cài đặt để không bấm nhầm Home hoặc Quay lại.");
        setContentView(scroll);
    }

    private void section(String s) {
        TextView t = Ui.text(this, s, 12, Color.rgb(135, 206, 250), true);
        t.setLetterSpacing(0.08f);
        t.setPadding(Ui.dp(this, 2), Ui.dp(this, 22), 0, Ui.dp(this, 8));
        root.addView(t);
    }

    private void row(int type, int number, String title, String desc) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        r.setBackground(Ui.round(this, Ui.PANEL, 14, Ui.LINE));
        r.addView(new DiagramView(this, type, number));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 12), 0, 0, 0);
        col.addView(Ui.text(this, title, 15, Color.WHITE, true));
        TextView d = Ui.text(this, desc, 13, Ui.MUTED, false);
        d.setPadding(0, Ui.dp(this, 2), 0, 0);
        col.addView(d);
        r.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 8);
        root.addView(r, lp);
    }

    private void tip(String s) {
        TextView t = Ui.text(this, "•  " + s, 13, Ui.MUTED, false);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, Ui.dp(this, 4));
        root.addView(t);
    }
}
