package vn.ltt.linkmouse.core;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Khung TCP: 4 byte độ dài (little-endian, bit 31 = đã mã hóa) + nội dung JSON hoặc gói chuột nhị phân 17 byte. */
public final class Wire {
    private static final int BINARY_MOVE_LENGTH = 17;
    private static final int MAX_FRAME = 1024 * 1024 + 256;

    private Wire() { }

    private static void readFully(InputStream in, byte[] buf, int len) throws IOException {
        int off = 0;
        while (off < len) {
            int n = in.read(buf, off, len - off);
            if (n < 0) throw new EOFException();
            off += n;
        }
    }

    private static int le(byte[] b, int o) { return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 | (b[o + 2] & 0xFF) << 16 | (b[o + 3] & 0xFF) << 24; }

    private static void putLe(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >>> 8); b[o + 2] = (byte) (v >>> 16); b[o + 3] = (byte) (v >>> 24); }

    /** Trả về null khi đầu bên kia đóng kết nối. */
    public static Msg read(InputStream in, Crypto.FrameCipher cipher) throws IOException {
        byte[] head = new byte[4];
        try { readFully(in, head, 4); } catch (EOFException e) { return null; }
        int raw = le(head, 0);
        boolean encrypted = raw < 0;
        int length = raw & Integer.MAX_VALUE;
        if (length <= 0 || length > MAX_FRAME) throw new IOException("Kích thước gói tin không hợp lệ.");
        if (encrypted != (cipher != null)) throw new IOException("Kiểu mã hóa của gói tin không khớp.");
        byte[] body = new byte[length];
        try { readFully(in, body, length); } catch (EOFException e) { return null; }
        if (encrypted) { body = cipher.decrypt(body, length); length = body.length; }
        if (length == BINARY_MOVE_LENGTH && body[0] == 1) {
            Msg m = new Msg("INPUT_MOUSE");
            m.x = le(body, 1); m.y = le(body, 5); m.width = le(body, 9); m.height = le(body, 13);
            return m;
        }
        return Json.decode(body, 0, length);
    }

    public static void write(OutputStream out, Msg msg, Crypto.FrameCipher cipher) throws IOException {
        byte[] json = Json.encode(msg);
        synchronized (out) {
            if (cipher == null) {
                byte[] frame = new byte[4 + json.length];
                putLe(frame, 0, json.length);
                System.arraycopy(json, 0, frame, 4, json.length);
                out.write(frame);
            } else {
                byte[] enc = cipher.encrypt(json, 0, json.length);
                byte[] frame = new byte[4 + enc.length];
                putLe(frame, 0, enc.length | Integer.MIN_VALUE);
                System.arraycopy(enc, 0, frame, 4, enc.length);
                out.write(frame);
            }
            out.flush();
        }
    }
}
