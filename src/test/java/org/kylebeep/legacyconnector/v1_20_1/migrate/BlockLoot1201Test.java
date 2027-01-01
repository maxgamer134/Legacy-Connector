package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.RegistryLayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BlockLoot1192;

/** The game's own block loot helpers, used by a mod while the game runs. */
class BlockLoot1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static String json(LootItemCondition.Builder condition) {
        return LootItemCondition.DIRECT_CODEC.encodeStart(BlockLoot1201.registries().createSerializationContext(JsonOps.INSTANCE), condition.build()).getOrThrow().toString();
    }

    private static String json(LootTable.Builder table) {
        return LootTable.DIRECT_CODEC.encodeStart(BlockLoot1201.registries().createSerializationContext(JsonOps.INSTANCE), table.build()).getOrThrow().toString();
    }

    @Test
    void theConditionsAskForWhatTheirNamesSay() {
        String silk = json(BlockLoot1201.hasSilkTouch());
        assertTrue(silk.contains("minecraft:match_tool") && silk.contains("minecraft:silk_touch"), silk);
        String not = json(BlockLoot1201.hasNoSilkTouch());
        assertTrue(not.contains("minecraft:inverted") && not.contains("minecraft:silk_touch"), not);
        String either = json(BlockLoot1201.hasShearsOrSilkTouch());
        assertTrue(either.contains("minecraft:any_of") && either.contains("minecraft:shears") && either.contains("minecraft:silk_touch"), either);
        assertTrue(json(BlockLoot1201.hasNoShearsOrSilkTouch()).contains(either), "the opposite of the one before");
    }

    /** An object kept from before any world builds tables, a stone that survives explosions not decaying among them. */
    @Test
    void theKeptObjectBuildsTables() {
        var loot = BlockLoot1201.newVanilla();
        assertTrue(json(loot.createSingleItemTable(Items.STICK)).contains("minecraft:stick"));
        String ore = json(BlockLoot1192.createSilkTouchDispatchTable(Blocks.IRON_ORE, LootItem.lootTableItem(Items.RAW_IRON)));
        assertTrue(ore.contains("minecraft:silk_touch") && ore.contains("minecraft:iron_ore") && ore.contains("minecraft:raw_iron"), ore);
    }

    /**
     * While a loot load runs (the first one of a world has no server yet) the enchantment is the one of the world being loaded: a tool carries that one, and a
     * condition compares by identity.
     */
    @Test
    void duringALoadTheEnchantmentIsTheLoadsOwn() {
        var other = BlockLoot1201.now().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        var mine = loadBegins(other.value());
        try {
            LootTableRegistries.parsed(); // tables built in code join after the parsing
            assertSame(mine, BlockLoot1201.registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH));
        } finally {
            LootTableRegistries.loadEnds();
        }
        assertSame(other, BlockLoot1201.registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH));
    }

    /** A table that cannot be read fails the load before its last step: the next world does not get the registries of this one. */
    @Test
    void aFailedLoadLeavesNothingBehind() {
        var other = BlockLoot1201.now().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        try {
            loadBegins(other.value());
            var failing = new java.util.concurrent.CompletableFuture<Object>();
            LootTableRegistries.endsWith(failing);
            assertTrue(LootTableRegistries.building() != null);
            failing.completeExceptionally(new IllegalStateException("a table"));
            assertSame(null, LootTableRegistries.building());
            assertSame(other, BlockLoot1201.registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH));

            loadBegins(other.value());
            var late = new java.util.concurrent.CompletableFuture<Object>();
            LootTableRegistries.endsWith(late);
            var mine = loadBegins(other.value());
            late.completeExceptionally(new IllegalStateException("a table"));
            assertSame(mine, BlockLoot1201.registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), "the load after it goes on");
        } finally {
            LootTableRegistries.parsed();
            LootTableRegistries.loadEnds();
        }
    }

    /** What {@code ApplyBonusCount.addOreBonusCount(Enchantments.BLOCK_FORTUNE)} and the like take from a mod's constant. */
    @Test
    void duringALoadAModsConstantIsTheLoadsOwnToo() {
        var constant = LegacyEnchantment.ofId(Enchantments.SILK_TOUCH.location());
        var mine = loadBegins(BlockLoot1201.now().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH).value());
        try {
            LootTableRegistries.parsed();
            assertSame(mine, constant.holder());
            // tags are bound after the loot: a function that names one gets it all the same
            var tag = net.minecraft.tags.EnchantmentTags.ON_RANDOM_LOOT;
            assertEquals(tag, MigrateContext.provider().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(tag).key());
        } finally {
            LootTableRegistries.loadEnds();
        }
    }

    /** A bonus a mod keeps in a static outlives the world it was made in, or was made before any. */
    @Test
    void aKeptBonusFindsThisWorldsEnchantment() {
        var kept = LegacyEnchantment.ofId(Enchantments.SILK_TOUCH.location()).holder();
        var world = new MappedRegistry<Enchantment>(Registries.ENCHANTMENT, Lifecycle.stable());
        var mine = world.register(Enchantments.SILK_TOUCH, kept.value(), RegistrationInfo.BUILT_IN);
        RegistryAccess access = new RegistryAccess.ImmutableRegistryAccess(List.of(world));
        assertSame(mine, KeptLootEnchantment1201.in(access, kept));
        assertSame(mine, KeptLootEnchantment1201.in(access, mine));
        // one this world does not have stays, and so does everything where there are no enchantments
        var fortune = BlockLoot1201.now().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE);
        assertSame(fortune, KeptLootEnchantment1201.in(access, fortune));
        assertSame(kept, KeptLootEnchantment1201.in(RegistryAccess.EMPTY, kept));
    }

    /** A loot load of a world that has this one enchantment; answers its holder. */
    private static net.minecraft.core.Holder<Enchantment> loadBegins(Enchantment silkTouch) {
        var world = new MappedRegistry<Enchantment>(Registries.ENCHANTMENT, Lifecycle.stable());
        var mine = world.register(Enchantments.SILK_TOUCH, silkTouch, RegistrationInfo.BUILT_IN);
        LayeredRegistryAccess<RegistryLayer> layers = new LayeredRegistryAccess<>(List.of(RegistryLayer.values())).replaceFrom(RegistryLayer.WORLDGEN,
                new RegistryAccess.ImmutableRegistryAccess(Stream.<RegistryAccess.RegistryEntry<?>>of(new RegistryAccess.RegistryEntry<>(Registries.ENCHANTMENT, world))).freeze());
        LootTableRegistries.loadBegins(layers);
        return mine;
    }

    /** 1.20.1's result: the serializer as type, the category "misc", the name as id, an empty advancement id and no advancement. */
    @Test
    void aSpecialRecipeIsItsTypeAndCategory() {
        List<Object> out = new ArrayList<>();
        RecipeBuilders1201.save(RecipeBuilders1201.special(RecipeSerializer.ARMOR_DYE), out::add, "pack:dye");
        assertEquals(1, out.size());
        LegacyRecipeResult r = (LegacyRecipeResult) out.get(0);
        JsonObject expected = new JsonObject();
        expected.addProperty("type", "minecraft:crafting_special_armordye");
        expected.addProperty("category", "misc");
        assertEquals(expected, r.serializeRecipe());
        assertEquals("pack:dye", r.getId().toString());
        assertEquals("minecraft:", r.getAdvancementId().toString());
        assertEquals(null, r.serializeAdvancement());
        assertSame(RecipeSerializer.ARMOR_DYE, r.getType());
    }
}
