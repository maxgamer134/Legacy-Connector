package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyDirection;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;

/** A model a mod puts for a block state in ModelBakeEvent is drawn by every metadata value that reads as the state, as in 1.12.2. */
class MetaAliasModels1122Test {
    private static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void aStatesModelReachesTheValuesThatReadAsIt() throws Exception {
        // the usual horizontal block: 2 to 5 are saved, everything else reads as north
        var block = new Block(Material.IRON) {
            @Override
            public BlockStateContainer createBlockState() {
                return new BlockStateContainer(this, FACING);
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                return state.getValue(FACING).getIndex();
            }

            @Override
            public IBlockState getStateFromMeta(int meta) {
                EnumFacing facing = meta >= 2 && meta < 6 ? EnumFacing.byIndex(meta) : EnumFacing.NORTH;
                return getDefaultState().withProperty(FACING, facing);
            }
        };
        register(block, "machine");
        try {
            assertEquals(List.of("meta=2", "meta=0", "meta=1", "meta=6", "meta=7", "meta=8", "meta=9", "meta=10", "meta=11", "meta=12", "meta=13", "meta=14", "meta=15"),
                    variants("machine", "facing=north"));
            assertEquals(List.of("meta=3"), variants("machine", "facing=south"));
        } finally {
            Models1122.invalidate();
        }
    }

    @Test
    void aNameOfManyStatesIsWrittenOncePerPlace() throws Exception {
        // a cable: its connections are no metadata, and its state mapper names all its states alike
        var links = PropertyInteger.create("links", 0, 63);
        var block = new Block(Material.IRON) {
            @Override
            public BlockStateContainer createBlockState() {
                return new BlockStateContainer(this, FACING, links);
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                return state.getValue(FACING).getIndex() - 2;
            }

            @Override
            public IBlockState getStateFromMeta(int meta) {
                return getDefaultState().withProperty(FACING, EnumFacing.byIndex(2 + (meta & 3))).withProperty(links, 0);
            }
        };
        var name = new ModelResourceLocation("aliasfixture:cable", "normal");
        ModelLoader.setCustomStateMapper(block, b -> {
            Map<IBlockState, ModelResourceLocation> names = new HashMap<>();
            for (IBlockState state : b.getBlockState().getValidStates()) names.put(state, name);
            return names;
        });
        register(block, "cable");
        try {
            var places = Models1122.modernLocations(name);
            assertEquals(new HashSet<>(places).size(), places.size());
            assertEquals(4, places.stream().map(l -> l.getVariant()).filter(v -> v.matches("meta=[0-3]")).count());
            var models = new HashMap<net.minecraft.client.resources.model.ModelResourceLocation, net.minecraft.client.resources.model.BakedModel>();
            var registry = new BakedRegistry1122(models);
            registry.putObject(name, model());
            registry.putObject(name, model());
            assertEquals(2 * places.size(), registry.replaced); // two models
            // the same model again, once per state as a mod does: nothing is written anew
            var model = model();
            for (int state = 0; state < 256; state++) registry.putObject(name, model);
            assertEquals(3 * places.size(), registry.replaced);
            // a place written past the registry, or by the name of one state, is written again
            models.put(places.get(0), Models1122.modern(model()));
            registry.putObject(name, model);
            assertEquals(4 * places.size(), registry.replaced);
            assertEquals(new HashSet<>(places), models.keySet());
            assertEquals(1, new HashSet<>(models.values()).size());
            assertEquals(Map.of(), registry.stateModels);
        } finally {
            Models1122.invalidate();
        }
    }

