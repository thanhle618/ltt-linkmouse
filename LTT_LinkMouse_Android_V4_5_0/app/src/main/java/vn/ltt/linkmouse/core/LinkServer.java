package vn.ltt.linkmouse.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Máy chủ TCP nhận kết nối điều khiển từ LTT_LinkMouse trên Windows. */
public final class LinkServer {
    public interface Logger { void log(String line); }
    public interface ScreenSize { int width(); int height(); }

    private final int port;
    private final String pin;
    private final String deviceName;
    private final ScreenSize screen;
    private final InputSink sink;
    private final Logger logger;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private final Map<Long, Long> seenStamps = new HashMap<>();
    private volatile boolean running;
    private ServerSocket server;
    private Thread acceptThread;
    private volatile Socket active;

    public LinkServer(int port, String pin, String deviceName, ScreenSize screen, InputSink sink, Logger logger) {
        if (pin == null || pin.length() < Crypto.MIN_PIN) throw new IllegalArgumentException("Mã ghép đôi cần ít nhất " + Crypto.MIN_PIN + " ký tự.");
        this.port = port; this.pin = pin; this.deviceName = deviceName; this.screen = screen; this.sink = sink; this.logger = logger;
    }

    public int port() { return server == null ? port : server.getLocalPort(); }

    public void start() throws IOException {
        server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(port));
        running = true;
        acceptThread = new Thread(new Runnable() { public void run() { acceptLoop(); } }, "ltt-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        Socket s = active;
        if (s != null) try { s.close(); } catch (IOException ignored) { }
    }

    private void log(String s) { if (logger != null) logger.log(s); }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket client = server.accept();
                client.setTcpNoDelay(true);
                client.setSoTimeout(15000);
                Thread t = new Thread(new Runnable() { public void run() { session(client); } }, "ltt-session");
                t.setDaemon(true);
                t.start();
            } catch (SocketException e) {
                if (!running) break;
            } catch (IOException e) {
                if (running) log("!Lỗi mạng: " + e.getMessage());
            }
        }
    }

    private String checkHello(Msg hello) {
        if (hello.auth == null || hello.auth.isEmpty() || hello.stamp <= 0) return "Cần mã ghép đôi. Hãy đặt cùng mã ở mục BẢO MẬT trên máy tính.";
        long skew = Math.abs(System.currentTimeMillis() - Crypto.ticksToUnixMillis(hello.stamp));
        if (skew > 10 * 60 * 1000L) return "Đồng hồ hai máy lệch quá 10 phút. Hãy chỉnh lại giờ.";
        String expected = Crypto.helloAuth(pin, hello.machine, hello.stamp);
        if (!Crypto.fixedEquals(expected.getBytes(), hello.auth.toUpperCase().getBytes())) return "Sai mã ghép đôi.";
        synchronized (seenStamps) {
            long now = System.currentTimeMillis();
            seenStamps.values().removeIf(t -> now - t > 15 * 60 * 1000L);
            if (seenStamps.put(hello.stamp, now) != null) return "Gói xác thực đã dùng rồi.";
        }
        return null;
    }

    private void session(Socket client) {
        boolean owner = false;
        String machine = null;
        InputStream in;
        OutputStream out;
        try {
            in = client.getInputStream();
            out = client.getOutputStream();
            Msg hello = Wire.read(in, null);
            if (hello == null || !"HELLO4".equals(hello.type) || hello.machine == null || hello.machine.trim().isEmpty()) throw new IOException("Gói HELLO không hợp lệ.");
            machine = hello.machine;
            String deny = checkHello(hello);
            if (deny != null) {
                try { Thread.sleep(600); } catch (InterruptedException ignored) { }
                Msg busyMsg = new Msg("BUSY4"); busyMsg.text = deny;
                Wire.write(out, busyMsg, null);
                log("!Từ chối " + machine + ": " + deny);
                return;
            }
            if (!busy.compareAndSet(false, true)) {
                Msg busyMsg = new Msg("BUSY4"); busyMsg.text = "Điện thoại này đang được máy khác điều khiển.";
                Wire.write(out, busyMsg, null);
                log("!Từ chối " + machine + ": đang bận");
                return;
            }
            owner = true;
            Msg ok = new Msg("HELLO_OK4");
            ok.text = "V4.3"; ok.machine = deviceName; ok.width = screen.width(); ok.height = screen.height(); ok.monitorCount = 1;
            ok.auth = Crypto.serverProof(pin, hello.stamp, deviceName, hello.machine);
            Wire.write(out, ok, null);
            Crypto.FrameCipher cipher = Crypto.FrameCipher.create(pin, hello.stamp, hello.machine, false);
            String ip = client.getInetAddress().getHostAddress();
            active = client;
            log("Kết nối: " + machine + " (" + ip + ")");
            sink.onConnected(machine, ip);
            loop(in, out, cipher);
        } catch (IOException | RuntimeException e) {
            if (running && owner) log("Mất kết nối: " + machine);
        } finally {
            if (owner) {
                active = null;
                try { sink.onReset(); sink.onDisconnected(); } catch (RuntimeException ignored) { }
                busy.set(false);
                log("Đã ngắt: " + machine);
            }
            try { client.close(); } catch (IOException ignored) { }
        }
    }

    private void loop(InputStream in, OutputStream out, Crypto.FrameCipher cipher) throws IOException {
        while (running) {
            Msg m = Wire.read(in, cipher);
            if (m == null || m.type == null) return;
            switch (m.type) {
                case "PING": {
                    Msg pong = new Msg("PONG"); pong.stamp = m.stamp;
                    Wire.write(out, pong, cipher);
                    break;
                }
                case "INPUT_MOUSE": {
                    int wheel = 0;
                    if (m.text != null) { try { wheel = Integer.parseInt(m.text.trim()); } catch (NumberFormatException ignored) { } }
                    sink.onMouse(m.x, m.y, m.code, m.down, Math.max(1, m.width), Math.max(1, m.height), wheel);
                    break;
                }
                case "INPUT_REL": {
                    int wheel = 0;
                    if (m.text != null) { try { wheel = Integer.parseInt(m.text.trim()); } catch (NumberFormatException ignored) { } }
                    sink.onRelative(Math.max(-2000, Math.min(2000, m.x)), Math.max(-2000, Math.min(2000, m.y)), m.code, m.down, wheel);
                    break;
                }
                case "INPUT_KEY": sink.onKey(m.code, m.down); break;
                case "RESET_INPUT": sink.onReset(); break;
                case "CLIPBOARD_TEXT": if (m.text != null && m.text.length() <= 500000) sink.onClipboard(m.text); break;
                case "STAT_REQ": case "APP_LIST_REQ": case "APP_RUN": case "POWER": {
                    Msg r = new Msg("CMD_RESULT");
                    r.stamp = m.stamp; r.machine = deviceName; r.down = false; r.text = "Điện thoại không hỗ trợ lệnh này.";
                    Wire.write(out, r, cipher);
                    break;
                }
                default: break;
            }
        }
    }
}
