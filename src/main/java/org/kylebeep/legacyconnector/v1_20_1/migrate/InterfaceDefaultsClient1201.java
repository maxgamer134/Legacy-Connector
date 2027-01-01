package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableMap;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The client's part of {@link InterfaceDefaults1201}. */
public final class InterfaceDefaultsClient1201 {
    private InterfaceDefaultsClient1201() {}

    /** Forge 37 to 40 {@code IItemRenderProperties.getFont}: {@code null}. */
    public static Font font(IClientItemExtensions self, ItemStack stack) {
        return null;
    }

    /** Forge 37 to 40 {@code IItemRenderProperties.getArmorModel}: {@code null}. */
    public static HumanoidModel<?> armorModel(IClientItemExtensions self, LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        return null;
    }

    /** Forge 37 to 40 {@code IForgeBakedModel.getQuads(state, side, random, data)}: the game's method without the data. */
    public static List<BakedQuad> quads(BakedModel self, BlockState state, Direction side, Random random, ModelData data) {
        return self.getQuads(state, side, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }

    /** Forge 28 {@code IModel.process} and {@code retexture}: {@code this}. */
    public static UnbakedModel sameModel(UnbakedModel self, ImmutableMap<String, String> values) {
        return self;
    }
}
