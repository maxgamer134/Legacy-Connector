package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A state mapper may name one of the game's own blocks by its 1.12.2 variant (EnderIO draws its levers as "minecraft:lever#facing=up_z,powered=true"). */
class VanillaVariants1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Identifier LEVER = Identifier.withDefaultNamespace("lever");

    @Test
    void theLeversOldOrientationsAreFound() {
        var floor = Assets1122.flattened(LEVER, "facing=up_z,powered=true");
        assertEquals(AttachFace.FLOOR, floor.getValue(LeverBlock.FACE));
        assertTrue(floor.getValue(LeverBlock.POWERED));
        var ceiling = Assets1122.flattened(LEVER, "facing=down_x,powered=false");
        assertEquals(AttachFace.CEILING, ceiling.getValue(LeverBlock.FACE));
        assertFalse(ceiling.getValue(LeverBlock.POWERED));
        var wall = Assets1122.flattened(LEVER, "facing=east,powered=false");
        assertEquals(AttachFace.WALL, wall.getValue(LeverBlock.FACE));
        assertEquals(net.minecraft.core.Direction.EAST, wall.getValue(LeverBlock.FACING));
        var seen = new java.util.HashSet<>();
        for (String facing : List.of("down_x", "east", "west", "south", "north", "up_z", "up_x", "down_z")) {
            for (String powered : List.of("true", "false")) seen.add(Assets1122.flattened(LEVER, "facing=" + facing + ",powered=" + powered));
        }
        assertEquals(16, seen.size());
    }

    private static class ModLever extends legacyconnector.v1_12_2.net.minecraft.block.BlockLever {
    }

    @Test
    void aModsLeverDrawnAsTheGamesHasAModelForEveryState() throws Exception {
        var translate = Assets1122.class.getDeclaredMethod("resolveState", com.google.gson.JsonObject.class, Identifier.class, IBlockState.class,
                legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation.class, String.class, java.util.Map.class);
        translate.setAccessible(true);
        var id = Identifier.fromNamespaceAndPath("somemod", "resetting_lever");
        var mapper = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.StateMapperBase() {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation getModelResourceLocation(IBlockState state) {
                return new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation(
                        new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "lever"), getPropertyString(state.getProperties()));
            }
        };
        var locations = mapper.putStateModelLocations(new ModLever());
        assertEquals(16, locations.size());
        var models = new java.util.HashSet<String>();
        for (var e : locations.entrySet()) {
            Object found = translate.invoke(null, null, id, e.getKey(), e.getValue(), "k", new java.util.HashMap<>());
            var fallback = found.getClass().getDeclaredField("fallback");
            fallback.setAccessible(true);
            assertNull(fallback.get(found), e.getValue().toString());
            var model = found.getClass().getDeclaredField("model");
            model.setAccessible(true);
            models.add(String.valueOf(model.get(found)));
        }
        assertEquals(16, models.size(), models.toString());
    }

    @Test
    void whatTheTableDoesNotKnowIsLeftToTheOtherWays() {
        assertNull(Assets1122.flattened(LEVER, "facing=sideways,powered=true"));
        assertNull(Assets1122.flattened(LEVER, "normal"));
        assertNull(Assets1122.flattened(Identifier.withDefaultNamespace("leaves"), "variant=oak"), "not all of the state's properties");
        assertNull(Assets1122.flattened(Identifier.fromNamespaceAndPath("somemod", "lever"), "facing=up_z,powered=true"));
    }

    private static class Portal extends Block {
        Portal() { super(Material.PORTAL); }
        @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.INVISIBLE; }
    }

    private static class Chest extends Block {
        Chest() { super(Material.WOOD); }
        @Override public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
    }

    private static class Stone extends Block {
        Stone() { super(Material.ROCK); }
    }

    @Test
    void assetTranslationUsesOneSnapshotOfTheStateMapper() throws ReflectiveOperationException {
        var block = new Stone();
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        ModelLoader.setCustomStateMapper(block, b -> {
            calls.incrementAndGet();
            return Map.of(b.getDefaultState(), new ModelResourceLocation("testmod:no_blockstate_file", "normal"));
        });
        try {
            var statsType = Class.forName(Assets1122.class.getName() + "$Stats");
            var constructor = statsType.getDeclaredConstructor();
            constructor.setAccessible(true);
            var translate = Assets1122.class.getDeclaredMethod("translate", Block.class, Identifier.class, Map.class, statsType);
            translate.setAccessible(true);
            translate.invoke(null, block, Identifier.fromNamespaceAndPath("testmod", "mapper_snapshot"), new java.util.HashMap<>(), constructor.newInstance());
            assertEquals(1, calls.get(), "the fallback and model generation must use the same answer");
        } finally {
            ModelLoader.setCustomStateMapper(block, null);
        }
    }

    @Test
    void anInvisibleBlockMissesNoModel() {
        assertTrue(Assets1122.drawnWithoutModel(new Portal(), new Portal().getDefaultState()));
        assertFalse(Assets1122.drawnWithoutModel(new Stone(), new Stone().getDefaultState()));
        assertFalse(Assets1122.drawnWithoutModel(new Portal(), null));
        assertFalse(Assets1122.drawnWithoutModel(new Chest(), new Chest().getDefaultState()));
        assertTrue(Assets1122.drawnByTileEntity(new Chest(), new Chest().getDefaultState()), "its state mapper may answer that there is no model");
        assertFalse(Assets1122.drawnByTileEntity(new Stone(), new Stone().getDefaultState()));
    }
}
