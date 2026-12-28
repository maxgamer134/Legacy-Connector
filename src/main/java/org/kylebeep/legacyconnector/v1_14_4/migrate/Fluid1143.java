package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.v1_18_2.fluids.FluidAttributes1182;
import org.kylebeep.legacyconnector.v1_18_2.fluids.Fluids1182;

/**
 * Forge's own {@code Fluid} until Forge 27 (1.13.2 to 1.14.3), beside the game's: a name, textures and numbers. It had no registry in these versions
 * ({@code FluidRegistry} was only the bucket switch), so what a mod makes with {@code new} stays its own object and no tank of the game can hold it. The
 * fluid of a stack is a view of the game's fluid ({@link #of}).
 */
public class Fluid1143 {
    public static final int BUCKET_VOLUME = 1000;
    private static final Map<Fluid, Fluid1143> VIEWS = new ConcurrentHashMap<>();

    protected final String fluidName;
    protected String unlocalizedName;
    protected final Identifier still;
    protected final Identifier flowing;
    protected final Identifier overlay;
    protected int luminosity = 0;
    protected int density = 1000;
    protected int temperature = 300;
    protected int viscosity = 1000;
    protected boolean isGaseous;
    protected Rarity rarity = Rarity.COMMON;
    protected Block block;
    protected int color = 0xFFFFFFFF;
    private SoundEvent fillSound = SoundEvents.BUCKET_FILL;
    private SoundEvent emptySound = SoundEvents.BUCKET_EMPTY;

    public Fluid1143(String name, Identifier still, Identifier flowing) {
        this(name, still, flowing, null);
    }

    public Fluid1143(String name, Identifier still, Identifier flowing, int color) {
        this(name, still, flowing, null, color);
    }

    public Fluid1143(String name, Identifier still, Identifier flowing, Identifier overlay, int color) {
        this(name, still, flowing, overlay);
        this.color = color;
    }

    public Fluid1143(String name, Identifier still, Identifier flowing, Identifier overlay) {
        fluidName = name.toLowerCase(java.util.Locale.ROOT);
        unlocalizedName = name;
        this.still = still;
        this.flowing = flowing;
        this.overlay = overlay;
    }

    /** The view of a fluid of the game, null for the empty one. */
    public static Fluid1143 of(Fluid fluid) {
        return fluid == null || fluid == Fluids.EMPTY ? null : VIEWS.computeIfAbsent(fluid, View::new);
    }

    /** The game's fluid behind this one; {@code EMPTY} for one a mod made itself. */
    public Fluid game() {
        return Fluids.EMPTY;
    }

    public Fluid1143 setUnlocalizedName(String name) {
        unlocalizedName = name;
        return this;
    }

    public Fluid1143 setBlock(Block block) {
        if (this.block == null) this.block = block;
        return this;
    }

    public Fluid1143 setLuminosity(int luminosity) {
        this.luminosity = luminosity;
        return this;
    }

    public Fluid1143 setDensity(int density) {
        this.density = density;
        return this;
    }

    public Fluid1143 setTemperature(int temperature) {
        this.temperature = temperature;
        return this;
    }

    public Fluid1143 setViscosity(int viscosity) {
        this.viscosity = viscosity;
        return this;
    }

    public Fluid1143 setGaseous(boolean gaseous) {
        isGaseous = gaseous;
        return this;
    }

    public Fluid1143 setRarity(Rarity rarity) {
        this.rarity = rarity;
        return this;
    }

    public Fluid1143 setFillSound(SoundEvent sound) {
        fillSound = sound;
        return this;
    }

    public Fluid1143 setEmptySound(SoundEvent sound) {
        emptySound = sound;
        return this;
    }

    public Fluid1143 setColor(int color) {
        this.color = color;
        return this;
    }

    public final String getName() {
        return fluidName;
    }

    public final Block getBlock() {
        return block;
    }

    public final boolean canBePlacedInWorld() {
        return block != null;
    }

    public final boolean isLighterThanAir() {
        return density <= 0;
    }

    public String getLocalizedName(FluidStack stack) {
        String key = getUnlocalizedName();
        return key == null ? "" : net.minecraft.locale.Language.getInstance().getOrDefault(key);
    }

    public String getUnlocalizedName(FluidStack stack) {
        return getUnlocalizedName();
    }

