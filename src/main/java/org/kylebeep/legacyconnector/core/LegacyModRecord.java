package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Runtime state of one legacy mod: identity, the instance of its {@code @Mod} class, and the NeoForge container
 * that hosts it.
 */
public final class LegacyModRecord {
    public final String version;
    public final String legacyId;
    public final String modernId;
    /**
     * The mod id in the legacy names of this mod's blocks and items ({@code <contentId>:<name>}): its own, except for a ModLoader mod beside an
     * {@code @Mod} in one jar, whose content is named after that {@code @Mod} as in the worlds made before both kinds loaded.
     */
    public final String contentId;
    public final String mainClassName;
    public final ModContainer container;
    public final IEventBus modBus;
    public final JsonObject metadata;
    public final Logger logger;
    /** Set by the platform during construction. */
    public Class<?> mainClass;
    public Object instance;
    /** Version-specific state (e.g. the legacy ModContainer/ModMetadata objects). */
    public Object platformData;

    public LegacyModRecord(String version, String legacyId, String mainClassName, ModContainer container, IEventBus modBus, JsonObject metadata) {
        this.version = version;
        this.legacyId = legacyId;
        // the registry namespace; the FML id differs when a modern mod uses the same id (witchery -> witchery_legacy)
        this.modernId = metadata != null && metadata.has("modernId") ? metadata.get("modernId").getAsString() : container.getModId();
        this.contentId = metadata != null && metadata.has("contentId") ? metadata.get("contentId").getAsString() : legacyId;
        this.mainClassName = mainClassName;
        this.container = container;
        this.modBus = modBus;
        this.metadata = metadata;
        this.logger = LogManager.getLogger(legacyId);
    }

    /** The mod's jar also holds a coremod (FMLCorePluginContainsFMLMod); FML loaded those mods first. */
    /**
     * True for the copy of a mod that runs next to the same mod of another legacy version under its own id ({@code <id>_l<version>}, the loader's
     * side-by-side libraries: EnderCore for 1.7.10 next to EnderCore for 1.12.2).
     */
    public boolean sideBySideCopy() {
        // FML's id carries the suffix; the record's modernId stays the mod's own (registry namespace)
        String fml = container != null ? container.getModId() : modernId;
        return fml != null && version != null && fml.endsWith("_l" + version.replaceAll("[^a-z0-9]", ""));
    }

    /**
     * The config folder this mod's legacy API hands it: the game's, or for a side-by-side copy {@code config/<version>/}, so the two versions
     * of one mod never read each other's files (they share file names but not formats: 1.12.2 EnderCore's crop list broke the 1.7.10 one).
     */
    public java.io.File configDir(java.io.File base) {
        if (!sideBySideCopy()) return base;
        java.io.File own = new java.io.File(base, version);
        own.mkdirs();
        return own;
    }

    public boolean inCoreModJar() {
        return metadata != null && metadata.has("inCoreModJar") && metadata.get("inCoreModJar").getAsBoolean();
    }

    public String name() {
        return metadata != null && metadata.has("name") ? metadata.get("name").getAsString() : legacyId;
    }

    public String modVersion() {
        return metadata != null && metadata.has("version") ? metadata.get("version").getAsString() : container.getModInfo().getVersion().toString();
    }

    /** The Minecraft version the jar was made for (1.11.2 for a jar the 1.12.2 layer hosts). */
    public String minecraftVersion() {
        return metadata != null && metadata.has("sourceVersion") ? metadata.get("sourceVersion").getAsString() : version;
    }

    /** What the user knows the jar as: "Minecraft 1.2.5" for a 1.2.5 jar hosted on the 1.4.7 layer (the layer version is only a detail), else the version. */
    public String displayVersion() {
        if (metadata != null && metadata.has("sourceVersion")) {
            String source = metadata.get("sourceVersion").getAsString();
            if (!source.equals(version)) return "Minecraft " + source + ", hosted on the " + version + " layer";
        }
        return version;
    }

    public String dependencies() {
        return metadata != null && metadata.has("dependencies") ? metadata.get("dependencies").getAsString() : "";
    }

    public boolean flag(String key) {
        return metadata != null && metadata.has(key) && metadata.get(key).getAsBoolean();
    }

    /** The mod's jar as the user installed it (mods read their own jar through the container's source); the translated one when that is gone. */
    public Path originalFile() {
        Path installed = installedFile();
        return installed != null ? installed : sourceFile();
    }

    /** The mod's jar or folder as the user installed it, or null when it is not there: where this launch found it, else where it lay when it was translated. */
    public Path installedFile() {
        if (container != null) {
            for (String line : org.kylebeep.legacyconnector.core.flags.Flags.INSTALLED_FILES.get("").split("\n")) {
                int tab = line.indexOf('\t');
                if (tab < 0 || !line.substring(0, tab).equals(container.getModId())) continue;
                Path found = present(line.substring(tab + 1));
                if (found != null) return found;
            }
        }
        return metadata != null && metadata.has("sourcePath") ? present(metadata.get("sourcePath").getAsString()) : null;
    }

    private static Path present(String path) {
        try {
            Path p = Path.of(path);
            return java.nio.file.Files.isRegularFile(p) || java.nio.file.Files.isDirectory(p) ? p : null; // a mod folder in mods/ is its own source
        } catch (java.nio.file.InvalidPathException e) {
            return null;
        }
    }

    public Path sourceFile() {
        return container.getModInfo().getOwningFile().getFile().getFilePath();
    }

    @Override
    public String toString() {
        return legacyId + " [" + (metadata != null && metadata.has("sourceVersion") ? metadata.get("sourceVersion").getAsString() : version) + "]";
    }
}
