package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a legacy mod gets from {@code URL.openStream()}, against a server on this machine. */
class NetCompatTest {
    private final AtomicInteger followed = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        answer("/page", 200, null, "[\"a\"]");
        answer("/moved", 301, "https://127.0.0.1:" + server.getAddress().getPort() + "/page", "<html>301 Moved Permanently</html>");
        answer("/near", 302, "/page", "<html>302 Found</html>");
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void answer(String path, int status, String location, String body) {
        server.createContext(path, exchange -> {
            if (path.equals("/page")) followed.incrementAndGet();
            if (location != null) exchange.getResponseHeaders().add("Location", location);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private URL url(String path) throws IOException {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path).toURL();
    }

    private String read(String path) throws IOException {
        try (var in = NetCompat.openStream(url(path))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Forge started the old games with IPv4 only, and mods put the address into a URL as it is. */
    @Test
    void thisComputerIsAnIPv4Address() throws Exception {
        var six = InetAddress.getByAddress("localhost", new byte[] {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1});
        assertEquals("127.0.0.1", NetCompat.ofThisComputer(six).getHostAddress());
        assertEquals("localhost", NetCompat.ofThisComputer(six).getHostName());
        var other = InetAddress.getByName("2001:db8::1");
        assertEquals(other, NetCompat.ofThisComputer(other));
        assertEquals("127.0.0.1", NetCompat.getLoopbackAddress().getHostAddress());
        assertEquals("127.0.0.1", NetCompat.getByName("localhost").getHostAddress());
        assertEquals(six, NetCompat.getByName("::1"), "an address written out");
    }

    @Test
    void aPageIsRead() throws IOException {
        assertEquals("[\"a\"]", read("/page"));
    }

    @Test
    void aRedirectJavaFollowsIsRead() throws IOException {
        assertEquals("[\"a\"]", read("/near"));
    }

    @Test
    void theNoticeOfARedirectToHttpsIsNotThePage() {
        assertThrows(IOException.class, () -> read("/moved"));
        assertEquals(0, followed.get(), "the new address is not asked");
    }
}
