package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ATM7 run 86: a library copying a vanilla block's properties reads {@code block.properties.material}; it answers the block's 1.19.2 material. */
class PropertiesMaterial1192Test {
    @BeforeAll
    static void boot() throws Exception {
        Worldgen1192Test.bootstrap();
        ((net.minecraft.core.MappedRegistry<net.minecraft.world.level.block.Block>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();   // the test makes blocks
    }

    @Test
    void aVanillaBlocksPropertiesAnswerItsMaterial() {
        assertSame(LegacyMaterial1192.STONE, Materials1192.propertiesMaterial(Blocks.STONE.properties()));
        assertSame(LegacyMaterial1192.WOOD, Materials1192.propertiesMaterial(Blocks.OAK_PLANKS.properties()));
    }

    @Test
    void propertiesMadeFromAMaterialAnswerIt() {
        BlockBehaviour.Properties p = Materials1192.of(LegacyMaterial1192.GLASS);
        assertSame(LegacyMaterial1192.GLASS, Materials1192.propertiesMaterial(p));
    }

    /** 1.19.2's {@code Properties.copy} took the source's material, whatever the new block sounds like. */
    @Test
    void aCopyKeepsTheMaterial() {
        net.minecraft.world.level.block.Block machine = new net.minecraft.world.level.block.Block(Materials1192.of(LegacyMaterial1192.METAL).sound(net.minecraft.world.level.block.SoundType.GLASS));
        BlockBehaviour.Properties copy = Materials1192.copy(machine);
        assertSame(LegacyMaterial1192.METAL, Materials1192.propertiesMaterial(copy));
        assertSame(LegacyMaterial1192.METAL, Materials1192.getMaterial(new net.minecraft.world.level.block.Block(copy.sound(net.minecraft.world.level.block.SoundType.WOOD)).defaultBlockState()));
        assertSame(LegacyMaterial1192.STONE, Materials1192.propertiesMaterial(Materials1192.copy(Blocks.END_PORTAL_FRAME)));
    }

    /** 1.16.5's to 1.19.2's default: a full cube of a material that is not "solid blocking" is no redstone conductor. Also in a copy, which left the source's answer out. */
    @Test
    void aGlassCubeConductsNoRedstone() {
        var empty = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        var zero = net.minecraft.core.BlockPos.ZERO;
        for (Object[] c : new Object[][] {{LegacyMaterial1192.GLASS, false}, {LegacyMaterial1192.LEAVES, false}, {LegacyMaterial1192.METAL, true}}) {
            var block = new net.minecraft.world.level.block.Block(Materials1192.of((LegacyMaterial1192) c[0]));
            org.junit.jupiter.api.Assertions.assertEquals(c[1], block.defaultBlockState().isRedstoneConductor(empty, zero), c[0].toString());
            var copy = new net.minecraft.world.level.block.Block(Materials1192.copy(block));
            org.junit.jupiter.api.Assertions.assertEquals(c[1], copy.defaultBlockState().isRedstoneConductor(empty, zero), "copy of " + c[0]);
        }
        var own = new net.minecraft.world.level.block.Block(Materials1192.of(LegacyMaterial1192.GLASS).isRedstoneConductor((s, l, p) -> true));
        org.junit.jupiter.api.Assertions.assertTrue(own.defaultBlockState().isRedstoneConductor(empty, zero));
    }

    /** What the copies of the versions took: never the emissive rendering, the offset since 1.19, and the material of the properties, not one written to the block. */
    @Test
    void aCopyTakesWhatItsVersionTook() {
        var empty = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        var zero = net.minecraft.core.BlockPos.ZERO;
        var magma = new net.minecraft.world.level.block.Block(Materials1192.copy(Blocks.MAGMA_BLOCK));
        org.junit.jupiter.api.Assertions.assertFalse(magma.defaultBlockState().emissiveRendering(empty, zero));
        org.junit.jupiter.api.Assertions.assertTrue(new net.minecraft.world.level.block.Block(Materials1192.copy(Blocks.SHORT_GRASS)).defaultBlockState().hasOffsetFunction());
        org.junit.jupiter.api.Assertions.assertFalse(new net.minecraft.world.level.block.Block(Materials1192.copyInPlace(Blocks.SHORT_GRASS)).defaultBlockState().hasOffsetFunction());
        Materials1192.setMaterial(magma, LegacyMaterial1192.WOOD);
        assertSame(LegacyMaterial1192.STONE, Materials1192.propertiesMaterial(Materials1192.copy(magma)));
    }

    /** {@code BlockStateBase} of 1.16.5 to 1.19.2 took air from {@code Properties.air()} alone; Forge up to 36 asked the material where it was given a position. */
    @Test
    void theMaterialAirMakesNoBlockAir() {
        var level = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        var zero = net.minecraft.core.BlockPos.ZERO;
        var light = new net.minecraft.world.level.block.Block(Materials1192.of(LegacyMaterial1192.AIR)).defaultBlockState();
        org.junit.jupiter.api.Assertions.assertFalse(light.isAir());
        assertSame(LegacyMaterial1192.AIR, Materials1192.getMaterial(light));
        org.junit.jupiter.api.Assertions.assertTrue(org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.isAir(light, level, zero));
        org.junit.jupiter.api.Assertions.assertFalse(org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.isAir(Blocks.STONE.defaultBlockState(), level, zero));
        org.junit.jupiter.api.Assertions.assertTrue(new net.minecraft.world.level.block.Block(Materials1192.of(LegacyMaterial1192.AIR).air()).defaultBlockState().isAir());
    }

    /** Fluids and iron golems asked the material: {@code FlowingFluid.canHoldFluid} and the golem's strategy of 1.19.2. */
    @Test
    void portalsKeepWaterOutAndGlassNoGolem() {
        for (Object[] c : new Object[][] {{LegacyMaterial1192.PORTAL, true}, {LegacyMaterial1192.STRUCTURAL_AIR, true}, {LegacyMaterial1192.WATER_PLANT, true},
                {LegacyMaterial1192.REPLACEABLE_WATER_PLANT, true}, {LegacyMaterial1192.PLANT, false}, {LegacyMaterial1192.AIR, false}}) {
            var state = new net.minecraft.world.level.block.Block(Materials1192.of((LegacyMaterial1192) c[0])).defaultBlockState();
            org.junit.jupiter.api.Assertions.assertEquals(c[1], Materials1192.refusesFluid(state), c[0].toString());
        }
        for (Object[] c : new Object[][] {{LegacyMaterial1192.GLASS, true}, {LegacyMaterial1192.ICE, true}, {LegacyMaterial1192.EXPLOSIVE, true}, {LegacyMaterial1192.STONE, false}}) {
            var state = new net.minecraft.world.level.block.Block(Materials1192.of((LegacyMaterial1192) c[0])).defaultBlockState();
            org.junit.jupiter.api.Assertions.assertEquals(c[1], Materials1192.refusesGolem(state), c[0].toString());
        }
        org.junit.jupiter.api.Assertions.assertFalse(Materials1192.refusesFluid(Blocks.KELP.defaultBlockState()) || Materials1192.refusesGolem(Blocks.GLASS.defaultBlockState())); // the game's own: 1.21.1 names them
    }

    /** {@code NoteBlockInstrument.byState} of 1.19.2: the single blocks' sounds were theirs alone. */
    @Test
    void aCopySoundsAsItsMaterial() {
        var harp = net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HARP;
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.CLAY, Blocks.HAY_BLOCK})
            assertSame(harp, new net.minecraft.world.level.block.Block(Materials1192.copy(block)).defaultBlockState().instrument(), block.toString());
        assertSame(net.minecraft.world.level.block.state.properties.NoteBlockInstrument.BASEDRUM, new net.minecraft.world.level.block.Block(Materials1192.copy(Blocks.BONE_BLOCK)).defaultBlockState().instrument());
        assertSame(net.minecraft.world.level.block.state.properties.NoteBlockInstrument.GUITAR, new net.minecraft.world.level.block.Block(Materials1192.copy(Blocks.WHITE_WOOL)).defaultBlockState().instrument());
        assertSame(harp, new net.minecraft.world.level.block.Block(Materials1192.copied(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), Blocks.IRON_BLOCK)).defaultBlockState().instrument());
    }

    private static void expect(LegacyMaterial1192 material, String blocks) {
        for (String id : blocks.split(" "))
            assertSame(material, Materials1192.classify(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id))), id);
    }

    /** Read from the lines of 1.19.2's {@code Blocks}: the blocks the guess by class, sound and push reaction had wrong. */
    @Test
    void blocksWhoseSoundSaysAnotherMaterial() {
        expect(LegacyMaterial1192.DIRT, "podzol muddy_mangrove_roots soul_soil dirt_path");
        expect(LegacyMaterial1192.METAL, "lapis_block brewing_stand cauldron water_cauldron lava_cauldron powder_snow_cauldron command_block"
                + " repeating_command_block chain_command_block bell structure_block jigsaw ancient_debris");
        expect(LegacyMaterial1192.REPLACEABLE_PLANT, "dead_bush");
        expect(LegacyMaterial1192.PISTON, "piston_head");
        expect(LegacyMaterial1192.STONE, "spawner stone_pressure_plate end_portal_frame polished_blackstone_pressure_plate pointed_dripstone");
        expect(LegacyMaterial1192.DECORATION, "redstone_torch redstone_wall_torch tripwire_hook oak_button spruce_button birch_button jungle_button"
                + " acacia_button dark_oak_button mangrove_button end_rod crimson_button warped_button");
        expect(LegacyMaterial1192.PLANT, "sugar_cane cocoa chorus_plant chorus_flower weeping_vines weeping_vines_plant twisting_vines"
                + " twisting_vines_plant spore_blossom moss_carpet big_dripleaf big_dripleaf_stem small_dripleaf");
        expect(LegacyMaterial1192.SAND, "soul_sand");
        expect(LegacyMaterial1192.CLAY, "infested_stone infested_cobblestone infested_stone_bricks infested_mossy_stone_bricks"
                + " infested_cracked_stone_bricks infested_chiseled_stone_bricks honeycomb_block infested_deepslate");
        expect(LegacyMaterial1192.AIR, "light");
        expect(LegacyMaterial1192.GRASS, "nether_wart_block warped_wart_block shroomlight");
        expect(LegacyMaterial1192.STRUCTURAL_AIR, "structure_void");
        expect(LegacyMaterial1192.WATER_PLANT, "tube_coral brain_coral bubble_coral fire_coral horn_coral tube_coral_fan brain_coral_fan"
                + " bubble_coral_fan fire_coral_fan horn_coral_fan tube_coral_wall_fan brain_coral_wall_fan bubble_coral_wall_fan fire_coral_wall_fan"
                + " horn_coral_wall_fan sea_pickle");
        expect(LegacyMaterial1192.GLASS, "conduit");
        expect(LegacyMaterial1192.HEAVY_METAL, "grindstone lodestone");
        expect(LegacyMaterial1192.REPLACEABLE_FIREPROOF_PLANT, "warped_roots nether_sprouts crimson_roots");
        expect(LegacyMaterial1192.CAKE, "candle_cake white_candle_cake orange_candle_cake magenta_candle_cake light_blue_candle_cake yellow_candle_cake"
                + " lime_candle_cake pink_candle_cake gray_candle_cake light_gray_candle_cake cyan_candle_cake purple_candle_cake blue_candle_cake"
                + " brown_candle_cake green_candle_cake red_candle_cake black_candle_cake");
        expect(LegacyMaterial1192.AMETHYST, "large_amethyst_bud medium_amethyst_bud small_amethyst_bud");
        expect(LegacyMaterial1192.SCULK, "sculk_vein");
        expect(LegacyMaterial1192.STONE, "stone dead_tube_coral dead_fire_coral_fan deepslate");
        expect(LegacyMaterial1192.WATER_PLANT, "kelp kelp_plant");
        expect(LegacyMaterial1192.WOOD, "oak_pressure_plate");
        expect(LegacyMaterial1192.AMETHYST, "amethyst_cluster amethyst_block");
    }
}
