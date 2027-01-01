package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** An entity that a mod removes in its join event, without cancelling it, is not put into the world. */
class GoneWhileJoiningTest {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    /** Posts the event as the game does and answers whether the entity is gone although nobody cancelled. */
    private static boolean gone(Entity entity, Consumer<EntityJoinLevelEvent> mod) {
        IEventBus bus = BusBuilder.builder().build();
        bus.addListener(mod);
        assertFalse(bus.post(new EntityJoinLevelEvent(entity, entity.level())).isCanceled());
        return GoneWhileJoining.test(entity);
    }

    /** Arcane Archives 1.12.2 puts its fire-proof item in the place of a dropped one. */
    @Test
    void aDroppedItemThatIsReplaced() throws ReflectiveOperationException {
        assertTrue(gone(new ItemEntity(EntityType.ITEM, BlocksLevel.of(Map.of())), e -> e.getEntity().discard()));
    }

    /** ChromatiCraft 1.7.10 (convertCrystals) puts its own crystal in the place of an ender crystal. */
    @Test
    void anEnderCrystalThatIsReplaced() throws ReflectiveOperationException {
        assertTrue(gone(new EndCrystal(EntityType.END_CRYSTAL, BlocksLevel.of(Map.of())), e -> e.getEntity().discard()));
    }

    @Test
    void everythingElseJoins() throws ReflectiveOperationException {
        assertFalse(gone(new ItemEntity(EntityType.ITEM, BlocksLevel.of(Map.of())), e -> {}));
    }

    /** The one call the mixin wraps: after the event, and asked for every entity that is added with one. */
    @Test
    void theGameAddsAtOnePlaceAfterTheEvent() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = PersistentEntitySectionManager.class.getResourceAsStream("PersistentEntitySectionManager.class")) {
            new ClassReader(in).accept(node, 0);
        }
        String calls = "";
        for (var method : node.methods) {
            if (!method.name.equals("addEntity") || !method.desc.equals("(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && (call.name.equals("post") || call.name.equals("addEntityWithoutEvent"))) calls += call.name + " ";
            }
        }
        assertEquals("post addEntityWithoutEvent ", calls);
    }
}
