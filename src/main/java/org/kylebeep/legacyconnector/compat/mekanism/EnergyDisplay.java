package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.energy.IEnergyContainer;
import mekanism.api.text.IHasTextComponent;
import mekanism.common.MekanismLang;
import mekanism.common.util.UnitDisplayUtils;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.network.chat.Component;

/** Mekanism 10.4's {@code EnergyDisplay}: 10.7's takes whole joules, and a mod shows fractions of them too (energy per mB of steam). In 10.7's own texts and unit. */
public class EnergyDisplay implements IHasTextComponent {
    public static final EnergyDisplay ZERO = of(FloatingLong.ZERO);

    private final FloatingLong energy;
    private final FloatingLong max;

    private EnergyDisplay(FloatingLong energy, FloatingLong max) {
        this.energy = energy;
        this.max = max;
    }

    public static EnergyDisplay of(IEnergyContainer container) {
        return of(FloatingLong.create(container.getEnergy()), FloatingLong.create(container.getMaxEnergy()));
    }

    public static EnergyDisplay of(FloatingLong energy, FloatingLong max) {
        return new EnergyDisplay(energy, max);
    }

    public static EnergyDisplay of(FloatingLong energy) {
        return of(energy, FloatingLong.ZERO);
    }

    @Override
    public Component getTextComponent() {
        // 10.4's own bound, and the one 10.7 counts to
        if (energy.equals(FloatingLong.MAX_VALUE) || energy.longValue() == Long.MAX_VALUE) return MekanismLang.INFINITE.translate();
        EnergyUnit unit = EnergyUnit.getConfigured();
        return max.isZero() ? text(energy, unit) : MekanismLang.GENERIC_FRACTION.translate(text(energy, unit), of(max));
    }

    static Component text(FloatingLong energy, EnergyUnit unit) {
        return UnitDisplayUtils.getDisplayShort(energy.isZero() ? 0 : energy.doubleValue() / unit.getConversion(), unit);
    }
}
