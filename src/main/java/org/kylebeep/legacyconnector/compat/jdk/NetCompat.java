package org.kylebeep.legacyconnector.compat.jdk;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

/**
 * Legacy mods open URL connections (update checks, name generators, wiki downloads) without timeouts, which
 * stalls the loading thread for as long as a dead, firewalled or moved host takes to give up (Ars Magica 2's
 * postInit waited 20 s on such hosts). Connections opened by translated mods get bounded timeouts unless the
 * mod set its own; the mod's usual error path then handles the failure.
 */
public final class NetCompat {
    /** Milliseconds to establish a connection. */
    public static final int CONNECT_TIMEOUT = 3000;
    /** Milliseconds a read may stall. */
    public static final int READ_TIMEOUT = 5000;

    private NetCompat() {}

    /** Milliseconds a host name may take to resolve (the timeouts above do not cover the lookup, which can take 10 s for a dead domain). */
    public static final int RESOLVE_TIMEOUT = 3000;

    /** The last lookup of each host: true once it has an address. A lookup that ran out of time goes on, and its answer counts for the next connection. */
    private static final Map<String, CompletableFuture<Boolean>> LOOKUPS = new ConcurrentHashMap<>();
    /** Hosts that were waited for once in vain: later connections wait no more. */
    private static final Set<String> SLOW = ConcurrentHashMap.newKeySet();

    public static URLConnection openConnection(URL url) throws IOException {
        URLConnection successor = RetiredServices.open(url);
        if (successor != null) return successor;
        if (!throughProxy(url)) resolve(url.getHost(), NetCompat::known, RESOLVE_TIMEOUT);
        URLConnection connection = org.kylebeep.legacyconnector.core.TranslatedJars.address(url).openConnection();
        bound(connection);
        return connection;
    }

    /**
     * Opens the page's content. Java follows no redirect from http to https, so a page that has since moved to https answers with the redirect's own
     * notice (a 301 with a line of HTML), which a mod then reads as its data (parsed as JSON in a static initializer, it takes the
     * whole class down). The notice is not the page, so it counts as a page that could not be reached and the mod's offline path runs. The new
     * address is not asked.
     */
    public static InputStream openStream(URL url) throws IOException {
        URLConnection connection = openConnection(url);
        InputStream in = connection.getInputStream();
        if (connection instanceof HttpURLConnection http && http.getResponseCode() / 100 == 3) {
            in.close();
            throw new IOException("Server returned a redirect (HTTP " + http.getResponseCode() + ") that is not followed for URL: " + url);
        }
        return in;
    }

    /** Whether Java asks a proxy for this address. The proxy looks the name up then; this computer may not know it. */
    private static boolean throughProxy(URL url) {
        ProxySelector selector = ProxySelector.getDefault();
        if (selector == null || url.getHost() == null || url.getHost().isEmpty()) return false;
        try {
            var proxies = selector.select(new URI(url.getProtocol(), null, url.getHost(), url.getPort(), null, null, null));
            return proxies != null && !proxies.isEmpty() && proxies.get(0).type() != Proxy.Type.DIRECT;
        } catch (URISyntaxException | IllegalArgumentException e) {
            return false; // no address a proxy is asked for
        }
    }

    private static boolean known(String host) {
        try {
            return InetAddress.getByName(host) != null;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /**
     * Fails for a host without an address. A dead host holds the game up once, for {@code wait} milliseconds at most. That it has no address is no lasting
     * answer: the lookup still running is looked at again by the next connection, and one that failed is made again.
     */
    static void resolve(String host, Predicate<String> lookup, long wait) throws IOException {
        if (host == null || host.isEmpty()) return;
        var answer = LOOKUPS.compute(host, (h, last) -> last == null || last.isDone() && !last.join() ? start(h, lookup) : last);
        boolean found;
        try {
            found = answer.get(SLOW.contains(host) ? 0 : wait, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (TimeoutException e) {
            SLOW.add(host);
            found = false;
        } catch (ExecutionException e) {
            found = false;
        }
        if (!found) throw new UnknownHostException(host);
    }

    private static CompletableFuture<Boolean> start(String host, Predicate<String> lookup) {
        var answer = new CompletableFuture<Boolean>();
        Thread thread = new Thread(() -> {
            boolean found = false;
            try {
                found = lookup.test(host);
            } finally {
                answer.complete(found);
            }
        }, "Legacy Connector host lookup " + host);
        thread.setDaemon(true);
        thread.start();
        return answer;
    }

    /**
     * Forge 1.7.10 and 1.12.2 started the game with {@code java.net.preferIPv4Stack}, so this computer was 127.0.0.1. Today's launchers let the system choose
     * ({@code java.net.preferIPv6Addresses=system}), and it is ::1: a mod that puts its address into a URL as it is ({@code "http://" + address + ":" + port})
     * gets none that can be read. The property holds for the whole game and is read before any mod is, so the answers for this computer are what
     * legacy code is given in its place. Every other address is the system's choice.
     */
    public static InetAddress getLoopbackAddress() {
        return ofThisComputer(InetAddress.getLoopbackAddress());
    }

    /** {@code InetAddress.getByName}; an address written out stays the one it is. */
    public static InetAddress getByName(String host) throws UnknownHostException {
        InetAddress address = InetAddress.getByName(host);
        return host != null && host.indexOf(':') >= 0 ? address : ofThisComputer(address);
    }

    public static InetAddress getLocalHost() throws UnknownHostException {
        InetAddress address = InetAddress.getLocalHost();
        if (!(address instanceof java.net.Inet6Address)) return address;
        try {
            for (InetAddress other : InetAddress.getAllByName(address.getHostName())) if (other instanceof java.net.Inet4Address) return other;
        } catch (UnknownHostException e) {
            // it has the one address only
        }
        return ofThisComputer(address);
    }

    /** 127.0.0.1 with the same name for ::1, any other address as it is. */
    static InetAddress ofThisComputer(InetAddress address) {
        if (!(address instanceof java.net.Inet6Address) || !address.isLoopbackAddress()) return address;
        try {
            return InetAddress.getByAddress("localhost", new byte[] {127, 0, 0, 1});
        } catch (UnknownHostException e) {
            return address; // four bytes are an address
        }
    }

    private static void bound(URLConnection connection) {
        if (!connection.getURL().getProtocol().startsWith("http")) return;
        if (connection.getConnectTimeout() == 0) connection.setConnectTimeout(CONNECT_TIMEOUT);
        if (connection.getReadTimeout() == 0) connection.setReadTimeout(READ_TIMEOUT);
    }
}
