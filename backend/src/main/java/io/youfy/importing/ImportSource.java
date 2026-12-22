package io.youfy.importing;

import java.net.URI;
import java.util.List;
import java.util.Map;

interface ImportSource {
    record Video(String id, String title, String channel, Long durationMs, URI thumbnail,
                 Map<String, Object> metadata, Double audioBitrate) {}
    record Batch(List<Video> videos, boolean partial, boolean limited) {}
    record Thumbnail(byte[] bytes, String contentType) {}
    Batch inspect(YouTubeLink link) throws Exception;
    default Thumbnail thumbnail(URI uri) throws Exception { return null; }
}
