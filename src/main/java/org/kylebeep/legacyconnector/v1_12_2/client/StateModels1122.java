package org.kylebeep.legacyconnector.v1_12_2.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlock;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.VariantList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.multipart.ICondition;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.multipart.Multipart;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.multipart.Selector;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.statemap.BlockStateMapper;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.BlockStateLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * The model behind every block state, as Forge's {@code ModelLoader} held them between reading the block state files and stitching the textures: a coremod asks
 * there which blocks are made of which vanilla model (leaves, a column, the grass block) and with which textures. A mod's block is read from its own file, a
 * vanilla block from today's file, whose models get the names of 1.12.2 where a mod looks for one ({@link #OLD_MODELS}, {@link #OLD_PARENTS}). Made only for
 * such a hook, and only read: the game bakes its models itself.
 */
public final class StateModels1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Models1122");
    /** Today's name of a vanilla block's model and 1.12.2's, whose parent is one of {@link #OLD_PARENTS}. */
    private static final Map<String, String> OLD_MODELS = Map.of("grass_block", "grass_normal");
    /** The vanilla models others are made from that have another name today, or whose place another took; the texture names in them are the same. */
    private static final Map<String, String> OLD_PARENTS = Map.of("block/grass_block", "block/grass", "block/cube_column_horizontal", "block/column_side");

    private StateModels1122() {}

    /** Fills the loader's table for as long as the hooks read it. */
    static void during(ModelLoader loader, BlockStateMapper mapper, Runnable hooks) {
        long start = System.nanoTime();
        Map<ModelResourceLocation, IModel> models = loader.mcc$stateModels();
        models.putAll(read(mapper, Block.REGISTRY));
        LOG.info("Read the models of {} block state variants for a coremod that asks for them, in {} ms", models.size(), (System.nanoTime() - start) / 1_000_000);
        try {
            hooks.run();
        } finally {
            models.clear();
        }
    }

    static Map<ModelResourceLocation, IModel> read(BlockStateMapper mapper, Iterable<Block> blocks) {
        Files files = new Files();
        Map<ModelResourceLocation, IModel> out = new LinkedHashMap<>();
        for (Block block : blocks) {
            for (Map.Entry<IBlockState, ModelResourceLocation> e : mapper.getVariants(block).entrySet()) {
                ModelResourceLocation at = e.getValue();
                if (at == null || out.containsKey(at)) continue;
                IModel model = null;
                try {
                    model = files.model(block, e.getKey(), at);
                } catch (Exception | LinkageError t) {
                    LOG.debug("No model for the state {} of {}: {}", at, block, t.toString());
                }
                out.put(at, model == null ? ModelLoaderRegistry.getMissingModel() : model);
            }
        }
        return out;
    }

    /** What was read already: every variant of a file is one of its lists. */
    private static final class Files {
        private final Map<ResourceLocation, ModelBlockDefinition> own = new HashMap<>();
        private final Map<net.minecraft.world.level.block.Block, Today> today = new HashMap<>();
        private final Map<VariantList, IModel> made = new java.util.IdentityHashMap<>();
        private final Map<Multipart, IModel> multiparts = new java.util.IdentityHashMap<>();

        IModel model(Block block, IBlockState state, ModelResourceLocation at) throws Exception {
            if (ModelLoaderRegistry.mcc$loaderFor(at) != null) return ModelLoaderRegistry.getModel(at);
            ResourceLocation file = new ResourceLocation(at.getNamespace(), at.getPath());
            if ("minecraft".equals(at.getNamespace()) && block.getRegistryName() != null && "minecraft".equals(block.getRegistryName().getNamespace())) {
                BlockState modern = StatesBridge1122.toModern(state);
                Today read = today.get(modern.getBlock());
                if (read == null) today.put(modern.getBlock(), read = Today.of(BuiltInRegistries.BLOCK.getKey(modern.getBlock())));
                if (read.multipart != null) return multipart(file, read.multipart);
                for (var v : read.variants.entrySet()) if (matches(v.getKey(), modern)) return variants(at, v.getValue());
                return null;
            }
            ModelBlockDefinition definition = own.get(file);
            if (definition == null) own.put(file, definition = definition(file));
            if (definition.hasVariant(at.getVariant())) return variants(at, definition.getVariant(at.getVariant()));
            if (!definition.hasMultipartData()) return null;
            definition.getMultipartData().setStateContainer(block.getBlockState());
            return multipart(file, definition.getMultipartData());
        }

        private IModel variants(ResourceLocation at, VariantList list) throws Exception {
            IModel known = made.get(list);
            if (known == null) made.put(list, known = new ModelLoader.WeightedRandomModel(at, list, ModelLoaderRegistry::mcc$ofState));
            return known;
        }

        private IModel multipart(ResourceLocation file, Multipart parts) throws Exception {
            IModel known = multiparts.get(parts);
            if (known == null) multiparts.put(parts, known = new ModelLoader.MultipartModel(file, parts, ModelLoaderRegistry::mcc$ofState));
            return known;
        }

        /** A mod's file as the mod wrote it, those of all packs put together as in 1.12.2. */
        private static ModelBlockDefinition definition(ResourceLocation file) throws IOException {
            ResourceLocation json = new ResourceLocation(file.getNamespace(), "blockstates/" + file.getPath() + ".json");
            List<ModelBlockDefinition> all = new ArrayList<>();
            for (IResource resource : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager().getAllResources(json)) {
                try (Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                    all.add(BlockStateLoader.load(reader, json, ModelBlockDefinition.GSON));
                }
            }
            return new ModelBlockDefinition(all);
        }
    }

    /** Today's file of a vanilla block. */
    record Today(Map<String, VariantList> variants, Multipart multipart) {
        static Today of(net.minecraft.resources.ResourceLocation block) throws IOException {
            IResource resource = SimpleReloadableResourceManager.mcc$converted(new ResourceLocation(block.getNamespace(), "blockstates/" + block.getPath() + ".json"));
            try (Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                return of(JsonParser.parseReader(reader).getAsJsonObject());
            }
        }

        static Today of(JsonObject json) {
            oldModelNames(json);
            if (!json.has("multipart")) {
                Map<String, VariantList> variants = new LinkedHashMap<>();
                for (var e : json.getAsJsonObject("variants").entrySet()) variants.put(e.getKey(), VariantList.mcc$fromJson(e.getValue()));
                return new Today(variants, null);
            }
            List<Selector> parts = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray("multipart")) {
                JsonObject part = e.getAsJsonObject();
                JsonObject when = part.getAsJsonObject("when");
                ICondition condition = when == null ? ICondition.TRUE : container -> state -> matches(when, StatesBridge1122.toModern(state));
                parts.add(new Selector(condition, VariantList.mcc$fromJson(part.get("apply"))));
            }
            return new Today(Map.of(), new Multipart(parts));
        }
    }

    /** 1.12.2's block state files named a model without its folder. */
    private static void oldModelNames(JsonElement json) {
        if (json instanceof JsonArray array) {
            array.forEach(StateModels1122::oldModelNames);
        } else if (json instanceof JsonObject object) {
            object.entrySet().forEach(e -> oldModelNames(e.getValue()));
            if (object.get("model") == null || !object.get("model").isJsonPrimitive()) return;
            var model = net.minecraft.resources.ResourceLocation.parse(object.get("model").getAsString());
            String name = model.getPath().startsWith("block/") ? model.getPath().substring("block/".length()) : model.getPath();
            if (model.getNamespace().equals("minecraft")) name = OLD_MODELS.getOrDefault(name, name);
            object.addProperty("model", model.getNamespace() + ":" + name);
        }
    }

    /** A variant's name, {@code axis=y,lit=true}: every property it names has that value. */
    static boolean matches(String variant, BlockState state) {
        if (variant.isEmpty()) return true;
        for (String one : variant.split(",")) {
            int eq = one.indexOf('=');
            if (eq < 0 || !one.substring(eq + 1).equals(value(state, one.substring(0, eq)))) return false;
        }
        return true;
    }

    /** A part's condition: {@code OR}, {@code AND}, or properties with the values ({@code a|b}, {@code !a}) they all must have. */
    static boolean matches(JsonObject when, BlockState state) {
        for (var e : when.entrySet()) {
            if (e.getKey().equals("OR") || e.getKey().equals("AND")) {
                boolean any = false, all = true;
                for (JsonElement one : e.getValue().getAsJsonArray()) {
                    boolean holds = matches(one.getAsJsonObject(), state);
                    any |= holds;
                    all &= holds;
                }
                if (!(e.getKey().equals("OR") ? any : all)) return false;
                continue;
            }
            String wanted = e.getValue().getAsString(), value = value(state, e.getKey());
            boolean not = wanted.startsWith("!");
            if (value == null || List.of((not ? wanted.substring(1) : wanted).split("\\|")).contains(value) == not) return false;
        }
        return true;
    }

    private static String value(BlockState state, String name) {
        for (var property : state.getProperties()) if (property.getName().equals(name)) return value(state, property);
        return null;
    }

    private static <T extends Comparable<T>> String value(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** The model with the names of 1.12.2 in its line of parents; each keeps the textures and shape it has. */
    public static ModelBlock oldParents(ModelBlock model) {
        for (ModelBlock cur = model; cur != null; cur = cur.mcc$parent()) {
            ResourceLocation parent = cur.getParentLocation();
            if (parent == null || cur.mcc$parent() == null || !"minecraft".equals(parent.getNamespace())) continue;
            String old = OLD_PARENTS.get(parent.getPath());
            if (old != null) cur = cur.mcc$putBetween(new ResourceLocation("minecraft", old));
        }
        return model;
    }
}
