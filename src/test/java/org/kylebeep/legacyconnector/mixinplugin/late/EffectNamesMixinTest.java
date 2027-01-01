package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An old mod's effect registered as {@code minecraft:poison} and the like, in the game's effect class with the real Mixin ({@link EffectNamesRun}). */
class EffectNamesMixinTest {
    private static final String EFFECT = "net.minecraft.world.effect.MobEffect";

    @TempDir
    Path dir;

    private List<String> effects(boolean layer) throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        if (layer) {
            Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                    + "\"mixins\":[\"EffectNames1201Mixin\"],\"injectors\":{\"defaultRequire\":1}}");
            FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                    dir.resolve("MobEffect.class").toString(), "layer.json", EFFECT);
            Path target = root.resolve(EFFECT.replace('.', '/') + ".class");
            Files.createDirectories(target.getParent());
            Files.move(dir.resolve("MobEffect.class"), target);
        }
        return FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", EffectNamesRun.class.getName()).stream()
                .filter(l -> l.startsWith("EFFECT ")).map(l -> l.substring(7)).toList();
    }

    /** As often as 1.20.1's {@code isDurationEffectTick} said for the name, and the work of its {@code applyEffectTick}. */
    @Test
    void anEffectUnderANameOfTheGameHasItsTurnsAndItsWork() throws Exception {
        assertEquals(List.of("poison 4", "wither 2", "regeneration 2 heals 1.0 stays true half splash 1.0", "hunger 100",
                "instant_health 0 heals 4.0 stays true half splash 2.0", "saturation 0", "speed 0", "own 0 heals 0.0 stays true half splash 0.0"), effects(true));
    }

    /** The control: 1.21.1's base class never has a turn and does nothing. */
    @Test
    void withoutTheLayerNothingHappens() throws Exception {
        assertEquals(List.of("poison 0", "wither 0", "regeneration 0 heals 0.0 stays true half splash 0.0", "hunger 0",
                "instant_health 0 heals 0.0 stays true half splash 0.0", "saturation 0", "speed 0", "own 0 heals 0.0 stays true half splash 0.0"), effects(false));
    }
}
