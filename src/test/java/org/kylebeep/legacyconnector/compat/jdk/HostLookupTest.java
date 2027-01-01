package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** What stands before a legacy mod's connection: the host's name is looked up within a limit, unless a proxy does that. */
class HostLookupTest {
    /** Behind a proxy this computer often knows no name outside: the mod's download asks the proxy. ({@code .invalid} is a name nobody has.) */
    @Test
    void aProxyIsAskedForANameThisComputerDoesNotKnow() throws Exception {
        HttpServer proxy = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        proxy.createContext("/", exchange -> {
            byte[] page = ("page of " + exchange.getRequestURI()).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        proxy.start();
        ProxySelector before = ProxySelector.getDefault();
        try {
            ProxySelector.setDefault(new ProxySelector() {
                @Override
                public List<Proxy> select(URI uri) {
                    return List.of("mods.invalid".equals(uri.getHost()) ? new Proxy(Proxy.Type.HTTP, proxy.getAddress()) : Proxy.NO_PROXY);
                }

                @Override
                public void connectFailed(URI uri, SocketAddress address, IOException e) {}
            });
            try (var in = NetCompat.openStream(new URI("http://mods.invalid/list.json").toURL())) {
                assertEquals("page of http://mods.invalid/list.json", new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            assertThrows(UnknownHostException.class, () -> NetCompat.openConnection(new URI("http://direct.invalid/").toURL()), "no proxy is asked for this one");
        } finally {
            ProxySelector.setDefault(before);
            proxy.stop(0);
        }
    }

    /** A name server that takes longer than the limit: waited for once, and the host is there as soon as it has answered. */
    @Test
    void aSlowLookupHoldsTheGameUpOnceAndCountsWhenItIsDone() throws Exception {
        var answer = new CountDownLatch(1);
        var asked = new AtomicInteger();
        java.util.function.Predicate<String> slow = host -> {
            asked.incrementAndGet();
            try {
                return answer.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                return false;
            }
        };
        assertThrows(UnknownHostException.class, () -> NetCompat.resolve("slow.test", slow, 50));
        long start = System.nanoTime();
        for (int i = 0; i < 5; i++) assertThrows(UnknownHostException.class, () -> NetCompat.resolve("slow.test", slow, 20_000));
        assertTrue(System.nanoTime() - start < 10_000_000_000L, "waited again for a host that was waited for before");
        assertEquals(1, asked.get());
        answer.countDown();
        for (int i = 0; i < 200 && !found("slow.test", slow); i++) Thread.sleep(50);
        assertDoesNotThrow(() -> NetCompat.resolve("slow.test", slow, 20_000));
        assertEquals(1, asked.get());
    }

    /** No address at first (the computer wasn't online yet), then one. */
    @Test
    void aHostWithoutAnAddressIsLookedUpAgain() {
        var asked = new AtomicInteger();
        assertThrows(UnknownHostException.class, () -> NetCompat.resolve("later.test", host -> asked.incrementAndGet() > 1, 20_000));
        assertDoesNotThrow(() -> NetCompat.resolve("later.test", host -> asked.incrementAndGet() > 1, 20_000));
        assertDoesNotThrow(() -> NetCompat.resolve("later.test", host -> asked.incrementAndGet() > 1, 20_000));
        assertEquals(2, asked.get(), "a known host is not looked up again");
    }

    private static boolean found(String host, java.util.function.Predicate<String> lookup) {
        try {
            NetCompat.resolve(host, lookup, 20_000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
