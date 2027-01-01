package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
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

    static void wrap(Map<ModelResourceLocation, BakedModel> models, List<Item> items) {
        Map<TextureAtlasSprite, Boolean> sprites = new IdentityHashMap<>();
        for (Item modern : items) {
            if (!(modern instanceof BlockItem)) continue;
            var key = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(modern));
            BakedModel model = models.get(key);
            if (model == null || model instanceof Blended || model.isCustomRenderer()) continue;
            try {
                ItemStack stack = new ItemStack(modern);
                BakedModel drawn = picked(model.getOverrides(), model, stack);
                if (!drawn.isCustomRenderer() && cutOut(drawn, stack) && showsBlendedTexel(drawn, sprites)) models.put(key, new Blended(model));
                else if (picksItself(model)) models.put(key, new Picks(model, drawn));
            } catch (UnsupportedOperationException e) {
                // a model that says it has no faces of its own: as it is
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("looking for see-through texels in the item model of " + key.id(), e);
            }
        }
    }

    /**
     * The model that is drawn for the stack: 1.12's RenderItem asked the overrides first and only then for faces, so a model whose overrides always
     * pick another one (a block model that needs a state) was never asked itself.
     */
    private static BakedModel picked(ItemOverrides overrides, BakedModel model, ItemStack stack) {
        BakedModel picked = overrides.resolve(model, stack, null, null, 0);
        return picked == null ? model : picked;
    }

    /** Whether code of the mod picks a model for each stack (from its tag, as a framed block's material), so that a plain stack says little about the others. */
    private static boolean picksItself(BakedModel model) {
        if (model instanceof Models1122.ModernView view) {
            var overrides = view.legacy.getOverrides();
            return overrides != null && overrides.getClass() != ItemOverrideList.class;
        }
        return model.getOverrides().getClass() != ItemOverrides.class;
    }

    /** What the overrides picked, blended when the game would cut it out. */
    private static BakedModel blended(BakedModel picked, ItemStack stack) {
        return !(picked instanceof Blended) && !picked.isCustomRenderer() && cutOut(picked, stack) ? new Blended(picked) : picked;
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
                TextureAtlasSprite sprite = quad.getSprite();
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

    /**
     * A model whose plain stack shows no see-through texel, while its overrides pick others for other stacks. Those are blended without a look at their
     * texels: 1.12 blended every one, and overrides may make a new model each time they are asked.
     */
    static final class Picks extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        Picks(BakedModel model, BakedModel plain) {
            super(model);
            ItemOverrides own = model.getOverrides();
            this.overrides = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel asked, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                    BakedModel picked = own.resolve(originalModel, stack, level, entity, seed);
                    return picked == null || picked == originalModel || picked == plain ? picked : blended(picked, stack);
                }
            };
        }

        BakedModel original() {
            return originalModel;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    /** The model, drawn in the blending item render types. */
    static final class Blended extends BakedModelWrapper<BakedModel> {
        private ItemOverrides overrides;

        Blended(BakedModel model) {
            super(model);
        }

        /** What the overrides pick is blended as well, when the game would cut it out. */
        @Override
        public ItemOverrides getOverrides() {
            ItemOverrides own = super.getOverrides();
            if (own == null || own == ItemOverrides.EMPTY) return own;
            if (overrides == null) overrides = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                    BakedModel picked = own.resolve(originalModel, stack, level, entity, seed);
                    if (picked == null || picked == originalModel) return Blended.this;
                    return blended(picked, stack);
                }
            };
            return overrides;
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
