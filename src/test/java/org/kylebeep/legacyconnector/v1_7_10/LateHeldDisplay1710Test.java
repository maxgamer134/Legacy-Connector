package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BuiltInModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemDisplayContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylebeep.legacyconnector.v1_7_10.client.LateHeldDisplay;

/** An item's renderer is asked whether it draws the hand when the hand is drawn, not for every item while the asset pack is generated; the item is held as before. */
class LateHeldDisplay1710Test {
    private static final Set<ItemDisplayContext> FIRST = EnumSet.of(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
    private static final Set<ItemDisplayContext> THIRD = EnumSet.of(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);

    private static OpenItemRegistry items;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        items = OpenItemRegistry.open();
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    /** Answers for the hands as told and notes each question about them. */
    private static final class Hands implements IItemRenderer {
        private final boolean first, third;
        final List<ItemRenderType> asked = new ArrayList<>();

        Hands(boolean first, boolean third) {
            this.first = first;
            this.third = third;
        }

        @Override
        public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
            if (type != ItemRenderType.EQUIPPED && type != ItemRenderType.EQUIPPED_FIRST_PERSON) return false;
            asked.add(type);
            return type == ItemRenderType.EQUIPPED ? third : first;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
            return false;
        }

        @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {}
    }

    private static class Tool extends Item {
        private final boolean full3d, turned;

        Tool(boolean full3d, boolean turned) {
            this.full3d = full3d;
            this.turned = turned;
        }

        @Override
        public boolean isFull3D() {
            return full3d;
        }

        @Override
        public boolean shouldRotateAroundWhenRendering() {
            return turned;
        }
    }

    private static JsonObject generated(Item item) {
        item.mcc$variants.put(0, new LegacyItemAdapter(item, 0, new net.minecraft.world.item.Item.Properties()));
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        Assets1710.itemModels(item, false, out);
        assertEquals(1, out.size());
        return JsonParser.parseString(new String(out.values().iterator().next().get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static ItemTransforms transforms(JsonObject display) {
        JsonObject model = new JsonObject();
        model.add("display", display);
        return BlockModel.fromString(model.toString()).getTransforms();
    }

    private static BakedModel bake(ItemTransforms transforms, boolean blockLight) {
        return new BuiltInModel(transforms, ItemOverrides.EMPTY, null, blockLight);
    }

    /** The baked model of the item after the bake event. */
    private static BakedModel after(Item item, BakedModel baked) {
        var location = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(item.mcc$variants.get(0)));
        Map<ModelResourceLocation, BakedModel> models = new HashMap<>(Map.of(location, baked));
        LateHeldDisplay.apply(models);
        return models.get(location);
    }

    /** The display the pack was given when the answers were asked for while it was generated. */
    private static ItemTransforms before(Item item, boolean blockIn3d, boolean first, boolean third, boolean full3d, boolean turned) {
        JsonObject display = Assets1710.builtinDisplay(false, first, third, full3d, turned);
        if (blockIn3d) HeldDisplay1710.block(display, !first, !third, false);
        else if (item instanceof ItemBlock) HeldDisplay1710.headIcon(display);
        return transforms(display);
    }

    private static void check(Item item, boolean blockIn3d, boolean first, boolean third, boolean full3d, boolean turned) {
        String what = item.getClass().getSimpleName() + " in 3D " + blockIn3d + ", draws " + first + "/" + third + ", tool " + full3d + ", turned " + turned;
        var renderer = new Hands(first, third);
        MinecraftForgeClient.registerItemRenderer(item, renderer);
        try {
            JsonObject json = generated(item);
            assertEquals(List.of(), renderer.asked, "asked while the pack was generated: " + what);
            BakedModel baked = bake(transforms(json.getAsJsonObject("display")), true);
            BakedModel shown = after(item, baked);
            assertNotSame(baked, shown, what);
            assertEquals(true, shown.isCustomRenderer() && shown.usesBlockLight(), what);
            var was = before(item, blockIn3d, first, third, full3d, turned);
            for (var context : ItemDisplayContext.values()) {
                if (FIRST.contains(context) || THIRD.contains(context)) continue;
                assertEquals(was.getTransform(context), shown.getTransforms().getTransform(context), context + ": " + what);
            }
            assertEquals(List.of(), renderer.asked, "asked for a slot, a drop, a frame or a head: " + what);
            for (int again = 0; again < 2; again++) {
                for (var context : THIRD) assertEquals(was.getTransform(context), shown.getTransforms().getTransform(context), context + ": " + what);
                if (again == 0) assertEquals(List.of(IItemRenderer.ItemRenderType.EQUIPPED), renderer.asked, "the third person alone: " + what);
                for (var context : FIRST) assertEquals(was.getTransform(context), shown.getTransforms().getTransform(context), context + ": " + what);
            }
            assertEquals(List.of(IItemRenderer.ItemRenderType.EQUIPPED, IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON), renderer.asked, "once each: " + what);
        } finally {
            MinecraftForgeClient.registerItemRenderer(item, null);
        }
    }

    @Test
    void everyAnswerHoldsTheItemAsBefore() {
        for (int i = 0; i < 16; i++) {
            boolean first = (i & 1) != 0, third = (i & 2) != 0, full3d = (i & 4) != 0, turned = (i & 8) != 0;
            check(new Tool(full3d, turned), false, first, third, full3d, turned);
        }
    }

    @Test
    void everyAnswerHoldsABlockAsBefore() {
        for (int i = 0; i < 4; i++) {
            boolean first = (i & 1) != 0, third = (i & 2) != 0;
            check(new ItemBlock(Blocks.furnace), true, first, third, false, false);
            check(new ItemBlock(Blocks.sapling), false, first, third, false, false);
        }
    }

    /** A resource pack's own model of the item keeps the display it names. */
    @Test
    void aResourcePacksModelStays() {
        Item item = new Tool(true, false);
        var renderer = new Hands(false, false);
        MinecraftForgeClient.registerItemRenderer(item, renderer);
        try {
            JsonObject display = generated(item).getAsJsonObject("display");
            display.getAsJsonObject("gui").add("scale", JsonParser.parseString("[2, 2, 2]"));
            BakedModel baked = bake(transforms(display), false);
            assertSame(baked, after(item, baked));
            assertEquals(List.of(), renderer.asked);
        } finally {
            MinecraftForgeClient.registerItemRenderer(item, null);
        }
    }

    /** The mod took its renderer back before the next reload: nothing is asked for that item any more. */
    @Test
    void anItemThatLostItsRendererStays() {
        Item item = new ItemBlock(Blocks.furnace);
        MinecraftForgeClient.registerItemRenderer(item, new Hands(false, false));
        JsonObject drawn = generated(item);
        MinecraftForgeClient.registerItemRenderer(item, null);
        generated(item);
        BakedModel baked = bake(transforms(drawn.getAsJsonObject("display")), false);
        assertSame(baked, after(item, baked));
    }
}
