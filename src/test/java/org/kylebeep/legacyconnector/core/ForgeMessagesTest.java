package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.ForgeI18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.ForgeFeature;
import org.apache.maven.artifact.versioning.VersionRange;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_15_2.migrate.ForgeI18n1152;

/** The layer's Forge text formatter gives the answers of Forge's own classes of 1.13.2 to 1.20.1 (forge-texts.tsv, written by tools/dev/ForgeTexts.java). */
class ForgeMessagesTest {
    private static final List<String> OLD = List.of("1.13.2", "1.14.4", "1.15.2", "1.16.1");
    private static final List<String> NEW = List.of("1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2", "1.19.3", "1.19.4", "1.20.1");

    private final Language before = Language.getInstance();
    private final Locale locale = Locale.getDefault();
    private final Map<String, String> texts = new HashMap<>();
    private final List<String[]> cases = new ArrayList<>();

    @BeforeAll
    static void features() {
        ForgeFeature.registerFeature("flag", new ForgeFeature.BooleanFeatureTest(IModInfo.DependencySide.BOTH, true));
        ForgeFeature.registerFeature("range", ForgeFeature.VersionFeatureTest.forVersionString(IModInfo.DependencySide.BOTH, "1.0"));
    }

    @BeforeEach
    void read() throws IOException {
        Locale.setDefault(Locale.US);
        try (var in = ForgeMessagesTest.class.getResourceAsStream("/legacyconnector/forge-texts.tsv")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\r?\n")) {
                if (line.isEmpty() || line.charAt(0) == '#') continue;
                String[] c = line.split("\t", -1);
                if (c[0].equals("text")) texts.put(c[1], c[2].replace("\\n", "\n"));
                else cases.add(c);
            }
        }
        Language.inject(new Language() {
            @Override public String getOrDefault(String key, String fallback) { return texts.getOrDefault(key, fallback); }
            @Override public boolean has(String key) { return texts.containsKey(key); }
            @Override public boolean isDefaultRightToLeft() { return false; }
            @Override public FormattedCharSequence getVisualOrder(FormattedText text) { return sink -> true; }
        });
    }

    @AfterEach
    void restore() {
        Language.inject(before);
        Locale.setDefault(locale);
    }

    @Test
    void everyCaseAnswersAsForge() {
        List<String> wrong = new ArrayList<>();
        int compared = 0;
        for (String[] c : cases) {
            for (String version : NEW) {
                // the one format 1.20.1 added: a text that names it is broken in the versions before
                if (c[1].contains("featurebound") && !version.equals("1.20.1")) continue;
                compared += compare(c, version, true, wrong);
            }
            for (String version : OLD) compared += compare(c, version, false, wrong);
        }
        assertEquals("", String.join("\n", wrong));
        assertTrue(compared > 1400, compared + " answers compared");
    }

    private int compare(String[] c, String version, boolean from1165, List<String> wrong) {
        String expected = expected(c, version);
        if (expected.equals("-") || expected.contains("InvalidVersionSpecificationException")) return 0;
        // a pattern that ended the game in Forge (ArrayIndexOutOfBounds out of the handler) is left as written
        if (c[0].equals("component") && expected.startsWith("!")) expected = "(left)";
        String got;
        try {
            Object[] args = args(c[2]);
            String text = c[1].equals("<null>") ? null : c[1].replace("\\n", "\n");
            got = switch (c[0]) {
                case "component" -> {
                    String filled = OldMessageTexts.filled(text, args, from1165);
                    yield filled == null ? "(left)" : filled;
                }
                case "strip" -> ForgeI18n.stripSpecialChars(text);
                case "message" -> from1165 ? ForgeI18n.parseMessage(text, args) : ForgeI18n1152.parseMessage(text, args);
                default -> from1165 ? ForgeI18n.parseFormat(text, args) : ForgeI18n1152.parseFormat(text, args);
            };
            got = got.replace("\n", "\\n");
        } catch (Exception e) {
            got = "!" + (e instanceof IllegalArgumentException ? IllegalArgumentException.class : e.getClass()).getName();
        }
        if (!got.equals(expected)) wrong.add(version + " " + String.join(" ", c[0], c[1], c[2]) + ": Forge <" + expected + ">, layer <" + got + ">");
        return 1;
    }

    private static String expected(String[] c, String version) {
        for (int i = 3; i < c.length; i++) {
            int eq = c[i].indexOf('=');
            String versions = c[i].substring(0, eq);
            if (versions.equals("*") || List.of(versions.split(",")).contains(version)) return c[i].substring(eq + 1);
        }
        throw new AssertionError("no answer of " + version + " for " + c[1]);
    }

    /** NeoForge writes its texts with %s where Forge had {0}: under a key of its own, or an old Forge key that leads to one, its notation is read. */
    @Test
    void textsOfTheHostAreReadInItsNotation() {
        texts.put("fml.menu.mods.info.version", "Version: %1$s");
        texts.put("neoforge.update.newversion", "New: %s");
        texts.put("forge.update.newversion", "New: %s");
        texts.put("forge.gui.exit", "Exit %s");
        texts.put("neoforge.gui.exit", "Other");
        assertEquals("Version: 1.0", ForgeI18n.parseMessage("fml.menu.mods.info.version", "1.0"));
        assertEquals("New: 2", ForgeI18n.parseMessage("forge.update.newversion", "2"));
        assertEquals("Exit %s", ForgeI18n.parseMessage("forge.gui.exit", "2"), "a pack's own text for the old key is a text for Forge");
        texts.put("fml.menu.loadingmods", ForgeLangKeys.text("fml.menu.loadingmods", k -> false, k -> k));
        assertEquals("5 mods loaded", ForgeI18n.parseMessage("fml.menu.loadingmods", 5));
    }

    @Test
    void theHostsKeysAreKnown() {
        assertTrue(ForgeMessages.HostKeys.KEYS.contains("fml.menu.mods.info.version"));
        assertTrue(ForgeMessages.HostKeys.KEYS.contains("neoforge.swim_speed"));
        assertThrows(IllegalArgumentException.class, () -> ForgeI18n.parseFormat("{x}", 1));
    }

    private static Object[] args(String spec) throws Exception {
        if (spec.isEmpty()) return new Object[0];
        String[] parts = spec.split("\\|", -1);
        Object[] out = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = arg(parts[i]);
        return out;
    }

    private static Object arg(String p) throws Exception {
        if (p.equals("null")) return null;
        String v = p.substring(2);
        int colon = v.indexOf(':');
        return switch (p.charAt(0)) {
            case 'i' -> Integer.valueOf(v);
            case 'd' -> Double.valueOf(v);
            case 'z' -> Boolean.valueOf(v);
            case 'x' -> new IllegalStateException(v.isEmpty() ? null : v);
            case 'r' -> VersionRange.createFromVersionSpec(v);
            case 'm' -> Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class},
                    (self, m, x) -> m.getName().equals("getModId") ? v.substring(0, colon) : m.getName().equals("getDisplayName") ? v.substring(colon + 1) : null);
            case 'b' -> {
                yield new ForgeFeature.Bound(v.substring(0, colon), v.substring(colon + 1), null);
            }
            default -> v;
        };
    }
}
