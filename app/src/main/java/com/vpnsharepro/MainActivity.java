package com.vpnsharepro;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.LinkProperties;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.security.SecureRandom;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int VPN_REQUEST = 1001;
    private EditText linkInput;
    private CheckBox shareCheck;
    private TextView status, parsedInfo, proxyInfo;
    private String proxyPassword;
    private JSONObject parsedConfig;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        proxyPassword = getPreferences(MODE_PRIVATE).getString("proxy_password", null);
        if (proxyPassword == null) {
            byte[] b = new byte[12];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x));
            proxyPassword = s.toString();
            getPreferences(MODE_PRIVATE).edit().putString("proxy_password", proxyPassword).apply();
        }

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 24, 24, 24);
        page.setBackgroundColor(0xFFF4F6FA);

        TextView title = new TextView(this);
        title.setText("VPN Share Pro");
        title.setTextSize(26);
        title.setTextColor(0xFF17233A);
        page.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("粘贴节点或订阅地址 · 自动识别协议 · 一键连接");
        subtitle.setTextColor(0xFF667085);
        subtitle.setPadding(0, 4, 0, 16);
        page.addView(subtitle);

        status = new TextView(this);
        status.setText("状态：未连接");
        status.setTextSize(17);
        status.setTextColor(0xFF17233A);
        page.addView(status);

        TextView label = new TextView(this);
        label.setText("节点分享链接 / 订阅地址");
        label.setPadding(0, 18, 0, 6);
        page.addView(label);

        linkInput = new EditText(this);
        linkInput.setGravity(Gravity.TOP | Gravity.START);
        linkInput.setTextSize(14);
        linkInput.setMinLines(5);
        linkInput.setPadding(12, 12, 12, 12);
        linkInput.setHint("粘贴 vless://、vmess://、trojan://、ss:// 或订阅 URL");
        page.addView(linkInput, new LinearLayout.LayoutParams(-1, -2));

        Button paste = new Button(this);
        paste.setText("从剪贴板粘贴");
        paste.setOnClickListener(v -> pasteClipboard());
        page.addView(paste);

        Button parse = new Button(this);
        parse.setText("解析节点 / 订阅");
        parse.setOnClickListener(v -> parseInput());
        page.addView(parse);

        parsedInfo = new TextView(this);
        parsedInfo.setText("尚未解析节点");
        parsedInfo.setTextColor(0xFF344054);
        parsedInfo.setPadding(0, 8, 0, 8);
        page.addView(parsedInfo);

        shareCheck = new CheckBox(this);
        shareCheck.setText("允许同一 Wi-Fi 下的电脑使用手机代理");
        shareCheck.setChecked(false);
        shareCheck.setOnCheckedChangeListener((button, checked) -> refreshProxyInfo());
        page.addView(shareCheck);

        proxyInfo = new TextView(this);
        proxyInfo.setText("局域网代理：关闭");
        proxyInfo.setTextIsSelectable(true);
        proxyInfo.setPadding(0, 8, 0, 12);
        page.addView(proxyInfo);

        Button start = new Button(this);
        start.setText("连接 VPN");
        start.setOnClickListener(v -> requestStart());
        page.addView(start);

        Button stop = new Button(this);
        stop.setText("断开连接");
        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, XrayVpnService.class);
            i.setAction(XrayVpnService.ACTION_STOP);
            startService(i);
            status.setText("状态：正在断开");
        });
        page.addView(stop);

        TextView note = new TextView(this);
        note.setText("支持常见 VLESS、VMess、Trojan、Shadowsocks 分享链接及 Base64 订阅。节点仅在本机解析；订阅更新由本机直接获取。部分特殊传输参数或非标准订阅格式可能需要后续适配。请只在可信任的 Wi-Fi 网络开启代理共享。");
        note.setTextSize(12);
        note.setTextColor(0xFF667085);
        note.setPadding(0, 12, 0, 0);
        page.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        refreshProxyInfo();
        handleSharedIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleSharedIntent(intent);
    }

    private void handleSharedIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (shared == null && intent.getCharSequenceExtra(Intent.EXTRA_TEXT) != null)
            shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT).toString();
        if (shared != null && !shared.trim().isEmpty()) {
            linkInput.setText(shared.trim());
            parsedInfo.setText("已接收分享内容，正在解析…");
            parseInput();
        }
    }

    private void pasteClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip()) {
            ClipData d = cm.getPrimaryClip();
            if (d != null && d.getItemCount() > 0) {
                CharSequence t = d.getItemAt(0).coerceToText(this);
                if (t != null) linkInput.setText(t);
            }
        }
    }

    private void parseInput() {
        String raw = linkInput.getText().toString().trim();
        parsedInfo.setText("正在解析…");
        new Thread(() -> {
            try {
                JSONObject result = ProfileParser.parseInput(raw);
                runOnUiThread(() -> {
                    parsedConfig = result;
                    int count = result.optJSONArray("outbounds").length();
                    parsedInfo.setText("解析成功：识别到 " + count + " 个节点。可以连接 VPN。");
                    Toast.makeText(this, "节点解析成功", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    parsedConfig = null;
                    parsedInfo.setText("解析失败：" + (e.getMessage() == null ? "格式不受支持" : e.getMessage()));
                });
            }
        }, "profile-parser").start();
    }

    private void requestStart() {
        if (parsedConfig == null) {
            Toast.makeText(this, "请先粘贴并解析节点或订阅", Toast.LENGTH_LONG).show();
            return;
        }
        Intent permission = VpnService.prepare(this);
        if (permission != null) startActivityForResult(permission, VPN_REQUEST);
        else startVpnService();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_REQUEST) {
            if (resultCode == RESULT_OK) startVpnService();
            else status.setText("状态：未获得 VPN 权限");
        }
    }

    private void startVpnService() {
        Intent i = new Intent(this, XrayVpnService.class);
        i.setAction(XrayVpnService.ACTION_START);
        i.putExtra(XrayVpnService.EXTRA_CONFIG, parsedConfig.toString());
        i.putExtra(XrayVpnService.EXTRA_SHARE, shareCheck.isChecked());
        i.putExtra(XrayVpnService.EXTRA_PASSWORD, proxyPassword);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i);
        else startService(i);
        status.setText("状态：正在启动 Xray…");
        refreshProxyInfo();
    }

    private void refreshProxyInfo() {
        if (shareCheck == null || proxyInfo == null) return;
        if (!shareCheck.isChecked()) {
            proxyInfo.setText("局域网代理：关闭（默认）");
            return;
        }
        String ip = wifiIpAddress();
        proxyInfo.setText("手机 Wi-Fi IP：" + (ip.isEmpty() ? "未获取到，请确认已连接 Wi-Fi" : ip)
            + "\nSOCKS5：" + ip + ":10808\nHTTP：" + ip + ":10809"
            + "\n用户名：vpnshare\n密码：" + proxyPassword);
    }

    private String wifiIpAddress() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "";
            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
                LinkProperties links = cm.getLinkProperties(network);
                if (links == null) continue;
                for (android.net.LinkAddress link : links.getLinkAddresses()) {
                    java.net.InetAddress address = link.getAddress();
                    if (address instanceof java.net.Inet4Address && !address.isLoopbackAddress())
                        return address.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "";
    }
}
