package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import org.kylebeep.legacyconnector.util.Declared;

/** The client members of {@link Members1132}, apart so that a dedicated server never loads their types. */
public final class ClientMembers1132 {
    private ClientMembers1132() {}

    /** {@code minecraft.refreshResources()}: the reload runs on its own. */
    public static void reloadResources(Minecraft minecraft) {
        minecraft.reloadResourcePacks();
    }

    /**
     * The answer of a 1.13 confirmation screen: {@code callback.confirmResult(result, id)}. A mod screen that only overrode the method of
     * {@code GuiScreen} implements no interface, so it is found by name.
     */
    public static it.unimi.dsi.fastutil.booleans.BooleanConsumer confirm(ConfirmCallback1132 callback, int id) {
        Object target = callback;
        if (target instanceof ConfirmCallback1132 own) return result -> own.confirmResult(result, id);
        return result -> {
            try {
                var method = Declared.publicMethod(target.getClass(), "confirmResult", boolean.class, int.class);
                method.setAccessible(true);
                method.invoke(target, result, id);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("No confirmResult on " + target.getClass().getName(), e);
            }
        };
    }

    /** {@code playerController.processRightClickBlock(player, world, pos, side, hit, hand)}. */
    public static net.minecraft.world.InteractionResult rightClick(net.minecraft.client.multiplayer.MultiPlayerGameMode mode,
            net.minecraft.client.player.LocalPlayer player, net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction side, net.minecraft.world.phys.Vec3 hit, net.minecraft.world.InteractionHand hand) {
        return mode.useItemOn(player, hand, new net.minecraft.world.phys.BlockHitResult(hit, side, pos, false));
    }

    /** {@code gui.drawTexturedModalRect(x, y, sprite, width, height)}. */
    public static void blit(Object gui, int x, int y, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, int width, int height) {
        org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152.blit(x, y, 0, width, height, sprite);
    }

    /** {@code humanoidModel.copyModelAngles(from, to)}. */
    public static void copyAngles(Object model, ModelPart from, ModelPart to) {
        to.copyFrom(from);
    }

    /** {@code model.setModelAttributes(other)}: takes over the other model's swing, riding and age state. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void copyAttributes(EntityModel model, EntityModel other) {
        other.copyPropertiesTo(model);
    }

    /** {@code skullModel.render(entity, limbSwing, limbSwingAmount, age, yaw, pitch, scale)}: 1.14 dropped the entity, which was not read. */
    public static void renderSkull(net.minecraft.client.model.SkullModel model, net.minecraft.world.entity.Entity entity, float limbSwing, float limbSwingAmount,
            float age, float yaw, float pitch, float scale) {
        org.kylebeep.legacyconnector.v1_14_4.migrate.ClientLeftovers1144.render(model, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
    }

    /** {@code GlStateManager.clear(mask)}. */
    public static void clear(int mask) {
        com.mojang.blaze3d.systems.RenderSystem.clear(mask, net.minecraft.client.Minecraft.ON_OSX);
    }

    /** {@code gameSettings.ambientOcclusion}: 0 off, 1 minimum, 2 maximum; the game has only off and on now. */
    public static int ambientOcclusion(net.minecraft.client.Options options) {
        return options.ambientOcclusion().get() ? 2 : 0;
    }

}
