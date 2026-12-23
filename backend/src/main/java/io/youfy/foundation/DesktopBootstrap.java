package io.youfy.foundation;

import io.youfy.YouFyApplication;
import io.youfy.storage.NativeStorage;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

public final class DesktopBootstrap {
    private DesktopBootstrap() {}

    public static void run() throws IOException {
        var json = JsonMapper.builder().build();
        String line = readLine(System.in);
        if (line == null) throw new IOException("Bootstrap ausente.");
        var message = json.readTree(line);
        if (!"bootstrap".equals(message.path("type").asString())) throw new IOException("Bootstrap inválido.");
        var credentials = new LoopbackCredentials(message.path("controlToken").asString(), message.path("sessionToken").asString());
        Path dataRoot = Path.of(message.path("dataDirectory").asString());
        if (!dataRoot.isAbsolute()) throw new IOException("Diretório de dados inválido.");
        WindowsProcessJob.containCurrentProcess();
        DataArea.createDirectories(dataRoot);

        var builder = new SpringApplicationBuilder(YouFyApplication.class).profiles("desktop")
            .properties("spring.main.banner-mode=off")
            .initializers(ctx -> ctx.getBeanFactory().registerSingleton("loopbackCredentials", credentials));
        if (message.path("development").asBoolean()) builder.profiles("development");
        try (var context = (ServletWebServerApplicationContext) builder.run(
            "--youfy.data-dir=" + dataRoot, "--logging.file.name=" + dataRoot.resolve("logs/backend.log"))) {
            context.getBean(io.youfy.settings.Settings.class).initializeMusicFolder(message.path("musicDirectory").asString(""));
            var announce = Map.of("type", "ready", "apiVersion", "1",
                "port", context.getWebServer().getPort(), "generation", UUID.randomUUID().toString());
            System.out.println(json.writeValueAsString(announce));
            System.out.flush();
            var storage = context.getBean(NativeStorage.class);
            // Main closes the private pipe on graceful exit and the OS closes it if Main crashes.
            for (String command; (command = readLine(System.in)) != null;) {
                var request = json.readTree(command);
                String correlation = UUID.fromString(request.path("requestId").asString()).toString();
                System.out.println(json.writeValueAsString(Map.of("type", "control-result", "requestId", correlation,
                    "result", storage.command(request))));
                System.out.flush();
            }
        }
    }

    private static String readLine(InputStream stream) throws IOException {
        var bytes = new ByteArrayOutputStream();
        for (int value; (value = stream.read()) != -1;) {
            if (value == '\n') return bytes.toString(StandardCharsets.UTF_8);
            if (bytes.size() >= 8192) throw new IOException("Mensagem de controle muito longa.");
            bytes.write(value);
        }
        return null;
    }
}
