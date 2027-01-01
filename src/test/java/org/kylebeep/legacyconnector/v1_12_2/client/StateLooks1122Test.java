package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ICustomModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.Assets1122;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * The looks of a block with more states than are baked with the resources: built when they are drawn, and the same as the baked ones. The reference is the
 * game's own ModelBakery over the files the translation writes for a block within the limits.
 */
class StateLooks1122Test {
    private static final String NS = "looksfixture";
    private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};
    private static final PropertyInteger META = PropertyInteger.create("kind", 0, 2);

    @TempDir
    static Path mod;
    private static ClassLoader before;

    // ---------------------------------------------------------------------------------------------------------------- the mod's files

    private static void file(String path, String json) throws Exception {
        Path file = mod.resolve("assets/" + NS + "/" + path + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json.replace('\'', '"').replace("@", NS + ":"));
    }

    private static String cube(String from, String to, String texture, int tint) {
        StringBuilder faces = new StringBuilder();
        for (String side : SIDES) {
            faces.append(faces.isEmpty() ? "" : ",").append("'").append(side).append("':{'uv':[").append(side.length()).append(",2,12,13],'texture':'").append(texture)
                    .append("','tintindex':").append(tint).append(side.equals("north") ? ",'cullface':'north'" : "").append("}");
        }
        return "{'from':" + from + ",'to':" + to + ",'faces':{" + faces + "}}";
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        file("models/block/core", "{'textures':{'particle':'@blocks/core','all':'@blocks/core'},'display':{'gui':{'rotation':[30,225,0],'scale':[0.6,0.6,0.6]}},"
                + "'elements':[" + cube("[4,4,4]", "[12,12,12]", "#all", 0) + "]}");
        file("models/block/arm", "{'ambientocclusion':false,'textures':{'particle':'@blocks/arm','side':'@blocks/arm'},'elements':[" + cube("[5,5,0]", "[11,10,4]", "#side", 1) + "]}");
        file("models/block/plug", "{'parent':'@block/arm','textures':{'side':'@blocks/plug'}}");
        file("models/block/weed_a", "{'textures':{'particle':'@blocks/weed'},'elements':[" + cube("[1,0,1]", "[2,9,3]", "@blocks/weed", -1).replace("'@blocks/weed'", "'#particle'") + "]}");
        file("models/block/weed_b", "{'textures':{'particle':'@odd/weed'},'elements':[" + cube("[7,0,1]", "[9,5,3]", "#particle", -1) + "]}");
        before = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(new URLClassLoader(new URL[] {mod.toUri().toURL()}, before));
        // what NeoForge sets up when a client starts
        set(Class.forName("net.neoforged.neoforge.client.model.geometry.GeometryLoaderManager"), "LOADERS", ImmutableMap.of(
                VariantModel1122.ID, VariantModel1122.Loader.INSTANCE, WeightedVariants1122.ID, WeightedVariants1122.Loader.INSTANCE,
                net.minecraft.resources.ResourceLocation.parse("neoforge:composite"), net.neoforged.neoforge.client.model.CompositeModel.Loader.INSTANCE));
        Class<?> named = Class.forName("net.neoforged.neoforge.client.NamedRenderTypeManager");
        Map<Object, Object> types = new HashMap<>();
        Method register = named.getDeclaredMethod("preRegisterVanillaRenderTypes", Map.class);
        register.setAccessible(true);
        register.invoke(null, types);
        set(named, "RENDER_TYPES", ImmutableMap.copyOf(types));
    }

    @AfterAll
    static void leave() throws Exception {
        Thread.currentThread().setContextClassLoader(before);
        StateLooks1122.begin(Map.of(), material -> null, name -> null);
        Models1122.invalidate();
    }

    private static void set(Class<?> owner, String name, Object value) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private static Object get(Object of, String name) throws Exception {
        var field = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of instanceof Class<?> ? null : of);
    }

    // ---------------------------------------------------------------------------------------------------------------- the blocks

    private static class Fixture extends Block {
        private static IProperty<?>[] making;
        IBlockState actual;

        Fixture(Material material) {
            super(material);
        }

        static Fixture of(String name, IProperty<?>... properties) throws Exception {
            making = new IProperty<?>[properties.length + 1];
            making[0] = META;
            System.arraycopy(properties, 0, making, 1, properties.length);
            Fixture block = new Fixture(Material.IRON);
            block.setRegistryName(new ResourceLocation(NS, name));
            var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
            var frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
            frozen.setAccessible(true);
            boolean was = frozen.getBoolean(registry);
            try {
                frozen.setBoolean(registry, false);
                block.mcc$modern = net.minecraft.core.Registry.register(registry, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NS, name),
                        new Legacy1122PlainBlock(block, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()));
            } finally {
                frozen.setBoolean(registry, was);
            }
            Registries1122.BLOCKS.registerVanilla(block);
            Models1122.invalidate();
            return block;
        }

        /** The default state with these off, as a wall's own constructor set it. */
        void off(PropertyBool... sides) {
            IBlockState state = getDefaultState();
            for (PropertyBool side : sides) state = state.withProperty(side, false);
            setDefaultState(state);
        }

        @Override
        public BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, making);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(META);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(META, meta % 3);
        }

        @Override
        public IBlockState getActualState(IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return actual == null ? state : actual;
        }

        /** The layer follows the state, as for a machine with a see-through setting. */
        @Override
        public boolean canRenderInLayer(IBlockState state, BlockRenderLayer layer) {
            return layer == (state.getValue(META) == 0 ? BlockRenderLayer.SOLID : state.getValue(META) == 1 ? BlockRenderLayer.CUTOUT : BlockRenderLayer.TRANSLUCENT);
        }

        List<IBlockState> beyond() {
            List<IBlockState> all = new ArrayList<>();
            for (IBlockState state : getBlockState().getValidStates()) if (!StatesBridge1122.metaHolds(state)) all.add(state);
            return all;
        }
    }

    private static final IProperty<?>[] LINKS = Arrays.stream(SIDES).map(PropertyBool::create).toArray(IProperty<?>[]::new);
    private static final int[][] TURNS = {{90, 0}, {270, 0}, {0, 0}, {0, 180}, {0, 270}, {0, 90}};

    private static String turn(int side) {
        return "'x':" + TURNS[side][0] + ",'y':" + TURNS[side][1];
    }

    /** Six sides that connect in {@code ways} ways each. */
    private static String pump(int ways) {
        StringBuilder parts = new StringBuilder("{'multipart':[{'apply':{'model':'@core'}}");
        for (int side = 0; side < 6; side++) {
            parts.append(",{'when':{'").append(SIDES[side]).append("':'").append(ways == 2 ? "true" : "1").append("'},'apply':{'model':'@arm',").append(turn(side)).append(",'uvlock':true}}");
            if (ways > 2) parts.append(",{'when':{'").append(SIDES[side]).append("':'2'},'apply':{'model':'@plug',").append(turn(side)).append("}}");
        }
        parts.append(",{'when':{'OR':[{'kind':'2','up':'").append(ways == 2 ? "false" : "0").append("'},{'kind':'1','north|south':'x'}]},'apply':[{'model':'@weed_a','weight':3},{'model':'@weed_b','y':90}]}");
        return parts.append("]}").toString();
    }

    private static Fixture pump(String name) throws Exception {
        Fixture block = Fixture.of(name, Arrays.stream(SIDES).map(side -> PropertyInteger.create(side, 0, 2)).toArray(IProperty<?>[]::new));
        file("blockstates/" + name, pump(3));
        return block;
    }

    // ---------------------------------------------------------------------------------------------------------------- translating and baking

    private static final class Sprite extends TextureAtlasSprite {
        Sprite(net.minecraft.resources.ResourceLocation name, int n) {
            super(TextureAtlas.LOCATION_BLOCKS, new SpriteContents(name, new FrameSize(16, 16), new NativeImage(16, 16, true), ResourceMetadata.EMPTY), 4096, 4096,
                    16 * (n % 256), 16 * (n / 256));
        }
    }

    private static Function<net.minecraft.client.resources.model.Material, TextureAtlasSprite> atlas() {
        Map<net.minecraft.resources.ResourceLocation, TextureAtlasSprite> sprites = new ConcurrentHashMap<>();
        return material -> {
            synchronized (sprites) {
                TextureAtlasSprite known = sprites.get(material.texture());
                if (known == null) sprites.put(material.texture(), known = new Sprite(material.texture(), sprites.size()));
                return known;
            }
        };
    }

    private static Map<String, Supplier<byte[]>> translate() throws Exception {
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        Method all = Assets1122.class.getDeclaredMethod("translateAll", Map.class, boolean.class);
        all.setAccessible(true);
        all.invoke(null, out, false);
        Models1122.invalidate();
        return out;
    }

    /** A model file of the game's resources: the pack's own, or the mod's. */
    private static String text(net.minecraft.resources.ResourceLocation file, Map<String, Supplier<byte[]>> out) {
        String path = "assets/" + file.getNamespace() + "/" + file.getPath();
        Supplier<byte[]> generated = out.get(path);
        if (generated != null) return new String(generated.get(), StandardCharsets.UTF_8);
        try (var in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    /** The game's own bakery over the files of the pack, without the parts of its constructor that load every block and item. */
    private static final class Game {
        final Map<String, Supplier<byte[]>> out;
        final ModelBakery bakery;
        final ModelBakery.ModelBakerImpl baker;
        final Method getModel;

        Game(Map<String, Supplier<byte[]>> out, Function<net.minecraft.client.resources.model.Material, TextureAtlasSprite> atlas) throws Exception {
            this.out = out;
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            bakery = (ModelBakery) ((sun.misc.Unsafe) field.get(null)).allocateInstance(ModelBakery.class);
            BlockModel missing = BlockModel.fromString(ModelBakery.MISSING_MODEL_MESH);
            put("modelResources", new HashMap<net.minecraft.resources.ResourceLocation, BlockModel>() {
                @Override
                public BlockModel get(Object key) {
                    return computeIfAbsent((net.minecraft.resources.ResourceLocation) key, k -> {
                        String json = text(k, out);
                        return json == null ? null : BlockModel.fromString(json);
                    });
                }
            });
            put("loadingStack", new HashSet<>());
            put("unbakedCache", new HashMap<>());
            put("bakedCache", new HashMap<>());
            put("topLevelModels", new HashMap<>());
            put("missingModel", missing);
            baker = bakery.new ModelBakerImpl((location, material) -> atlas.apply(material), ModelBakery.MISSING_MODEL_VARIANT);
            getModel = ModelBakery.class.getDeclaredMethod("getModel", net.minecraft.resources.ResourceLocation.class);
            getModel.setAccessible(true);
        }

        private void put(String name, Object value) throws Exception {
            var field = ModelBakery.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(bakery, value);
        }

        BakedModel bake(net.minecraft.resources.ResourceLocation model) throws Exception {
            UnbakedModel unbaked = (UnbakedModel) getModel.invoke(bakery, model);
            unbaked.resolveParents(name -> {
                try {
                    return (UnbakedModel) getModel.invoke(bakery, name);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            return baker.bake(model, BlockModelRotation.X0_Y0);
        }

        /** What the block state file draws for a metadata value, as one model. */
        BakedModel ofMeta(String block, int meta) throws Exception {
            JsonObject file = JsonParser.parseString(text(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NS, "blockstates/" + block + ".json"), out)).getAsJsonObject();
            List<JsonElement> drawn = new ArrayList<>();
            if (file.has("variants")) {
                drawn.add(file.getAsJsonObject("variants").get("meta=" + meta));
            } else {
                for (JsonElement part : file.getAsJsonArray("multipart")) {
                    if (part.getAsJsonObject().getAsJsonObject("when").get("meta").getAsInt() == meta) drawn.add(part.getAsJsonObject().get("apply"));
                }
            }
            Method write = Assets1122.class.getDeclaredMethod("stateModelFile", net.minecraft.resources.ResourceLocation.class, String.class, List.class, Map.class);
            write.setAccessible(true);
            return bake((net.minecraft.resources.ResourceLocation) write.invoke(null, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NS, block), "meta_" + meta + "_whole", drawn, out));
        }
    }

    private static String quads(List<BakedQuad> quads) {
        StringBuilder all = new StringBuilder();
        for (BakedQuad q : quads) {
            all.append(q.getSprite().contents().name()).append(' ').append(q.getTintIndex()).append(' ').append(q.getDirection()).append(' ').append(q.isShade()).append(' ')
                    .append(q.hasAmbientOcclusion()).append(' ').append(Arrays.hashCode(q.getVertices())).append('\n');
        }
        return all.toString();
    }

    /** All a model shows: its quads by side, layer and random number, its layers, its particle and its place in an inventory. */
    @SuppressWarnings("deprecation")
    private static String shown(BakedModel model) {
        StringBuilder all = new StringBuilder();
        for (int seed = 0; seed < 6; seed++) {
            for (RenderType type : new RenderType[] {null, RenderType.solid(), RenderType.cutout(), RenderType.cutoutMipped(), RenderType.translucent()}) {
                for (int side = -1; side < 6; side++) {
                    String quads = quads(model.getQuads(null, side < 0 ? null : Direction.from3DDataValue(side), RandomSource.create(seed), ModelData.EMPTY, type));
                    if (!quads.isEmpty()) all.append(seed).append(' ').append(type).append(' ').append(side).append(": ").append(quads);
                }
            }
            all.append(model.getRenderTypes(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), RandomSource.create(seed), ModelData.EMPTY).asList()).append('\n');
        }
        return all.append(model.getParticleIcon().contents().name()).append(' ').append(model.useAmbientOcclusion()).append(' ').append(model.isGui3d()).append(' ')
                .append(model.usesBlockLight()).append(' ').append(model.getTransforms().gui.scale).append(model.getTransforms().gui.rotation).toString();
    }

    /** Equal, or the first line that is not. */
    private static void same(String wanted, String got, String what) {
        if (wanted.equals(got)) return;
        String[] a = wanted.split("\n");
        String[] b = got.split("\n");
        for (int i = 0; i < Math.min(a.length, b.length); i++) assertEquals(a[i], b[i], what + ", line " + i);
        assertEquals(a.length, b.length, what);
    }

    private static int count(BakedModel model) {
        int n = 0;
        for (int side = -1; side < 6; side++) n += model.getQuads(null, side < 0 ? null : Direction.from3DDataValue(side), RandomSource.create(1), ModelData.EMPTY, null).size();
        return n;
    }

    // ---------------------------------------------------------------------------------------------------------------- the tests

    /**
     * Every state of blocks within the limits, both ways: the model baked with the resources by the game's bakery, and the look built when it is asked for.
     */
    @Test
    void aLookBuiltLaterIsTheBakedOne() throws Exception {
        List<Fixture> blocks = new ArrayList<>();
        // a vanilla file of parts: turned, with uvlock, one of them weighted
        blocks.add(Fixture.of("parts", LINKS));
        file("blockstates/parts", pump(2));
        // a Forge file: a base with a submodel for each connected side, textures by a property, a turn from the metadata
        StringBuilder sides = new StringBuilder();
        for (int side = 0; side < 6; side++) {
            sides.append(",'").append(SIDES[side]).append("':{'true':{'submodel':{'").append(SIDES[side]).append("':{'model':'@arm',").append(turn(side))
                    .append(side % 2 == 0 ? ",'uvlock':true" : ",'textures':{'side':'@blocks/other'}").append("}}},'false':{}}");
        }
        blocks.add(Fixture.of("cable", join(LINKS, PropertyInteger.create("colour", 0, 2))));
        file("blockstates/cable", "{'forge_marker':1,'defaults':{'model':'@core','textures':{'particle':'@blocks/core'}},'variants':{"
                + "'colour':{'0':{'textures':{'all':'@blocks/red'}},'1':{'textures':{'all':'@odd/green'}},'2':{'textures':{'all':'minecraft:entity/bed/blue'}}},"
                + "'kind':{'0':{},'1':{'y':90},'2':{'transform':{'rotation':[{'z':45},{'y':30}],'translation':[0,0.25,0],'scale':0.5}}}" + sides + "}}");
        // submodels without a model of the block's own, moved and scaled; the display of a full block
        blocks.add(Fixture.of("bare", LINKS));
        file("blockstates/bare", "{'forge_marker':1,'defaults':{'transform':'forge:default-block'},'variants':{'kind':{'0':{},'1':{'x':90},'2':{}}"
                + sides.toString().replace("'model':'@arm',", "'model':'@arm','transform':{'scale':[0.5,1,0.5],'rotation':{'z':20}},") + "}}");
        // weighted alternatives with their own turns, textures and submodels
        blocks.add(Fixture.of("weeds", PropertyInteger.create("grown", 0, 7)));
        StringBuilder grown = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            grown.append(i == 0 ? "" : ",").append("'").append(i).append("':[{'model':'@weed_a','weight':").append(i + 1).append("},{'model':'@weed_b','y':").append(90 * (i % 4))
                    .append("},{'model':'@core','textures':{'all':'@blocks/grown").append(i).append("'}").append(i % 2 == 0 ? "" : ",'submodel':{'cap':[{'model':'@arm','x':90},{'model':'@plug'}]}").append("}]");
        }
        file("blockstates/weeds", "{'forge_marker':1,'variants':{'grown':{" + grown + "}}}");
        // whole names, one state named wrongly: that one keeps the look of its metadata
        blocks.add(Fixture.of("exact", PropertyInteger.create("level", 0, 5), PropertyBool.create("lit")));
        StringBuilder exact = new StringBuilder();
        for (int kind = 0; kind < 3; kind++) {
            for (int level = 0; level < 6; level++) {
                for (boolean lit : new boolean[] {false, true}) {
                    String model = lit && level == 3 ? "@nowhere" : lit ? "@core" : level % 2 == 0 ? "@arm" : "@plug";
                    exact.append(exact.isEmpty() ? "" : ",").append("'kind=").append(kind).append(",level=").append(level).append(",lit=").append(lit).append("':{'model':'").append(model)
                            .append("','y':").append(90 * (level % 4)).append(level > 3 ? ",'uvlock':true" : "").append("}");
                }
            }
        }
        file("blockstates/exact", "{'variants':{" + exact + "}}");
        // a layer of its own for each part
        blocks.add(Fixture.of("lens", PropertyInteger.create("charge", 0, 3), PropertyBool.create("lit")));
        file("blockstates/lens", "{'forge_marker':1,'defaults':{'model':'forge:multi-layer','custom':{'Solid':'@lens_parts#frame','Translucent':'@lens_parts#glass'}},"
                + "'variants':{'lit':{'true':{'y':90},'false':{}},'charge':{'0':{},'1':{'x':90},'2':{'custom':{'Translucent':'@lens_parts#spark'}},'3':{'model':'@core'}}}}");
        file("blockstates/lens_parts", "{'forge_marker':1,'variants':{'frame':[{'model':'@core'}],'glass':[{'model':'@arm','textures':{'side':'@blocks/glass'}}],'spark':[{'model':'@plug'}]}}");
        // a state mapper of the mod's own: another file by a property, which is not in the name then
        Fixture mapped = Fixture.of("mapped", PropertyInteger.create("tone", 0, 2), PropertyBool.create("hidden"), PropertyBool.create("on"));
        blocks.add(mapped);
        ModelLoader.setCustomStateMapper(mapped, b -> {
            Map<IBlockState, ModelResourceLocation> names = new HashMap<>();
            for (IBlockState state : b.getBlockState().getValidStates()) {
                var properties = new TreeMap<String, String>();
                state.getProperties().forEach((p, v) -> properties.put(p.getName(), v.toString()));
                String tone = properties.remove("tone");
                properties.remove("hidden");
                names.put(state, new ModelResourceLocation(NS + ":mapped_" + tone, properties.toString().replaceAll("[{} ]", "")));
            }
            return names;
        });
        for (int tone = 0; tone < 3; tone++) {
            file("blockstates/mapped_" + tone, "{'forge_marker':1,'defaults':{'model':'@core','textures':{'all':'@blocks/tone" + tone + "'}},'variants':{'kind':{'0':{},'1':{'y':90},'2':{'y':180}},"
                    + "'on':{'true':{'submodel':'@plug'},'false':{}}}}");
        }

        var out = translate();
        assertFalse(Assets1122.stateLooks().keySet().stream().anyMatch(blocks::contains), "within the limits all are baked with the resources");
        var atlas = atlas();
        Game game = new Game(out, atlas);
        Method of = null;
        for (Method m : Assets1122.StateLooks.class.getDeclaredMethods()) if (m.getName().equals("of")) of = m;
        of.setAccessible(true);
        for (Fixture block : blocks) {
            String name = block.getRegistryName().getPath();
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NS, name);
            String text = text(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(NS, "blockstates/" + name + ".json"), Map.of());
            JsonObject file = text == null ? null : JsonParser.parseString(text).getAsJsonObject();
            var mapper = ModelLoader.mcc$stateMapper(block);
            var names = mapper == null ? null : ModelLoader.mcc$ownStateModels(mapper, block);
            Object looks = of.invoke(null, block, id, file, file != null && file.has("multipart"), names, block.beyond(), out);
            assertNotNull(looks, name);
            StateLooks1122.begin(Map.of(block, (Assets1122.StateLooks) looks), atlas, f -> text(f, out));
            Map<IBlockState, net.minecraft.client.resources.model.ModelResourceLocation> baked = Models1122.stateLocations();
            int own = 0, likeMeta = 0;
            Set<String> different = new HashSet<>();
            for (IBlockState state : block.beyond()) {
                BakedModel look = StateLooks1122.of(block).look(state);
                var location = baked.get(state);
                BakedModel wanted = location != null ? game.bake(location.id()) : game.ofMeta(name, block.getMetaFromState(state));
                if (location != null) own++;
                else likeMeta++;
                if (location != null) assertNotNull(look, state::toString);
                String shown = shown(wanted);
                different.add(shown);
                if (look != null) same(shown, shown(look), state.toString());
                else assertNull(location, state::toString);
            }
            assertTrue(own > 0 && different.size() > 5, name + ": " + own + " models of their own, " + likeMeta + " of the metadata, " + different.size() + " looks");
        }
    }

    private static IProperty<?>[] join(IProperty<?>[] some, IProperty<?> one) {
        IProperty<?>[] all = Arrays.copyOf(some, some.length + 1);
        all[some.length] = one;
        return all;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState with(IBlockState state, String side, Comparable value) {
        for (Object p : state.getPropertyKeys()) if (((IProperty) p).getName().equals(side)) return state.withProperty((IProperty) p, value);
        throw new AssertionError(side);
    }

    /** 2187 states, 2184 of them beyond the metadata: each side that connects shows its arm. This failed as long as such a block drew the look of its metadata. */
    @Test
    void aBlockPastTheLimitShowsItsConnections() throws Exception {
        Fixture block = pump("pump");
        assertTrue(block.beyond().size() > 2048);
        var out = translate();
        var atlas = atlas();
        Game game = new Game(out, atlas);
        StateLooks1122.begin(Assets1122.stateLooks(), atlas, f -> text(f, out));
        Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models = new HashMap<>();
        var modern = (Legacy1122Block) block.mcc$modern;
        for (int meta = 0; meta < 3; meta++) models.put(BlockModelShaper.stateToModelLocation(modern.stateForMeta(meta)), game.ofMeta("pump", meta));
        ActualStateModels1122.wrap(models);
        BlockAndTintGetter level = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BlockAndTintGetter.class}, (self, method, args) -> null);
        for (int[] ways : new int[][] {{0, 0, 0, 0, 0, 1}, {1, 1, 0, 0, 0, 0}, {2, 1, 2, 1, 2, 1}, {0, 2, 0, 0, 0, 0}, {1, 1, 1, 1, 1, 1}}) {
            IBlockState actual = block.getDefaultState();
            int arms = 0;
            for (int side = 0; side < 6; side++) {
                actual = with(actual, SIDES[side], ways[side]);
                if (ways[side] > 0) arms++;
            }
            block.actual = actual;
            var state = modern.stateForMeta(0);
            BakedModel model = models.get(BlockModelShaper.stateToModelLocation(state));
            ModelData data = model.getModelData(level, BlockPos.ZERO, state, ModelData.EMPTY);
            int quads = 0;
            for (int side = -1; side < 6; side++) quads += model.getQuads(state, side < 0 ? null : Direction.from3DDataValue(side), RandomSource.create(1), data, null).size();
            assertEquals(6 + 6 * arms, quads, Arrays.toString(ways));
        }
        // the pack has none of the thousands of files
        assertEquals(0, out.keySet().stream().filter(f -> f.contains("/lc1122/state/pump_state_")).count());
    }

    /** ModelBakeEvent's registry: walking it builds nothing, a look taken from it is the state's, and a model put is the one that is there. */
    @Test
    void theRegistryHasTheLooks() throws Exception {
        Fixture block = pump("registry_pump");
        var out = translate();
        var atlas = atlas();
        StateLooks1122.begin(Assets1122.stateLooks(), atlas, f -> text(f, out));
        Map<net.minecraft.client.resources.model.ModelResourceLocation, BakedModel> models = new HashMap<>();
        Game game = new Game(out, atlas);
        for (int meta = 0; meta < 3; meta++) models.put(BlockModelShaper.stateToModelLocation(((Legacy1122Block) block.mcc$modern).stateForMeta(meta)), game.ofMeta("registry_pump", meta));
        var registry = new BakedRegistry1122(models);
        for (var key : registry.getKeys()) registry.getObject(key);
        assertEquals(0, StateLooks1122.of(block).built());
        IBlockState linked = with(with(block.getDefaultState(), "up", 1), "east", 1);
        var name = new ModelResourceLocation(NS + ":registry_pump", "down=0,east=1,kind=0,north=0,south=0,up=1,west=0");
        var legacy = registry.getObject(name);
        assertEquals(18, count(Models1122.modern(legacy)));
        assertEquals(1, StateLooks1122.of(block).built());
        assertSame(legacy, registry.getObject(name));
        // the name of a stored state is the model of the metadata
        var stored = new ModelResourceLocation(NS + ":registry_pump", "down=0,east=0,kind=0,north=0,south=0,up=0,west=0");
        assertSame(models.get(BlockModelShaper.stateToModelLocation(((Legacy1122Block) block.mcc$modern).stateForMeta(0))), Models1122.modern(registry.getObject(stored)));
        var put = Models1122.legacy(game.ofMeta("registry_pump", 1));
        registry.putObject(name, put);
        assertSame(put, registry.getObject(name));
        assertSame(Models1122.modern(put), registry.stateModels.get(StatesBridge1122.canonical(linked)));
    }

    /** Many threads that want all looks at once: every state has one model. The next bake begins with nothing of this one. */
    @Test
    void manyThreadsAndTheNextBake() throws Exception {
        Fixture block = pump("busy_pump");
        var out = translate();
        var atlas = atlas();
        StateLooks1122.begin(Assets1122.stateLooks(), atlas, f -> text(f, out));
        var looks = StateLooks1122.of(block);
        List<IBlockState> states = block.beyond();
        assertTimeoutPreemptively(Duration.ofSeconds(180), () -> {
            var pool = Executors.newFixedThreadPool(8);
            try {
                List<java.util.concurrent.Future<List<BakedModel>>> all = new ArrayList<>();
                for (int t = 0; t < 8; t++) all.add(pool.submit(() -> {
                    List<BakedModel> mine = new ArrayList<>();
                    for (IBlockState state : states) mine.add(looks.look(state));
                    return mine;
                }));
                List<BakedModel> first = all.get(0).get(150, TimeUnit.SECONDS);
                for (var other : all) {
                    List<BakedModel> theirs = other.get(150, TimeUnit.SECONDS);
                    for (int i = 0; i < first.size(); i++) assertSame(first.get(i), theirs.get(i));
                }
            } finally {
                pool.shutdownNow();
            }
        });
        assertEquals(states.size(), looks.built());
        // built by one thread alone, all the same
        BakedModel shared = looks.look(states.get(states.size() - 1));
        StateLooks1122.begin(Assets1122.stateLooks(), atlas, f -> text(f, out));
        var next = StateLooks1122.of(block);
        assertNotSame(looks, next);
        assertEquals(0, next.built());
        for (IBlockState state : states) same(shown(next.look(state)), shown(looks.look(state)), "built by many: " + state);
        // other files, another atlas: the look has them
        var other = atlas();
        StateLooks1122.begin(Assets1122.stateLooks(), other, f -> text(f, out).replace("[5,5,0]", "[6,6,0]").replace("[5, 5, 0]", "[6,6,0]"));
        BakedModel changed = StateLooks1122.of(block).look(states.get(states.size() - 1));
        assertFalse(shown(shared).equals(shown(changed)));
        assertNotSame(shared.getParticleIcon(ModelData.EMPTY), changed.getParticleIcon(ModelData.EMPTY));
    }

    /** What the atlas and the connected textures must know before any look is built. */
    @Test
    void theTexturesAreKnownBeforehand() throws Exception {
        Fixture block = pump("textured_pump");
        translate();
        var looks = Assets1122.stateLooks().get(block);
        assertTrue(looks.textures().containsAll(Set.of(NS + ":blocks/core", NS + ":blocks/arm", NS + ":blocks/plug", NS + ":blocks/weed", NS + ":odd/weed")), looks.textures().toString());
        StateLooks1122.begin(Map.of(block, looks), atlas(), f -> null);
        var sprites = atlas();
        assertTrue(StateLooks1122.of(block).mayShow(Set.of(sprite(sprites, NS + ":block/plug"))));
        assertFalse(StateLooks1122.of(block).mayShow(Set.of(sprite(sprites, NS + ":blocks/none"), sprite(sprites, "minecraft:block/stone"))));
    }

    /** A model names the game's textures with and without "minecraft:", and in capitals: a connected texture for one is found either way. */
    @Test
    void aTextureWithoutADomainIsTheGames() throws Exception {
        Fixture block = pump("game_textured_pump");
        file("models/block/named", "{'parent':'block/cube_all','textures':{'all':'blocks/Glass'}}");
        file("blockstates/game_textured_pump", pump(3).replace("@core", "@named"));
        translate();
        var looks = Assets1122.stateLooks().get(block);
        assertFalse(looks.gameModels(), "else every texture of the game would do");
        StateLooks1122.begin(Map.of(block, looks), atlas(), f -> null);
        var sprites = atlas();
        assertTrue(StateLooks1122.of(block).mayShow(Set.of(sprite(sprites, "minecraft:block/glass"))), looks.textures().toString());
        assertFalse(StateLooks1122.of(block).mayShow(Set.of(sprite(sprites, "minecraft:block/dirt"), sprite(sprites, NS + ":block/glass"))));
    }

    private static TextureAtlasSprite sprite(Function<net.minecraft.client.resources.model.Material, TextureAtlasSprite> atlas, String name) {
        return atlas.apply(new net.minecraft.client.resources.model.Material(TextureAtlas.LOCATION_BLOCKS, net.minecraft.resources.ResourceLocation.parse(name)));
    }

    /** A mod's model loader bakes with the resources only: such a block has all its models then, past the limit too. */
    @Test
    void aBlockOfAModelLoaderHasAllItsModels() throws Exception {
        ModelLoaderRegistry.registerLoader(new ICustomModelLoader() {
            @Override
            public boolean accepts(ResourceLocation location) {
                return location.getNamespace().equals(NS) && location.getPath().contains("smart");
            }

            @Override
            public IModel loadModel(ResourceLocation location) {
                return ModelLoaderRegistry.getMissingModel();
            }

            @Override
            public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager) {}
        });
        Fixture block = Fixture.of("smart", PropertyInteger.create("a", 0, 29), PropertyInteger.create("b", 0, 29));
        StringBuilder a = new StringBuilder();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            a.append(i == 0 ? "" : ",").append("'").append(i).append("':{'custom':{'a':").append(i).append("},'y':").append(90 * (i % 4)).append(",'textures':{'t':'@blocks/a").append(i).append("'}}");
            b.append(i == 0 ? "" : ",").append("'").append(i).append("':{'textures':{'u':'@blocks/b").append(i).append("'}}");
        }
        file("blockstates/smart", "{'forge_marker':1,'defaults':{'model':'@smart'},'variants':{'a':{" + a + "},'b':{" + b + "}}}");
        translate();
        assertFalse(Assets1122.stateLooks().containsKey(block));
        long states = Assets1122.loaderVariants().stream().filter(v -> v.block().getPath().equals("smart") && v.state() != null).count();
        assertEquals(block.beyond().size(), states);
        assertTrue(states > 2048);
    }

    /** A wall whose post and arms are submodels, and no model of its own: the bare state of the metadata is drawn as one that shows something. */
    @Test
    void aBareStateOfSubmodelsIsNoCube() throws Exception {
        PropertyBool up = PropertyBool.create("up"), north = PropertyBool.create("north");
        Fixture.of("wall", up, north).off(up, north);
        file("blockstates/wall", "{'forge_marker':1,'defaults':{'textures':{'side':'@blocks/arm'}},'variants':{'kind':{'0':{},'1':{},'2':{}},"
                + "'up':{'true':{'submodel':{'post':{'model':'@core'}}},'false':{}},'north':{'true':{'submodel':{'north':{'model':'@arm','uvlock':true}}},'false':{}}}}");
        // nothing in this one is a model: the cube says that something is missing
        Fixture.of("nothing", PropertyBool.create("up"));
        file("blockstates/nothing", "{'forge_marker':1,'variants':{'up':{'true':{},'false':{}}}}");
        var out = translate();
        JsonArray wall = JsonParser.parseString(text(net.minecraft.resources.ResourceLocation.parse(NS + ":blockstates/wall.json"), out)).getAsJsonObject().getAsJsonArray("multipart");
        assertTrue(wall.size() >= 3, wall.toString());
        for (JsonElement part : wall) assertFalse(part.toString().contains("_fallback_"), part.toString());
        assertTrue(text(net.minecraft.resources.ResourceLocation.parse(NS + ":blockstates/nothing.json"), out).contains("_fallback_"));
    }

}
