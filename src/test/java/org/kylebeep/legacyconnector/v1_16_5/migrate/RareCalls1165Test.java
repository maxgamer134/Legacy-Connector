package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.critereon.*;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/** 1.16.5's predicates made by their constructors ask what 1.21.1's own ones ask, and the rows name helpers that are there. */
class RareCalls1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private record Named<T>(ResourceLocation getName) implements Tag1171.Named<T> {
        @Override
        public boolean contains(T value) {
            return false;
        }

        @Override
        public List<T> getValues() {
            return List.of();
        }
    }

    @Test
    void blocksAndFluids() {
        var stone = RareCalls1165.newBlock(null, Blocks.STONE, StatePropertiesPredicate.Builder.properties().build().orElse(null), null);
        assertTrue(stone.blocks().orElseThrow().contains(Blocks.STONE.builtInRegistryHolder()));
        assertEquals(1, stone.blocks().orElseThrow().size());
        var own = RareCalls1165.newBlock(Tag1171.fromSet(Set.of(Blocks.DIRT, Blocks.SAND)), null, null, null);
        assertEquals(2, own.blocks().orElseThrow().size());
        assertEquals(0, RareCalls1165.newBlock(Tag1171.fromSet(Set.of(Blocks.DIRT)), Blocks.STONE, null, null).blocks().orElseThrow().size(), "both are asked");
        var named = RareCalls1165.newBlock(new Named<>(ResourceLocation.withDefaultNamespace("logs")), null, null, null);
        assertEquals(net.minecraft.tags.BlockTags.LOGS, named.blocks().orElseThrow().unwrapKey().orElseThrow());
        assertTrue(RareCalls1165.newBlock(null, null, null, null).blocks().isEmpty());
        assertTrue(RareCalls1165.newFluid(null, Fluids.LAVA, null).fluids().orElseThrow().contains(Fluids.LAVA.builtInRegistryHolder()));
        assertEquals(1, RareCalls1165.newFluid(Tag1171.fromSet(Set.of(Fluids.WATER)), null, null).fluids().orElseThrow().size());
    }

    @Test
    void damageAsksWhatIsNotNull() {
        var pig = EntityPredicate.Builder.entity().of(EntityType.PIG).build();
        var any = EntityPredicate.Builder.entity().build();
        var made = RareCalls1165.newDamageSource(true, null, null, null, null, false, null, null, any, pig);
        assertEquals(List.of(TagPredicate.is(DamageTypeTags.IS_PROJECTILE), TagPredicate.isNot(DamageTypeTags.IS_FIRE)), made.tags());
        assertTrue(made.directEntity().isEmpty());
        assertEquals(Optional.of(pig), made.sourceEntity());
    }

    @Test
    void equipmentSlotsInTheOldOrder() {
        ItemPredicate[] p = new ItemPredicate[6];
        var items = List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.IRON_SWORD, Items.SHIELD);
        for (int i = 0; i < 6; i++) p[i] = ItemPredicate.Builder.item().of(items.get(i)).build();
        var made = RareCalls1165.newEquipment(p[0], p[1], p[2], p[3], p[4], p[5]);
        assertEquals(List.of(p[0], p[1], p[2], p[3], p[4], p[5]), List.of(made.head().orElseThrow(), made.chest().orElseThrow(), made.legs().orElseThrow(),
                made.feet().orElseThrow(), made.mainhand().orElseThrow(), made.offhand().orElseThrow()));
        assertTrue(made.body().isEmpty());
        assertTrue(RareCalls1165.newEquipment(ItemPredicate.Builder.item().build(), null, null, null, null, null).head().isEmpty());
    }

    @Test
    void placesAndTypes() {
        var made = RareCalls1165.newLocation(null, MinMaxBounds.Doubles.atLeast(60), null, Biomes.PLAINS, null, Level.NETHER, true, null, null, null);
        assertEquals(MinMaxBounds.Doubles.atLeast(60), made.position().orElseThrow().y());
        assertEquals(Optional.of(Level.NETHER), made.dimension());
        assertEquals(Optional.of(true), made.smokey());
        assertTrue(made.biomes().isPresent() && made.structures().isEmpty());
        var types = RareCalls1165.entityTypes(Tag1171.fromSet(Set.of(EntityType.PIG, EntityType.COW)));
        assertTrue(types.matches(EntityType.PIG) && types.matches(EntityType.COW) && !types.matches(EntityType.BAT));
        var asked = RareCalls1165.ofTag(EntityPredicate.Builder.entity(), Tag1171.fromSet(Set.of(EntityType.PIG))).build();
        assertTrue(asked.entityType().orElseThrow().matches(EntityType.PIG) && !asked.entityType().orElseThrow().matches(EntityType.BAT));
    }

    /** The rows of each table that name these helpers, with the class of the game or of NeoForge they stand for. */
    @Test
    void everyRowHasItsHelper() throws Exception {
        int rows = 0;
        for (String version : List.of("1.16.5", "1.18.2", "1.19.2")) {
            try (var in = new java.io.BufferedReader(new java.io.InputStreamReader(
                    RareCalls1165Test.class.getResourceAsStream("/legacyconnector/forward/" + version + "/mc-calls.tsv"), StandardCharsets.UTF_8))) {
                for (String line; (line = in.readLine()) != null;) {
                    String[] c = line.split("\t");
                    if (c.length < 5 || !c[3].endsWith("/RareCalls1165") && !c[3].endsWith("/ObjReader1165")) continue;
                    rows++;
                    String owner = "L" + c[0] + ";";
                    List<String> forms = List.of(c[4] + c[2], c[4] + "(" + owner + c[2].substring(1), c[4] + (c.length > 5 ? c[5] : ""), c[4] + c[2].substring(0, c[2].lastIndexOf(')') + 1) + owner);
                    boolean found = false;
                    for (var m : Class.forName(c[3].replace('/', '.')).getDeclaredMethods()) {
                        found |= forms.contains(m.getName() + org.objectweb.asm.Type.getMethodDescriptor(m));
                    }
                    assertTrue(found, line);
                    Class.forName(c[0].replace('/', '.'), false, getClass().getClassLoader());
                }
            }
        }
        assertEquals(19, rows);
    }

    @Test
    void stylesReadAndFluidsAsked() {
        var adapter = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyComponentSerializer.createStyle();
        var style = RareCalls1165.readStyle(adapter, com.google.gson.JsonParser.parseString("{\"color\":\"red\",\"bold\":true}"), net.minecraft.network.chat.Style.class, null);
        assertTrue(style.isBold());
        assertEquals(net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED), style.getColor());
        // a reader that is no world asks nobody
        assertTrue(RareCalls1165.canCreateFluidSource(null, net.minecraft.core.BlockPos.ZERO, Blocks.WATER.defaultBlockState(), true));
        assertFalse(RareCalls1165.canCreateFluidSource(null, net.minecraft.core.BlockPos.ZERO, Blocks.WATER.defaultBlockState(), false));
    }

    /** A column of blocks from y 0 up. */
    private static net.minecraft.world.level.BlockGetter column(net.minecraft.world.level.block.Block... blocks) {
        return new net.minecraft.world.level.BlockGetter() {
            @Override
            public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) {
                return null;
            }

            @Override
            public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) {
                return (pos.getY() < blocks.length ? blocks[pos.getY()] : Blocks.AIR).defaultBlockState();
            }

            @Override
            public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) {
                return getBlockState(pos).getFluidState();
            }

            @Override
            public int getHeight() {
                return 16;
            }

            @Override
            public int getMinBuildHeight() {
                return 0;
            }
        };
    }

    private static Integer above(net.minecraft.world.level.BlockGetter column, net.minecraft.world.level.block.Block ground, boolean valid) {
        var at = RareCalls1165.above(column, 0, 0, 8, ground == null ? null : ground.defaultBlockState(), valid);
        return at == null ? null : at.getY();
    }

    /** 1.16.5's {@code SpawnLocationHelper}: down to the biome's own top block, whatever stands on it, with the check and without. */
    @Test
    void theSpawnIsOnTheGroundAndNotOnATree() {
        var tree = column(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.OAK_LOG, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        blocks.bindTags(java.util.Map.of(net.minecraft.tags.BlockTags.LOGS, List.of(Blocks.OAK_LOG.builtInRegistryHolder()),
                net.minecraft.tags.BlockTags.LEAVES, List.of(Blocks.OAK_LEAVES.builtInRegistryHolder()),
                net.minecraft.tags.BlockTags.VALID_SPAWN, List.of(Blocks.GRASS_BLOCK.builtInRegistryHolder())));
        for (boolean valid : new boolean[] {false, true}) {
            assertEquals(3, above(tree, Blocks.GRASS_BLOCK, valid));
            assertEquals(3, above(tree, null, valid));
        }
        assertEquals(2, above(column(Blocks.SANDSTONE, Blocks.SAND, Blocks.CACTUS), Blocks.SAND, false));
        assertNull(above(column(Blocks.GRASS_BLOCK, Blocks.WATER), Blocks.GRASS_BLOCK, false));
        assertNull(above(column(Blocks.STONE, Blocks.STONE), Blocks.GRASS_BLOCK, false));
        assertEquals(2, above(column(Blocks.STONE, Blocks.STONE), null, false));
        assertNull(above(column(Blocks.STONE, Blocks.STONE), null, true));
        blocks.resetTags();
    }

    @Test
    void aBiomesTopBlockIsThatOf116() {
        var tops = new java.util.TreeMap<String, net.minecraft.world.level.block.Block>();
        for (String id : List.of("plains", "desert", "mushroom_fields", "badlands", "nether_wastes", "the_end", "meadow", "stony_peaks")) {
            var top = org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.topOfId("minecraft:" + id);
            if (top != null) tops.put(id, top.getBlock());
        }
        assertEquals(java.util.Map.of("plains", Blocks.GRASS_BLOCK, "desert", Blocks.SAND, "mushroom_fields", Blocks.MYCELIUM, "badlands", Blocks.RED_SAND,
                "nether_wastes", Blocks.NETHERRACK, "the_end", Blocks.END_STONE), tops);
        assertNull(org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.topOfId("amod:unknown"));
    }
}
