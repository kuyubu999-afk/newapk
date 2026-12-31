package com.vpnsharepro;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.LinkProperties;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;

public class MainActivity extends Activity {
    private TextView status;
    private TextView details;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 28, 24, 24);
        page.setBackgroundColor(0xFFF4F6FA);

        TextView heading = new TextView(this);
        heading.setText("VPN Share Pro");
        heading.setTextSize(26);
        heading.setTextColor(0xFF17233A);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(heading);

        TextView subtitle = new TextView(this);
        subtitle.setText("Network status · Android 10+");
        subtitle.setTextSize(14);
        subtitle.setTextColor(0xFF637083);
        page.addView(subtitle);

        status = new TextView(this);
        status.setTextSize(18);
        status.setTextColor(0xFF17233A);
        status.setPadding(0, 28, 0, 16);
        page.addView(status);

        details = new TextView(this);
        details.setTextSize(15);
        details.setTextColor(0xFF344054);
        details.setLineSpacing(8, 1f);
        page.addView(details);

        Button refresh = new Button(this);
        refresh.setText("Refresh status");
        refresh.setOnClickListener(v -> refreshStatus());
        page.addView(refresh);

        TextView note = new TextView(this);
        note.setText("Prototype only: this build reports Android network state. It does not create a VPN tunnel or share/forward proxy traffic.");
        note.setTextSize(12);
        note.setTextColor(0xFF667085);
        note.setPadding(0, 24, 0, 0);
        page.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        refreshStatus();
    }

    @SuppressWarnings("deprecation")
    private void refreshStatus() {
        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        boolean vpnActive = false;
        boolean wifiConnected = false;
        String localAddress = "Unavailable";
        String transport = "No active network";

        if (cm != null) {
            Network active = cm.getActiveNetwork();
            if (active != null) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                if (caps != null) {
                    vpnActive = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    wifiConnected = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transport = "Wi-Fi";
                    else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transport = "Mobile data";
                    else if (vpnActive) transport = "VPN";
                    else transport = "Other";
                }
            }

            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    LinkProperties props = cm.getLinkProperties(network);
                    if (props != null) {
                        for (LinkAddress link : props.getLinkAddresses()) {
                            InetAddress address = link.getAddress();
                            if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                                localAddress = address.getHostAddress();
                                break;
                            }
                        }
                    }
                }
            }
        }

        status.setText(vpnActive ? "VPN transport detected" : "No active VPN transport detected");
        details.setText(
                "Active network: " + transport + "\n" +
                "Wi-Fi connected: " + (wifiConnected ? "Yes" : "No") + "\n" +
                "VPN transport: " + (vpnActive ? "Detected" : "Not detected") + "\n" +
                "Wi-Fi local IP: " + localAddress + "\n\n" +
                "Note: Android reporting a VPN transport does not prove that hotspot or LAN clients are routed through it."
        );
    }
}
