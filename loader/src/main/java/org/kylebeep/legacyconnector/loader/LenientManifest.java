package org.kylebeep.legacyconnector.loader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.jar.Manifest;
import java.util.regex.Pattern;

/**
 * A jar's manifest as far as it can be read. A build script that writes a line which is no header ({@code Version-Range="[1.18, 1.18.2)"}) makes
 * {@link Manifest} refuse the whole file, and with it the jar; such lines are dropped and the rest is read.
 */
public final class LenientManifest {
    private static final Pattern HEADER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,69}: .*");

    private LenientManifest() {}

    public static Manifest read(byte[] data) throws IOException {
        try {
            return new Manifest(new ByteArrayInputStream(data));
        } catch (IOException refused) {
            StringBuilder kept = new StringBuilder();
            boolean header = false; // whether the line a continuation (leading space) belongs to was kept
            for (String line : new String(data, StandardCharsets.UTF_8).split("\r\n|\r|\n")) {
                if (line.startsWith(" ")) {
                    if (header) kept.append(line).append("\r\n");
                    continue;
                }
                header = HEADER.matcher(line).matches();
                if (header || line.isEmpty()) kept.append(line).append("\r\n");
            }
            return new Manifest(new ByteArrayInputStream(kept.toString().getBytes(StandardCharsets.UTF_8)));
        }
    }
}
