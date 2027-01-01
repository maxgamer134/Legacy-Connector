package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** {@code LivingEntityOldAttributes1201Mixin}, applied by the real Mixin: the constructor asks for the defaults before it makes the map, and for nothing after it. */
class OldAttributes1201MixinTest {
    private static final String LIVING = "net.minecraft.world.entity.LivingEntity", ATTRIBUTES = "net/minecraft/world/entity/ai/attributes/";

    @Test
    void theMapIsMadeWithTheOldDefaults(@TempDir Path dir) throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve("LivingEntity.class");
        Files.writeString(root.resolve("attributes.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"LivingEntityOldAttributes1201Mixin\"],\"injectors\":{\"defaultRequire\":1}}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                "attributes.json", LIVING);
        ClassNode node = new ClassNode();
        new ClassReader(Files.readAllBytes(made)).accept(node, 0);
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : node.methods.stream().filter(m -> m.name.equals("<init>")).findFirst().orElseThrow().instructions) {
            if (in instanceof MethodInsnNode c && (c.owner.startsWith(ATTRIBUTES) || c.name.contains("legacyconnector$"))) {
                calls.add(c.name.replaceAll(".*\\$legacyconnector\\$", ""));
            }
        }
        assertEquals(List.of("getSupplier", "defaults", "<init>"), calls);
        assertTrue(node.methods.stream().noneMatch(m -> m.name.contains("legacyconnector$inherit")));
    }
}
