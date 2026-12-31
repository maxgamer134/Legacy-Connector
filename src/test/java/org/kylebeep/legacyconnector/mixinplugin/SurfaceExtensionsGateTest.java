package org.kylebeep.legacyconnector.mixinplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The game's surface code is only touched when a mod with one of 1.16's surface builders can be there. */
class SurfaceExtensionsGateTest {
    private static final String MIXIN = "org.kylebeep.legacyconnector.mixin.mixinextras.SurfaceExtensions1165Mixin";

    private static boolean applied(String sources) {
        String key = LegacyMixinPlugin.SOURCES_PROPERTY, before = System.getProperty(key);
        try {
            if (sources == null) System.clearProperty(key); else System.setProperty(key, sources);
            return new LegacyMixinPlugin().shouldApplyMixin("net.minecraft.world.level.levelgen.SurfaceSystem", MIXIN);
        } finally {
            if (before == null) System.clearProperty(key); else System.setProperty(key, before);
        }
    }

    @Test
    void notWithoutAModFromBefore118() {
        assertFalse(applied(null), "no translated mod");
        assertFalse(applied(""), "no mod of an older version");
        for (String version : new String[] {"1.18.2", "1.19.2"}) assertFalse(applied("a=" + version), version);
        assertFalse(applied("a=1.18.2,b=1.19.2"));
    }

    @Test
    void withAModFromBefore118() {
        for (String version : new String[] {"1.17.1", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"}) {
            assertTrue(applied("a=" + version), version);
            assertTrue(applied("a=1.19.2,b=" + version + ",c=1.18.2"), version + " among others");
        }
    }

    @Test
    void theGameStillAsksForTheBiomesThere() throws Exception {
        ClassNode system = new ClassNode();
        try (var in = SurfaceExtensionsGateTest.class.getResourceAsStream("/net/minecraft/world/level/levelgen/SurfaceSystem.class")) {
            new ClassReader(in).accept(system, 0);
        }
        long asked = 0, methods = 0;
        for (var m : system.methods) {
            if (!m.name.equals("buildSurface")) continue;
            methods++;
            for (var i : m.instructions) {
                if (i instanceof MethodInsnNode call && call.owner.equals("net/minecraft/core/Holder") && call.name.equals("is")
                        && call.desc.equals("(Lnet/minecraft/resources/ResourceKey;)Z")) asked++;
            }
        }
        assertEquals(1, methods);
        assertEquals(3, asked, "eroded badlands, frozen ocean, deep frozen ocean");
    }
}
