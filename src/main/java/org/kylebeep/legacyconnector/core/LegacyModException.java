package org.kylebeep.legacyconnector.core;

/** Wraps a failure inside legacy code so crash reports name the legacy mod and lifecycle phase. */
public final class LegacyModException extends RuntimeException {
    private final String phase;
    private final transient ModApiMismatch.Clash clash;
    private final String library;

    /** The lifecycle phase the mod failed in (construction, preInit, init, imc, postInit, loadComplete). */
    public String phase() {
        return phase;
    }

    public LegacyModException(LegacyModRecord mod, String phase, Throwable cause) {
        this(mod, phase, cause, ModApiMismatch.find(mod, cause, LegacyMods.all()));
    }

    /** The two mods whose versions do not fit when that is what failed, else null. */
    public ModApiMismatch.Clash clash() {
        return clash;
    }

    /** "needs GeckoLib 3 for Minecraft 1.12.2; ..." when a library the mod lacks is what failed, else null. */
    public String library() {
        return library;
    }

    LegacyModException(LegacyModRecord mod, String phase, Throwable cause, ModApiMismatch.Clash clash) {
        this(mod, phase, cause, clash, clash != null || downloadedLibrary(cause) != null ? null : LibraryNeeds.sentence(mod, cause));
    }

    LegacyModException(LegacyModRecord mod, String phase, Throwable cause, ModApiMismatch.Clash clash, String library) {
        super(missing(mod) + "Legacy mod " + mod.legacyId + " (" + mod.displayVersion() + ", from " + safeFile(mod) + ") failed during " + phase
                + ": " + (library != null ? library + " (missing class " + ModApiMismatch.missingClassOf(cause) + ")" : rootMessage(cause, clash))
                + (clash == null && library == null ? EarlierBuild.hint(mod, phase, cause) : ""), cause);
        this.phase = phase;
        this.clash = clash;
        this.library = library;
    }

    /** "X requires Y (range), which is not installed. " for each required dependency the loader found missing: the likely cause of the failure. */
    private static String missing(LegacyModRecord mod) {
        StringBuilder sb = new StringBuilder();
        for (String m : LegacyLifecycle.missingDependencies(mod.legacyId)) sb.append(m).append(". ");
        return sb.toString();
    }

    private static String safeFile(LegacyModRecord mod) {
        try {
            return mod.sourceFile().getFileName().toString();
        } catch (Exception e) {
            return "?";
        }
    }

    private static String rootMessage(Throwable t, ModApiMismatch.Clash clash) {
        if (clash != null) return clash.sentence() + "; it needs " + clash.missing() + " in a form this version does not have. Install versions made for each other";
        while (t.getCause() != null && t.getCause() != t && (t instanceof java.lang.reflect.InvocationTargetException || t.getMessage() == null)) {
            t = t.getCause();
        }
        String plain = plainReason(t);
        return plain != null ? plain + " [" + t + "]" : t + hint(t);
    }

    /** What the packages of the old game, its loader and its libraries are called in a translated mod, or in one that was not. */
    private static final String[] GAME = {"legacyconnector.", "legacyconnector_synth.", "net.minecraft.", "net.minecraftforge.", "cpw.mods.fml.", "org.lwjgl.", "com.mojang."};

    /** Whether a missing class or member is one the layer has to have, or belongs to another mod. */
    static String hint(Throwable t) {
        if (!(t instanceof NoSuchMethodError || t instanceof NoSuchFieldError || t instanceof NoClassDefFoundError || t instanceof AbstractMethodError)) return "";
        String said = String.valueOf(t.getMessage()).replace('/', '.');
        if (t instanceof NoClassDefFoundError && said.startsWith("Could not initialize class")) return " (this class failed before: its first error in the log names the cause)";
        for (String game : GAME) {
            // of a missing class its name; of a member the text the JVM gives, which names the owner somewhere
            if (t instanceof NoClassDefFoundError ? said.startsWith(game) : said.contains(game)) {
                return " (the Legacy Connector layer does not implement this legacy API yet - see logs/legacyconnector-report.txt)";
            }
        }
        if (!(t instanceof NoClassDefFoundError) || said.indexOf('.') < 0) return " (see logs/legacyconnector-report.txt)";
        return " (this class belongs neither to Minecraft nor to Forge: another mod or library that this mod needs is not installed, or another version of it is)";
    }

