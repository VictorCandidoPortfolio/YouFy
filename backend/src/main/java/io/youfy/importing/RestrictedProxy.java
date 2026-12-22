package io.youfy.importing;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.*;

final class RestrictedProxy implements AutoCloseable {
    private final ServerSocket server = new ServerSocket();
    private final ExecutorService tasks = Executors.newVirtualThreadPerTaskExecutor();
    private final Semaphore capacity = new Semaphore(12);
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();

    RestrictedProxy() throws IOException {
        server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 12);
        tasks.submit(this::accept);
    }

    InetSocketAddress address() { return new InetSocketAddress("127.0.0.1", server.getLocalPort()); }

    static boolean allowedHost(String host) {
        return host != null && (host.equals("youtubei.googleapis.com") || host.equals("www.youtube-nocookie.com")
            || Set.of("youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com", "googleusercontent.com")
                .stream().anyMatch(domain -> host.equals(domain) || host.endsWith("." + domain)));
    }

    static boolean publicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
            || address.isSiteLocalAddress() || address.isMulticastAddress()) return false;
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 255, second = bytes[1] & 255;
        if (bytes.length == 16) return (first & 224) == 32 && !(first == 32 && second == 1
            && ((bytes[2] & 255) < 2 || ((bytes[2] & 255) == 13 && (bytes[3] & 255) == 184)));
        return first != 0 && first < 224 && !(first == 100 && second >= 64 && second <= 127)
            && !(first == 192 && (second == 0 || second == 168))
            && !(first == 198 && (second == 18 || second == 19 || second == 51))
            && !(first == 203 && second == 0);
    }

    private void accept() {
        while (!server.isClosed()) {
            try {
                var client = server.accept();
                if (!capacity.tryAcquire()) { client.close(); continue; }
                sockets.add(client);
                try { tasks.submit(() -> tunnel(client)); }
                catch (RejectedExecutionException e) { sockets.remove(client); client.close(); capacity.release(); }
            } catch (IOException e) { return; }
        }
    }

    private void tunnel(Socket client) {
        try (client) {
            client.setSoTimeout(10_000);
            var input = client.getInputStream();
            String headers = readHeaders(input);
            String[] line = headers.split("\r\n", 2)[0].split(" ");
            if (line.length != 3 || !line[0].equals("CONNECT") ||
                !line[1].matches("[a-zA-Z0-9.-]{1,253}:443") || !line[2].matches("HTTP/1\\.[01]")) {
                reject(client);
                return;
            }
            String host = line[1].substring(0, line[1].length() - 4).toLowerCase(java.util.Locale.ROOT);
            if (!allowedHost(host)) { reject(client); return; }
            var addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0 || java.util.Arrays.stream(addresses).anyMatch(ip -> !publicAddress(ip))) {
                reject(client);
                return;
            }
            try (var upstream = new Socket()) {
                sockets.add(upstream);
                try {
                    upstream.connect(new InetSocketAddress(addresses[0], 443), 8_000);
                    upstream.setSoTimeout(25_000);
                    client.setSoTimeout(25_000);
                    client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    tasks.submit(() -> copy(client, upstream));
                    copy(upstream, client);
                } finally { sockets.remove(upstream); }
            }
        } catch (IOException | RejectedExecutionException ignored) {
            // Closing both sockets ends a failed tunnel without retrying outside the proxy.
        } finally { sockets.remove(client); capacity.release(); }
    }

    private static String readHeaders(InputStream input) throws IOException {
        var bytes = new ByteArrayOutputStream();
        int state = 0;
        while (bytes.size() < 8192) {
            int value = input.read();
            if (value < 0) throw new EOFException();
            bytes.write(value);
            if (value == (state % 2 == 0 ? '\r' : '\n')) state++;
            else state = value == '\r' ? 1 : 0;
            if (state == 4) return bytes.toString(StandardCharsets.US_ASCII);
        }
        throw new IOException("Cabeçalho grande demais.");
    }

    private static void reject(Socket socket) throws IOException {
        socket.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
    }

    private static void copy(Socket from, Socket to) {
        try { from.getInputStream().transferTo(to.getOutputStream()); to.shutdownOutput(); }
        catch (IOException ignored) { }
    }

    @Override public void close() throws IOException {
        server.close();
        for (var socket : sockets) try { socket.close(); } catch (IOException ignored) { }
        tasks.shutdownNow();
    }
}
