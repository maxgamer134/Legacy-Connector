package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Crackiness;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_19_2.migrate.RemovedCalls1192;

/** Members 1.20.2 to 1.21.1 removed, as the layer answers them. */
class RemovedMembers1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void anIdSerializerWritesTheNumberOfTheValue() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        RemovedMembers1201.<Item>simpleId(BuiltInRegistries.ITEM).codec().encode(buf, Items.APPLE);
        assertEquals(BuiltInRegistries.ITEM.getId(Items.APPLE), net.minecraft.network.VarInt.read(buf.duplicate()));
        assertSame(Items.APPLE, RemovedMembers1201.<Item>simpleId(BuiltInRegistries.ITEM).codec().decode(buf));
    }

    @Test
    void anIronGolemCracksAtItsOwnThresholds() {
        assertEquals(Crackiness.Level.NONE, RemovedMembers1201.golemCrackiness(1F));
        assertEquals(Crackiness.Level.LOW, RemovedMembers1201.golemCrackiness(0.7F));
        assertEquals(Crackiness.Level.HIGH, RemovedMembers1201.golemCrackiness(0.1F));
    }

    @Test
    void predicatesWithoutAConditionMatchEverything() {
        assertTrue(RemovedMembers1201.distanceAny().matches(0, 0, 0, 500, 60, -500));
        assertTrue(RemovedMembers1201.damageAny().sourceEntity().isEmpty());
        assertTrue(RemovedCalls1192.effects().effectMap().isEmpty());
    }

    @Test
    void theRecipeIteratorGivesOneItemPerSlot() {
        var items = List.of(3, 5).iterator();
        assertEquals(3, RemovedMembers1201.nextItem(items));
        assertEquals(5, RemovedMembers1201.nextItem(items));
        assertEquals(0, RemovedMembers1201.nextItem(items));
    }

    @Test
    void aBundleTooltipKeepsItsItems() {
        NonNullList<ItemStack> items = NonNullList.create();
        items.add(new ItemStack(Items.APPLE, 2));
        assertEquals(1, RemovedMembers1201.contents(Round19Compat.newBundleTooltip(items, 2)).size());
    }

    @Test
    void theTagsNeoForgeDroppedKeepTheirConventionName() {
        assertEquals("c:dusts/prismarine", TagStandIns1201.itemTag("DUSTS_PRISMARINE").location().toString());
        assertEquals("c:storage_blocks/amethyst", TagStandIns1201.blockTag("STORAGE_BLOCKS_AMETHYST").location().toString());
        assertFalse(TagStandIns1201.itemTag("STORAGE_BLOCKS_AMETHYST").location().getPath().contains("_amethyst"));
    }

    @Test
    void aFormerJsonCriterionAndALateRegisteredDistanceTrigger() {
        var json = com.google.gson.JsonParser.parseString("{\"trigger\":\"minecraft:impossible\"}").getAsJsonObject();
        assertSame(net.minecraft.advancements.CriteriaTriggers.IMPOSSIBLE, RemovedMembers1201.criterionFromJson(json, null).trigger());
        var id = net.minecraft.resources.Identifier.fromNamespaceAndPath("test", "fall");
        var trigger = RemovedMembers1201.newDistanceTrigger(id);
        assertEquals(id, Round19Compat.TRIGGER_IDS.remove(trigger));
        assertTrue(RemovedMembers1201.distanceCondition(id, null, null, null).distance().isEmpty());
    }

    @Test
    void everyObjectiveOfACriterionGetsTheScore() {
        var board = new net.minecraft.world.scores.Scoreboard();
        var dummy = net.minecraft.world.scores.criteria.ObjectiveCriteria.DUMMY;
        for (String name : new String[] {"a", "b"}) board.addObjective(name, dummy, net.minecraft.network.chat.Component.literal(name), dummy.getDefaultRenderType(), false, null);
        MemberGaps1201.forAllObjectives(board, dummy, "Alex", score -> score.setScore(7));
        assertEquals(2, board.listPlayerScores(net.minecraft.world.scores.ScoreHolder.forNameOnly("Alex")).size());
        assertEquals(7, MiddleCompat.playerScore(board, "Alex", board.getObjective("b")).getScore());
    }
}
