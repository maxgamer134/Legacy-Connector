package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * The library a mod lacks when it fails on a missing class of one, from the class's package ({@code library-packages.tsv}). Many mods do not declare the
 * library they need, and a player who installed its build for Minecraft 1.21.1 cannot tell from the class name that the old one is still missing.
 */
public final class LibraryNeeds {
    record Library(String pkg, String name, String legacyId, String modernId) {}

    private static final List<Library> LIBRARIES = read();

    private LibraryNeeds() {}

    private static List<Library> read() {
        List<Library> out = new ArrayList<>();
        try (InputStream in = LibraryNeeds.class.getResourceAsStream("/legacyconnector/library-packages.tsv")) {
            if (in == null) return out;
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String[] p = line.split("\t");
                if (!line.startsWith("#") && p.length == 4) out.add(new Library(p[0].replace('/', '.'), p[1], p[2], p[3]));
            }
        } catch (IOException e) {
            return List.of();
        }
        return out;
    }

    /**
     * "needs GeckoLib 3 for Minecraft 1.12.2; the 1.21.1 build does not replace it", or null when {@code t} is no missing class of a known library or that
     * library's legacy mod is there.
     *
     * @param minecraft   the Minecraft version the failing mod was made for
     * @param legacyThere whether a legacy mod with this id is hosted
     * @param modernThere whether a mod for 1.21.1 with this id is installed
     */
    static String sentence(Throwable t, String minecraft, Predicate<String> legacyThere, Predicate<String> modernThere) {
        Library l = libraryOf(t);
        if (l == null || legacyThere.test(l.legacyId)) return null;
        return "needs " + l.name + " for Minecraft " + minecraft + (!l.modernId.equals("-") && modernThere.test(l.modernId)
                ? "; the 1.21.1 build does not replace it" : ", which is not installed");
    }

    private static Library libraryOf(Throwable t) {
        String missing = ModApiMismatch.missingClassOf(t);
        if (missing != null) for (Library l : LIBRARIES) if (missing.startsWith(l.pkg)) return l;
        return null;
    }

    static String sentence(LegacyModRecord mod, Throwable t) {
        return sentence(t, mod.minecraftVersion(), id -> LegacyMods.all().stream().anyMatch(m -> m.legacyId.equalsIgnoreCase(id)), LibraryNeeds::modern);
    }

    /**
     * The sentence for a mod translated in place (1.13.2 to 1.20.1), whose libraries the installed builds for 1.21.1 do serve: only when there is none, or
     * when the installed one has nothing under the missing class's package (GeckoLib 3's {@code geckolib3} in a pack with today's GeckoLib); else "".
     */
    public static String notInstalled(String minecraft, Throwable t) {
        return notInstalled(minecraft, t, id -> modern(id) || modern(id.replace("_", "")), LibraryNeeds::modern, LibraryNeeds::modernHasPackage);
    }

    static String notInstalled(String minecraft, Throwable t, Predicate<String> legacyThere, Predicate<String> modernThere,
            BiPredicate<String, String> modernCarries) {
        String s = sentence(t, minecraft, legacyThere, modernThere);
        if (s == null) return "";
        Library l = libraryOf(t);
        return s.endsWith("which is not installed") || !modernCarries.test(l.modernId, l.pkg.replace('.', '/')) ? ". It " + s : "";
    }

    private static boolean modernHasPackage(String id, String pkg) {
        var file = net.neoforged.fml.ModList.get().getModFileById(id);
        return file != null && java.nio.file.Files.exists(file.getFile().findResource(pkg.split("/")));
    }

    private static boolean modern(String id) {
        var mods = net.neoforged.fml.ModList.get();
        return mods != null && mods.isLoaded(id);
    }
}