    @Test
    void aNameOfStatesBeyondTheMetadataWritesThemOncePerModel() throws Exception {
        // connections no metadata value holds, under a name of their own
        var links = PropertyInteger.create("links", 0, 63);
        var block = new Block(Material.IRON) {
            @Override
            public BlockStateContainer createBlockState() {
                return new BlockStateContainer(this, FACING, links);
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                return state.getValue(FACING).getIndex() - 2;
            }

            @Override
            public IBlockState getStateFromMeta(int meta) {
                return getDefaultState().withProperty(FACING, EnumFacing.byIndex(2 + (meta & 3))).withProperty(links, 0);
            }
        };
        var linked = new ModelResourceLocation("aliasfixture:wire", "linked");
        ModelLoader.setCustomStateMapper(block, b -> {
            Map<IBlockState, ModelResourceLocation> names = new HashMap<>();
            for (IBlockState state : b.getBlockState().getValidStates()) {
                names.put(state, state.getValue(links) == 0 ? new ModelResourceLocation("aliasfixture:wire", "normal") : linked);
            }
            return names;
        });
        register(block, "wire");
        try {
            var registry = new BakedRegistry1122(new HashMap<>());
            var first = model();
            var second = model();
            registry.putObject(linked, first);
            assertEquals(4 * 63, registry.stateModels.size());
            var one = registry.stateModels.keySet().iterator().next();
            // a mark that shows whether the states are written again
            var mark = Models1122.modern(model());
            registry.stateModels.put(one, mark);
            registry.putObject(linked, first);
            assertSame(mark, registry.stateModels.get(one), "the same model again writes no state");
            registry.putObject(linked, second);
            assertEquals(java.util.Set.of(Models1122.modern(second)), new HashSet<>(registry.stateModels.values()));
            registry.putObject(linked, first);
            assertEquals(java.util.Set.of(Models1122.modern(first)), new HashSet<>(registry.stateModels.values()));
        } finally {
            Models1122.invalidate();
        }
    }

    /** As Ender IO's machines: the mod's smart model takes the place of the stored state only, its item draws the plain model of a render part. */
    @Test
    void aStateThatLooksLikeTheStoredOneKeepsItsLookWhenTheStoredOnesModelIsReplaced() throws Exception {
        keepsItsLook("spawner", new HashMap<>());
    }

    /** The same where models are baked when asked for (ModernFix's dynamic resources): that map's put never tells what was there. */
    @Test
    void aStateThatLooksLikeTheStoredOneKeepsItsLookInAMapThatBakesOnDemand() throws Exception {
        keepsItsLook("spawner_on_demand", new HashMap<>() {
            @Override
            public net.minecraft.client.resources.model.BakedModel put(net.minecraft.client.resources.model.ModelResourceLocation key,
                    net.minecraft.client.resources.model.BakedModel value) {
                super.put(key, value);
                return null;
            }
        });
    }

    private static void keepsItsLook(String path, Map<net.minecraft.client.resources.model.ModelResourceLocation, net.minecraft.client.resources.model.BakedModel> models)
            throws Exception {
        String id = "aliasfixture:" + path;
        var part = PropertyInteger.create("part", 0, 3);
        var block = new Block(Material.IRON) {
            @Override
            public BlockStateContainer createBlockState() {
                return new BlockStateContainer(this, part);
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                return 0;
            }

            @Override
            public IBlockState getStateFromMeta(int meta) {
                return getDefaultState().withProperty(part, 0);
            }
        };
        register(block, path);
        var likeMeta = org.kylebeep.legacyconnector.v1_12_2.Assets1122.class.getDeclaredField("likeMeta");
        likeMeta.setAccessible(true);
        Object known = likeMeta.get(null);
        try {
            likeMeta.set(null, java.util.Set.of(id + "#part=1", id + "#part=2"));
            var cube = Models1122.modern(Models1122.unbaked());
            var smart = new net.neoforged.neoforge.client.model.BakedModelWrapper<net.minecraft.client.resources.model.BakedModel>(cube) {};
            var shape = new net.neoforged.neoforge.client.model.BakedModelWrapper<net.minecraft.client.resources.model.BakedModel>(cube) {};
            for (var place : Models1122.modernLocations(new ModelResourceLocation(id, "part=0"))) models.put(place, cube);
            var registry = new BakedRegistry1122(models);
            registry.putObject(new ModelResourceLocation(id, "part=0"), Models1122.legacy(smart));
            registry.putObject(new ModelResourceLocation(id, "part=2"), Models1122.legacy(shape));
            assertEquals(java.util.Set.of(smart), new HashSet<>(models.values()));
            assertEquals(Models1122.legacy(smart), registry.getObject(new ModelResourceLocation(id, "part=0")));
            assertEquals(Models1122.legacy(cube), registry.getObject(new ModelResourceLocation(id, "part=1")));
            Models1122.setBakedLooks(registry.stateModels, registry.keptLooks());
            IBlockState stored = block.getDefaultState();
            assertEquals(Models1122.legacy(cube), Models1122.stateModel(stored.withProperty(part, 1)));
            assertEquals(Models1122.legacy(shape), Models1122.stateModel(stored.withProperty(part, 2)));
            // not said to look like the stored state: the stored state's model draws it, as before
            org.junit.jupiter.api.Assertions.assertNull(Models1122.stateModel(stored.withProperty(part, 3)));
        } finally {
            likeMeta.set(null, known);
            Models1122.setBakedLooks(Map.of(), Map.of());
            Models1122.invalidate();
        }
    }

