package org.kylebeep.legacyconnector.core.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;

/**
 * Vanilla sound files under the names they had before 1.21.1 ({@code music/game/hal1}, {@code block/chest/close}): a mod's {@code sounds.json} may list
 * them, and an entry without its file is dropped with a warning. Served from the generated asset pack as copies of today's files.
 */
public final class LegacySoundFileNames {
    private static final String TABLE = "/legacyconnector/resource/vanilla-sound-files.tsv";

    private LegacySoundFileNames() {}

    public static void register() {
        GeneratedPack.addLateContributor((type, out) -> {
            if (type == PackType.CLIENT_RESOURCES) contribute(out);
        });
    }

    /** Old file name to today's, under {@code sounds/} and without {@code .ogg}. */
    static Map<String, String> names() {
        Map<String, String> names = new LinkedHashMap<>();
        try (InputStream in = LegacySoundFileNames.class.getResourceAsStream(TABLE)) {
            if (in == null) return names;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab > 0 && line.charAt(0) != '#') names.put(line.substring(0, tab), line.substring(tab + 1).trim());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return names;
    }

    /** A mod that ships one of the files keeps its own. */
    static void contribute(Map<String, Supplier<byte[]>> out) {
        names().forEach((old, now) -> out.putIfAbsent("assets/minecraft/sounds/" + old + ".ogg", () -> read(now)));
    }

    private static byte[] read(String name) {
        Identifier id = Identifier.withDefaultNamespace("sounds/" + name + ".ogg");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
