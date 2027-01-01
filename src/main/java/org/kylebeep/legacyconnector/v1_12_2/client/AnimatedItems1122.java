package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.AnimationItemOverrideList;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * Animated items whose json model the game baked: no legacy override list is asked for them, so their models ask here. Forge baked every json
 * model itself and moved it for a stack with an animation state machine. Only items whose model has joints are wrapped.
 */
final class AnimatedItems1122 {
    private AnimatedItems1122() {}

    static void wrap(Map<ModelResourceLocation, BakedModel> models, ResourceManager resources, Map<String, BakedModel> putByName) {
        if (resources.listResources("armatures", path -> path.getPath().endsWith(".json")).isEmpty()) return;
        Set<BakedModel> put = Collections.newSetFromMap(new IdentityHashMap<>());
        put.addAll(putByName.values());
        for (var item : ItemBridge1122.modItems()) {
            var subtypes = ItemBridge1122.variants(item);
            for (int meta : ItemBridge1122.subtypeMetas(item)) {
                var modern = subtypes.size() > 1 ? subtypes.get(meta) : ItemBridge1122.modern(item, meta);
                if (modern == null || item.getRegistryName() == null) continue;
                var key = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(modern));
                var base = models.get(key);
                // a model a mod put there picks by its own overrides
                if (base == null || base instanceof View || base instanceof Models1122.ModernView || put.contains(base)) continue;
                try {
                    var location = ModelLoader.mcc$model(item, meta);
                    if (location == null) location = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation(
                            item.getRegistryName(), "inventory");
                    var animation = ModelLoaderRegistry.mcc$itemAnimation(location, DefaultVertexFormats.ITEM, ModelLoader.defaultTextureGetter());
                    if (animation != null) models.put(key, new View(base, animation));
                } catch (RuntimeException | LinkageError e) {
                    RenderErrors1122.report("finding the animation of an item model", e);
                }
            }
        }
    }

    /** The model moved for the stack, or null for a stack without an animation state machine. */
    static BakedModel moved(BakedModel still, AnimationItemOverrideList animation, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            World world, EntityLivingBase living) {
        IBakedModel moved = animation.mcc$moved(stack, world, living);
        return moved == null ? null : new Frame(still, moved);
    }

    static final class View extends BakedModelWrapper<BakedModel> {
        private final AnimationItemOverrideList animation;
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                try {
                    World world = level == null ? null : WorldBridge1122.wrap(level);
                    EntityLivingBase living = entity != null && EntityBridge1122.wrap(entity) instanceof EntityLivingBase l ? l : null;
                    BakedModel moved = moved(originalModel, animation, ItemProperties1122.stackFor(stack, entity, living), world, living);
                    if (moved != null) return moved;
                } catch (RuntimeException | LinkageError e) {
                    RenderErrors1122.report("animating a legacy item", e);
                }
                return originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
            }
        };

        View(BakedModel still, AnimationItemOverrideList animation) {
            super(still);
            this.animation = animation;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    /** One draw's model: the moved quads, everything else of the still model. */
    private static final class Frame extends BakedModelWrapper<BakedModel> {
        private final IBakedModel moved;

        Frame(BakedModel still, IBakedModel moved) {
            super(still);
            this.moved = moved;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            List<BakedQuad> out = new ArrayList<>();
            for (var quad : moved.getQuads(null, Quads1122.facing(side), 0)) out.add(Quads1122.toModern(quad));
            return out;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, net.neoforged.neoforge.client.model.data.ModelData data,
                net.minecraft.client.renderer.RenderType renderType) {
            return getQuads(state, side, rand);
        }

        /** The still model's transform, and this model stays the one drawn (the wrapper answered the still one). */
        @Override
        public BakedModel applyTransform(ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose, boolean leftHand) {
            originalModel.applyTransform(context, pose, leftHand);
            return this;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }
    }
}
