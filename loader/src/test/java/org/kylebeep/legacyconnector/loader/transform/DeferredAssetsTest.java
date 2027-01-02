package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.ArchiveBudget;
import org.kylebeep.legacyconnector.loader.DeferredAssets;
import org.kylebeep.legacyconnector.loader.OverlayJars;

class DeferredAssetsTest {
    private static byte[] random(int size, int seed) {
        byte[] b = new byte[size];
        new Random(seed).nextBytes(b);
        return b;
    }

    private static byte[] png(int size, int seed) {
        byte[] b = random(size, seed);
        b[0] = (byte) 0x89;
        b[1] = 'P';
        b[2] = 'N';
        b[3] = 'G';
        return b;
    }

    private static Map<String, byte[]> files() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("assets/m/models/a.bmd", random(200_000, 1));
        files.put("assets/m/models/copy.bmd", random(200_000, 1));
        files.put("assets/m/sounds/s.ogg", random(50_000, 2));
        files.put("assets/m/textures/p.png", png(10_000, 3));
        files.put("assets/m/textures/gif_named.png", random(10_000, 4));
        files.put("assets/m/lang/en_us.json", random(10_000, 5));
        files.put("assets/m/models/small.bmd", random(100, 6));
        return files;
    }

    private static Path zip(Path dir, Map<String, byte[]> files) throws IOException {
        Path jar = dir.resolve("mod.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (var e : files.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    private static Map<String, byte[]> read(Path jar, DeferredAssets deferred) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (deferred.wants(e)) {
                    out.put(e.getName(), deferred.take(e, new ArchiveBudget()));
                } else {
                    try (var in = zip.getInputStream(e)) {
                        out.put(e.getName(), in.readAllBytes());
                    }
                }
            }
        }
        return out;
    }

    private static Map<String, byte[]> entries(Path jar) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                try (var in = zip.getInputStream(e)) {
                    if (!e.isDirectory()) out.put(e.getName(), in.readAllBytes());
                }
            }
        }
        return out;
    }

    @Test
    void largeAssetsAreHeldAsPlaceholders(@TempDir Path dir) throws IOException {
        Map<String, byte[]> files = files();
        try (DeferredAssets deferred = new DeferredAssets(zip(dir, files), DeferredAssets.IN_PLACE)) {
            Map<String, byte[]> map = read(dir.resolve("mod.jar"), deferred);
            for (String name : new String[] {"assets/m/models/a.bmd", "assets/m/sounds/s.ogg", "assets/m/textures/p.png"}) {
                assertTrue(map.get(name).length < 100, name);
                assertEquals(files.get(name).length, DeferredAssets.length(map.get(name)), name);
                assertArrayEquals(files.get(name), DeferredAssets.bytes(map.get(name)), name);
            }
            // a picture's header is in the placeholder
            assertArrayEquals(java.util.Arrays.copyOf(files.get("assets/m/textures/p.png"), 32), java.util.Arrays.copyOf(map.get("assets/m/textures/p.png"), 32));
            // equal files give equal placeholders, different ones do not
            assertArrayEquals(map.get("assets/m/models/a.bmd"), map.get("assets/m/models/copy.bmd"));
            assertFalse(java.util.Arrays.equals(map.get("assets/m/models/a.bmd"), map.get("assets/m/sounds/s.ogg")));
            // kept whole: what the converter rewrites, and small files
            for (String name : new String[] {"assets/m/textures/gif_named.png", "assets/m/lang/en_us.json", "assets/m/models/small.bmd"}) {
                assertArrayEquals(files.get(name), map.get(name), name);
                assertSame(map.get(name), DeferredAssets.bytes(map.get(name)), name);
            }
        }
    }

    @Test
    void theWriterWritesTheFilesThemselves(@TempDir Path dir) throws IOException {
        Map<String, byte[]> files = files();
        Path jar = zip(dir, files);
        Path whole = dir.resolve("whole.jar");
        Path overlay = dir.resolve("overlay.jar");
        try (DeferredAssets deferred = new DeferredAssets(jar, DeferredAssets.IN_PLACE)) {
            Map<String, byte[]> map = read(jar, deferred);
            // a pass renames an entry: its placeholder moves with it
            map.put("assets/m/models/moved.bmd", map.remove("assets/m/models/a.bmd"));
            files.put("assets/m/models/moved.bmd", files.remove("assets/m/models/a.bmd"));
            LegacyJarTransformer.write(whole, new Manifest(), Map.of(), map);
            LegacyJarTransformer.write(overlay, new Manifest(), Map.of(), map, jar);
        }
        Map<String, byte[]> written = entries(whole);
        for (var e : files.entrySet()) assertArrayEquals(e.getValue(), written.get(e.getKey()), e.getKey());
        // the files the user's jar serves are listed with their real sizes, the renamed one under its old name
        String index = new String(entries(overlay).get(OverlayJars.INDEX), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(index.contains("\t200000\tassets/m/models/moved.bmd\t"), index);
        assertTrue(index.contains("\t50000\tassets/m/sounds/s.ogg"), index);
    }
}
