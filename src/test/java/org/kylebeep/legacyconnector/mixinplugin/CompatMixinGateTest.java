package org.kylebeep.legacyconnector.mixinplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Compat mixins on a Minecraft or NeoForge class apply only when their mod is installed (#701: Astral Sorcery's collision mixin on
 * {@code Entity} applied to every game and, beside Lithium, left a bridge method that failed to verify at bootstrap).
 */
class CompatMixinGateTest {
    private static final java.util.function.Predicate<String> NO_NATIVE = id -> false;

    @Test
    void aModIdMatchesTheLoadersListInAnyFamilyWithoutCase() {
        assertTrue(LegacyMixinPlugin.anyModPresent(new String[] {"astralsorcery"}, "1.7.10:CoFHCore,1.20.1:AstralSorcery", NO_NATIVE));
        assertTrue(LegacyMixinPlugin.anyModPresent(new String[] {"betterquesting"}, "betterquesting", NO_NATIVE));
        assertFalse(LegacyMixinPlugin.anyModPresent(new String[] {"astralsorcery"}, "1.7.10:CoFHCore,1.12.2:quark", NO_NATIVE));
        assertFalse(LegacyMixinPlugin.anyModPresent(new String[] {"astralsorcery"}, "", NO_NATIVE));
        // an id is the whole entry, not a part of it
        assertFalse(LegacyMixinPlugin.anyModPresent(new String[] {"astral"}, "1.20.1:astralsorcery", NO_NATIVE));
    }

    @Test
    void aFamilyNamesOneLegacyVersionAndNoNativeMod() {
        assertTrue(LegacyMixinPlugin.anyModPresent(new String[] {"1.20.1:astralsorcery"}, "1.20.1:astralsorcery", NO_NATIVE));
        assertFalse(LegacyMixinPlugin.anyModPresent(new String[] {"1.20.1:astralsorcery"}, "1.12.2:astralsorcery", NO_NATIVE));
        assertFalse(LegacyMixinPlugin.anyModPresent(new String[] {"1.20.1:astralsorcery"}, "", id -> true));
    }

    /**
     * Mekanism's registry objects: the mixins give today's class, a holder, the method of the older one. An original Mekanism (1.15.2 to 1.20.1) has classes of
     * the same name with the method in them, and lost every block entity when the mixin's body, which casts to a holder, took its place.
     */
    @Test
    void aClassThatHasTheMethodItselfKeepsIt() throws Exception {
        String block = "()Lnet/minecraft/world/level/block/Block;", module = "()Lmekanism/api/gear/ModuleData;";
        for (String[] m : new String[][] {{"MekanismBlockObjectMixin", "getBlock", block}, {"MekanismModuleObjectMixin", "getModuleData", module}}) {
            org.objectweb.asm.tree.ClassNode mixin = node("org/kylebeep/legacyconnector/mixin/compat/" + m[0]);
            assertTrue(LegacyMixinPlugin.addsWhatTargetHas(mixin, target(m[1], m[2])), m[0] + " on the original class");
            assertFalse(LegacyMixinPlugin.addsWhatTargetHas(mixin, target("asItem", "()Lnet/minecraft/world/item/Item;")), m[0] + " on today's class");
            assertFalse(LegacyMixinPlugin.addsWhatTargetHas(mixin, target(m[1], "(I)V")), "another method of that name");
        }
        // a handler in a compat mixin is not a method it adds
        org.objectweb.asm.tree.ClassNode sodium = node("org/kylebeep/legacyconnector/mixin/compat/SodiumExpFogMixin");
        for (var handler : sodium.methods) assertFalse(LegacyMixinPlugin.addsWhatTargetHas(sodium, target(handler.name, handler.desc)), handler.name);
    }

