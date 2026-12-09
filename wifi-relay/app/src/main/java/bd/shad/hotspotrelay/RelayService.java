package bd.shad.hotspotrelay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Creates a Wi-Fi Direct group (own name + password, visible as a normal Wi-Fi network) and runs a
 * small HTTP/SOCKS5 proxy on it that forwards traffic through the chosen upstream: Wi-Fi or SIM.
 */
public class RelayService extends Service {
    public static final String ACTION_STOP = "bd.shad.hotspotrelay.STOP";
    public static final int PORT = 8282;
    private static final int IDLE_MS = 300000;

    // ---- state read by the UI ----
    public static volatile boolean running = false;
    public static volatile boolean groupUp = false;
    public static volatile boolean upstreamReady = false;
    public static volatile String phase = "Stopped";
    public static volatile String error = "";
    public static volatile String ssid = "";
    public static volatile String pass = "";
    public static volatile String goIp = "";
    public static volatile String upstreamDesc = "Looking for internet…";
    public static volatile int clients = 0;
    public static volatile String clientNames = "";
    public static final AtomicLong bytesDown = new AtomicLong();
    public static final AtomicLong bytesUp = new AtomicLong();
    public static final AtomicInteger activeConns = new AtomicInteger();
    public static final AtomicInteger totalConns = new AtomicInteger();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ConnectivityManager cm;
    private volatile Network wifiNet;
    private volatile boolean wifiValidated = false;
    private volatile String wifiGw = null;
    private volatile Network cellNet;
    private ConnectivityManager.NetworkCallback wifiCb;
    private ConnectivityManager.NetworkCallback cellCb;
    private WifiP2pManager p2p;
    private WifiP2pManager.Channel channel;
    private ServerSocket server;
    private ExecutorService pool;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private String fullSsid = "";
    private String wantPass = "";

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            refreshGroup();
            updateNotification();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;

        String name = intent.getStringExtra("name");
        wantPass = intent.getStringExtra("pass");
        fullSsid = "DIRECT-SY-" + (name == null ? "Relay" : name);

        error = "";
        ssid = fullSsid;
        pass = wantPass;
        goIp = "";
        clients = 0;
        clientNames = "";
        groupUp = false;
        upstreamReady = false;
        bytesDown.set(0);
        bytesUp.set(0);
        activeConns.set(0);
        totalConns.set(0);
        running = true;
        phase = "Starting…";

        Notification n = buildNotif("Starting…");
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        begin();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        shutdown();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ start / stop

