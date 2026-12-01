package com.inhouse.whatsapp;

import android.net.Uri;
import java.util.Arrays;
import java.util.List;

enum Provider {
    WHATSAPP("WhatsApp", "https://web.whatsapp.com/", "web.whatsapp.com",
        Arrays.asList("com.whatsapp", "com.whatsapp.w4b")),
    TELEGRAM("Telegram", "https://web.telegram.org/k/", "web.telegram.org",
        Arrays.asList("org.telegram.messenger", "org.telegram.messenger.web"));

    final String label;
    final String home;
    final String host;
    final List<String> packages;

    Provider(String label, String home, String host, List<String> packages) {
        this.label = label;
        this.home = home;
        this.host = host;
        this.packages = packages;
    }

    static Provider forPackage(String pkg) {
        for (Provider provider : values()) {
            if (provider.packages.contains(pkg)) return provider;
        }
        return null;
    }

    static Provider fromName(String value) {
        return TELEGRAM.name().equals(value) ? TELEGRAM : WHATSAPP;
    }

    static boolean https(Uri uri) {
        return "https".equals(uri.getScheme()) && uri.getHost() != null
            && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    boolean allows(Uri uri) {
        return https(uri) && host.equals(uri.getHost());
    }

    String normalize(String input) {
        String value = input.trim();
        if (value.isEmpty() || value.length() > 2048) return "";
        return this == TELEGRAM ? telegramLink(value) : whatsappLink(value);
    }

    private String whatsappLink(String value) {
        if (value.matches("\\+?[0-9][0-9 .()\\-]*")) {
            return whatsappNumber(value.replaceAll("[^0-9]", ""));
        }
        Uri uri = Uri.parse(value);
        if (!https(uri)) return "";
        String path = uri.getPath();
        if (path == null) return "";
        if ("wa.me".equals(uri.getHost()) && path.matches("/[0-9]+/?")) {
            return whatsappNumber(path.replaceAll("[^0-9]", ""));
        }
        if (allows(uri) && "/send".equals(path)) {
            return whatsappNumber(uri.getQueryParameter("phone"));
        }
        if ("chat.whatsapp.com".equals(uri.getHost()) && path.matches("/[a-zA-Z0-9_-]+/?")) {
            return "https://chat.whatsapp.com" + path;
        }
        return "";
    }

    private String whatsappNumber(String number) {
        return number != null && number.matches("[1-9][0-9]{5,14}") ? home + "send?phone=" + number : "";
    }

    private String telegramLink(String value) {
        if (value.matches("@[A-Za-z0-9_]{3,32}")) {
            return telegramAddress("tg://resolve?domain=" + value.substring(1));
        }
        Uri uri = Uri.parse(value);
        if (!https(uri)) return "";
        String path = uri.getPath();
        String fragment = uri.getFragment();
        if (allows(uri) && path != null && path.matches("/[ak]/?") && fragment != null
                && fragment.matches("(?:@?[A-Za-z][A-Za-z0-9_]{2,31}|-?[0-9]{1,20})")) {
            return "https://web.telegram.org/" + path.charAt(1) + "/#" + fragment;
        }
        if (!"t.me".equals(uri.getHost()) || path == null) return "";
        if (path.matches("/[A-Za-z][A-Za-z0-9_]{2,31}/?")) {
            return telegramAddress("tg://resolve?domain=" + path.replace("/", ""));
        }
        if (path.matches("/(?:\\+|joinchat/)[A-Za-z0-9_-]+/?")) {
            return telegramAddress("tg://join?invite=" + path.replaceFirst("^/(?:\\+|joinchat/)", "").replace("/", ""));
        }
        return "";
    }

    private String telegramAddress(String address) {
        return home + "#?tgaddr=" + Uri.encode(address);
    }
}
