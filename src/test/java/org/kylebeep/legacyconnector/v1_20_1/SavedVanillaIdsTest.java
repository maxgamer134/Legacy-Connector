package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.DSL;
import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SavedBlockStates;
import org.kylebeep.legacyconnector.core.VanillaBiomeIds;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;

/**
 * Vanilla ids and states a mod kept in its own data, where the game upgrades nothing: each means what the game's own upgrade makes of it. The ids are those
 * the versions 1.13.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1, 1.18.2, 1.19.2 and 1.20.1 had and 1.21.1 has not, with the data version of the last one that had it.
 */
class SavedVanillaIdsTest {
    private static final int V1132 = 1631, V1152 = 2230, V1165 = 2586, V1201 = 3465;
    private static final Map<String, Integer> ITEMS = Map.of("rose_red", V1132, "dandelion_yellow", V1132, "cactus_green", V1132, "sign", V1132,
            "zombie_pigman_spawn_egg", V1152, "grass_path", V1165, "grass", V1201, "scute", V1201);
    private static final Map<String, Integer> BLOCKS = Map.of("sign", V1132, "wall_sign", V1132, "grass_path", V1165, "grass", V1201);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (var key : List.of(Registries.ITEM, Registries.BLOCK, Registries.ENTITY_TYPE)) ForgeIds1201.aliasVanilla(key);
    }

    private static Tag fixed(DSL.TypeReference type, Tag old, int from) {
        return DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, old), from, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
    }

    private static String name(DSL.TypeReference type, String old, int from) {
        return fixed(type, StringTag.valueOf("minecraft:" + old), from).getAsString();
    }

    private static CompoundTag tag(String snbt) {
        try {
            return TagParser.parseTag(snbt);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aStackUnderEveryRenamedIdKeepsItsItem() {
        ITEMS.forEach((old, version) -> {
            ResourceLocation id = ResourceLocation.withDefaultNamespace(old), now = ResourceLocation.parse(name(References.ITEM_NAME, old, version));
            assertFalse(BuiltInRegistries.ITEM.containsKey(id), old);
            assertTrue(BuiltInRegistries.ITEM.containsKey(now), old);
            var read = ItemStackNbt.of(tag("{id:\"minecraft:" + old + "\",Count:3b,tag:{own:7}}"));
            assertSame(BuiltInRegistries.ITEM.get(now), read.getItem(), old);
            assertEquals(3, read.getCount(), old);
            assertEquals(7, ItemStackNbt.getTag(read).getInt("own"), old);
            var coded = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemStackCodec.legacyCodec()
                    .parse(net.minecraft.nbt.NbtOps.INSTANCE, tag("{id:\"minecraft:" + old + "\",Count:3}")).getOrThrow();
            assertSame(read.getItem(), coded.getItem(), old);
            assertEquals(3, coded.getCount(), old);
            // saved again under the present name, and read again
            CompoundTag saved = ItemStackNbt.save(read, new CompoundTag());
            assertEquals(now.toString(), saved.getString("id"), old);
            assertSame(read.getItem(), ItemStackNbt.of(saved).getItem(), old);
        });
        assertTrue(ItemStackNbt.of(tag("{id:\"minecraft:no_such_item\",Count:3b}")).isEmpty());
        // a name that is another item's now stays that item: the data does not say which version wrote it
        assertSame(net.minecraft.world.item.Items.STONE_SLAB, ItemStackNbt.of(tag("{id:\"minecraft:stone_slab\",Count:3b}")).getItem());
    }

    @Test
    void blocksEntitiesAndEnchantmentsToo() {
        BLOCKS.forEach((old, version) -> {
            var now = ResourceLocation.parse(name(References.BLOCK_NAME, old, version));
            assertTrue(BuiltInRegistries.BLOCK.containsKey(now), old);
            assertSame(BuiltInRegistries.BLOCK.get(now), BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(old)), old);
            assertSame(BuiltInRegistries.BLOCK.get(now), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag("{Name:\"minecraft:" + old + "\"}")).getBlock(), old);
        });
        assertSame(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(name(References.ENTITY_NAME, "zombie_pigman", V1152))),
                BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.withDefaultNamespace("zombie_pigman")));
        assertSame(net.minecraft.world.entity.EntityType.ZOMBIFIED_PIGLIN,
                net.minecraft.world.entity.EntityType.by(tag("{id:\"minecraft:zombie_pigman\"}")).orElseThrow());
        String sword = fixed(References.ITEM_STACK, tag("{id:\"minecraft:iron_sword\",Count:1b,tag:{Enchantments:[{id:\"minecraft:sweeping\",lvl:2s}]}}"), V1201).toString();
        String now = HolderCompat.renamedEnchantmentId(ResourceLocation.withDefaultNamespace("sweeping")).toString();
        assertTrue(sword.contains("\"" + now + "\""), sword);
    }

    /** The biomes the layer renames are renamed as the game does. (Those 1.18 merged into others stay unknown to a mod that asks: its world generation asks too.) */
    @Test
    void renamedBiomesAreTheGames() {
        for (String old : List.of("mountains", "snowy_tundra", "jungle_edge", "giant_tree_taiga", "giant_spruce_taiga", "wooded_mountains", "gravelly_mountains",
                "shattered_savanna", "wooded_badlands_plateau", "tall_birch_forest", "stone_shore", "nether")) {
            assertEquals(name(References.BIOME, old, old.equals("nether") ? V1152 : V1165), VanillaBiomeIds.current("minecraft:" + old), old);
        }
    }

    private static BlockState state(String snbt) {
        CompoundTag tag = tag(snbt), before = tag.copy();
        BlockState now = SavedBlockStates.now(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag), tag);
        assertEquals(before, tag); // the mod's own data is only read
        return now;
    }

    @Test
    void aStateTodaysBlockCannotHoldIsUpgraded() {
        for (int level = 0; level <= 3; level++) {
            String old = "{Name:\"minecraft:cauldron\",Properties:{level:\"" + level + "\"}}";
            var want = level == 0 ? Blocks.CAULDRON.defaultBlockState()
                    : Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, level);
            assertSame(want, state(old), old);
            assertSame(want, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), (CompoundTag) fixed(References.BLOCK_STATE, tag(old), V1165)), old);
        }
        String wall = "{Name:\"minecraft:cobblestone_wall\",Properties:{north:\"true\",south:\"true\",east:\"false\",west:\"false\",up:\"false\",waterlogged:\"true\"}}";
        assertSame(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), (CompoundTag) fixed(References.BLOCK_STATE, tag(wall), V1152)), state(wall));
        assertEquals("low", state(wall).getValue(net.minecraft.world.level.block.WallBlock.NORTH_WALL).getSerializedName());
        String jigsaw = "{Name:\"minecraft:jigsaw\",Properties:{facing:\"east\"}}";
        assertEquals("east_up", state(jigsaw).getValue(net.minecraft.world.level.block.JigsawBlock.ORIENTATION).getSerializedName());
    }

    @Test
    void everyStateOfTodayStaysAsItIs() {
        for (var block : BuiltInRegistries.BLOCK) for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            assertSame(state, SavedBlockStates.now(state, NbtUtils.writeBlockState(state)));
        }
        BlockState tall = Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(net.minecraft.world.level.block.WallBlock.NORTH_WALL,
                net.minecraft.world.level.block.state.properties.WallSide.TALL);
        CompoundTag strange = NbtUtils.writeBlockState(tall);
        strange.getCompound("Properties").putString("of_a_later_version", "1");
        assertSame(tall, SavedBlockStates.now(tall, strange));
        CompoundTag mod = tag("{Name:\"somemod:cauldron\",Properties:{level:\"3\"}}");
        assertSame(tall, SavedBlockStates.now(tall, mod));
    }
}
