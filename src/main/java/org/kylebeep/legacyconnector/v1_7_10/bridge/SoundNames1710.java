package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * What a sound of today's game was called when a mod of 1.7.10 or older hears of it ({@code entity.creeper.primed} was {@code creeper.primed}); the other
 * way round from {@link SoundBridge}. The table is made from both games' sounds.json ({@code tools/gen_sounds_1710.py}).
 */
public final class SoundNames1710 {
    private SoundNames1710() {}

    private static final Map<String, String> NAMES = read();

    /** The names of 1.7.10 that 1.4.7 to 1.6.4 had others for, by the strings of those games' code. */
    private static final Map<String, String> BEFORE_17 = Map.ofEntries(Map.entry("creeper.primed", "random.fuse"), Map.entry("game.tnt.primed", "random.fuse"),
            Map.entry("dig.glass", "random.glass"), Map.entry("game.potion.smash", "random.glass"), Map.entry("gui.button.press", "random.click"));

    private static Map<String, String> read() {
        Map<String, String> names = new HashMap<>();
        try (var in = new BufferedReader(new InputStreamReader(SoundNames1710.class.getResourceAsStream("/legacyconnector/sounds-1710.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab > 0 && line.charAt(0) != '#') names.put(line.substring(0, tab), line.substring(tab + 1));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return names;
    }

    /** The 1.7.10 name (without its domain) of a sound event; a mod's own and one the old game had nothing for keep theirs. */
    public static String of(ResourceLocation sound) {
        return sound.getNamespace().equals("minecraft") ? NAMES.getOrDefault(sound.getPath(), sound.getPath()) : sound.getPath();
    }

    /** The name 1.4.7 to 1.6.4 used: 1.7 split the sounds of being hurt, falling and swimming by who makes them. */
    public static String before17(ResourceLocation sound) {
        String name = of(sound);
        if (name.startsWith("game.") && !name.equals("game.tnt.primed") && !name.equals("game.potion.smash")) {
            if (name.endsWith(".hurt.fall.big")) return "damage.fallbig";
            if (name.endsWith(".hurt.fall.small")) return "damage.fallsmall";
            if (name.endsWith(".swim.splash")) return "liquid.splash";
            if (name.endsWith(".swim")) return "liquid.swim";
            if (name.endsWith(".hurt") || name.endsWith(".die")) return "damage.hit";
        }
        return BEFORE_17.getOrDefault(name, name);
    }
}
