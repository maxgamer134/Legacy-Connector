package org.kylebeep.legacyconnector.loader.fabric;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LoaderFlags;
import org.slf4j.LoggerFactory;

/** The Minecraft versions whose Fabric mods {@link FabricLane} translates, newest first; each has a name table, a switch and a folder of its own. */
public enum FabricSource {
    MC_1_20_1(LegacyVersion.V1_20_1, List.of("1.20.1", "1.20"), LoaderFlags.FABRIC1201, true),
    /** First tables only (docs/wiki/Fabric-1.19.2-Estimate.md); 1.19 and 1.19.1 use the same names but for a few of the chat's. */
    MC_1_19_2(LegacyVersion.V1_19_2, List.of("1.19.2", "1.19.1", "1.19"), LoaderFlags.FABRIC1192, true),
    /** First tables only (docs/wiki/Fabric-1.18.2.md); what 1.18.2 itself removed from 1.18 and 1.18.1 (block tags as objects, structure features) has no rows. */
    MC_1_18_2(LegacyVersion.V1_18_2, List.of("1.18.2", "1.18.1", "1.18"), LoaderFlags.FABRIC1182, true),
    /** First tables only (docs/wiki/Fabric-1.16.5.md); 1.16 and 1.16.1 had other biomes and dimensions and are not taken. */
    MC_1_16_5(LegacyVersion.V1_16_5, List.of("1.16.5", "1.16.4", "1.16.3", "1.16.2"), LoaderFlags.FABRIC1165, true);

    private static volatile Set<FabricSource> configured; // null before configure(): the defaults

    /** The Minecraft version whose intermediary names the mods use. */
    public final String mc;
    /** The folder below {@code mods/}, and the {@code ForwardStage} the chain of such a jar starts with. */
    public final String folder;
    public final String configKey;
    final LegacyVersion version;
    /** The Minecraft versions a mod may ask for to belong here. */
    final List<String> taken;
    private final LoaderFlags flag;
    /** Whether the version is on when neither the system property nor the config file says. */
    public final boolean byDefault;

    FabricSource(LegacyVersion version, List<String> taken, LoaderFlags flag, boolean byDefault) {
        this.byDefault = byDefault;
        this.version = version;
        this.mc = version.id();
        this.folder = "fabric-" + mc;
        this.configKey = "versions.fabric" + mc.replace(".", "");
        this.taken = taken;
        this.flag = flag;
    }

    /** In the comment above a version's key once it is on by default: a {@code false} below it is the player's own. */
    private static final String KNOWS = "On by default";

    /**
     * The config file is written with every default in it, so a version that was off when the file was made would stay off for good. A {@code false} under
     * the comment of that time was written by the layer: it becomes {@code true} once, with a comment that says so, and a later {@code false} stays.
     */
    public static void upgradeConfig(Path file) {
        if (!Files.isRegularFile(file)) return;
        try {
            String text = Files.readString(file, StandardCharsets.ISO_8859_1); // byte for byte, whatever the player's encoding
            String upgraded = upgraded(text);
            if (upgraded.equals(text)) return;
            Files.writeString(file, upgraded, StandardCharsets.ISO_8859_1);
            LoggerFactory.getLogger("LegacyConnector/Fabric").info("Fabric versions that are on by default now were switched on in {}; set them to false there to turn them off", file.getFileName());
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Fabric").warn("Could not bring the Fabric settings in {} up to date", file, e);
        }
    }

    static String upgraded(String text) {
        for (FabricSource s : values()) {
            if (!s.byDefault) continue;
            Matcher m = Pattern.compile("(?m)((?:^[ \\t]*#.*\\R)++)([ \\t]*" + Pattern.quote(s.configKey) + "[ \\t]*[=:][ \\t]*)false[ \\t]*$").matcher(text);
            if (!m.find() || !m.group(1).contains("Fabric mods of Minecraft " + s.mc) || m.group(1).contains(KNOWS)) continue;
            String newline = m.group(1).endsWith("\r\n") ? "\r\n" : "\n";
            text = text.substring(0, m.end(1)) + "# " + KNOWS + " since this file was made; false turns it off." + newline + m.group(2) + "true" + text.substring(m.end());
        }
        return text;
    }

    static void configure(Properties config) {
        Set<FabricSource> on = EnumSet.noneOf(FabricSource.class);
        for (FabricSource s : values()) {
            String value = config.getProperty(s.configKey, "").trim();
            if (value.isEmpty() ? s.byDefault : "true".equalsIgnoreCase(value)) on.add(s);
        }
        configured = on;
    }

    /** The system property when set, else the config key, else {@link #byDefault}. */
    public boolean enabled() {
        String prop = flag.get();
        return prop != null && !prop.isBlank() && !"unset".equals(prop) ? Boolean.parseBoolean(prop.trim()) : configured == null ? byDefault : configured.contains(this);
    }
}
