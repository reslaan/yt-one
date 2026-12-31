package com.reslan.ytone.filter;

/** What a request loads. A set of bits, because WebView doesn't always tell which one it is. */
public final class Type {
    public static final int SCRIPT = 1, IMAGE = 2, STYLE = 4, XHR = 8, FRAME = 16, FONT = 32, MEDIA = 64,
            SOCKET = 128, PING = 256, OTHER = 512, POPUP = 1024;
    static final int DOCUMENT = 2048;
    static final int DEFAULT = SCRIPT | IMAGE | STYLE | XHR | FRAME | FONT | MEDIA | SOCKET | PING | OTHER;

    private Type() {}

    static int fromOption(String name) {
        switch (name) {
            case "script": return SCRIPT;
            case "image": return IMAGE;
            case "stylesheet": case "css": return STYLE;
            case "xmlhttprequest": case "xhr": return XHR;
            case "subdocument": case "frame": return FRAME;
            case "font": return FONT;
            case "media": return MEDIA;
            case "websocket": return SOCKET;
            case "ping": case "beacon": return PING;
            case "other": case "object": return OTHER;
            case "popup": return POPUP;
            case "document": case "doc": return DOCUMENT;
            default: return 0;
        }
    }

    /** Best guess from what WebView gives: the Accept header, the extension and a few other headers. */
    public static int guess(String url, String accept, boolean range, boolean ajax) {
        String a = accept == null ? "" : accept;
        if (a.startsWith("text/html")) return FRAME;
        if (a.startsWith("image/")) return IMAGE;
        if (a.startsWith("text/css")) return STYLE;
        if (range) return MEDIA;
        int end = url.length();
        int q = url.indexOf('?');
        if (q >= 0) end = q;
        int dot = url.lastIndexOf('.', end - 1);
        String ext = dot > url.lastIndexOf('/', end - 1) && end - dot <= 6 ? url.substring(dot + 1, end) : "";
        switch (ext) {
            case "js": case "mjs": return SCRIPT;
            case "css": return STYLE;
            case "gif": case "png": case "jpg": case "jpeg": case "webp": case "svg": case "avif": case "ico": return IMAGE;
            case "woff": case "woff2": case "ttf": case "otf": return FONT;
            case "mp4": case "webm": case "m3u8": case "mp3": case "ts": case "m4a": return MEDIA | XHR;
            default: return ajax ? XHR : SCRIPT | XHR | PING | OTHER;
        }
    }
}
