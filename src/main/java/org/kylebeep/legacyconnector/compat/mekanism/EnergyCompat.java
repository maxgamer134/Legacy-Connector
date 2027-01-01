package org.kylebeep.legacyconnector.compat.mekanism;

import java.lang.reflect.Field;
import java.util.function.LongUnaryOperator;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.energy.IEnergyConversion;
import mekanism.api.energy.ISidedStrictEnergyHandler;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.gear.IModuleHelper;
import mekanism.common.attachments.containers.ContainerType;
import mekanism.common.config.value.CachedDoubleValue;
import mekanism.common.config.value.CachedLongValue;
import mekanism.common.content.matrix.MatrixMultiblockData;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Mekanism 10.4's energy members, which counted in {@link FloatingLong}, over 10.7's, which count whole joules in a long (rows of {@code lib-calls.tsv}). A
 * transfer never makes energy: of an amount with a fraction, the whole joules are inserted and the fraction is answered as not taken; an extraction takes the
 * joule the fraction needs and answers the amount asked for, so at most one joule is lost.
 */
public final class EnergyCompat {
    private EnergyCompat() {}

    // ---- numbers

    /** The whole joules that hold {@code amount}. */
    static long up(FloatingLong amount) {
        return amount.ceil().longValue();
    }

    private static FloatingLong insert(FloatingLong amount, LongUnaryOperator into) {
        long whole = amount.longValue();
        long taken = whole == 0 ? 0 : whole - into.applyAsLong(whole);
        return taken <= 0 ? amount : amount.subtract(taken);
    }

    static FloatingLong extract(FloatingLong amount, LongUnaryOperator from) {
        long got = amount.isZero() ? 0 : from.applyAsLong(up(amount));
        return got <= 0 ? FloatingLong.ZERO : FloatingLong.create(got).min(amount).copy();
    }

    /** A mod's own handler answers in the old numbers ({@code lib-bridges.tsv}): what it has or gave is no more than that, what it left is no less. */
    public static long whole(FloatingLong amount) {
        return amount.longValue();
    }

    public static long left(FloatingLong amount) {
        return up(amount);
    }

    // ---- handlers

    public static FloatingLong getEnergy(IStrictEnergyHandler handler, int container) {
        return FloatingLong.create(handler.getEnergy(container));
    }

    public static void setEnergy(IStrictEnergyHandler handler, int container, FloatingLong energy) {
        handler.setEnergy(container, energy.longValue());
    }

    public static FloatingLong getMaxEnergy(IStrictEnergyHandler handler, int container) {
        return FloatingLong.create(handler.getMaxEnergy(container));
    }

    public static FloatingLong getNeededEnergy(IStrictEnergyHandler handler, int container) {
        return FloatingLong.create(handler.getNeededEnergy(container));
    }

    public static FloatingLong insertEnergy(IStrictEnergyHandler handler, int container, FloatingLong amount, Action action) {
        return insert(amount, whole -> handler.insertEnergy(container, whole, action));
    }

    public static FloatingLong extractEnergy(IStrictEnergyHandler handler, int container, FloatingLong amount, Action action) {
        return extract(amount, whole -> handler.extractEnergy(container, whole, action));
    }

    public static FloatingLong insertEnergy(IStrictEnergyHandler handler, FloatingLong amount, Action action) {
        return insert(amount, whole -> handler.insertEnergy(whole, action));
    }

    public static FloatingLong extractEnergy(IStrictEnergyHandler handler, FloatingLong amount, Action action) {
        return extract(amount, whole -> handler.extractEnergy(whole, action));
    }

    public static FloatingLong insertEnergy(ISidedStrictEnergyHandler handler, FloatingLong amount, Direction side, Action action) {
        return insert(amount, whole -> handler.insertEnergy(whole, side, action));
    }

    public static FloatingLong extractEnergy(ISidedStrictEnergyHandler handler, FloatingLong amount, Direction side, Action action) {
        return extract(amount, whole -> handler.extractEnergy(whole, side, action));
    }

    /** {@code MatrixMultiblockData.getEnergy()}. */
    public static FloatingLong matrixEnergy(MatrixMultiblockData matrix) {
        return FloatingLong.create(matrix.getEnergy());
    }

    // ---- containers

    public static FloatingLong getEnergy(IEnergyContainer container) {
        return FloatingLong.create(container.getEnergy());
    }

    public static void setEnergy(IEnergyContainer container, FloatingLong energy) {
        container.setEnergy(energy.longValue());
    }

    public static FloatingLong getMaxEnergy(IEnergyContainer container) {
        return FloatingLong.create(container.getMaxEnergy());
    }

    public static FloatingLong getNeeded(IEnergyContainer container) {
        return FloatingLong.create(container.getNeeded());
    }

    public static FloatingLong insert(IEnergyContainer container, FloatingLong amount, Action action, AutomationType automationType) {
        return insert(amount, whole -> container.insert(whole, action, automationType));
    }

