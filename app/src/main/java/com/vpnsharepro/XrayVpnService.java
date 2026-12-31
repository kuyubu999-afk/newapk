package com.vpnsharepro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import org.json.JSONArray;
import org.json.JSONObject;
import go.Seq;
import libv2ray.CoreCallbackHandler;
import libv2ray.CoreController;
import libv2ray.Libv2ray;

public class XrayVpnService extends VpnService {
    public static final String ACTION_START = "com.vpnsharepro.START";
    public static final String ACTION_STOP = "com.vpnsharepro.STOP";
    public static final String EXTRA_CONFIG = "config";
    public static final String EXTRA_SHARE = "share";
    public static final String EXTRA_PASSWORD = "password";
    private static final String CHANNEL = "vpn_share_status";
    private static final int NOTIFICATION_ID = 71;
    private ParcelFileDescriptor vpnInterface;
    private CoreController controller;

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel c = new NotificationChannel(CHANNEL, "VPN Share Pro", NotificationManager.IMPORTANCE_LOW);
            NotificationManager m = getSystemService(NotificationManager.class);
            if (m != null) m.createNotificationChannel(c);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(intent.getAction())) {
            startForeground(NOTIFICATION_ID, notification("Starting Xray core"));
            String config = intent.getStringExtra(EXTRA_CONFIG);
            boolean share = intent.getBooleanExtra(EXTRA_SHARE, false);
            String password = intent.getStringExtra(EXTRA_PASSWORD);
            new Thread(() -> startVpn(config, share, password), "xray-start").start();
        }
        return START_NOT_STICKY;
    }

    private void startVpn(String raw, boolean share, String password) {
        try {
            stopCoreAndTun();
            if (raw == null || raw.trim().isEmpty()) throw new IllegalArgumentException("Profile is empty");
            if (password == null || password.length() < 16) throw new IllegalArgumentException("Proxy password is missing");
            JSONObject config = new JSONObject(raw);
            JSONArray outbounds = config.optJSONArray("outbounds");
            if (outbounds == null || outbounds.length() == 0) throw new IllegalArgumentException("Profile needs at least one outbound");

            Builder b = new Builder().setSession("VPN Share Pro").setMtu(1500)
                    .addAddress("10.0.85.2", 32).addRoute("0.0.0.0", 0).addDnsServer("1.1.1.1")
                    .addAddress("fd00:85::2", 128).addRoute("::", 0).addDnsServer("2606:4700:4700::1111");
            b.addDisallowedApplication(getPackageName());
            vpnInterface = b.establish();
            if (vpnInterface == null) throw new IllegalStateException("Android did not create the VPN interface");

            JSONArray inbounds = config.optJSONArray("inbounds");
            if (inbounds == null) inbounds = new JSONArray();
            inbounds.put(new JSONObject().put("tag", "vpnshare-tun").put("protocol", "tun").put("port", 0)
                    .put("settings", new JSONObject().put("name", "vpnshare0").put("MTU", 1500)));

            String listen = share ? "0.0.0.0" : "127.0.0.1";
            JSONArray accounts = new JSONArray().put(new JSONObject().put("user", "vpnshare").put("pass", password));
            JSONObject socksSettings = new JSONObject().put("auth", "password").put("accounts", accounts)
                    .put("udp", true).put("userLevel", 0);
            inbounds.put(new JSONObject().put("tag", "vpnshare-socks").put("listen", listen)
                    .put("port", 10808).put("protocol", "socks").put("settings", socksSettings));
            JSONObject httpSettings = new JSONObject().put("accounts", accounts).put("userLevel", 0);
            inbounds.put(new JSONObject().put("tag", "vpnshare-http").put("listen", listen)
                    .put("port", 10809).put("protocol", "http").put("settings", httpSettings));
            config.put("inbounds", inbounds);

            // Route LAN proxy requests explicitly through the first usable configured node.
            String proxyOutboundTag = null;
            for (int i = 0; i < outbounds.length(); i++) {
                JSONObject candidate = outbounds.optJSONObject(i);
                if (candidate == null) continue;
                String protocol = candidate.optString("protocol", "");
                if (!"blackhole".equals(protocol) && !"dns".equals(protocol)) {
                    proxyOutboundTag = candidate.optString("tag", "");
                    if (proxyOutboundTag.isEmpty()) {
                        proxyOutboundTag = "vpnshare-selected-outbound";
                        candidate.put("tag", proxyOutboundTag);
                    }
                    break;
                }
            }
            if (proxyOutboundTag == null) throw new IllegalArgumentException("No usable proxy outbound found");
            JSONObject routing = config.optJSONObject("routing");
            if (routing == null) routing = new JSONObject();
            JSONArray rules = routing.optJSONArray("rules");
            if (rules == null) rules = new JSONArray();
            JSONArray updatedRules = new JSONArray();
            updatedRules.put(new JSONObject().put("type", "field")
                    .put("inboundTag", new JSONArray().put("vpnshare-socks").put("vpnshare-http"))
                    .put("outboundTag", proxyOutboundTag));
            for (int i = 0; i < rules.length(); i++) updatedRules.put(rules.get(i));
            routing.put("rules", updatedRules);
            config.put("routing", routing);

            Seq.setContext(getApplicationContext());
            Libv2ray.initCoreEnv(getFilesDir().getAbsolutePath(), "");
            controller = Libv2ray.newCoreController(new CoreCallbackHandler() {
                @Override public long startup() { updateNotification("VPN connected"); return 0L; }
                @Override public long shutdown() { updateNotification("VPN stopped"); return 0L; }
                @Override public long onEmitStatus(long code, String message) {
                    updateNotification(message == null ? "VPN status changed" : message);
                    return 0L;
                }
            });
            controller.startLoop(config.toString(), vpnInterface.getFd());
            updateNotification(share ? "VPN connected · LAN proxy enabled" : "VPN connected · LAN sharing off");
        } catch (Exception e) {
            stopCoreAndTun();
            updateNotification("VPN start failed: " + safeMessage(e));
            stopSelf();
        }
    }

    private synchronized void stopCoreAndTun() {
        if (controller != null) {
            try { controller.stopLoop(); } catch (Exception ignored) {}
            controller = null;
        }
        if (vpnInterface != null) {
            try { vpnInterface.close(); } catch (Exception ignored) {}
            vpnInterface = null;
        }
    }

    private void stopVpn() {
        stopCoreAndTun();
        stopForeground(true);
    }

    @Override public void onRevoke() {
        stopVpn();
        stopSelf();
        super.onRevoke();
    }

    @Override public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return super.onBind(intent); }

    private Notification notification(String message) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, XrayVpnService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent ps = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return n.setSmallIcon(android.R.drawable.stat_sys_warning).setContentTitle("VPN Share Pro")
                .setContentText(message).setContentIntent(pi).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stop", ps).build()).build();
    }

    private void updateNotification(String message) {
        NotificationManager m = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (m != null) m.notify(NOTIFICATION_ID, notification(message));
    }

    private String safeMessage(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
