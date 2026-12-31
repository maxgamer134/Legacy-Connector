package org.kylebeep.legacyconnector.v1_18_2.fluids;

import java.util.function.BiFunction;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Forge 1.18.2's {@code net.minecraftforge.fluids.FluidAttributes} (Forge 41 replaced it with {@code FluidType}): the loader renames the class to this
 * one, which keeps Forge 40's members. The values a mod's builder sets (or its subclass's overrides) answer a {@link LegacyFluidType1182}, the
 * NeoForge fluid type the fluid reports, and its client extension ({@code FluidClient1182}). For a fluid that is not a hosted 1.18.2 mod's,
 * {@code Fluid.getAttributes()} answers a {@link Foreign} view over the fluid's own type.
 */
public class FluidAttributes1182 {
    public static final int BUCKET_VOLUME = 1000;

    private final ResourceLocation stillTexture;
    private final ResourceLocation flowingTexture;
    private final ResourceLocation overlayTexture;
    private final SoundEvent fillSound;
    private final SoundEvent emptySound;
    private final int luminosity;
    private final int density;
    private final int temperature;
    private final int viscosity;
    private final boolean isGaseous;
    private final Rarity rarity;
    private final int color;
    private final Fluid fluid;
    private String translationKey;

    protected FluidAttributes1182(Builder builder, Fluid fluid) {
        this.stillTexture = builder.stillTexture;
        this.flowingTexture = builder.flowingTexture;
        this.overlayTexture = builder.overlayTexture;
        this.color = builder.color;
        this.fillSound = builder.fillSound;
        this.emptySound = builder.emptySound;
        this.translationKey = builder.translationKey;
        this.luminosity = builder.luminosity;
        this.temperature = builder.temperature;
        this.viscosity = builder.viscosity;
        this.density = builder.density;
        this.isGaseous = builder.isGaseous;
        this.rarity = builder.rarity;
        this.fluid = fluid;
    }

    /** A view's constructor: no builder values. */
    FluidAttributes1182(Fluid fluid) {
        this(new Builder(null, null, null), fluid);
    }

    public static Builder builder(ResourceLocation stillTexture, ResourceLocation flowingTexture) {
        return new Builder(stillTexture, flowingTexture, FluidAttributes1182::new);
    }

    /** The fluid these attributes were built for. */
    public final Fluid fluid() {
        return fluid;
    }

    public ItemStack getBucket(FluidStack stack) {
        return new ItemStack(fluid.getBucket());
    }

    public BlockState getBlock(BlockAndTintGetter reader, BlockPos pos, FluidState state) {
        return state.createLegacyBlock();
    }

    public FluidState getStateForPlacement(BlockAndTintGetter reader, BlockPos pos, FluidStack stack) {
        return fluid.defaultFluidState();
    }

    public final boolean canBePlacedInWorld(BlockAndTintGetter reader, BlockPos pos, FluidState state) {
        return !getBlock(reader, pos, state).isAir();
    }

    public final boolean canBePlacedInWorld(BlockAndTintGetter reader, BlockPos pos, FluidStack stack) {
        return !getBlock(reader, pos, getStateForPlacement(reader, pos, stack)).isAir();
    }

    public final boolean isLighterThanAir() {
        return getDensity() <= 0;
    }

    /** Forge 40: a water-like fluid placed in an ultra-warm dimension (the Nether) vaporizes. */
    public boolean doesVaporize(BlockAndTintGetter reader, BlockPos pos, FluidStack stack) {
        if (!(reader instanceof Level level) || !level.dimensionType().ultraWarm()) return false;
        try {
            return getStateForPlacement(reader, pos, stack).is(FluidTags.WATER);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void vaporize(Player player, Level level, BlockPos pos, FluidStack stack) {
        level.playSound(player, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
        for (int l = 0; l < 8; ++l) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + Math.random(), pos.getY() + Math.random(), pos.getZ() + Math.random(), 0.0D, 0.0D, 0.0D);
        }
    }

    public Component getDisplayName(FluidStack stack) {
        return Component.translatable(getTranslationKey());
    }

    public String getTranslationKey(FluidStack stack) {
        return getTranslationKey();
    }

    public String getTranslationKey() {
        if (translationKey == null) {
            ResourceLocation id = fluid == null ? null : BuiltInRegistries.FLUID.getKey(fluid);
            return id == null ? "fluid.unregistered" : Util.makeDescriptionId("fluid", id);
        }
        return translationKey;
    }

    public int getLuminosity() {
        return luminosity;
    }

    public int getDensity() {
        return density;
    }

    public int getTemperature() {
        return temperature;
    }

    public int getViscosity() {
        return viscosity;
    }

    public boolean isGaseous() {
        return isGaseous;
    }

    public Rarity getRarity() {
        return rarity;
    }

    public int getColor() {
        return color;
    }

    public ResourceLocation getStillTexture() {
        return stillTexture;
    }

    public ResourceLocation getFlowingTexture() {
        return flowingTexture;
    }

    public ResourceLocation getOverlayTexture() {
        return overlayTexture;
    }

    public SoundEvent getFillSound() {
        return fillSound;
    }

    public SoundEvent getEmptySound() {
        return emptySound;
    }

    public int getLuminosity(FluidStack stack) {
        return getLuminosity();
    }

    public int getDensity(FluidStack stack) {
        return getDensity();
    }

    public int getTemperature(FluidStack stack) {
        return getTemperature();
    }

    public int getViscosity(FluidStack stack) {
        return getViscosity();
    }

    public boolean isGaseous(FluidStack stack) {
        return isGaseous();
    }

    public Rarity getRarity(FluidStack stack) {
        return getRarity();
    }

    public int getColor(FluidStack stack) {
        return getColor();
    }

    public ResourceLocation getStillTexture(FluidStack stack) {
        return getStillTexture();
    }

    public ResourceLocation getFlowingTexture(FluidStack stack) {
        return getFlowingTexture();
    }

    public SoundEvent getFillSound(FluidStack stack) {
        return getFillSound();
    }

    public SoundEvent getEmptySound(FluidStack stack) {
        return getEmptySound();
    }

    public int getLuminosity(BlockAndTintGetter world, BlockPos pos) {
        return getLuminosity();
    }

    public int getDensity(BlockAndTintGetter world, BlockPos pos) {
        return getDensity();
    }

    public int getTemperature(BlockAndTintGetter world, BlockPos pos) {
        return getTemperature();
    }

    public int getViscosity(BlockAndTintGetter world, BlockPos pos) {
        return getViscosity();
    }

    public boolean isGaseous(BlockAndTintGetter world, BlockPos pos) {
        return isGaseous();
    }

    public Rarity getRarity(BlockAndTintGetter world, BlockPos pos) {
        return getRarity();
    }

    public int getColor(BlockAndTintGetter world, BlockPos pos) {
        return getColor();
    }

    public ResourceLocation getStillTexture(BlockAndTintGetter world, BlockPos pos) {
        return getStillTexture();
    }

    public ResourceLocation getFlowingTexture(BlockAndTintGetter world, BlockPos pos) {
        return getFlowingTexture();
    }

    public SoundEvent getFillSound(BlockAndTintGetter world, BlockPos pos) {
        return getFillSound();
    }

    public SoundEvent getEmptySound(BlockAndTintGetter world, BlockPos pos) {
        return getEmptySound();
    }

    public Stream<ResourceLocation> getTextures() {
        return Stream.of(getStillTexture(), getFlowingTexture(), getOverlayTexture()).filter(java.util.Objects::nonNull);
    }

    /** Forge 40's builder: the same defaults. */
    /** Whether both answer the same for the same fluid. Never for a mod's own class, whose answers nobody knows. */
    final boolean sameAs(FluidAttributes1182 o) {
        if (getClass() != o.getClass() || getClass() != FluidAttributes1182.class && getClass() != Water.class) return false;
        return fluid == o.fluid && java.util.Objects.equals(stillTexture, o.stillTexture) && java.util.Objects.equals(flowingTexture, o.flowingTexture)
                && java.util.Objects.equals(overlayTexture, o.overlayTexture) && fillSound == o.fillSound && emptySound == o.emptySound
                && luminosity == o.luminosity && density == o.density && temperature == o.temperature && viscosity == o.viscosity
                && isGaseous == o.isGaseous && rarity == o.rarity && color == o.color && java.util.Objects.equals(translationKey, o.translationKey);
    }

    public static class Builder {
        private final ResourceLocation stillTexture;
        private final ResourceLocation flowingTexture;
        private ResourceLocation overlayTexture;
        private int color = 0xFFFFFFFF;
        private String translationKey;
        private SoundEvent fillSound;
        private SoundEvent emptySound;
        private int luminosity = 0;
        private int density = 1000;
        private int temperature = 300;
        private int viscosity = 1000;
        private boolean isGaseous;
        private Rarity rarity = Rarity.COMMON;
        private final BiFunction<Builder, Fluid, FluidAttributes1182> factory;

        protected Builder(ResourceLocation stillTexture, ResourceLocation flowingTexture, BiFunction<Builder, Fluid, FluidAttributes1182> factory) {
            this.factory = factory;
            this.stillTexture = stillTexture;
            this.flowingTexture = flowingTexture;
        }

        public final Builder translationKey(String translationKey) {
            this.translationKey = translationKey;
            return this;
        }

        public final Builder color(int color) {
            this.color = color;
            return this;
        }

        public final Builder overlay(ResourceLocation texture) {
            this.overlayTexture = texture;
            return this;
        }

        public final Builder luminosity(int luminosity) {
            this.luminosity = luminosity;
            return this;
        }

        public final Builder density(int density) {
            this.density = density;
            return this;
        }

        public final Builder temperature(int temperature) {
            this.temperature = temperature;
            return this;
        }

        public final Builder viscosity(int viscosity) {
            this.viscosity = viscosity;
            return this;
        }

        public final Builder gaseous() {
            this.isGaseous = true;
            return this;
        }

        public final Builder rarity(Rarity rarity) {
            this.rarity = rarity;
            return this;
        }

        public final Builder sound(SoundEvent sound) {
            this.fillSound = this.emptySound = sound;
            return this;
        }

        public final Builder sound(SoundEvent fillSound, SoundEvent emptySound) {
            this.fillSound = fillSound;
            this.emptySound = emptySound;
            return this;
        }

        public FluidAttributes1182 build(Fluid fluid) {
            return factory.apply(this, fluid);
        }
    }

    /** Forge 40's water attributes: tinted with the biome's water colour. */
    public static class Water extends FluidAttributes1182 {
        protected Water(Builder builder, Fluid fluid) {
            super(builder, fluid);
        }

        @Override
        public int getColor(BlockAndTintGetter world, BlockPos pos) {
            return FluidClient1182.waterColor(world, pos, getColor());
        }

        public static Builder builder(ResourceLocation stillTexture, ResourceLocation flowingTexture) {
            return new Builder(stillTexture, flowingTexture, Water::new);
        }
    }

    /** Attributes of a fluid that is not a hosted 1.18.2 mod's: every answer comes from the fluid's own type (and on the client its extension). */
    static final class Foreign extends FluidAttributes1182 {
        private final net.neoforged.neoforge.fluids.FluidType type;

        Foreign(Fluid fluid) {
            this(fluid, fluid.getFluidType());
        }

        Foreign(Fluid fluid, net.neoforged.neoforge.fluids.FluidType type) {
            super(fluid);
            this.type = type;
        }

        @Override public ItemStack getBucket(FluidStack stack) { return type.getBucket(stack); }
        @Override public BlockState getBlock(BlockAndTintGetter reader, BlockPos pos, FluidState state) { return type.getBlockForFluidState(reader, pos, state); }
        @Override public FluidState getStateForPlacement(BlockAndTintGetter reader, BlockPos pos, FluidStack stack) { return type.getStateForPlacement(reader, pos, stack); }
        @Override public boolean doesVaporize(BlockAndTintGetter reader, BlockPos pos, FluidStack stack) { return reader instanceof Level level && type.isVaporizedOnPlacement(level, pos, stack); }
        @Override public void vaporize(Player player, Level level, BlockPos pos, FluidStack stack) { type.onVaporize(player, level, pos, stack); }
        @Override public Component getDisplayName(FluidStack stack) { return type.getDescription(stack); }
        @Override public String getTranslationKey(FluidStack stack) { return type.getDescriptionId(stack); }
        @Override public String getTranslationKey() { return type.getDescriptionId(); }
        @Override public Rarity getRarity() { return type.getRarity(); }
        @Override public int getLuminosity() { return type.getLightLevel(); }
        @Override public int getDensity() { return type.getDensity(); }
        @Override public int getTemperature() { return type.getTemperature(); }
        @Override public int getViscosity() { return type.getViscosity(); }
        @Override public boolean isGaseous() { return type.isLighterThanAir(); }
        @Override public int getColor() { return FluidClient1182.tint(type, null); }
        @Override public ResourceLocation getStillTexture() { return FluidClient1182.still(type, null); }
        @Override public ResourceLocation getFlowingTexture() { return FluidClient1182.flowing(type, null); }
        @Override public ResourceLocation getOverlayTexture() { return FluidClient1182.overlay(type); }
        @Override public SoundEvent getFillSound() { return type.getSound(net.neoforged.neoforge.common.SoundActions.BUCKET_FILL); }
        @Override public SoundEvent getEmptySound() { return type.getSound(net.neoforged.neoforge.common.SoundActions.BUCKET_EMPTY); }
        @Override public int getLuminosity(FluidStack stack) { return type.getLightLevel(stack); }
        @Override public int getDensity(FluidStack stack) { return type.getDensity(stack); }
        @Override public int getTemperature(FluidStack stack) { return type.getTemperature(stack); }
        @Override public int getViscosity(FluidStack stack) { return type.getViscosity(stack); }
        @Override public boolean isGaseous(FluidStack stack) { return type.isLighterThanAir(); }
        @Override public Rarity getRarity(FluidStack stack) { return type.getRarity(stack); }
        @Override public int getColor(FluidStack stack) { return FluidClient1182.tint(type, stack); }
        @Override public ResourceLocation getStillTexture(FluidStack stack) { return FluidClient1182.still(type, stack); }
        @Override public ResourceLocation getFlowingTexture(FluidStack stack) { return FluidClient1182.flowing(type, stack); }
        @Override public SoundEvent getFillSound(FluidStack stack) { return type.getSound(stack, net.neoforged.neoforge.common.SoundActions.BUCKET_FILL); }
        @Override public SoundEvent getEmptySound(FluidStack stack) { return type.getSound(stack, net.neoforged.neoforge.common.SoundActions.BUCKET_EMPTY); }
        @Override public int getLuminosity(BlockAndTintGetter world, BlockPos pos) { return type.getLightLevel(world.getFluidState(pos), world, pos); }
        @Override public int getDensity(BlockAndTintGetter world, BlockPos pos) { return type.getDensity(world.getFluidState(pos), world, pos); }
        @Override public int getTemperature(BlockAndTintGetter world, BlockPos pos) { return type.getTemperature(world.getFluidState(pos), world, pos); }
        @Override public int getViscosity(BlockAndTintGetter world, BlockPos pos) { return type.getViscosity(world.getFluidState(pos), world, pos); }
        @Override public boolean isGaseous(BlockAndTintGetter world, BlockPos pos) { return type.isLighterThanAir(); }
        @Override public Rarity getRarity(BlockAndTintGetter world, BlockPos pos) { return type.getRarity(); }
        @Override public int getColor(BlockAndTintGetter world, BlockPos pos) { return FluidClient1182.tintAt(type, world, pos); }
        @Override public ResourceLocation getStillTexture(BlockAndTintGetter world, BlockPos pos) { return FluidClient1182.still(type, null); }
        @Override public ResourceLocation getFlowingTexture(BlockAndTintGetter world, BlockPos pos) { return FluidClient1182.flowing(type, null); }
    }
}
