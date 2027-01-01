package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelDynBucket;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.Assets1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;
import testmod1122.FluidCan1122;

/**
 * An item whose blockstate variant names {@code forge:forgebucket}: Forge 1.12.2 baked ModelDynBucket with the variant's textures and custom data, and its
 * overrides drew the fluid of each stack. The layer drew base and cover as a flat item.
 */
class ForgeBucketItemModel1122Test {
    private static final String FILE = "assets/testmod/blockstates/can.json";
    /** With a custom fluid as the mods write it: Forge looked it up with its quotes and found none. */
    private static final String BLOCKSTATE = "{'forge_marker':1,'variants':{'inventory':{'model':'forge:forgebucket','textures':{"
            + "'base':'testmod:items/can.bottle','fluid':'testmod:items/can.contents','cover':'testmod:items/can.cover'},"
            + "'transform':'forge:default-item','custom':{'fluid':'water','flipGas':true,'applyTint':false}}}}";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static JsonObject blockstate() {
        return JsonParser.parseString(BLOCKSTATE.replace('\'', '"')).getAsJsonObject();
    }

    @Test
    void theItemsModelIsForgesDynamicBucketAndShowsEachStacksFluid() throws Exception {
        var field = Assets1122.class.getDeclaredField("JSON_FILES"); // the mod files as read
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var files = (Map<String, Optional<JsonObject>>) field.get(null);
        files.put(FILE, Optional.of(blockstate()));
        try {
            IModel model = CustomModels1122.load("testmod:can#inventory");
            assertInstanceOf(ModelDynBucket.class, model, "no dynamic bucket: the stack's fluid cannot be drawn");
            var textures = model.getTextures().stream().map(Object::toString).collect(Collectors.toSet());
            assertEquals(Set.of("testmod:items/can.bottle", "testmod:items/can.contents", "testmod:items/can.cover"), textures);

            IBakedModel empty = model.bake(model.getDefaultState(), DefaultVertexFormats.ITEM, ForgeBucketItemModel1122Test::sprite);
            var stack = new ItemStack(new FluidCan1122());
            assertEquals(Set.of("testmod:items/can.bottle", "testmod:items/can.cover"), drawn(empty.getOverrides().handleItemState(empty, stack, null, null)));
            assertEquals(1000, FluidUtil.getFluidHandler(stack).fill(new FluidStack(FluidRegistry.WATER, 1000), true));
            assertEquals(Set.of("testmod:items/can.bottle", "testmod:items/can.cover", FluidRegistry.WATER.getStill().toString()),
                    drawn(empty.getOverrides().handleItemState(empty, stack, null, null)));
        } finally {
            files.remove(FILE);
            CustomModels1122.forgetLoaded();
        }
    }

    @Test
    void aFluidInTheBlockstatesCustomDataIsItsJsonTextAndNamesNone() {
        var bucket = new ModelDynBucket().process(ImmutableMap.of("fluid", "\"water\""));
        assertTrue(bucket.getTextures().isEmpty(), bucket.getTextures().toString());
        var named = new ModelDynBucket().process(ImmutableMap.of("fluid", "water")); // as the overrides name a stack's fluid
        assertTrue(named.getTextures().contains(FluidRegistry.WATER.getStill()), named.getTextures().toString());
    }

    /** What the model lists and what it bakes with are two calls: the fluid on the game's bucket is cut out by the mask of today's bucket in both. */
    @Test
    void theBakedFluidIsCutOutByTheMaskTheModelNames() {
        assertTrue(asked("forge:items/bucket_base").contains("legacyconnector:item/bucket_opening"));
        assertFalse(asked("forge:items/bucket_base").contains("forge:items/bucket_fluid"));
        assertTrue(asked("testmod:items/wooden_bucket").contains("forge:items/bucket_fluid"));
    }

    /** The pictures a bucket of water with this base asks for while it is baked. */
    private static Set<String> asked(String base) {
        Set<String> asked = new java.util.HashSet<>();
        IModel model = ModelDynBucket.MODEL.retexture(ImmutableMap.of("base", base, "fluid", "forge:items/bucket_fluid")).process(ImmutableMap.of("fluid", "water"));
        model.bake(model.getDefaultState(), DefaultVertexFormats.ITEM, name -> {
            asked.add(name.toString());
            return sprite(name);
        });
        return asked;
    }

    @Test
    void theModelPassesRunWithoutAnyModLoader() throws Exception {
        var loadersField = ClientRegistrations1122.class.getDeclaredField("MODEL_LOADERS");
        loadersField.setAccessible(true);
        @SuppressWarnings("unchecked")
        var loaders = (List<Object>) loadersField.get(null);
        List<Object> before;
        synchronized (loaders) {
            before = new ArrayList<>(loaders);
            loaders.clear();
        }
        try {
            var translate = Assets1122.class.getDeclaredMethod("itemModelOfVariant", JsonObject.class, String.class, String.class);
            translate.setAccessible(true);
            translate.invoke(null, blockstate(), "testmod:can", "inventory");
            var any = CustomModels1122.class.getDeclaredMethod("anyLoader");
            any.setAccessible(true);
            assertEquals(true, any.invoke(null), "a pack with no model loader of its own never bakes the bucket");
        } finally {
            synchronized (loaders) {
                loaders.addAll(before);
            }
            try {
                var buckets = Assets1122.class.getDeclaredField("DYNAMIC_BUCKETS");
                buckets.setAccessible(true);
                ((Set<?>) buckets.get(null)).clear();
            } catch (NoSuchFieldException withoutTheRepair) {
                // nothing was noted
            }
        }
    }

    private static TextureAtlasSprite sprite(ResourceLocation name) {
        var sprite = new TextureAtlasSprite(name.toString()) {};
        sprite.initSprite(16, 16, 0, 0, false);
        sprite.setIconWidth(16);
        sprite.setIconHeight(16);
        int[] pixels = new int[256];
        java.util.Arrays.fill(pixels, 0xFFFFFFFF);
        sprite.setFramesTextureData(List.<int[][]>of(new int[][] {pixels}));
        return sprite;
    }

    private static Set<String> drawn(IBakedModel model) {
        return model.getQuads(null, null, 0).stream().map(q -> q.getSprite().getIconName()).collect(Collectors.toSet());
    }
}
