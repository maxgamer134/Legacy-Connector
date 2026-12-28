package org.kylebeep.legacyconnector.v1_13_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BlockModel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_14_4.client.model.Models1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.PerspectiveMapWrapper1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.SimpleModelState1144;
import org.kylebeep.legacyconnector.v1_14_4.client.model.TRSRTransformation1144;
import org.kylebeep.legacyconnector.v1_16_5.client.model.BakedItemModel1165;

/** The display transformations of json models a 1.13.2 or 1.14.4 mod bakes itself, and of the models an override chooses. */
class StateViews1132Test {
    private static TRSRTransformation1144 scaled(float s) {
        return TRSRTransformation1144.blockCenterToCorner(new TRSRTransformation1144(null, null, new javax.vecmath.Vector3f(s, s, s), null));
    }

    private static BakedModel item(ItemOverrides overrides) {
        return new BakedItemModel1165(ImmutableList.of(), null, ImmutableMap.of(), overrides, false, false);
    }

    private static float scale(BakedModel model, ItemDisplayContext context) {
        PoseStack pose = new PoseStack();
        model.applyTransform(context, pose, false);
        return pose.last().pose().m00();
    }

    @Test
    void theStatesViewsComeBeforeTheModels() {
        BlockModel model = BlockModel.fromString("{\"display\":{\"gui\":{\"scale\":[0.625,0.625,0.625]},\"ground\":{\"scale\":[0.25,0.25,0.25]}}}");
        assertNull(Models1144.views(model, BlockModelRotation.X0_Y90), "a plain rotation leaves the model's own");
        var state = new SimpleModelState1144(ImmutableMap.of(ItemDisplayContext.GUI, scaled(0.5F)), Optional.empty());
        BakedModel baked = new PerspectiveMapWrapper1132(item(ItemOverrides.EMPTY), Models1144.views(model, state));
        assertEquals(0.5F, scale(baked, ItemDisplayContext.GUI), 1.0E-4F);
        assertEquals(0.25F, scale(baked, ItemDisplayContext.GROUND), 1.0E-4F);
        assertEquals(1F, scale(baked, ItemDisplayContext.HEAD), 1.0E-4F);
        // a retextured copy knows its parent's
        BakedModel copy = new PerspectiveMapWrapper1132(item(ItemOverrides.EMPTY),
                Models1144.views(Models1144.retexture(model, ImmutableMap.of("all", "minecraft:block/stone")), state));
        assertEquals(0.25F, scale(copy, ItemDisplayContext.GROUND), 1.0E-4F);
    }

    @Test
    void aModelAnOverrideChooses() {
        BakedModel chosen = new PerspectiveMapWrapper1132(item(ItemOverrides.EMPTY), ImmutableMap.of(ItemDisplayContext.GUI, scaled(0.75F)));
        ItemOverrides list = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                return chosen;
            }
        };
        ImmutableMap<ItemDisplayContext, TRSRTransformation1144> views = ImmutableMap.of(ItemDisplayContext.GUI, scaled(0.5F));
        BakedModel old = new PerspectiveMapWrapper1132(item(list), views), forge28 = new PerspectiveMapWrapper1144(item(list), views);
        assertSame(chosen, old.getOverrides().resolve(old, null, null, null, 0), "Forge 25: with its own transformations");
        assertEquals(0.5F, scale(forge28.getOverrides().resolve(forge28, null, null, null, 0), ItemDisplayContext.GUI), 1.0E-4F, "Forge 28: with the wrapper's");
    }
}
