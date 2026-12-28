package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;
import org.kylebeep.legacyconnector.client.DrawnInOrder;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;

/**
 * Block items with see-through texels. 1.12's RenderItem drew every item model with alpha blending; the game now does so for plain items, but a
 * block item is only blended when its block is on the translucent layer, and is cut out otherwise: stained glass panes a mod draws in the cutout
 * layer were solid colours in the inventory. The item models that show such a texel are blended. 1.13 and 1.14 drew items the same way (1.15 gave a
 * block item its block's layer), so their block items are looked at too.
 */
public final class BlendedBlockItems1122 {
    /** 1.12 discarded item texels up to this alpha (alphaFunc(GREATER, 0.1)). */
    private static final int DISCARDED = 25;

    private BlendedBlockItems1122() {}

    static void wrap(Map<ModelResourceLocation, BakedModel> models) {
        List<Item> items = new ArrayList<>();
        for (var item : ItemBridge1122.modItems()) items.addAll(ItemBridge1122.variants(item).values());
        wrap(models, items);
    }

    /** The block items of 1.13.2 and 1.14.4 mods, after the mods' own changes to the baked models. */
    public static void registerInPlace(IEventBus modBus) {
        modBus.addListener(EventPriority.LOW, (ModelEvent.ModifyBakingResult event) -> {
            List<Item> items = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                if (item instanceof BlockItem block && blendedItems(LegacyCallers.sourceVersion(block.getBlock().getClass()))) items.add(item);
            }
            wrap(event.getModels(), items);
        });
    }

    /** Whether an in-place version drew every item blended. */
    static boolean blendedItems(String sourceVersion) {
        return sourceVersion.startsWith("1.13") || sourceVersion.startsWith("1.14");
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models, List<Item> items) {
        Map<TextureAtlasSprite, Boolean> sprites = new IdentityHashMap<>();
        for (Item modern : items) {
            if (!(modern instanceof BlockItem)) continue;
            var key = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(modern));
            BakedModel model = models.get(key);
            if (model == null || model instanceof Blended || model.isCustomRenderer()) continue;
            try {
                if (cutOut(model, new ItemStack(modern)) && showsBlendedTexel(model, sprites)) models.put(key, new Blended(model));
            } catch (UnsupportedOperationException e) {
                // a model that only picks another one for the stack (its overrides) and says that it has no faces: as it is
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("looking for see-through texels in the item model of " + key.id(), e);
            }
        }
    }

    /** Whether the game draws the whole model cut out (a model of several passes, or with a render type of its own, says itself what blends). */
    private static boolean cutOut(BakedModel model, ItemStack stack) {
        var passes = model.getRenderPasses(stack, false);
        if (passes.size() != 1 || passes.get(0) != model) return false;
        var types = model.getRenderTypes(stack, false);
        return types.size() == 1 && types.get(0) == Sheets.cutoutBlockSheet();
    }

    private static boolean showsBlendedTexel(BakedModel model, Map<TextureAtlasSprite, Boolean> sprites) {
        RandomSource random = RandomSource.create(42);
        for (int i = -1; i < 6; i++) {
            random.setSeed(42);
            for (BakedQuad quad : model.getQuads(null, i < 0 ? null : Direction.from3DDataValue(i), random, ModelData.EMPTY, null)) {
                TextureAtlasSprite sprite = quad.materialInfo().sprite();
                if (sprite != null && sprites.computeIfAbsent(sprite, s -> blends(s.contents().width(), s.contents().height(), (x, y) -> s.getPixelRGBA(0, x, y)))) return true;
            }
        }
        return false;
    }

    /** Whether any texel is neither opaque nor discarded. {@code pixels}: x, y to a colour with its alpha in the top byte. */
    static boolean blends(int width, int height, IntBinaryOperator pixels) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int alpha = pixels.applyAsInt(x, y) >>> 24;
                if (alpha > DISCARDED && alpha < 255) return true;
            }
        }
        return false;
    }

    /** The model, drawn in the blending item render types. */
    static final class Blended extends BakedModelWrapper<BakedModel> {
        Blended(BakedModel model) {
            super(model);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return List.of(DrawnInOrder.of(fabulous ? Sheets.translucentCullBlockSheet() : Sheets.translucentItemSheet()));
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            BakedModel moved = super.applyTransform(context, pose, leftHand);
            return moved == originalModel ? this : new Blended(moved);
        }
    }
}
