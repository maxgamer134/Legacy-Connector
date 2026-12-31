package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod's weather renderer draws before the translucent blocks, once a frame. */
class EarlyWeatherTest {
    @AfterEach
    void forget() {
        EarlyWeather.alreadyDrawn();
    }

    @Test
    void drawnOnceAFrame() {
        int[] draws = {0};
        for (int frame = 0; frame < 2; frame++) {
            EarlyWeather.start(false, () -> ++draws[0] > 0);
            assertTrue(EarlyWeather.alreadyDrawn(), "the game's weather place draws nothing");
        }
        assertEquals(2, draws[0]);
    }

    @Test
    void withoutTheEarlierHookTheWeatherStaysInItsPlace() {
        assertFalse(EarlyWeather.alreadyDrawn());
        EarlyWeather.start(false, () -> true);
        EarlyWeather.alreadyDrawn();
        assertFalse(EarlyWeather.alreadyDrawn(), "one frame's drawing does not count for the next");
    }

    @Test
    void noRendererOfAModLeavesTheGamesWeather() {
        EarlyWeather.start(false, () -> false);
        assertFalse(EarlyWeather.alreadyDrawn());
        EarlyWeather.start(false, () -> true);
        EarlyWeather.start(false, () -> false);
        assertFalse(EarlyWeather.alreadyDrawn(), "a new frame forgets one that never reached the weather");
    }

    @Test
    void fabulousGraphicsAndShaderPacksKeepThePlace() {
        assertTrue(EarlyWeather.keepsPlace(true, null));
        assertTrue(EarlyWeather.keepsPlace(false, true));
        assertFalse(EarlyWeather.keepsPlace(false, null));
        assertFalse(EarlyWeather.keepsPlace(false, false));
        EarlyWeather.start(true, () -> {
            throw new AssertionError("drawn early");
        });
        assertFalse(EarlyWeather.alreadyDrawn());
    }

    /** The place the mixin injects at: before the translucent blocks in both branches of renderLevel, and before the weather. */
    @Test
    void theGameNamesTheTranslucentStepInBothBranches() throws Exception {
        ClassNode game = new ClassNode();
        try (InputStream in = LevelRenderer.class.getResourceAsStream("LevelRenderer.class")) {
            new ClassReader(in).accept(game, 0);
        }
        MethodNode level = game.methods.stream().filter(m -> m.name.equals("renderLevel")).findFirst().orElseThrow();
        List<String> steps = new ArrayList<>();
        for (AbstractInsnNode insn : level.instructions) {
            if (!(insn instanceof MethodInsnNode call)) continue;
            if (call.name.equals("popPush") && call.desc.equals("(Ljava/lang/String;)V")
                    && call.owner.equals("net/minecraft/util/profiling/ProfilerFiller") && call.getPrevious() instanceof LdcInsnNode name) {
                if (name.cst.equals("translucent") || name.cst.equals("weather")) steps.add((String) name.cst);
            }
        }
        assertEquals(List.of("translucent", "translucent", "weather", "weather"), steps);
    }
}
