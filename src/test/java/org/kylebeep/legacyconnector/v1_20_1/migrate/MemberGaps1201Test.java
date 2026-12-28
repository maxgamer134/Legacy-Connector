package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.frog.FrogVariant;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MemberGaps1201Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void forgetChunkKeepsItsCoordinates() {
        var packet = MemberGaps1201.newForgetChunk(3, -7);
        assertEquals(3, packet.pos().x);
        assertEquals(-7, packet.pos().z);
    }

    @Test
    void aModifierIsFoundByItsUuid() {
        AttributeMap map = new AttributeMap(AttributeSupplier.builder().add(Attributes.MAX_HEALTH).build());
        UUID id = UUID.fromString("0b5a8a3c-1f0e-4a5e-9d7a-3d6f6a1c2b11");
        assertFalse(MemberGaps1201.hasModifier(map, Attributes.MAX_HEALTH.value(), id));
        map.getInstance(Attributes.MAX_HEALTH).addTransientModifier(new AttributeModifier(HolderCompat.modifierId(id), 2, AttributeModifier.Operation.ADD_VALUE));
        assertTrue(MemberGaps1201.hasModifier(map, Attributes.MAX_HEALTH.value(), id));
        assertTrue(MemberGaps1201.hasModifier(map, Attributes.MAX_HEALTH, id));
    }

    @Test
    void aScoreIsResetForOneObjectiveOrForAll() {
        Scoreboard board = new Scoreboard();
        Objective a = objective(board, "a");
        Objective b = objective(board, "b");
        ScoreHolder name = ScoreHolder.forNameOnly("Steve");
        for (Objective o : new Objective[] {a, b}) board.getOrCreatePlayerScore(name, o).set(5);
        MemberGaps1201.resetPlayerScore(board, "Steve", a);
        assertNull(board.getPlayerScoreInfo(name, a));
        assertEquals(5, board.getPlayerScoreInfo(name, b).value());
        MemberGaps1201.resetPlayerScore(board, "Steve", null);
        assertNull(board.getPlayerScoreInfo(name, b));
    }

    private static Objective objective(Scoreboard board, String name) {
        return board.addObjective(name, ObjectiveCriteria.DUMMY, net.minecraft.network.chat.Component.literal(name), ObjectiveCriteria.RenderType.INTEGER, true, null);
    }

    @Test
    void theLootTableOfABrushableBlockIsReadAndWrittenByItsId() {
        BrushableBlockEntity block = new BrushableBlockEntity(BlockPos.ZERO, Blocks.SUSPICIOUS_SAND.defaultBlockState());
        assertNull(MemberGaps1201.brushableLootTable(block));
        Identifier table = Identifier.fromNamespaceAndPath("somemod", "archaeology/ruin");
        MemberGaps1201.setBrushableLootTable(block, table);
        assertEquals(table, MemberGaps1201.brushableLootTable(block));
        MemberGaps1201.setBrushableLootTable(block, null);
        assertNull(MemberGaps1201.brushableLootTable(block));
    }

    @Test
    void frogVariantsAreTheRegisteredOnes() {
        FrogVariant cold = MemberGaps1201.frogVariant(FrogVariant.COLD);
        assertSame(BuiltInRegistries.FROG_VARIANT.getValue(FrogVariant.COLD), cold);
        assertTrue(cold.texture().getPath().contains("cold"));
    }

    @Test
    void aCompoundsEntriesAreAReadOnlyMap() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("a", 3);
        var entries = MemberGaps1201.tagEntries(tag);
        assertEquals(java.util.Map.of("a", net.minecraft.nbt.IntTag.valueOf(3)), entries);
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, entries::clear);
    }

    /** 1.20.1's condition named its trigger; the criterion built from it later must be of that trigger, not of any player trigger. */
    @Test
    void aPlayerConditionKeepsTheTriggerItWasMadeFor() {
        var slept = Round6Compat.playerCondition(Identifier.withDefaultNamespace("slept_in_bed"), null);
        assertSame(net.minecraft.advancements.CriteriaTriggers.SLEPT_IN_BED, Round6Compat.newCriterion(slept).trigger());
        assertTrue(slept.player().isEmpty());
        var tick = Round6Compat.playerCondition(Identifier.withDefaultNamespace("tick"), null);
        assertEquals(slept, tick);
        assertSame(net.minecraft.advancements.CriteriaTriggers.TICK, Round6Compat.newCriterion(tick).trigger());
        assertSame(net.minecraft.advancements.CriteriaTriggers.SLEPT_IN_BED, Round6Compat.newCriterion(slept).trigger(), "an equal condition of another trigger");
        var used = Round6Compat.itemUsedOnEntity(null, net.minecraft.advancements.criterion.ItemPredicate.Builder.item(), null);
        assertSame(net.minecraft.advancements.CriteriaTriggers.PLAYER_INTERACTED_WITH_ENTITY, Round6Compat.newCriterion(used).trigger());
    }

    @Test
    void theToolBlockSetsOf1165AreTheSameSetEachTime() {
        var other = org.kylebeep.legacyconnector.v1_15_2.migrate.Removed1152.otherAxeBlocks();
        assertTrue(other.contains(Blocks.LADDER));
        assertSame(other, org.kylebeep.legacyconnector.v1_15_2.migrate.Removed1152.otherAxeBlocks());
        assertTrue(org.kylebeep.legacyconnector.v1_15_2.migrate.Removed1152.hoeBlocks().contains(Blocks.HAY_BLOCK));
    }

    @Test
    void anIdMappersIdsAreALiveObjectMap() {
        var mapper = new net.minecraft.core.IdMapper<String>();
        mapper.add("a");
        mapper.add("b");
        var ids = IdMapperIds1201.of(mapper);
        assertEquals(1, ids.getInt("b"));
        assertEquals(2, ids.object2IntEntrySet().size());
        assertEquals(-1, ids.getInt("c"));
        ids.clear();
        assertEquals(-1, mapper.getId("a"));
    }

    @Test
    void aBuilderReadsAnAdvancementOf1201FromJson() {
        var json = com.google.gson.JsonParser.parseString("{\"display\":{\"icon\":{\"item\":\"minecraft:stone\",\"nbt\":\"{}\"},\"title\":\"t\",\"description\":\"d\"},"
                + "\"criteria\":{\"a\":{\"trigger\":\"minecraft:impossible\"}}}").getAsJsonObject();
        var id = Identifier.withDefaultNamespace("test");
        var made = AdvancementCompat.builderFromJson(json, new LegacyDeserializationContext(id)).build(id).value();
        assertTrue(made.display().orElseThrow().getIcon().is(net.minecraft.world.item.Items.STONE));
        assertEquals(java.util.Set.of("a"), made.criteria().keySet());
        assertTrue(json.getAsJsonObject("display").getAsJsonObject("icon").has("item"), "the mod's own JSON is left alone");
    }

    @Test
    void anItemWithoutEnchantmentsCallsNoVisitor() {
        MemberGaps1201.visitEnchantments((enchantment, level) -> org.junit.jupiter.api.Assertions.fail(), net.minecraft.world.item.ItemStack.EMPTY);
        MemberGaps1201.visitEnchantments((enchantment, level) -> org.junit.jupiter.api.Assertions.fail(), java.util.List.of(net.minecraft.world.item.ItemStack.EMPTY));
    }
}
