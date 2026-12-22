package io.youfy.importing;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ImportSessionTest {
    @Test void identifiesDuplicatesAndKeepsPartialAndEmptyPlaylists() throws Exception {
        ImportSource source = link -> link.id().equals("PLempty")
            ? new ImportSource.Batch(List.of(), false, false)
            : new ImportSource.Batch(List.of(new ImportSource.Video("abcdefghijk", "Título", null,
                1200L, null, null, null)), link.playlist(), false);
        try (var sessions = new ImportSessions(source)) {
            var created = sessions.create(List.of("https://youtu.be/abcdefghijk", "https://www.youtube.com/playlist?list=PLpartial",
                "https://www.youtube.com/playlist?list=PLempty", "https://example.org/watch?v=abcdefghijk", "texto"));
            var current = sessions.find(created.id());
            for (int i = 0; i < 100 && !current.status().equals("completed"); i++) {
                Thread.sleep(20);
                current = sessions.find(created.id());
            }
            assertEquals("completed", current.status());
            assertNull(current.items().getFirst().issue());
            assertEquals(List.of("DUPLICATE", "PLAYLIST_PARTIAL", "PLAYLIST_EMPTY", "UNSUPPORTED_SOURCE", "INVALID_URL"),
                current.items().subList(1, 6).stream().map(ImportSessions.Item::issue).toList());
        }
    }

    @Test void restrictsNetworkTargetsBeforeConnecting() throws Exception {
        assertTrue(RestrictedProxy.allowedHost("i.ytimg.com"));
        assertFalse(RestrictedProxy.allowedHost("youtube.com.example.org"));
        assertFalse(RestrictedProxy.allowedHost("127.0.0.1"));
        for (String host : List.of("127.0.0.1", "10.0.0.1", "169.254.169.254", "100.64.0.1", "::1", "fc00::1")) {
            assertFalse(RestrictedProxy.publicAddress(java.net.InetAddress.getByName(host)));
        }
    }

    @Test void keepsOnlyAvailableMetadataAndValidatesImageBytes() throws Exception {
        var adapter = new YtDlpImportSource(".", ".");
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        var video = adapter.video(json.readTree("""
            {"id":"abcdefghijk","title":"Vídeo","artist":"Artista","abr":128,"duration":2.1,
             "thumbnail":"https://127.0.0.1/private.png"}
            """));
        assertEquals(2100L, video.durationMs());
        assertEquals(128.0, video.audioBitrate());
        assertEquals(java.util.Map.of("title", "Vídeo", "artist", "Artista"), video.metadata());
        assertNull(video.thumbnail());
        assertNull(adapter.validateImage(new byte[]{1, 2}));
        var bytes = new java.io.ByteArrayOutputStream();
        var image = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        assertTrue(javax.imageio.ImageIO.write(image, "png", bytes));
        assertEquals("image/png", adapter.validateImage(bytes.toByteArray()).contentType());
    }
}