    public String getUnlocalizedName() {
        return "fluid." + unlocalizedName;
    }

    public final int getLuminosity() {
        return luminosity;
    }

    public final int getDensity() {
        return density;
    }

    public final int getTemperature() {
        return temperature;
    }

    public final int getViscosity() {
        return viscosity;
    }

    public final boolean isGaseous() {
        return isGaseous;
    }

    public Rarity getRarity() {
        return rarity;
    }

    public int getColor() {
        return color;
    }

    public Identifier getStill() {
        return still;
    }

    public Identifier getFlowing() {
        return flowing;
    }

    public Identifier getOverlay() {
        return overlay;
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

    public Identifier getStill(FluidStack stack) {
        return getStill();
    }

    public Identifier getFlowing(FluidStack stack) {
        return getFlowing();
    }

    public SoundEvent getFillSound(FluidStack stack) {
        return getFillSound();
    }

    public SoundEvent getEmptySound(FluidStack stack) {
        return getEmptySound();
    }

    public int getLuminosity(Level level, BlockPos pos) {
        return getLuminosity();
    }

    public int getDensity(Level level, BlockPos pos) {
        return getDensity();
    }

    public int getTemperature(Level level, BlockPos pos) {
        return getTemperature();
    }

    public int getViscosity(Level level, BlockPos pos) {
        return getViscosity();
    }

    public boolean isGaseous(Level level, BlockPos pos) {
        return isGaseous();
    }

    public Rarity getRarity(Level level, BlockPos pos) {
        return getRarity();
    }

    public int getColor(Level level, BlockPos pos) {
        return getColor();
    }

    public Identifier getStill(Level level, BlockPos pos) {
        return getStill();
    }

    public Identifier getFlowing(Level level, BlockPos pos) {
        return getFlowing();
    }

    public SoundEvent getFillSound(Level level, BlockPos pos) {
        return getFillSound();
    }

    public SoundEvent getEmptySound(Level level, BlockPos pos) {
        return getEmptySound();
    }

    /** A fluid of the game in the old shape. Textures and colour are asked when wanted: they exist on the client only. */
    private static final class View extends Fluid1143 {
        private final Fluid fluid;

        View(Fluid fluid) {
            super(name(fluid), null, null);
            this.fluid = fluid;
            FluidAttributes1182 a = Fluids1182.attributes(fluid);
            unlocalizedName = a.getTranslationKey();
            luminosity = a.getLuminosity();
            density = a.getDensity();
            temperature = a.getTemperature();
            viscosity = a.getViscosity();
            isGaseous = a.isGaseous();
            rarity = a.getRarity();
            Block block = fluid.defaultFluidState().createLegacyBlock().getBlock();
            this.block = block == net.minecraft.world.level.block.Blocks.AIR ? null : block;
        }

        /** Vanilla's by their plain names, as Forge called them; a mod's with its id. */
        private static String name(Fluid fluid) {
            Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
            return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
        }

        @Override
        public Fluid game() {
            return fluid;
        }

        @Override
        public String getUnlocalizedName() {
            return unlocalizedName;
        }

        @Override
        public String getLocalizedName(FluidStack stack) {
            return Fluids1182.attributes(fluid).getDisplayName(stack == null ? new FluidStack(fluid, BUCKET_VOLUME) : stack).getString();
        }

        @Override
        public Identifier getStill() {
            return Fluids1182.attributes(fluid).getStillTexture();
        }

        @Override
        public Identifier getFlowing() {
            return Fluids1182.attributes(fluid).getFlowingTexture();
        }

        @Override
        public Identifier getOverlay() {
            return Fluids1182.attributes(fluid).getOverlayTexture();
        }

        @Override
        public int getColor() {
            return Fluids1182.attributes(fluid).getColor();
        }

        @Override
        public int getColor(FluidStack stack) {
            return stack == null ? getColor() : Fluids1182.attributes(fluid).getColor(stack);
        }

        @Override
        public SoundEvent getFillSound() {
            SoundEvent sound = Fluids1182.attributes(fluid).getFillSound();
            return sound == null ? super.getFillSound() : sound;
        }

        @Override
        public SoundEvent getEmptySound() {
            SoundEvent sound = Fluids1182.attributes(fluid).getEmptySound();
            return sound == null ? super.getEmptySound() : sound;
        }
    }
}