    /** The one sentence the chat line and the log add when a mod refused the version of a library or API it found. */
    public static final String VERSION_REFUSED = "the mod refuses this version of its library; install the matching version it names";

    /** True when the failure (or a cause) is a version check of the mod itself: an exception named for a version mismatch, or a message saying versions must match. */
    public static boolean versionRefused(Throwable t) {
        for (int depth = 0; t != null && depth < 8; depth++, t = t.getCause()) {
            if (t.getClass().getName().contains("VersionMismatch")) return true;
            String lower = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("version numbers must match") || lower.contains("version does not match") || lower.contains("versions do not match")
                    || lower.contains("version mismatch")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Libraries 1.4-1.6 mods fetched at startup through ChickenBones' bundled DepLoader (that download is gone): package prefix of the missing class
     * (internal or binary name), then the library to install.
     */
    private static final String[][] DOWNLOADED = {
            {"codechicken.lib.", "CodeChickenLib"}, {"codechicken/lib/", "CodeChickenLib"},
            {"codechicken.core.", "CodeChickenCore"}, {"codechicken/core/", "CodeChickenCore"},
            {"codechicken.microblock.", "ForgeMultipart"}, {"codechicken/microblock/", "ForgeMultipart"},
            {"codechicken.multipart.", "ForgeMultipart"}, {"codechicken/multipart/", "ForgeMultipart"},
    };

    /** The sentence for a mod that died on a class of a library it used to download itself, else null. */
    static String downloadedLibrary(Throwable t) {
        if (!(t instanceof NoClassDefFoundError) && !(t instanceof ClassNotFoundException)) return null;
        String name = String.valueOf(t.getMessage());
        for (String[] d : DOWNLOADED) {
            if (name.startsWith(d[0])) {
                return "needs " + d[1] + ", which the mod used to download itself (ChickenBones' DepLoader, which no longer works): put the " + d[1]
                        + " jar for this Minecraft version into mods/<version>/ (missing class " + name.replace('/', '.') + ")";
            }
        }
        return null;
    }

    /** A plain-words reason for the failures that are not layer defects (null otherwise). */
    static String plainReason(Throwable t) {
        String m = String.valueOf(t.getMessage());
        if (versionRefused(t)) return VERSION_REFUSED + " (" + m.lines().findFirst().orElse(m).trim() + ")";
        String library = downloadedLibrary(t);
        if (library != null) return library;
        if (m.contains("net/java/games/input") || m.contains("net.java.games.input")) {
            return "needs LWJGL joystick libs (JInput, net.java.games.input), which this game does not ship";
        }
        if (t instanceof ClassNotFoundException && m.startsWith("mod_")) {
            return "does not start: patched-game jar mod (it replaces vanilla classes of minecraft.jar, which the layer cannot express)";
        }
        String lower = m.toLowerCase(java.util.Locale.ROOT);
        // a mod that only guesses ("there might be ID conflicts", Cyclops Core after any registration error) names no id collision
        if (!lower.contains("might be") && (lower.contains("conflict") || lower.contains("occupied") || lower.contains("already in use") || lower.contains("already used") || lower.contains("already taken"))
                && (lower.contains(" id") || lower.contains("slot") || lower.contains("id "))) {
            return "its numeric block or item id is already used by another legacy mod (default ids of old mods collide; as in the original game, change the id"
                    + " in the config file of one of the two mods, config/<mod>.cfg, and restart; the mod says: " + m + ")";
        }
        return null;
    }
}
