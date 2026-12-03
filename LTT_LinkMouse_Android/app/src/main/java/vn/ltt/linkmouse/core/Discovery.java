package vn.ltt.linkmouse.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;

/** Trả lời tín hiệu BEACON của máy tính để điện thoại hiện trong danh sách thiết bị. */
public final class Discovery {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final int port;
    private final String name;
    private final LinkServer.ScreenSize screen;
    private volatile boolean running;
    private DatagramSocket socket;

    public Discovery(int port, String name, LinkServer.ScreenSize screen) { this.port = port; this.name = name.replace("|", " "); this.screen = screen; }

    public void start() throws IOException {
        socket = new DatagramSocket(null);
        socket.setReuseAddress(true);
        socket.setBroadcast(true);
        socket.bind(new InetSocketAddress(port));
        running = true;
        Thread t = new Thread(new Runnable() { public void run() { loop(); } }, "ltt-discovery");
        t.setDaemon(true);
        t.start();
    }

    public void stop() { running = false; if (socket != null) socket.close(); }

    static String reply(String name, int w, int h) { return "LTTID4|PEER|" + name + "|" + w + "|" + h + "|1||ANDROID"; }

    private void loop() {
        byte[] buf = new byte[512];
        while (running) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                socket.receive(p);
                String s = new String(p.getData(), 0, p.getLength(), UTF8);
                String[] parts = s.split("\\|");
                if (parts.length >= 2 && "LTTID4".equals(parts[0]) && "BEACON".equals(parts[1])) {
                    byte[] data = reply(name, screen.width(), screen.height()).getBytes(UTF8);
                    socket.send(new DatagramPacket(data, data.length, p.getAddress(), p.getPort()));
                }
            } catch (IOException e) {
                if (!running) break;
            }
        }
    }
}
