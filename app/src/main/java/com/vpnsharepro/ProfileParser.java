package com.vpnsharepro;

import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ProfileParser {
    private ProfileParser() {}

    public static JSONObject parseInput(String input) throws Exception {
        String value = input == null ? "" : input.trim();
        if (value.isEmpty()) throw new IllegalArgumentException("请粘贴节点链接或订阅地址");
        if (value.startsWith("{")) {
            JSONObject raw = new JSONObject(value);
            if (raw.optJSONArray("outbounds") == null || raw.optJSONArray("outbounds").length() == 0)
                throw new IllegalArgumentException("JSON 配置中没有 outbounds");
            return raw;
        }
        if (value.startsWith("https://") || value.startsWith("http://")) value = fetchSubscription(value);
        List<String> links = extractLinks(value);
        if (links.isEmpty()) {
            String decoded = decodeSubscription(value);
            links = extractLinks(decoded);
        }
        JSONArray outbounds = new JSONArray();
        for (String link : links) {
            JSONObject outbound = parseLink(link);
            if (outbound != null) outbounds.put(outbound);
        }
        if (outbounds.length() == 0) throw new IllegalArgumentException("没有识别到支持的节点。请检查链接或订阅内容。");
        JSONObject config = new JSONObject();
        config.put("log", new JSONObject().put("loglevel", "warning"));
        config.put("inbounds", new JSONArray());
        config.put("outbounds", outbounds);
        config.put("routing", new JSONObject().put("domainStrategy", "AsIs"));
        return config;
    }

    private static String fetchSubscription(String address) throws Exception {
        URL url = new URL(address);
        if (!"https".equalsIgnoreCase(url.getProtocol()) && !"http".equalsIgnoreCase(url.getProtocol()))
            throw new IllegalArgumentException("订阅地址只支持 HTTP/HTTPS");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "VPN-Share-Pro/0.3");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalArgumentException("订阅下载失败，HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 2 * 1024 * 1024) throw new IllegalArgumentException("订阅内容超过 2 MB，已停止读取");
                out.write(buf, 0, n);
            }
            in.close();
            return new String(out.toByteArray(), StandardCharsets.UTF_8).trim();
        } finally { c.disconnect(); }
    }

    private static List<String> extractLinks(String text) {
        List<String> result = new ArrayList<>();
        String[] lines = text.split("[\\r\\n]+");
        for (String line : lines) {
            String s = line.trim();
            if (s.startsWith("vless://") || s.startsWith("vmess://") ||
                s.startsWith("trojan://") || s.startsWith("ss://")) result.add(s);
        }
        return result;
    }

    private static String decodeSubscription(String text) {
        try {
            String compact = text.replaceAll("\\s+", "");
            byte[] bytes = Base64.decode(compact, Base64.DEFAULT);
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }

    private static JSONObject parseLink(String link) throws Exception {
        if (link.startsWith("vmess://")) return parseVmess(link);
        URI u = new URI(link);
        String scheme = u.getScheme().toLowerCase(Locale.ROOT);
        if ("vless".equals(scheme)) return parseVless(u);
        if ("trojan".equals(scheme)) return parseTrojan(u);
        if ("ss".equals(scheme)) return parseShadowsocks(u, link);
        return null;
    }

    private static JSONObject parseVless(URI u) throws Exception {
        String uuid = decode(u.getRawUserInfo());
        String host = u.getHost();
        int port = u.getPort();
        if (uuid.isEmpty() || host == null || port < 1) throw new IllegalArgumentException("VLESS 链接缺少 UUID、服务器或端口");
        Map<String,String> q = query(u.getRawQuery());
        JSONObject user = new JSONObject().put("id", uuid).put("encryption", q.getOrDefault("encryption", "none"));
        if (q.containsKey("flow") && !q.get("flow").isEmpty()) user.put("flow", q.get("flow"));
        JSONObject settings = new JSONObject().put("vnext", new JSONArray().put(
            new JSONObject().put("address", host).put("port", port).put("users", new JSONArray().put(user))));
        JSONObject stream = streamSettings(q);
        return outbound("vless", settings, stream, fragment(u));
    }

    private static JSONObject parseTrojan(URI u) throws Exception {
        String password = decode(u.getRawUserInfo());
        String host = u.getHost();
        int port = u.getPort();
        if (password.isEmpty() || host == null || port < 1) throw new IllegalArgumentException("Trojan 链接缺少密码、服务器或端口");
        Map<String,String> q = query(u.getRawQuery());
        JSONObject settings = new JSONObject().put("servers", new JSONArray().put(
            new JSONObject().put("address", host).put("port", port).put("password", password)));
        Map<String,String> tls = new LinkedHashMap<>(q);
        if (!tls.containsKey("security")) tls.put("security", "tls");
        return outbound("trojan", settings, streamSettings(tls), fragment(u));
    }

    private static JSONObject parseVmess(String link) throws Exception {
        String encoded = link.substring("vmess://".length()).trim();
        String json = new String(Base64.decode(padBase64(encoded), Base64.DEFAULT), StandardCharsets.UTF_8);
        JSONObject v = new JSONObject(json);
        String host = v.optString("add", "");
        String id = v.optString("id", "");
        int port = parsePort(v.opt("port"));
        if (host.isEmpty() || id.isEmpty() || port < 1) throw new IllegalArgumentException("VMess 节点缺少服务器、UUID 或端口");
        JSONObject user = new JSONObject().put("id", id).put("alterId", v.optInt("aid", 0))
            .put("security", nonEmpty(v.optString("scy", "auto"), "auto"));
        JSONObject settings = new JSONObject().put("vnext", new JSONArray().put(
            new JSONObject().put("address", host).put("port", port).put("users", new JSONArray().put(user))));
        Map<String,String> q = new LinkedHashMap<>();
        q.put("type", v.optString("net", "tcp"));
        q.put("security", "tls".equalsIgnoreCase(v.optString("tls", "")) ? "tls" : "none");
        q.put("host", v.optString("host", ""));
        q.put("path", v.optString("path", ""));
        q.put("sni", v.optString("sni", ""));
        q.put("fp", v.optString("fp", ""));
        q.put("alpn", v.optString("alpn", ""));
        JSONObject result = outbound("vmess", settings, streamSettings(q), v.optString("ps", "VMess"));
        return result;
    }

    private static JSONObject parseShadowsocks(URI u, String original) throws Exception {
        String host = u.getHost();
        int port = u.getPort();
        String userInfo = u.getRawUserInfo();
        if ((host == null || port < 1) && original.length() > 5) {
            String body = original.substring(5).split("[?#]", 2)[0];
            String decoded = new String(Base64.decode(padBase64(body), Base64.DEFAULT), StandardCharsets.UTF_8);
            int at = decoded.lastIndexOf('@');
            if (at > 0) {
                String[] hp = decoded.substring(at + 1).split(":", 2);
                String[] mp = decoded.substring(0, at).split(":", 2);
                if (hp.length == 2 && mp.length == 2) {
                    host = hp[0]; port = Integer.parseInt(hp[1]);
                    userInfo = Base64.encodeToString((mp[0] + ":" + mp[1]).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                }
            }
        }
        String methodPassword = userInfo == null ? "" : decodeMaybeBase64(userInfo);
        int colon = methodPassword.indexOf(':');
        if (host == null || port < 1 || colon < 1) throw new IllegalArgumentException("暂不支持这种 Shadowsocks 分享格式");
        JSONObject server = new JSONObject().put("address", host).put("port", port)
            .put("method", methodPassword.substring(0, colon)).put("password", methodPassword.substring(colon + 1));
        JSONObject settings = new JSONObject().put("servers", new JSONArray().put(server));
        return outbound("shadowsocks", settings, new JSONObject(), fragment(u));
    }

    private static JSONObject streamSettings(Map<String,String> q) throws Exception {
        String network = q.getOrDefault("type", q.getOrDefault("network", "tcp"));
        String security = q.getOrDefault("security", "none");
        JSONObject stream = new JSONObject().put("network", network).put("security", security);
        if ("tls".equalsIgnoreCase(security)) {
            JSONObject tls = new JSONObject();
            putIf(tls, "serverName", q.getOrDefault("sni", q.getOrDefault("host", "")));
            putIf(tls, "fingerprint", q.getOrDefault("fp", ""));
            if (q.containsKey("alpn")) tls.put("alpn", new JSONArray().put(q.get("alpn")));
            stream.put("tlsSettings", tls);
        } else if ("reality".equalsIgnoreCase(security)) {
            JSONObject reality = new JSONObject();
            putIf(reality, "serverName", q.getOrDefault("sni", ""));
            putIf(reality, "fingerprint", q.getOrDefault("fp", "chrome"));
            putIf(reality, "publicKey", q.getOrDefault("pbk", ""));
            putIf(reality, "shortId", q.getOrDefault("sid", ""));
            putIf(reality, "spiderX", q.getOrDefault("spx", ""));
            stream.put("realitySettings", reality);
        }
        if ("ws".equalsIgnoreCase(network)) {
            JSONObject ws = new JSONObject();
            putIf(ws, "path", q.getOrDefault("path", ""));
            if (!q.getOrDefault("host", "").isEmpty()) ws.put("headers", new JSONObject().put("Host", q.get("host")));
            stream.put("wsSettings", ws);
        } else if ("grpc".equalsIgnoreCase(network)) {
            JSONObject grpc = new JSONObject();
            putIf(grpc, "serviceName", q.getOrDefault("serviceName", q.getOrDefault("service-name", "")));
            stream.put("grpcSettings", grpc);
        } else if ("httpupgrade".equalsIgnoreCase(network)) {
            JSONObject h = new JSONObject();
            putIf(h, "path", q.getOrDefault("path", ""));
            putIf(h, "host", q.getOrDefault("host", ""));
            stream.put("httpupgradeSettings", h);
        }
        return stream;
    }

    private static JSONObject outbound(String protocol, JSONObject settings, JSONObject stream, String tag) throws Exception {
        JSONObject o = new JSONObject().put("tag", nonEmpty(tag, protocol)).put("protocol", protocol).put("settings", settings);
        if (stream.length() > 0) o.put("streamSettings", stream);
        return o;
    }
    private static Map<String,String> query(String raw) throws Exception {
        Map<String,String> m = new LinkedHashMap<>();
        if (raw == null) return m;
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            m.put(URLDecoder.decode(kv[0], "UTF-8"), kv.length > 1 ? URLDecoder.decode(kv[1], "UTF-8") : "");
        }
        return m;
    }
    private static String decode(String s) throws Exception {
        return s == null ? "" : URLDecoder.decode(s, "UTF-8");
    }
    private static String decodeMaybeBase64(String s) {
        try { return new String(Base64.decode(padBase64(s), Base64.DEFAULT), StandardCharsets.UTF_8); }
        catch (Exception e) { return s; }
    }
    private static String padBase64(String s) {
        String v = s.replace('-', '+').replace('_', '/');
        while (v.length() % 4 != 0) v += "=";
        return v;
    }
    private static int parsePort(Object p) {
        try { return Integer.parseInt(String.valueOf(p)); } catch (Exception e) { return -1; }
    }
    private static String fragment(URI u) throws Exception {
        return u.getRawFragment() == null ? "" : URLDecoder.decode(u.getRawFragment(), "UTF-8");
    }
    private static String nonEmpty(String s, String fallback) { return s == null || s.isEmpty() ? fallback : s; }
    private static void putIf(JSONObject o, String k, String v) throws Exception { if (v != null && !v.isEmpty()) o.put(k, v); }
}