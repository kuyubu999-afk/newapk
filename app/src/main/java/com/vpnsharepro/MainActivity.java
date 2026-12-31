package com.vpnsharepro;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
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

public class MainActivity extends Activity {
    private static final int VPN_REQUEST = 1001;
    private EditText configInput;
    private CheckBox shareCheck;
    private TextView status;
    private String proxyPassword;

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
        subtitle.setText("Android 10+ · Integrated Xray VPN + LAN proxy");
        subtitle.setTextColor(0xFF667085);
        subtitle.setPadding(0, 4, 0, 16);
        page.addView(subtitle);

        status = new TextView(this);
        status.setText("Status: stopped");
        status.setTextSize(17);
        status.setTextColor(0xFF17233A);
        page.addView(status);

        TextView label = new TextView(this);
        label.setText("Paste a complete Xray JSON profile (with at least one valid outbound):");
        label.setPadding(0, 18, 0, 6);
        page.addView(label);

        configInput = new EditText(this);
        configInput.setGravity(Gravity.TOP | Gravity.START);
        configInput.setTextSize(12);
        configInput.setMinLines(9);
        configInput.setPadding(12, 12, 12, 12);
        configInput.setHint("{\"outbounds\":[{\"protocol\":\"freedom\",\"tag\":\"direct\"}]}");
        page.addView(configInput, new LinearLayout.LayoutParams(-1, 0, 1f));

        shareCheck = new CheckBox(this);
        shareCheck.setText("Enable HTTP + SOCKS5 sharing on this Wi-Fi");
        shareCheck.setChecked(false);
        page.addView(shareCheck);

        TextView proxyInfo = new TextView(this);
        proxyInfo.setText("Proxy login (only when sharing is enabled)\nUser: vpnshare\nPassword: " + proxyPassword
                + "\nSOCKS5 port: 10808 · HTTP port: 10809");
        proxyInfo.setTextIsSelectable(true);
        proxyInfo.setPadding(0, 8, 0, 12);
        page.addView(proxyInfo);

        Button start = new Button(this);
        start.setText("Start VPN");
        start.setOnClickListener(v -> requestStart());
        page.addView(start);

        Button stop = new Button(this);
        stop.setText("Stop VPN");
        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, XrayVpnService.class);
            i.setAction(XrayVpnService.ACTION_STOP);
            startService(i);
            status.setText("Status: stopping");
        });
        page.addView(stop);

        TextView note = new TextView(this);
        note.setText("LAN sharing is disabled by default and requires proxy authentication. Use only a trusted Wi-Fi network. The direct-outbound JSON example is not an encrypted VPN profile. The profile is not saved by this screen.");
        note.setTextSize(12);
        note.setTextColor(0xFF667085);
        note.setPadding(0, 12, 0, 0);
        page.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void requestStart() {
        String config = configInput.getText().toString().trim();
        if (config.isEmpty()) {
            Toast.makeText(this, "Paste an Xray JSON profile first.", Toast.LENGTH_LONG).show();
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
            else status.setText("Status: VPN permission not granted");
        }
    }

    private void startVpnService() {
        Intent i = new Intent(this, XrayVpnService.class);
        i.setAction(XrayVpnService.ACTION_START);
        i.putExtra(XrayVpnService.EXTRA_CONFIG, configInput.getText().toString().trim());
        i.putExtra(XrayVpnService.EXTRA_SHARE, shareCheck.isChecked());
        i.putExtra(XrayVpnService.EXTRA_PASSWORD, proxyPassword);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i);
        else startService(i);
        status.setText("Status: starting Xray core…");
    }
}
