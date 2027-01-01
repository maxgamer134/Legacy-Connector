package legacyconnector.v1_7_10.forestry.core.fluids;

import java.awt.Color;
import java.util.Locale;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;

/** Forestry 4's list of fluids, found by name; the fluids are the installed Forestry's (or another mod's of that name). */
public enum Fluids {
    ETHANOL("bioethanol", 0xFF6F00, 790, 1000), BIOMASS(null, 0x648429, 400, 6560), GLASS(null, 0xA4A4A4, 2400, 10000), HONEY("for.honey", 0xFFC423, 1420, 73600),
    LEGACY_HONEY("honey", 0xFFC423, 1000, 1000), ICE(null, 0xAFF2FF, 920, 1000), JUICE(null, 0xA8C972, 1000, 1000), MILK(null, 0xFFFFFF, 1030, 3000),
    SEEDOIL(null, 0xFFFFA8, 885, 5000), SHORT_MEAD("short.mead", 0xEF9A38, 1000, 1200), MEAD(null, 0xCA6600, 1000, 1200), WATER(null, 2372332, 1000, 1000),
    LAVA(null, 16598559, 1000, 1000), FUEL(null, 16776960, 1000, 1000), OIL(null, 4210752, 1000, 1000), CREOSOTE(null, 6511619, 1000, 1000), STEAM(null, 9540495, 1000, 1000);

    public static final Fluids[] forestryFluids = {ETHANOL, BIOMASS, GLASS, HONEY, LEGACY_HONEY, ICE, JUICE, MILK, SEEDOIL, SHORT_MEAD, MEAD};

    private final String tag;
    private final Color color;
    private final int density, viscosity;

    Fluids(String tag, int color, int density, int viscosity) {
        this.tag = tag == null ? name().toLowerCase(Locale.ENGLISH) : tag;
        this.color = new Color(color);
        this.density = density;
        this.viscosity = viscosity;
    }

    public int getTemperature() { return this == GLASS ? 1200 : this == ICE ? 265 : 295; }
    public String getTag() { return tag; }
    public final int getDensity() { return density; }
    public final int getViscosity() { return viscosity; }
    public final Color getColor() { return color; }

    /** By Forestry 4's name, else the fluid Forestry CE has for it. */
    public final Fluid getFluid() {
        Fluid fluid = FluidRegistry.getFluid(tag);
        return fluid != null ? fluid : FluidRegistry.getFluid("forestry:" + switch (this) {
            case ETHANOL -> "ethanol";
            case GLASS -> "liquid_glass";
            case ICE -> "crushed_ice";
            case JUICE -> "fruit_juice";
            case SEEDOIL -> "seed_oil";
            default -> name().toLowerCase(Locale.ENGLISH);
        });
    }

    public final FluidStack getFluid(int mb) {
        Fluid fluid = getFluid();
        return fluid == null ? null : new FluidStack(fluid, mb);
    }

    public final Block getBlock() {
        Fluid fluid = getFluid();
        return fluid == null ? null : fluid.getBlock();
    }

    public final boolean is(Fluid fluid) { return getFluid() == fluid; }
    public final boolean is(FluidStack stack) { return stack != null && getFluid() == stack.getFluid(); }

    public static boolean areEqual(Fluid fluid, FluidStack stack) { return stack == null ? fluid == null : fluid == stack.getFluid(); }
    public static boolean areEqual(FluidStack a, FluidStack b) { return a == b || a != null && b != null && a.isFluidEqual(b); }

    public static Color getFluidColor(FluidStack stack) {
        if (stack != null) for (Fluids fluid : values()) if (fluid.is(stack)) return fluid.color;
        return WATER.color;
    }
}