    private static org.objectweb.asm.tree.ClassNode target(String method, String desc) {
        var node = new org.objectweb.asm.tree.ClassNode();
        node.name = "example/RegistryObject";
        node.methods.add(new org.objectweb.asm.tree.MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, method, desc, null, null));
        return node;
    }

    @Test
    void aNativeModCountsForAPlainId() {
        assertTrue(LegacyMixinPlugin.anyModPresent(new String[] {"galacticraft"}, "", "galacticraft"::equals));
        assertFalse(LegacyMixinPlugin.anyModPresent(new String[] {"galacticraft"}, "", "galacticraftcore"::equals));
    }

    @Test
    void theAnnotationIsReadFromTheClassFile() throws Exception {
        org.objectweb.asm.tree.ClassNode gated = node("org/kylebeep/legacyconnector/mixin/compat/AstralCollision1165Mixin");
        assertNotNull(LegacyMixinPlugin.onlyWithMod(gated));
        assertEquals("astralsorcery", LegacyMixinPlugin.onlyWithMod(gated)[0]);
        assertEquals(null, LegacyMixinPlugin.onlyWithMod(node("org/kylebeep/legacyconnector/mixin/compat/SodiumExpFogMixin")));
    }

    /** The self check (MixinSelfCheck) expects nothing of a mixin its gate turned off; it is on again once the mod is in the loader's list. */
    @Test
    void aGatedMixinIsOffWithoutItsModAndOnWithIt() throws Exception {
        org.objectweb.asm.tree.ClassNode astral = node("org/kylebeep/legacyconnector/mixin/compat/AstralCollision1165Mixin");
        String key = LegacyMixinPlugin.PRESENT_LEGACY_MODS_PROPERTY, before = System.getProperty(key);
        try {
            System.setProperty(key, "1.7.10:CoFHCore");
            assertTrue(LegacyMixinPlugin.gatedOff(astral));
            System.setProperty(key, "1.7.10:CoFHCore,1.20.1:astralsorcery");
            assertFalse(LegacyMixinPlugin.gatedOff(astral));
            assertFalse(LegacyMixinPlugin.gatedOff(node("org/kylebeep/legacyconnector/mixin/compat/SodiumExpFogMixin")), "no gate");
        } finally {
            if (before == null) System.clearProperty(key); else System.setProperty(key, before);
        }
    }

    /** The two mixins on the face culling of chunk meshing are off until a coremod's hook list names their site, by its key or its earlier key. */
    @Test
    void faceCullingMixinsNeedACoremodThatHooksThem(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        String site = "net/minecraft/block/Block.func_149646_a(Lnet/minecraft/world/IBlockAccess;IIII)Z#tail";
        Path other = Files.writeString(dir.resolve("a.txt"), "net/minecraft/world/World.func_72835_b()V#head-cancel\tm/Hooks\tweather\t()Z\n");
        Path hooking = Files.writeString(dir.resolve("b.txt"), site + "\tm/Hooks\tside\t(Z)Z\n");
        Path earlier = Files.writeString(dir.resolve("c.txt"), "net/minecraft/block/Block.other()V#tail\tm/Hooks\tside\t(Z)Z\t\t\t" + site + "\n");
        String key = LegacyMixinPlugin.COREMOD_HOOKS_PROPERTY, before = System.getProperty(key);
        try {
            for (String name : List.of("mixin/BlockFaceCoremodHookMixin", "mixin/compat/SodiumOcclusionSideMixin")) {
                org.objectweb.asm.tree.ClassNode mixin = node("org/kylebeep/legacyconnector/" + name);
                System.clearProperty(key);
                assertTrue(LegacyMixinPlugin.gatedOff(mixin), name + " without coremods");
                System.setProperty(key, other.toString());
                assertTrue(LegacyMixinPlugin.gatedOff(mixin), name + " with another hook");
                System.setProperty(key, other + java.io.File.pathSeparator + hooking);
                assertFalse(LegacyMixinPlugin.gatedOff(mixin), name);
                System.setProperty(key, earlier.toString());
                assertFalse(LegacyMixinPlugin.gatedOff(mixin), name + " by the earlier key");
            }
        } finally {
            if (before == null) System.clearProperty(key); else System.setProperty(key, before);
        }
    }

    private static org.objectweb.asm.tree.ClassNode node(String internal) throws Exception {
        try (var in = CompatMixinGateTest.class.getClassLoader().getResourceAsStream(internal + ".class")) {
            assertNotNull(in, internal);
            org.objectweb.asm.tree.ClassNode n = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(n, org.objectweb.asm.ClassReader.SKIP_CODE);
            return n;
        }
    }

    /** Every compat mixin whose {@code @Mixin} names a game class (an import from net.minecraft or net.neoforged) carries {@code @OnlyWithMod}. */
    @Test
    void everyCompatMixinOnAGameClassIsGatedOnItsMod() throws Exception {
        int checked = gated("compat");
        assertTrue(checked > 20, "read the compat mixins (" + checked + ")");
        checked = gated("embeddium");
        assertTrue(checked > 8, "read the Embeddium mixins (" + checked + ")");
    }

    private static int gated(String set) throws Exception {
        String json = Files.readString(Path.of("src/main/resources/legacyconnector." + set + ".mixins.json"), StandardCharsets.UTF_8);
        Matcher names = Pattern.compile("\"([A-Za-z0-9_]+Mixin)\"").matcher(json);
        Pattern mixin = Pattern.compile("@Mixin\\s*\\(\\s*(?:value\\s*=\\s*)?\\{?\\s*([A-Za-z0-9_.$]+)\\.class");
        List<String> ungated = new ArrayList<>();
        int checked = 0;
        while (names.find()) {
            String name = names.group(1);
            Path source = Path.of("src/main/java/org/kylebeep/legacyconnector/mixin", set, name + ".java");
            String text = Files.readString(source, StandardCharsets.UTF_8);
            checked++;
            Matcher m = mixin.matcher(text);
            if (!m.find()) continue; // targets = "..." (the other mod's own class)
            String target = m.group(1);
            String simple = target.substring(target.lastIndexOf('.') + 1);
            boolean game = target.startsWith("net.minecraft.") || target.startsWith("net.neoforged.")
                    || Pattern.compile("import\\s+net\\.(minecraft|neoforged)\\.[A-Za-z0-9_.]*\\." + Pattern.quote(simple) + "\\s*;").matcher(text).find();
            if (game && !text.contains("@OnlyWithMod(")) ungated.add(name + " -> " + target);
        }
        assertTrue(ungated.isEmpty(), "compat mixins on a game class without @OnlyWithMod: " + ungated);
        return checked;
    }
}
