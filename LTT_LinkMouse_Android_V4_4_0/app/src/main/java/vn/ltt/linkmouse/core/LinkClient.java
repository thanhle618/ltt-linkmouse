package vn.ltt.linkmouse.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/** Kết nối điện thoại tới máy tính (chế độ chuột cảm ứng): gửi di chuyển tương đối, nhấp và cuộn. */
public final class LinkClient {
    public interface Listener { void onClosed(String reason); }

    private final Object lock = new Object();
    private final List<Msg> queue = new ArrayList<>();
    private int accX, accY;
    private volatile boolean open;
    private Socket socket;
    private OutputStream out;
    private Crypto.FrameCipher cipher;
    private Listener listener;
    private String machine = "";
    private boolean encrypted;

    public String machine() { return machine; }
    public boolean encrypted() { return encrypted; }
    public boolean isOpen() { return open; }

    /** Chạy trên luồng nền. Ném IOException với thông báo tiếng Việt khi thất bại. */
    public void connect(String host, int port, String pin, String deviceName, int width, int height, Listener l) throws IOException {
        this.listener = l;
        String me = deviceName == null || deviceName.trim().isEmpty() ? "Android" : deviceName.replace("|", " ").trim();
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 5000);
            s.setTcpNoDelay(true);
            s.setSoTimeout(10000);
            InputStream in = s.getInputStream();
            OutputStream o = s.getOutputStream();
            boolean usePin = pin != null && !pin.isEmpty();
            long stamp = usePin ? Crypto.unixMillisToTicks(System.currentTimeMillis()) : 0;
            Msg hello = new Msg("HELLO4");
            hello.text = "V4.4"; hello.machine = me; hello.width = Math.max(1, width); hello.height = Math.max(1, height); hello.monitorCount = 1; hello.stamp = stamp;
            if (usePin) hello.auth = Crypto.helloAuth(pin, me, stamp);
            Wire.write(o, hello, null);
            Msg r = Wire.read(in, null);
            if (r == null) throw new IOException("Máy tính đóng kết nối. Kiểm tra mã ghép đôi và quyền cho phép điều khiển.");
            if ("BUSY4".equals(r.type)) throw new IOException(r.text == null ? "Máy tính từ chối kết nối." : r.text);
            if (!"HELLO_OK4".equals(r.type)) throw new IOException("Máy tính không xác nhận kết nối.");
            Crypto.FrameCipher c = null;
            if (usePin && r.auth != null && !r.auth.isEmpty()) {
                String proof = Crypto.serverProof(pin, stamp, r.machine == null ? "" : r.machine, me);
                if (!Crypto.fixedEquals(proof.getBytes(), r.auth.toUpperCase().getBytes())) throw new IOException("Máy tính không chứng minh được mã ghép đôi.");
                c = Crypto.FrameCipher.create(pin, stamp, me, true);
            }
            s.setSoTimeout(0);
            socket = s; out = o; cipher = c; encrypted = c != null; machine = r.machine == null ? host : r.machine;
            open = true;
            startThreads(in);
        } catch (IOException e) {
            try { s.close(); } catch (IOException ignored) { }
            throw e;
        }
    }

    private void startThreads(final InputStream in) {
        Thread reader = new Thread(new Runnable() {
            public void run() {
                try { while (open) { Msg m = Wire.read(in, cipher); if (m == null) break; } }
                catch (IOException ignored) { }
                close("Mất kết nối với máy tính.");
            }
        }, "ltt-client-read");
        reader.setDaemon(true);
        reader.start();
        Thread sender = new Thread(new Runnable() { public void run() { sendLoop(); } }, "ltt-client-send");
        sender.setDaemon(true);
        sender.start();
    }

    private void takeMove() {
        if (accX == 0 && accY == 0) return;
        int dx = accX, dy = accY;
        accX = 0; accY = 0;
        while (dx != 0 || dy != 0) {
            int sx = Math.max(-1500, Math.min(1500, dx)), sy = Math.max(-1500, Math.min(1500, dy));
            queue.add(rel(sx, sy, 0, false, 0));
            dx -= sx; dy -= sy;
        }
    }

    private static Msg rel(int x, int y, int code, boolean down, int wheel) {
        Msg m = new Msg("INPUT_REL");
        m.x = x; m.y = y; m.code = code; m.down = down;
        if (wheel != 0) m.text = String.valueOf(wheel);
        return m;
    }

    public void move(int dx, int dy) {
        if (!open || (dx == 0 && dy == 0)) return;
        synchronized (lock) { accX += dx; accY += dy; lock.notifyAll(); }
    }

    public void button(int code, boolean down) {
        if (!open) return;
        synchronized (lock) { takeMove(); queue.add(rel(0, 0, code, down, 0)); lock.notifyAll(); }
    }

    public void wheel(int code, int delta) {
        if (!open || delta == 0) return;
        synchronized (lock) { takeMove(); queue.add(rel(0, 0, code, false, delta)); lock.notifyAll(); }
    }

    private void sendLoop() {
        long lastPing = System.currentTimeMillis();
        try {
            while (open) {
                List<Msg> batch;
                synchronized (lock) {
                    if (queue.isEmpty() && accX == 0 && accY == 0) lock.wait(1000);
                    takeMove();
                    batch = new ArrayList<>(queue);
                    queue.clear();
                }
                for (Msg m : batch) Wire.write(out, m, cipher);
                long now = System.currentTimeMillis();
                if (now - lastPing >= 3000) {
                    Msg ping = new Msg("PING"); ping.stamp = Crypto.unixMillisToTicks(now);
                    Wire.write(out, ping, cipher);
                    lastPing = now;
                }
                if (!batch.isEmpty()) Thread.sleep(6);
            }
        } catch (IOException e) {
            close("Gửi dữ liệu thất bại: " + e.getMessage());
        } catch (InterruptedException ignored) { }
    }

    public void close() { close(null); }

    private void close(String reason) {
        boolean was;
        synchronized (lock) { was = open; open = false; lock.notifyAll(); }
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
        if (was && reason != null && listener != null) listener.onClosed(reason);
    }
}
