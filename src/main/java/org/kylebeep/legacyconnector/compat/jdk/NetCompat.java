package org.kylebeep.legacyconnector.compat.jdk;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLConnection;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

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

    /** Hosts that did not resolve in time: later connections fail at once instead of waiting again. */
    private static final Map<String, Boolean> UNRESOLVED = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> RESOLVED = new ConcurrentHashMap<>();

    public static URLConnection openConnection(URL url) throws IOException {
        URLConnection successor = RetiredServices.open(url);
        if (successor != null) return successor;
        resolve(url.getHost());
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

    private static void resolve(String host) throws IOException {
        if (host == null || host.isEmpty() || RESOLVED.containsKey(host)) return;
        if (UNRESOLVED.containsKey(host)) throw new UnknownHostException(host);
        var failure = new AtomicReference<Throwable>();
        Thread lookup = new Thread(() -> {
            try {
                InetAddress.getByName(host);
            } catch (Throwable e) {
                failure.set(e);
            }
        }, "Legacy Connector host lookup " + host);
        lookup.setDaemon(true);
        lookup.start();
        try {
            lookup.join(RESOLVE_TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (lookup.isAlive() || failure.get() != null) {
            UNRESOLVED.put(host, Boolean.TRUE);
            throw new UnknownHostException(host);
        }
        RESOLVED.put(host, Boolean.TRUE);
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