    private void begin() {
        pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hotspotrelay:wake");
            wakeLock.acquire();
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "hotspotrelay:wifi");
            wifiLock.acquire();
        } catch (Exception ignored) {
        }
        requestUpstream();
        startProxy();
        startGroup();
        handler.postDelayed(refresh, 2000);
    }

    private void shutdown() {
        boolean wasRunning = running;
        running = false;
        handler.removeCallbacks(refresh);
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
        }
        server = null;
        try {
            if (p2p != null && channel != null) {
                p2p.removeGroup(channel, null);
                channel.close();
            }
        } catch (Exception ignored) {
        }
        channel = null;
        try {
            if (cm != null && wifiCb != null) cm.unregisterNetworkCallback(wifiCb);
        } catch (Exception ignored) {
        }
        try {
            if (cm != null && cellCb != null) cm.unregisterNetworkCallback(cellCb);
        } catch (Exception ignored) {
        }
        wifiCb = null;
        cellCb = null;
        wifiNet = null;
        cellNet = null;
        if (pool != null) pool.shutdownNow();
        pool = null;
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
            if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        } catch (Exception ignored) {
        }
        groupUp = false;
        upstreamReady = false;
        clients = 0;
        clientNames = "";
        goIp = "";
        if (wasRunning) {
            phase = "Stopped";
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Exception ignored) {
            }
        }
    }

    private void fail(String msg) {
        error = msg;
        phase = "Problem";
    }

    // ------------------------------------------------------------------ upstream network

    private void requestUpstream() {
        cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        try {
            NetworkRequest wreq = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();
            wifiCb = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    wifiNet = network;
                    updateWifiInfo();
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities nc) {
                    if (network.equals(wifiNet)) {
                        wifiValidated = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                        updateWifiInfo();
                    }
                }

                @Override
                public void onLinkPropertiesChanged(Network network, android.net.LinkProperties lp) {
                    if (network.equals(wifiNet)) updateWifiInfo();
                }

                @Override
                public void onLost(Network network) {
                    if (network.equals(wifiNet)) {
                        wifiNet = null;
                        wifiValidated = false;
                        wifiGw = null;
                        updateWifiInfo();
                    }
                }
            };
            cm.registerNetworkCallback(wreq, wifiCb);

            NetworkRequest creq = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .build();
            cellCb = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    cellNet = network;
                    updateWifiInfo();
                }

                @Override
                public void onLost(Network network) {
                    if (network.equals(cellNet)) {
                        cellNet = null;
                        updateWifiInfo();
                    }
                }
            };
            cm.requestNetwork(creq, cellCb);
        } catch (SecurityException | IllegalArgumentException e) {
            fail("Network access problem: " + e.getMessage());
        }
    }

    private void updateWifiInfo() {
        Network w = wifiNet;
        String gw = null;
        if (w != null) {
            try {
                android.net.LinkProperties lp = cm.getLinkProperties(w);
                if (lp != null) {
                    for (android.net.RouteInfo r : lp.getRoutes()) {
                        if (r.isDefaultRoute() && r.getGateway() instanceof Inet4Address) {
                            gw = r.getGateway().getHostAddress();
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        wifiGw = gw;
        // decide what the relay will use right now
        if (w != null && wifiValidated) {
            upstreamDesc = "Wi-Fi";
            upstreamReady = true;
        } else if (w != null && gw != null && gw.startsWith("192.168.49.")) {
            upstreamDesc = "previous SYED Hotspot";
            upstreamReady = true;
        } else if (cellNet != null) {
            upstreamDesc = "SIM data";
            upstreamReady = true;
        } else {
            upstreamDesc = "no internet found";
            upstreamReady = false;
        }
    }

    // ------------------------------------------------------------------ Wi-Fi Direct group

    private void startGroup() {
        p2p = (WifiP2pManager) getSystemService(Context.WIFI_P2P_SERVICE);
        if (p2p == null) {
            fail("This phone does not support Wi-Fi Direct.");
            return;
        }
        channel = p2p.initialize(this, Looper.getMainLooper(), null);
        phase = "Creating network…";
        try {
            p2p.removeGroup(channel, new WifiP2pManager.ActionListener() {
                @Override
                public void onSuccess() {
                    handler.postDelayed(RelayService.this::createGroup, 600);
                }

                @Override
                public void onFailure(int reason) {
                    createGroup();
                }
            });
        } catch (SecurityException e) {
            fail("Permission missing: " + e.getMessage());
        }
    }

    private void createGroup() {
        if (!running || p2p == null || channel == null) return;
        WifiP2pConfig cfg;
        try {
            cfg = new WifiP2pConfig.Builder()
                    .setNetworkName(fullSsid)
                    .setPassphrase(wantPass)
                    .enablePersistentMode(false)
                    .build();
        } catch (IllegalArgumentException e) {
            fail("Invalid name or password: " + e.getMessage());
            return;
        }
        try {
            p2p.createGroup(channel, cfg, new WifiP2pManager.ActionListener() {
                @Override
                public void onSuccess() {
                    groupUp = true;
                    phase = "Network active";
                    refreshGroup();
                }

                @Override
                public void onFailure(int reason) {
                    fail("Could not create the network (" + reasonText(reason) + ").");
                }
            });
        } catch (SecurityException e) {
            fail("Permission missing: " + e.getMessage());
        }
    }

    private static String reasonText(int r) {
        switch (r) {
            case WifiP2pManager.P2P_UNSUPPORTED:
                return "Wi-Fi Direct not supported";
            case WifiP2pManager.BUSY:
                return "busy - switch Wi-Fi off and on, then retry";
            case WifiP2pManager.NO_SERVICE_REQUESTS:
                return "no service requests";
            default:
                return "internal error - check that Wi-Fi and Location are on";
        }
    }

    private void refreshGroup() {
        if (p2p == null || channel == null || !running) return;
        try {
            p2p.requestGroupInfo(channel, group -> {
                if (group == null) {
                    if (groupUp && running) {
                        groupUp = false;
                        phase = "Network stopped by the system";
                    }
                    return;
                }
                groupUp = true;
                ssid = group.getNetworkName();
                String pw = group.getPassphrase();
                if (pw != null) pass = pw;
                List<String> names = new ArrayList<>();
                for (WifiP2pDevice d : group.getClientList()) {
                    names.add(d.deviceName == null || d.deviceName.isEmpty() ? d.deviceAddress : d.deviceName);
                }
                clients = names.size();
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < names.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(names.get(i));
                }
                clientNames = sb.toString();
                if (error.isEmpty()) phase = "Network active";
            });
            p2p.requestConnectionInfo(channel, info -> {
                if (info != null && info.groupFormed && info.groupOwnerAddress != null) {
                    goIp = info.groupOwnerAddress.getHostAddress();
                }
            });
        } catch (SecurityException ignored) {
        }
    }

    // ------------------------------------------------------------------ notification

    private Notification buildNotif(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("relay", "Relay", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, RelayService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_IMMUTABLE);
        Notification.Action act = new Notification.Action.Builder(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Stop", stopPi).build();
        return new Notification.Builder(this, "relay")
                .setSmallIcon(android.R.drawable.ic_menu_share)
                .setContentTitle("SYED Hotspot running")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(act)
                .build();
    }

    private void updateNotification() {
        try {
            String t = phase + " · " + clients + " phone" + (clients == 1 ? "" : "s") + " · " + activeConns.get() + " links";
            getSystemService(NotificationManager.class).notify(1, buildNotif(t));
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ proxy server

    private void startProxy() {
        pool.execute(() -> {
            try {
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(PORT));
                server = ss;
                while (running) {
                    final Socket c = ss.accept();
                    ExecutorService p = pool;
                    if (p == null) {
                        closeQuiet(c);
                        break;
                    }
                    p.execute(() -> handle(c));
                }
            } catch (IOException e) {
                if (running) error = "Proxy error: " + e.getMessage();
            }
        });
    }

    private void handle(Socket c) {
        try {
            c.setTcpNoDelay(true);
            c.setSoTimeout(20000);
            BufferedInputStream in = new BufferedInputStream(c.getInputStream(), 16384);
            OutputStream out = c.getOutputStream();
            in.mark(1);
            int first = in.read();
            if (first < 0) return;
            in.reset();
            if (first == 5) socks(c, in, out);
            else http(c, in, out);
        } catch (Exception ignored) {
        } finally {
            closeQuiet(c);
        }
    }

    private void socks(Socket c, BufferedInputStream in, OutputStream out) throws IOException {
        DataInputStream d = new DataInputStream(in);
        d.readUnsignedByte();
        int n = d.readUnsignedByte();
        byte[] methods = new byte[n];
        d.readFully(methods);
        out.write(new byte[]{5, 0});
        out.flush();
        d.readUnsignedByte();
        int cmd = d.readUnsignedByte();
        d.readUnsignedByte();
        int atyp = d.readUnsignedByte();
        String host;
        if (atyp == 1) {
            byte[] b = new byte[4];
            d.readFully(b);
            host = InetAddress.getByAddress(b).getHostAddress();
        } else if (atyp == 3) {
            int l = d.readUnsignedByte();
            byte[] b = new byte[l];
            d.readFully(b);
            host = new String(b, StandardCharsets.UTF_8);
        } else if (atyp == 4) {
            byte[] b = new byte[16];
            d.readFully(b);
            host = InetAddress.getByAddress(b).getHostAddress();
        } else {
            out.write(socksReply(8));
            out.flush();
            return;
        }
        int port = d.readUnsignedShort();
        if (cmd != 1) {
            out.write(socksReply(7));
            out.flush();
            return;
        }
        Socket u;
        try {
            u = openUpstream(host, port);
        } catch (IOException e) {
            out.write(socksReply(5));
            out.flush();
            return;
        }
        out.write(socksReply(0));
        out.flush();
        pipe(c, in, u);
    }

    private static byte[] socksReply(int code) {
        return new byte[]{5, (byte) code, 0, 1, 0, 0, 0, 0, 0, 0};
    }

    private void http(Socket c, BufferedInputStream in, OutputStream out) throws IOException {
        String reqLine = readLine(in);
        if (reqLine == null || reqLine.isEmpty()) return;
        List<String> headers = new ArrayList<>();
        String l;
        int guard = 0;
        while ((l = readLine(in)) != null && !l.isEmpty() && guard++ < 100) headers.add(l);
        String[] p = reqLine.split(" ");
        if (p.length < 3) return;
        String method = p[0];
        String target = p[1];
        String ver = p[2];

        if (method.equalsIgnoreCase("CONNECT")) {
            String[] hp = splitHostPort(target, 443);
            Socket u;
            try {
                u = openUpstream(hp[0], Integer.parseInt(hp[1]));
            } catch (IOException e) {
                out.write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                return;
            }
            out.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            pipe(c, in, u);
        } else if (target.regionMatches(true, 0, "http://", 0, 7)) {
            String rest = target.substring(7);
            int slash = rest.indexOf('/');
            String hostPort = slash < 0 ? rest : rest.substring(0, slash);
            String path = slash < 0 ? "/" : rest.substring(slash);
            String[] hp = splitHostPort(hostPort, 80);
            Socket u;
            try {
                u = openUpstream(hp[0], Integer.parseInt(hp[1]));
            } catch (IOException e) {
                out.write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                return;
            }
            StringBuilder sb = new StringBuilder();
            sb.append(method).append(' ').append(path).append(' ').append(ver).append("\r\n");
            for (String h : headers) {
                String lc = h.toLowerCase();
                if (lc.startsWith("proxy-connection:") || lc.startsWith("connection:") || lc.startsWith("proxy-authorization:")) continue;
                sb.append(h).append("\r\n");
            }
            sb.append("Connection: close\r\n\r\n");
            OutputStream uo = u.getOutputStream();
            uo.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
            uo.flush();
            pipe(c, in, u);
        } else {
            String body;
            String type = "text/plain; charset=utf-8";
            if (target.startsWith("/proxy.pac")) {
                body = "function FindProxyForURL(url, host) { return \"PROXY "
                        + c.getLocalAddress().getHostAddress() + ":" + PORT + "; DIRECT\"; }";
                type = "application/x-ns-proxy-autoconfig";
            } else {
                body = "Hotspot Relay is running.\nSet this as HTTP proxy: "
                        + c.getLocalAddress().getHostAddress() + ":" + PORT + "\n";
            }
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\nContent-Length: " + b.length
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            out.write(b);
            out.flush();
        }
    }

    private static String[] splitHostPort(String s, int defPort) {
        String host = s;
        int port = defPort;
        int i = s.lastIndexOf(':');
        if (i > 0 && !s.endsWith("]")) {
            host = s.substring(0, i);
            try {
                port = Integer.parseInt(s.substring(i + 1));
            } catch (NumberFormatException ignored) {
            }
        }
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        return new String[]{host, String.valueOf(port)};
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int ch;
        int n = 0;
        while ((ch = in.read()) != -1) {
            if (ch == '\n') return sb.toString();
            if (ch != '\r') sb.append((char) ch);
            if (++n > 16384) throw new IOException("line too long");
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private void pipe(Socket c, InputStream cin, Socket u) {
        activeConns.incrementAndGet();
        totalConns.incrementAndGet();
        try {
            c.setSoTimeout(IDLE_MS);
            u.setSoTimeout(IDLE_MS);
            u.setTcpNoDelay(true);
            final CountDownLatch done = new CountDownLatch(1);
            ExecutorService p = pool;
            if (p == null) return;
            p.execute(() -> {
                try {
                    copy(cin, u.getOutputStream(), bytesUp);
                } catch (IOException ignored) {
                }
                try {
                    u.shutdownOutput();
                } catch (IOException ignored) {
                }
                done.countDown();
            });
            try {
                copy(u.getInputStream(), c.getOutputStream(), bytesDown);
            } catch (IOException ignored) {
            }
            try {
                c.shutdownOutput();
            } catch (IOException ignored) {
            }
            try {
                done.await(15, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
        } catch (IOException ignored) {
        } finally {
            closeQuiet(u);
            activeConns.decrementAndGet();
        }
    }

    private static void copy(InputStream in, OutputStream out, AtomicLong counter) throws IOException {
        byte[] buf = new byte[32768];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            out.flush();
            counter.addAndGet(n);
        }
    }

    private Socket openUpstream(String host, int port) throws IOException {
        Network w = wifiNet;
        Network net;
        String hop = null;
        if (w != null && wifiValidated) {
            net = w;
        } else if (w != null && wifiGw != null && wifiGw.startsWith("192.168.49.")) {
            net = w;
            hop = wifiGw;
        } else if (cellNet != null) {
            net = cellNet;
        } else {
            throw new IOException("no internet available");
        }
        if (hop != null) {
            Socket s = new Socket();
            try {
                net.bindSocket(s);
                s.connect(new InetSocketAddress(hop, PORT), 8000);
                s.setSoTimeout(15000);
                socks5Connect(s, host, port);
                return s;
            } catch (IOException e) {
                closeQuiet(s);
                throw e;
            }
        }
        InetAddress[] addrs = net.getAllByName(host);
        List<InetAddress> sorted = new ArrayList<>();
        for (InetAddress a : addrs) if (a instanceof Inet4Address) sorted.add(a);
        for (InetAddress a : addrs) if (!(a instanceof Inet4Address)) sorted.add(a);
        IOException last = null;
        int tries = 0;
        for (InetAddress a : sorted) {
            if (tries++ >= 4) break;
            Socket s = new Socket();
            try {
                net.bindSocket(s);
                s.connect(new InetSocketAddress(a, port), 8000);
                return s;
            } catch (IOException e) {
                last = e;
                closeQuiet(s);
            }
        }
        throw last != null ? last : new IOException("no address for " + host);
    }

    private static void socks5Connect(Socket s, String host, int port) throws IOException {
        OutputStream o = s.getOutputStream();
        InputStream i = s.getInputStream();
        o.write(new byte[]{5, 1, 0});
        o.flush();
        byte[] r = new byte[2];
        readFully(i, r);
        if (r[0] != 5 || r[1] != 0) throw new IOException("next relay refused");
        byte[] hb = host.getBytes(StandardCharsets.UTF_8);
        if (hb.length > 255) throw new IOException("host too long");
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(5);
        b.write(1);
        b.write(0);
        b.write(3);
        b.write(hb.length);
        b.write(hb);
        b.write(port >> 8);
        b.write(port & 255);
        o.write(b.toByteArray());
        o.flush();
        byte[] h = new byte[4];
        readFully(i, h);
        if (h[1] != 0) throw new IOException("next relay error " + h[1]);
        int skip;
        if (h[3] == 1) skip = 6;
        else if (h[3] == 4) skip = 18;
        else {
            int l = i.read();
            if (l < 0) throw new IOException("eof");
            skip = l + 2;
        }
        readFully(i, new byte[skip]);
    }

    private static void readFully(InputStream in, byte[] b) throws IOException {
        int off = 0;
        while (off < b.length) {
            int n = in.read(b, off, b.length - off);
            if (n < 0) throw new IOException("eof");
            off += n;
        }
    }

    private static void closeQuiet(Socket s) {
        try {
            if (s != null) s.close();
        } catch (IOException ignored) {
        }
    }
}
