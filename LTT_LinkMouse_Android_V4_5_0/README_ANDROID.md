# LTT LinkMouse cho Android (V4.3.0)

Biến điện thoại Android thành một "máy con" trong LTT LinkMouse: dùng chuột và bàn phím của máy tính để điều khiển điện thoại qua Wi-Fi cùng mạng LAN, trên đúng đường mạng và giao thức của bản Windows (TCP cổng 51000, tín hiệu LAN UDP cùng cổng).

## Cách tạo file APK
1. Cài Android Studio (bản mới), chọn **Open** và trỏ vào thư mục này. Studio tự tải Gradle, Android SDK 34 và tạo Gradle wrapper.
2. Chọn **Build > Build Bundle(s) / APK(s) > Build APK(s)**, hoặc cắm điện thoại (bật Gỡ lỗi USB) và bấm **Run**.
3. Không có thư viện ngoài nào, chỉ dùng API có sẵn của Android (minSdk 24 = Android 7.0 trở lên).

## Cài đặt trên điện thoại (làm một lần)
1. Mở ứng dụng, đặt **Mã ghép đôi** (tối thiểu 8 ký tự) bằng nút TẠO MÃ NGẪU NHIÊN hoặc tự nhập.
2. Bấm **BẬT QUYỀN TRỢ NĂNG** → chọn "LTT LinkMouse" → bật. Đây là quyền để ứng dụng thực hiện chạm, vuốt, cuộn và gõ chữ thay bạn. Android 13 trở lên có thể chặn với ứng dụng cài ngoài cửa hàng: vào Cài đặt > Ứng dụng > LTT LinkMouse > menu ⋮ > "Cho phép cài đặt bị hạn chế".
3. Bấm **KHÔNG TỐI ƯU PIN** để Android không tắt dịch vụ khi tắt màn hình.
4. Bấm **BẬT KẾT NỐI**.

## Trên máy tính (bản V4.3 trở lên)
1. Mục MỞ RỘNG > **BẢO MẬT**: nhập **đúng cùng mã ghép đôi** rồi LƯU. (Máy tính phải đặt mã, vì điện thoại từ chối mọi kết nối không có mã.)
2. Điện thoại tự hiện trong danh sách thiết bị với nhãn **[Android]**. Bấm **KẾT NỐI**, sau đó điều khiển như một máy tính khác (đẩy chuột qua cạnh màn hình theo bố cục đã sắp).
3. Điện thoại và máy tính phải cùng mạng Wi-Fi/LAN và lệch giờ nhau dưới 10 phút.

## Ánh xạ thao tác
| Máy tính | Điện thoại |
|---|---|
| Nhấp trái | Chạm |
| Giữ chuột trái (≥ 0,5 giây, không di chuyển) | Nhấn giữ |
| Kéo chuột trái | Vuốt theo đường kéo (thực hiện khi thả chuột) |
| Con lăn | Cuộn nội dung |
| Chuột phải / nút bên 1 | Quay lại |
| Chuột giữa | Màn hình chính |
| Nút bên 2 | Ứng dụng gần đây |
| Esc, Alt+←  | Quay lại |
| Phím Windows, Home | Màn hình chính |
| Gõ phím, Backspace, Delete, Enter, ← → Home End | Gõ vào ô nhập đang được chọn |
| Ctrl+A / C / V / X | Chọn hết / sao chép / dán / cắt trong ô nhập |
| PageUp, PageDown, ↑ ↓ (khi không ở ô nhập) | Cuộn |
| Clipboard từ máy tính | Được đặt vào clipboard của điện thoại |

## Giới hạn cần biết
- Không cần root, nên phải dùng dịch vụ Trợ năng. Kéo chuột chỉ thực hiện **sau khi thả** (không kéo "trực tiếp" theo chuột).
- Bàn phím gửi mã phím vật lý (bố cục US). Gõ tiếng Việt bằng bộ gõ trên máy tính (Telex/VNI) sẽ không ra dấu trên điện thoại.
- Ô mật khẩu không đọc được nội dung nên có thể gõ sai; ứng dụng chặn Trợ năng (một số app ngân hàng) sẽ không nhận thao tác.
- Màn hình tắt hoặc khóa thì không điều khiển được (Android không cho đánh thức/mở khóa từ ứng dụng).
- Chưa hỗ trợ: gửi tệp, giám sát CPU/RAM, điều khiển nguồn, chiều ngược lại (dùng điện thoại điều khiển máy tính), đa chạm.
- Toàn bộ dữ liệu điều khiển được mã hóa AES-256 + HMAC bằng mã ghép đôi (cùng cơ chế với bản Windows).

## Cấu trúc mã nguồn
- `core/` (Java thuần, không phụ thuộc Android): `Json`, `Crypto`, `Wire`, `LinkServer`, `Discovery`, `PointerLogic`, `KeyMap`.
- `PhoneInputService` (Trợ năng: chạm/vuốt/gõ), `LinkService` (dịch vụ nền), `MainActivity`, `CursorOverlay`.

## V4.4: hai chế độ
- **Bị điều khiển**: máy tính điều khiển điện thoại (như các bản trước).
- **Chuột cảm ứng**: điện thoại là bàn di chuột cho máy tính. Cần PC chạy LTT LinkMouse V4.4 trở lên. 1 ngón di chuyển, chạm = nhấp trái, 2 ngón chạm = nhấp phải, 3 ngón chạm = nhấp giữa, 2 ngón vuốt = cuộn, chạm rồi chạm lại và kéo = kéo thả.

## V4.5.0
- Bỏ dòng phụ ở màn chính, viết lại và rút gọn toàn bộ chữ.
- Danh sách thiết bị tự cập nhật, máy tắt sẽ biến mất sau ~9 giây.
- Nút **Hướng dẫn** (từng dòng, kèm hình minh họa) và **Cài đặt** chuột cảm ứng (màn hình, chống bấm nhầm, con trỏ, cuộn, nút bấm...).
- Mã bảo mật có biểu tượng con mắt; lỗi hiện màu đỏ; nhật ký có khung.
- Bắt buộc bật Trợ năng trước khi bật kết nối.
- Điện thoại cài app có thể điều khiển điện thoại khác (máy bị điều khiển cần bật "Bị điều khiển", bật Trợ năng, mã bảo mật từ 8 ký tự).
