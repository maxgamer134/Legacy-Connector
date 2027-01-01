package org.kylebeep.legacyconnector.v1_18_2.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A serializer's {@code read} gets the name of the modifier's file. */
class LootModifierFileName1182Test {
    private static final class Named extends GlobalLootModifierSerializer1182<IGlobalLootModifier> {
        ResourceLocation seen;
        boolean asked;

        @Override
        public IGlobalLootModifier read(ResourceLocation location, JsonObject object, LootItemCondition[] conditions) {
            seen = location;
            asked = true;
            return null;
        }

        @Override
        public JsonObject write(IGlobalLootModifier instance) {
            return new JsonObject();
        }
    }

    @Test
    void theFileIsNamed() {
        GameForTests.boot();
        var file = ResourceLocation.fromNamespaceAndPath("m", "more_wheat");
        var serializer = new Named();
        var map = JsonOps.INSTANCE.getMap(new JsonObject()).getOrThrow();
        Loot1182.reading(file, () -> serializer.codec().decode(JsonOps.INSTANCE, map));
        assertEquals(file, serializer.seen);
        var later = new Named();
        later.codec().decode(JsonOps.INSTANCE, map);
        assertTrue(later.asked);
        assertNull(later.seen, "nothing is left of the file read before");
    }

    @Test
    void theGameReadsAFileInOnePlace() throws Exception {
        int found = 0;
        try (var in = net.neoforged.neoforge.common.loot.LootModifierManager.class.getResourceAsStream("LootModifierManager.class")) {
            var node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
            for (var m : node.methods) {
                if (!m.name.equals("apply") || !m.desc.startsWith("(Ljava/util/Map;")) continue;
                for (var i : m.instructions) {
                    if (i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals("com/mojang/serialization/Codec") && c.name.equals("parse")) found++;
                }
            }
        }
        assertEquals(1, found);
    }
}
