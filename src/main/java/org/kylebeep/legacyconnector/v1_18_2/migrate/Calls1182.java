package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * Calls whose 1.18.2 form (also 1.19.2's) lost or changed a parameter by 1.21.1 (forward stage B, mc-calls.tsv): the missing argument is taken from
 * where the old game took it.
 */
public final class Calls1182 {
    private Calls1182() {}

    /** {@code AbstractArrow.setEnchantmentEffectsFromEntity}: up to 1.18.2 the damage spread as a Gaussian, 1.19 made it a triangle of a fixed width. */
    public static void arrowEnchantmentEffects(net.minecraft.world.entity.projectile.AbstractArrow arrow, net.minecraft.world.entity.LivingEntity shooter, float velocity) {
        baseDamage(arrow, velocity);
        org.kylebeep.legacyconnector.v1_20_1.migrate.Round16Compat.shootersEnchantments(arrow, shooter);
    }

    /** {@code ProjectileUtil.getMobArrow(shooter, arrow, velocity)}, which called the method above. */
    public static net.minecraft.world.entity.projectile.AbstractArrow mobArrow(net.minecraft.world.entity.LivingEntity shooter, ItemStack arrow, float velocity) {
        var made = net.minecraft.world.entity.projectile.ProjectileUtil.getMobArrow(shooter, arrow, velocity, null);
        arrowEnchantmentEffects(made, shooter, velocity);
        return made;
    }

    private static void baseDamage(net.minecraft.world.entity.projectile.AbstractArrow arrow, float velocity) {
        arrow.setBaseDamage(velocity * 2.0F + (arrow.getRandom().nextGaussian() * 0.25 + arrow.level().getDifficulty().getId() * 0.11F));
    }

    /**
     * {@code renderStatic(stack, context, light, overlay, pose, buffers, seed)}: 1.19.4 added the level (for item property functions). 1.18.2's and
     * 1.19.2's level-less overload passed no level (null) to the full one, so item properties saw none; kept that way.
     */
    public static void renderStatic(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack pose,
            MultiBufferSource buffers, int seed) {
        renderer.renderStatic(stack, context, light, overlay, pose, buffers, null, seed);
    }

    /** {@code drawInBatch(..., boolean seeThrough, background, light)}: 1.19.4 made the flag a display mode. */
    public static int drawInBatch(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            boolean seeThrough, int background, int light) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light);
    }

    public static int drawInBatch(Font font, Component text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            boolean seeThrough, int background, int light) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light);
    }

    public static int drawInBatch(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow, Matrix4f matrix,
            MultiBufferSource buffers, boolean seeThrough, int background, int light) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light);
    }

    /** The 1.18.2/1.19.2 string overload with the bidirectional-text flag last. */
    public static int drawInBatch(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            boolean seeThrough, int background, int light, boolean bidirectional) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light, bidirectional);
    }

    private static Font.DisplayMode mode(boolean seeThrough) {
        return seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
    }

    /** {@code NbtUtils.readBlockState(tag)}: 1.19.3 reads the block through a lookup; the built-in block registry is the one 1.18.2 read. */
    public static BlockState readBlockState(CompoundTag tag) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    /** {@code ItemBlockRenderTypes.canRenderInLayer(state, type)} (Forge 40): whether the block's chunk layers hold the type. */
    public static boolean canRenderInLayer(BlockState state, RenderType type) {
        return ItemBlockRenderTypes.getRenderLayers(state).contains(type);
    }

    public static boolean canRenderInLayer(FluidState state, RenderType type) {
        return ItemBlockRenderTypes.getRenderLayer(state) == type;
    }

    /** {@code BonemealableBlock.isValidBonemealTarget(BlockGetter, pos, state, isClient)}: 1.20.2 takes a level reader and no flag. */
    public static boolean isValidBonemealTarget(BonemealableBlock block, BlockGetter level, BlockPos pos, BlockState state, boolean isClient) {
        return level instanceof LevelReader reader && block.isValidBonemealTarget(reader, pos, state);
    }

    /** {@code RegisterShadersEvent.getResourceManager()}: 1.19.3 hands out a resource provider; the shaders load from the client's manager. */
    public static ResourceManager shaderResources(RegisterShadersEvent event) {
        return event.getResourceProvider() instanceof ResourceManager manager ? manager : Minecraft.getInstance().getResourceManager();
    }

    /** {@code builder.withRandom(random)} on the 1.19.2 loot context builder stand-in, which takes a RandomSource. */
    public static org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192 lootWithRandom(
            org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192 builder, java.util.Random random) {
        return builder.withRandom(Random1182.source(random));
    }

    /** {@code Entity.eyeBlockPosition()} (1.17 to 1.18; gone in 1.19): the block at the entity's eye height, {@code new BlockPos(x, eyeY, z)}, which floored. */
    public static net.minecraft.core.BlockPos eyeBlockPosition(net.minecraft.world.entity.Entity entity) {
        return net.minecraft.core.BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
    }

    /**
     * Forge 40's {@code ICondition.IContext.getTag(key)}: the tag's holders as a 1.18 {@code Tag} (a set with {@code contains}/{@code getValues}).
     * NeoForge answers the same holders as a collection.
     */
    public static <T> org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171<net.minecraft.core.Holder<T>> conditionTag(
            net.neoforged.neoforge.common.conditions.ICondition.IContext context, net.minecraft.tags.TagKey<T> key) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171.fromSet(new java.util.LinkedHashSet<>(context.getTag(key)));
    }

    /** 1.18.2's {@code TagAppender.add(T)} (one value; 1.21.1 kept only keys): same path as the varargs form. */
    public static net.minecraft.data.tags.TagsProvider.TagAppender<Object> tagAdd(net.minecraft.data.tags.TagsProvider.TagAppender<Object> appender,
            Object value) {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.Recipes1165.add(appender, new Object[] {value});
    }

    /** Bridge result: {@code InventoryCarrier.getInventory()} answered a {@code Container} up to 1.18.2, a {@code SimpleContainer} since 1.19. */
    public static net.minecraft.world.SimpleContainer simpleContainer(net.minecraft.world.Container container) {
        return container instanceof net.minecraft.world.SimpleContainer simple ? simple : new net.minecraft.world.SimpleContainer(0);
    }
}