    public static FloatingLong extract(IEnergyContainer container, FloatingLong amount, Action action, AutomationType automationType) {
        return extract(amount, whole -> container.extract(whole, action, automationType));
    }

    // ---- units

    /** {@code EnergyConversionHelper.feConversion()}. */
    public static IEnergyConversion feConversion() {
        return mekanism.api.energy.IEnergyConversionHelper.INSTANCE.feConversion();
    }

    /** {@code EnergyConversionHelper.jouleConversion()}. */
    public static IEnergyConversion jouleConversion() {
        return mekanism.api.energy.IEnergyConversionHelper.INSTANCE.jouleConversion();
    }

    private static FloatingLong rate(IEnergyConversion unit) {
        return FloatingLong.createConst(unit.getConversion());
    }

    public static FloatingLong convertFrom(IEnergyConversion unit, FloatingLong energy) {
        return unit == EnergyUnit.JOULES ? energy : energy.multiply(rate(unit));
    }

    public static FloatingLong convertInPlaceFrom(IEnergyConversion unit, FloatingLong energy) {
        return unit == EnergyUnit.JOULES ? energy : energy.timesEqual(rate(unit));
    }

    public static FloatingLong convertTo(IEnergyConversion unit, FloatingLong joules) {
        if (unit == EnergyUnit.JOULES) return joules;
        return joules.isZero() ? FloatingLong.ZERO : joules.multiply(FloatingLong.ONE.divide(rate(unit)));
    }

    public static FloatingLong convertInPlaceTo(IEnergyConversion unit, FloatingLong joules) {
        return unit == EnergyUnit.JOULES || joules.isZero() ? joules : joules.timesEqual(FloatingLong.ONE.divide(rate(unit)));
    }

    // ---- items

    /** The stack with {@code capacity} in its first container (10.7's holds no more than its own capacity). */
    public static ItemStack getFilledEnergyVariant(ItemStack stack, FloatingLong capacity) {
        var energy = ContainerType.ENERGY.createHandler(stack);
        IEnergyContainer container = energy == null ? null : energy.getEnergyContainer(0, null);
        if (container != null) container.setEnergy(capacity.longValue());
        return stack;
    }

    public static ItemStack getFilledEnergyVariant(ItemStack stack, CachedFloatingLongValue capacity) {
        return getFilledEnergyVariant(stack, capacity.getOrDefault());
    }

    /** A 10.4 module knew its item; 10.7 is told it. The wearer's: the very module first, then an equal one. */
    private static ItemStack stackOf(LivingEntity wearer, IModule<?> module) {
        if (module instanceof ModuleView view) return view.getContainer();
        ItemStack equal = ItemStack.EMPTY;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = wearer.getItemBySlot(slot);
            IModuleContainer modules = stack.isEmpty() ? null : IModuleHelper.INSTANCE.getModuleContainer(stack);
            IModule<?> there = modules == null ? null : modules.get(module.getDataHolder());
            if (there == module) return stack;
            if (equal.isEmpty() && module.equals(there)) equal = stack;
        }
        return equal;
    }

    public static boolean canUseEnergy(IModule<?> module, LivingEntity wearer, FloatingLong energy) {
        return module.canUseEnergy(wearer, stackOf(wearer, module), up(energy));
    }

    public static boolean canUseEnergy(IModule<?> module, LivingEntity wearer, FloatingLong energy, boolean ignoreCreative) {
        return module.canUseEnergy(wearer, stackOf(wearer, module), up(energy), ignoreCreative);
    }

    public static FloatingLong useEnergy(IModule<?> module, LivingEntity wearer, FloatingLong energy) {
        return extract(energy, whole -> module.useEnergy(wearer, stackOf(wearer, module), whole));
    }

    public static FloatingLong useEnergy(IModule<?> module, LivingEntity wearer, FloatingLong energy, boolean freeCreative) {
        return extract(energy, whole -> module.useEnergy(wearer, stackOf(wearer, module), whole, freeCreative));
    }

    // ---- configs

    /** The value of a config field that was a {@code CachedFloatingLongValue} in 10.4 (the {@code $get$*} row: Mekanism's configs and its add-ons'). */
    public static CachedFloatingLongValue config(Object config, String field) {
        Object value;
        try {
            Field f = org.kylebeep.legacyconnector.util.Declared.publicField(config.getClass(), field);
            value = f.get(config);
        } catch (NoSuchFieldException e) {
            throw new NoSuchFieldError(config.getClass().getName() + "." + field);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(config.getClass().getName() + "." + field);
        }
        if (value instanceof CachedLongValue v) {
            return new CachedFloatingLongValue(() -> FloatingLong.create(v.get()), () -> FloatingLong.create(v.getOrDefault()), n -> v.set(n.longValue()));
        }
        if (value instanceof CachedDoubleValue v) {
            return new CachedFloatingLongValue(() -> FloatingLong.create(v.get()), () -> FloatingLong.create(v.getOrDefault()), n -> v.set(n.doubleValue()));
        }
        throw new NoSuchFieldError(config.getClass().getName() + "." + field + " is no amount of energy any more");
    }
}
