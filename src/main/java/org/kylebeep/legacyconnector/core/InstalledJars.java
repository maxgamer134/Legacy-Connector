package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipFile;

/** The jar the user installed behind a translated copy, also for a jar no mod is in (an API or a library of its own), which {@link LegacyMods} does not list. */
public final class InstalledJars {
    private static final String PROVENANCE = "META-INF/legacyconnector/provenance.json";

    private InstalledJars() {}

    /** The installed jar {@code found} was made from; null when it is no translated copy or that jar is gone. */
    public static File of(File found) {
        if (found == null || !found.isFile()) return null;
        Path original = TranslatedJars.originalOf(found.toPath());
        if (original != null) return original.toFile();
        JsonObject made = provenance(found);
        if (made == null || !made.has("originalFile")) return null;
        Set<Path> folders = new LinkedHashSet<>();
        for (LegacyModRecord mod : LegacyMods.all()) {
            Path jar = mod.container == null ? null : mod.originalFile();
            if (jar != null && jar.getParent() != null) folders.add(jar.getParent().toAbsolutePath().normalize());
        }
        Path mods = net.neoforged.fml.loading.FMLPaths.MODSDIR.get();
        if (mods != null) {
            folders.add(mods.toAbsolutePath().normalize());
            for (String version : new String[] {"sourceVersion", "legacyVersion"}) {
                if (made.has(version)) folders.add(mods.resolve(made.get(version).getAsString()).toAbsolutePath().normalize());
            }
        }
        return in(folders, made.get("originalFile").getAsString(), made.has("originalSha256") ? made.get("originalSha256").getAsString() : null, found);
    }

    /** The file of that name in the folders; where several have one, the one with the content the copy was made from. */
    static File in(Iterable<Path> folders, String name, String sha256, File copy) {
        List<File> named = new ArrayList<>();
        for (Path folder : folders) {
            File file = folder.resolve(name).toFile();
            if (file.isFile() && !file.equals(copy)) named.add(file);
        }
        if (named.size() < 2) return named.isEmpty() ? null : named.get(0);
        for (File file : named) if (sha256 != null && sha256.equalsIgnoreCase(sha256(file))) return file;
        return named.get(0);
    }

    private static JsonObject provenance(File jar) {
        try (ZipFile zip = new ZipFile(jar)) {
            var entry = zip.getEntry(PROVENANCE);
            if (entry == null) return null;
            try (var in = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(in).getAsJsonObject();
            }
        } catch (IOException | RuntimeException e) {
            return null; // no jar that can be read
        }
    }

    private static String sha256(File file) {
        try (var in = Files.newInputStream(file.toPath())) {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0; ) digest.update(buffer, 0, n);
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (IOException | java.security.NoSuchAlgorithmException e) {
            return null;
        }
    }
}
