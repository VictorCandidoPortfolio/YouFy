package io.youfy.importing;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

record YouTubeLink(String id, boolean playlist) {
    private static final Set<String> HOSTS = Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be");
    static boolean videoId(String id) { return id != null && id.matches("[A-Za-z0-9_-]{11}"); }
    static YouTubeLink parse(String raw) {
        if (raw == null || raw.length() > 2048) throw new IllegalArgumentException("INVALID_URL");
        URI url;
        try { url = URI.create(raw.strip()); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("INVALID_URL"); }
        if (!Set.of("http", "https").contains(url.getScheme() == null ? "" : url.getScheme().toLowerCase(java.util.Locale.ROOT))
            || url.getHost() == null || url.getRawUserInfo() != null || url.getPort() != -1)
            throw new IllegalArgumentException("INVALID_URL");
        String host = url.getHost().toLowerCase(java.util.Locale.ROOT);
        if (!HOSTS.contains(host)) throw new IllegalArgumentException("UNSUPPORTED_SOURCE");
        String path = url.getPath();
        if (path.equals("/playlist") && !host.equals("youtu.be")) {
            String list = parameter(url, "list");
            if (list != null && list.matches("[A-Za-z0-9_-]{2,128}")) return new YouTubeLink(list, true);
        }
        String video = host.equals("youtu.be") ? path.substring(Math.min(1, path.length()))
            : path.equals("/watch") ? parameter(url, "v")
            : path.matches("/(?:shorts|live|embed)/[^/]+") ? path.substring(path.lastIndexOf('/') + 1) : null;
        if (!videoId(video)) throw new IllegalArgumentException("INVALID_URL");
        return new YouTubeLink(video, false);
    }

    private static String parameter(URI url, String name) {
        if (url.getRawQuery() == null) return null;
        String found = null;
        for (String part : url.getRawQuery().split("&")) {
            if (part.startsWith(name + "=")) {
                if (found != null) throw new IllegalArgumentException("INVALID_URL");
                found = URLDecoder.decode(part.substring(name.length() + 1), StandardCharsets.UTF_8);
            }
        }
        return found;
    }

    String url() { return "https://www.youtube.com/" + (playlist ? "playlist?list=" : "watch?v=") + id; }
}