    /** Two names share a place: the model put last is the one that stands, also when a name gets its old model back. */
    @Test
    void aModelPutBackAfterAnotherNameWroteItsPlacesIsWritten() throws Exception {
        var block = new Block(Material.IRON) {
            @Override
            public BlockStateContainer createBlockState() {
                return new BlockStateContainer(this, FACING);
            }

            @Override
            public int getMetaFromState(IBlockState state) {
                return state.getValue(FACING).getIndex();
            }

            @Override
            public IBlockState getStateFromMeta(int meta) {
                return getDefaultState().withProperty(FACING, meta >= 2 && meta < 6 ? EnumFacing.byIndex(meta) : EnumFacing.NORTH);
            }
        };
        register(block, "shared");
        try {
            var north = new ModelResourceLocation("aliasfixture:shared", "facing=north");
            var places = Models1122.modernLocations(north);
            var one = new ModelResourceLocation("aliasfixture:shared", places.get(3).getVariant());
            assertEquals(List.of(places.get(3)), Models1122.modernLocations(one));
            var models = new HashMap<net.minecraft.client.resources.model.ModelResourceLocation, net.minecraft.client.resources.model.BakedModel>();
            var registry = new BakedRegistry1122(models);
            var first = model();
            var second = model();
            registry.putObject(north, first);
            registry.putObject(one, second);
            assertEquals(Models1122.modern(second), models.get(places.get(3)));
            registry.putObject(north, first);
            for (var place : places) assertEquals(Models1122.modern(first), models.get(place));
        } finally {
            Models1122.invalidate();
        }
    }

    /** 1.12.2 had one registry: a mod that reads the manager's field during ModelBakeEvent gets the one the event carries. */
    @Test
    void theManagersRegistryIsTheEventsWhileModelsAreBaked() {
        var manager = legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$instance();
        var models = new HashMap<net.minecraft.client.resources.model.ModelResourceLocation, net.minecraft.client.resources.model.BakedModel>();
        var events = new BakedRegistry1122(models);
        CustomModels1122.setBaking(models);
        try {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$baking(events);
            assertSame(events, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$get$modelRegistry(manager));
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$baking(null);
            assertNotSame(events, legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$get$modelRegistry(manager));
        } finally {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$baking(null);
            CustomModels1122.setBaking(null);
        }
    }

    /** A model of its own (compared by identity, as a mod's model classes are). */
    private static IBakedModel model() {
        IBakedModel plain = Models1122.unbaked();
        return (IBakedModel) java.lang.reflect.Proxy.newProxyInstance(IBakedModel.class.getClassLoader(), new Class<?>[] {IBakedModel.class}, (self, method, args) ->
                switch (method.getName()) {
                    case "equals" -> self == args[0];
                    case "hashCode" -> System.identityHashCode(self);
                    default -> method.invoke(plain, args);
                });
    }

    private static void register(Block block, String path) throws Exception {
        block.setRegistryName(new ResourceLocation("aliasfixture", path));
        var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("aliasfixture", path);
        var frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        boolean wasFrozen = frozen.getBoolean(registry);
        try {
            frozen.setBoolean(registry, false);
            block.mcc$modern = net.minecraft.core.Registry.register(registry, id, new Legacy1122PlainBlock(block, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()));
        } finally {
            frozen.setBoolean(registry, wasFrozen);
        }
        Registries1122.BLOCKS.registerVanilla(block);
        Models1122.invalidate();
    }

    private static List<String> variants(String path, String name) {
        return Models1122.modernLocations(new ModelResourceLocation("aliasfixture:" + path, name)).stream().map(l -> l.getVariant()).toList();
    }
}
