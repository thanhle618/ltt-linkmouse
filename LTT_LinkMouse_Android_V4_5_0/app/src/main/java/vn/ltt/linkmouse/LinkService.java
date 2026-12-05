package vn.ltt.linkmouse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import vn.ltt.linkmouse.core.Discovery;
import vn.ltt.linkmouse.core.InputSink;
import vn.ltt.linkmouse.core.LinkServer;

/** Dịch vụ nền: nghe kết nối điều khiển và trả lời tín hiệu LAN. */
public class LinkService extends Service {
    private static final String CHANNEL = "ltt_link";
    static volatile boolean running;
    static volatile String connectedMachine;
    static volatile String error;
    private static final List<String> LOG = new ArrayList<>();

    private final Handler main = new Handler(Looper.getMainLooper());
    private LinkServer server;
    private Discovery discovery;
    private WifiManager.MulticastLock multicast;
    private WifiManager.WifiLock wifiLock;
    private PowerManager.WakeLock wakeLock;

    static synchronized List<String> logLines() { return new ArrayList<>(LOG); }

    /** Dòng bắt đầu bằng "!" là lỗi, hiển thị màu đỏ. */
    static synchronized void addLog(String s) {
        String time = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date());
        LOG.add(time + "  " + s);
        while (LOG.size() > 12) LOG.remove(0);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private final LinkServer.ScreenSize screen = new LinkServer.ScreenSize() {
        @Override public int width() { return size()[0]; }
        @Override public int height() { return size()[1]; }
    };

    private int[] size() {
        DisplayMetrics dm = new DisplayMetrics();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
        return new int[]{dm.widthPixels, dm.heightPixels};
    }

    private final InputSink sink = new InputSink() {
        @Override public void onMouse(int x, int y, int code, boolean down, int w, int h, int wheel) {
            PhoneInputService s = PhoneInputService.instance;
            if (s != null) s.onMouse(x, y, code, down, w, h, wheel);
        }
        @Override public void onRelative(int dx, int dy, int code, boolean down, int wheel) {
            PhoneInputService s = PhoneInputService.instance;
            if (s != null) s.onRelative(dx, dy, code, down, wheel);
        }
        @Override public void onKey(int vk, boolean down) { PhoneInputService s = PhoneInputService.instance; if (s != null) s.onKey(vk, down); }
        @Override public void onReset() { PhoneInputService s = PhoneInputService.instance; if (s != null) s.onReset(); }
        @Override public void onClipboard(final String text) {
            main.post(new Runnable() {
                public void run() {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("LTT LinkMouse", text));
                    } catch (RuntimeException ignored) { }
                }
            });
        }
        @Override public void onConnected(String machine, String ip) {
            connectedMachine = machine;
            if (PhoneInputService.instance == null) addLog("!Chưa bật Trợ năng nên chưa nhận được thao tác.");
            PhoneInputService s = PhoneInputService.instance;
            if (s != null) s.onConnected(machine, ip);
            updateNotification("Đang bị điều khiển bởi " + machine);
        }
        @Override public void onDisconnected() {
            connectedMachine = null;
            PhoneInputService s = PhoneInputService.instance;
            if (s != null) s.onDisconnected();
            updateNotification("Đang chờ kết nối");
        }
    };

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) { new Prefs(this).wantRunning(false); stopSelf(); return START_NOT_STICKY; }
        startForegroundCompat();
        if (!running) startEngine();
        return START_STICKY;
    }

    private void startEngine() {
        final Prefs prefs = new Prefs(this);
        error = null;
        try {
            WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            multicast = wifi.createMulticastLock("ltt-multicast");
            multicast.setReferenceCounted(false);
            multicast.acquire();
            wifiLock = wifi.createWifiLock(Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ltt-wifi");
            wifiLock.setReferenceCounted(false);
            wifiLock.acquire();
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ltt:link");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        } catch (RuntimeException e) {
            addLog("!Không giữ được khóa Wi-Fi: " + e.getMessage());
        }
        try {
            server = new LinkServer(prefs.port(), prefs.pin(), prefs.name(), screen, sink, new LinkServer.Logger() {
                @Override public void log(String line) { addLog(line); }
            });
            server.start();
            discovery = new Discovery(prefs.port(), prefs.name(), screen);
            discovery.start();
            running = true;
            addLog("Đã bật kết nối");
            updateNotification("Đang chờ kết nối");
        } catch (IOException | RuntimeException e) {
            error = e.getMessage();
            addLog("!Không bật được: " + e.getMessage());
            stopEngine();
            stopSelf();
        }
    }

    private void stopEngine() {
        running = false;
        connectedMachine = null;
        if (server != null) { server.stop(); server = null; }
        if (discovery != null) { discovery.stop(); discovery = null; }
        try { if (multicast != null && multicast.isHeld()) multicast.release(); } catch (RuntimeException ignored) { }
        try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (RuntimeException ignored) { }
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (RuntimeException ignored) { }
    }

    @Override public void onDestroy() {
        stopEngine();
        super.onDestroy();
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(this, LinkService.class).setAction("STOP");
        PendingIntent sp = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setContentTitle("LTT LinkMouse").setContentText(text).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentIntent(pi).setOngoing(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "TẮT", sp).build());
        return b.build();
    }

    private void startForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Kết nối điều khiển", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
        Notification n = buildNotification("Đang khởi động…");
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        else startForeground(1, n);
    }

    private void updateNotification(String text) {
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, buildNotification(text)); } catch (RuntimeException ignored) { }
    }
}
