package org.kylebeep.legacyconnector.v1_18_2.fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.SoundAction;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

/**
 * The NeoForge fluid type of a hosted 1.18.2 mod's fluid: its properties come from the mod's {@link FluidAttributes1182}, and every question
 * Forge 40 asked the attributes (with a stack, or at a position) goes to them, so a mod's attribute subclass keeps answering.
 */
public final class LegacyFluidType1182 extends FluidType {
    private final FluidAttributes1182 attributes;
    /** Forge 36 to 40 {@code Properties.canMultiply()}: the fluid's sources make new sources, as water's do (NeoForge: the type's). */
    volatile boolean multiplies;

    LegacyFluidType1182(FluidAttributes1182 attributes) {
        super(properties(attributes));
        this.attributes = attributes;
    }

    private static Properties properties(FluidAttributes1182 a) {
        Properties p = Properties.create()
                .lightLevel(Math.max(0, Math.min(15, a.getLuminosity())))
                .density(a.getDensity())
                .temperature(a.getTemperature())
                .viscosity(a.getViscosity())
                .rarity(a.getRarity());
        if (a.getFillSound() != null) p.sound(SoundActions.BUCKET_FILL, a.getFillSound());
        if (a.getEmptySound() != null) p.sound(SoundActions.BUCKET_EMPTY, a.getEmptySound());
        return p;
    }

    @Override
    public boolean canConvertToSource(net.minecraft.world.level.material.FluidState state, net.minecraft.world.level.LevelReader reader,
            net.minecraft.core.BlockPos pos) {
        return multiplies;
    }

    @Override
    public boolean canConvertToSource(net.neoforged.neoforge.fluids.FluidStack stack) {
        return multiplies;
    }

    /** Until 1.18.2 boats floated on every fluid of the water tag. */
    @Override
    public boolean supportsBoating(FluidState state, net.minecraft.world.entity.vehicle.boat.Boat boat) {
        return state.is(net.minecraft.tags.FluidTags.WATER);
    }

    public FluidAttributes1182 attributes() {
        return attributes;
    }

    @Override
    public String getDescriptionId() {
        return attributes.getTranslationKey();
    }

    @Override
    public String getDescriptionId(FluidStack stack) {
        return attributes.getTranslationKey(stack);
    }

    @Override
    public Component getDescription(FluidStack stack) {
        return attributes.getDisplayName(stack);
    }

    @Override
    public int getLightLevel(FluidStack stack) {
        return attributes.getLuminosity(stack);
    }

    @Override
    public int getLightLevel(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return attributes.getLuminosity(getter, pos);
    }

    @Override
    public int getDensity(FluidStack stack) {
        return attributes.getDensity(stack);
    }

    @Override
    public int getDensity(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return attributes.getDensity(getter, pos);
    }

    @Override
    public int getTemperature(FluidStack stack) {
        return attributes.getTemperature(stack);
    }

    @Override
    public int getTemperature(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return attributes.getTemperature(getter, pos);
    }

    @Override
    public int getViscosity(FluidStack stack) {
        return attributes.getViscosity(stack);
    }

    @Override
    public int getViscosity(FluidState state, BlockAndTintGetter getter, BlockPos pos) {
        return attributes.getViscosity(getter, pos);
    }

    @Override
    public Rarity getRarity(FluidStack stack) {
        return attributes.getRarity(stack);
    }

    @Override
    public SoundEvent getSound(FluidStack stack, SoundAction action) {
        SoundEvent own = action == SoundActions.BUCKET_FILL ? attributes.getFillSound(stack)
                : action == SoundActions.BUCKET_EMPTY ? attributes.getEmptySound(stack) : null;
        return own != null ? own : super.getSound(stack, action);
    }

    @Override
    public ItemStack getBucket(FluidStack stack) {
        return attributes.getBucket(stack);
    }

    @Override
    public BlockState getBlockForFluidState(BlockAndTintGetter getter, BlockPos pos, FluidState state) {
        return attributes.getBlock(getter, pos, state);
    }

    @Override
    public FluidState getStateForPlacement(BlockAndTintGetter getter, BlockPos pos, FluidStack stack) {
        return attributes.getStateForPlacement(getter, pos, stack);
    }

    @Override
    public boolean isVaporizedOnPlacement(Level level, BlockPos pos, FluidStack stack) {
        return attributes.doesVaporize(level, pos, stack);
    }

    @Override
    public void onVaporize(Player player, Level level, BlockPos pos, FluidStack stack) {
        attributes.vaporize(player, level, pos, stack);
    }
}
