package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * An archive in mods/ that holds no mod, only a mod's API (classes or sources): there is nothing to load, and without a line about it such a file
 * looks overlooked. Decided from the contents, never the name: no mod metadata ({@code mcmod.info} with an id, {@code mods.toml}, a loading
 * manifest entry), no nested archive, no {@code @Mod} or {@code BaseMod}, and every class or source file under an {@code api} package.
 * {@code tools/dev/verify/verify.py} ({@code api_only}) applies the same rules.
 */
public final class ApiOnlyArchive {
    private static final List<String> MARKERS = List.of("cpw/mods/fml/common/Mod;", "net/minecraftforge/fml/common/Mod;", "BaseMod", "@Mod(");
    private static final List<String> MOD_FILES = List.of("META-INF/mods.toml", "META-INF/neoforge.mods.toml", "fabric.mod.json", "litemod.json");
    private static final Pattern MANIFEST = Pattern.compile("(?m)^(FMLCorePlugin|TweakClass|FMLModType|FMLAT|MixinConfigs):");

    private ApiOnlyArchive() {}

    /** False when the archive cannot be read. */
    public static boolean test(Path archive) {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            int code = 0;
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                String name = entry.getName();
                String low = name.toLowerCase(java.util.Locale.ROOT);
                if (entry.isDirectory()) continue;
                if (MOD_FILES.contains(name) || low.endsWith(".jar") || low.endsWith(".zip")) return false;
                if (name.equals("mcmod.info") && namesMod(read(zip, entry))) return false;
                if (name.equals("META-INF/MANIFEST.MF") && MANIFEST.matcher(read(zip, entry)).find()) return false;
                if (!low.endsWith(".class") && !low.endsWith(".java")) continue;
                String[] parts = name.split("/");
                if (!Arrays.asList(parts).subList(0, parts.length - 1).contains("api") || parts[parts.length - 1].startsWith("mod_")) return false;
                String data = read(zip, entry);
                if (MARKERS.stream().anyMatch(data::contains)) return false;
                code++;
            }
            return code > 0;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** True when the file names a mod; a file nobody can read counts as one when it speaks of a mod id (nothing is called an API on a guess). */
    private static boolean namesMod(String info) {
        try {
            return LenientJson.modInfos(info).stream().anyMatch(m -> m.get("modid").isJsonPrimitive() && !m.get("modid").getAsString().isBlank());
        } catch (RuntimeException e) {
            return info.contains("modid");
        }
    }

    /** The entry's bytes, one char each (the markers are ASCII). */
    private static String read(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }
}
