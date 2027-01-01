package org.kylebeep.legacyconnector.util;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** File paths in the location of a module or a resource, such as {@code union:/C:/my%20pack/x.jar%23151!/}. */
public final class UrlPaths {
    private UrlPaths() {
    }

    /** The path behind its percent signs. A plus sign is one: only form data, which URLDecoder is made for, means a space by it ("Pack + Mods" became "Pack   Mods"). */
    public static String decode(String rawPath) {
        return URLDecoder.decode(rawPath.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
