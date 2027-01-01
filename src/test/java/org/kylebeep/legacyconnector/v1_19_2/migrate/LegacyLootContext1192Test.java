package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.19.2's LootContext constructor without a level (a recipe viewer's random context, made in a static initializer) builds. */
class LegacyLootContext1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void withoutALevel() {
        RandomSource random = RandomSource.create(1);
        var ctx = new LegacyLootContext1192(random, 2.5f, null, null, null, new java.util.IdentityHashMap<>(), new java.util.HashMap<>());
        assertEquals(2.5f, ctx.getLuck());
        assertEquals(random, ctx.getRandom());
        assertNotNull(Loot1192.newContext(random, 0f, null, null, null, null, null));
    }

    /** 1.18.2's and 1.19.2's builder threw IllegalArgumentException for a missing parameter (mods catch it); 1.21.1's throws NoSuchElementException. */
    @Test
    void aMissingParameterThrowsTheOldException() {
        var origin = net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN;
        var builder = new LegacyLootContextBuilder1192(new net.minecraft.world.level.storage.loot.LootParams.Builder(null));
        var e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> builder.getParameter(origin));
        assertEquals("No parameter " + origin, e.getMessage());
        builder.withParameter(origin, net.minecraft.world.phys.Vec3.ZERO);
        assertEquals(net.minecraft.world.phys.Vec3.ZERO, builder.getParameter(origin));
    }

    private static LegacyLootContext1192 context() {
        return new LegacyLootContext1192(RandomSource.create(1), 0f, null, null, null, new java.util.IdentityHashMap<>(), new java.util.HashMap<>());
    }

    /** Up to 1.19.2 the consumer form rolled the table alone: a global loot modifier that adds a table's items with it must not be asked again. */
    @Test
    void theConsumerFormRunsNoLootModifiers() {
        var table = net.minecraft.world.level.storage.loot.LootTable.lootTable().withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                .add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(net.minecraft.world.item.Items.STONE).apply(
                        net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(
                                net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(130))))).build();
        table.setLootTableId(net.minecraft.resources.ResourceLocation.parse("loottest:stone"));
        var context = context();
        var counts = new java.util.ArrayList<Integer>();
        Loot1192.unmodifiedItems(table, context, stack -> counts.add(stack.getCount()));
        assertEquals(List.of(64, 64, 2), counts);
        assertEquals(net.neoforged.neoforge.common.loot.LootTableIdCondition.UNKNOWN_LOOT_TABLE, context.getQueriedLootTableId());
    }

    /** Filling a container ran them: the table's name is given to the context just before the modifiers are asked (there are none in this test). */
    @Test
    void fillingAContainerRunsTheLootModifiers() {
        var table = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        var id = net.minecraft.resources.ResourceLocation.parse("loottest:chest");
        table.setLootTableId(id);
        var context = context();
        try {
            Loot1192.fill(table, new net.minecraft.world.SimpleContainer(9), context);
        } catch (IllegalStateException noModifiersLoaded) {
            // no server, so no modifiers to run
        }
        assertEquals(id, context.getQueriedLootTableId());
    }
}
