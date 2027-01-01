package org.kylebeep.legacyconnector.compat.mekanism;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributes;
import mekanism.api.gear.ICustomModule;
import mekanism.api.providers.IChemicalProvider;
import mekanism.api.radiation.IRadiationManager;
import mekanism.api.radiation.IRadiationSource;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.api.security.IEntitySecurityUtils;
import mekanism.api.security.IItemSecurityUtils;
import mekanism.api.security.IOwnerObject;
import mekanism.api.security.ISecurityObject;
import mekanism.api.security.ISecurityUtils;
import mekanism.api.security.SecurityMode;
import mekanism.common.attachments.containers.ContainerType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentConfig;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Calls of 1.20.1 add-ons into parts of Mekanism 10.4 that 10.7 asks for with other types (rows of {@code lib-calls.tsv}). */
public final class MekanismCalls {
    private MekanismCalls() {}

    // ---- registry objects: 10.4's were providers of their block and item

    public static net.minecraft.world.level.block.Block getBlock(mekanism.common.registration.impl.BlockRegistryObject<?, ?> registered) {
        return registered.get();
    }

    public static ItemStack getItemStack(mekanism.common.registration.impl.BlockRegistryObject<?, ?> registered) {
        return new ItemStack(registered.asItem());
    }

    public static ItemStack getItemStack(mekanism.common.registration.impl.ItemRegistryObject<?> registered) {
        return new ItemStack(registered.asItem());
    }

    // ---- radiation: 10.4 named a place with its own Coord4D

    public static double getRadiationLevel(IRadiationManager manager, Coord4D place) {
        return manager.getRadiationLevel(place.global());
    }

    public static void radiate(IRadiationManager manager, Coord4D place, double magnitude) {
        manager.radiate(place.global(), magnitude);
    }

    public static void removeRadiationSource(IRadiationManager manager, Coord4D place) {
        manager.removeRadiationSource(place.global());
    }

    public static void dumpRadiation(IRadiationManager manager, Coord4D place, IGasHandler gases, boolean clearRadioactive) {
        manager.dumpRadiation(place.global(), (IChemicalHandler) gases, clearRadioactive);
    }

    public static void dumpRadiation(IRadiationManager manager, Coord4D place, List<IChemicalTank> tanks, boolean clearRadioactive) {
        manager.dumpRadiation(place.global(), tanks, clearRadioactive);
    }

    public static boolean dumpRadiation(IRadiationManager manager, Coord4D place, ChemicalStack stack) {
        return manager.dumpRadiation(place.global(), stack);
    }

    public static Table<?, ?, ?> getRadiationSources(IRadiationManager manager) {
        Table<Object, Coord4D, Object> sources = HashBasedTable.create();
        for (var cell : manager.getRadiationSources().cellSet()) sources.put(cell.getRowKey(), Coord4D.of(cell.getColumnKey()), cell.getValue());
        return sources;
    }

    public static Coord4D getPos(IRadiationSource source) {
        return Coord4D.of(source.getPos());
    }

    // ---- security: 10.4 asked any object with capabilities; 10.7 asks blocks, items and entities in three ways

    private static ISecurityObject security(Object provider) {
        if (provider instanceof BlockEntity be) return be.getLevel() == null ? null : IBlockSecurityUtils.INSTANCE.securityCapability(be.getLevel(), be.getBlockPos(), be);
        if (provider instanceof ItemStack stack) return IItemSecurityUtils.INSTANCE.securityCapability(stack);
        return provider instanceof Entity entity ? IEntitySecurityUtils.INSTANCE.securityCapability(entity) : null;
    }

    private static IOwnerObject owner(Object provider) {
        if (provider instanceof BlockEntity be) return be.getLevel() == null ? null : IBlockSecurityUtils.INSTANCE.ownerCapability(be.getLevel(), be.getBlockPos(), be);
        if (provider instanceof ItemStack stack) return IItemSecurityUtils.INSTANCE.ownerCapability(stack);
        return provider instanceof Entity entity ? IEntitySecurityUtils.INSTANCE.ownerCapability(entity) : null;
    }

    public static boolean canAccess(ISecurityUtils utils, Player player, Object provider) {
        return utils.canAccess(player, () -> security(provider), () -> owner(provider));
    }

    public static boolean canAccess(ISecurityUtils utils, UUID player, Object provider, boolean isClient) {
        return utils.canAccess(player, () -> security(provider), () -> owner(provider), isClient);
    }

    public static UUID getOwnerUUID(ISecurityUtils utils, Object provider) {
        IOwnerObject owner = owner(provider);
        return owner == null ? null : owner.getOwnerUUID();
    }

    public static SecurityMode getSecurityMode(ISecurityUtils utils, Object provider, boolean isClient) {
        return utils.getSecurityMode(() -> security(provider), () -> owner(provider), isClient);
    }

    // ---- side configuration: 10.4's knew the way the machine faces

    private static final Map<ConfigInfo, java.lang.ref.WeakReference<TileComponentConfig>> MACHINES = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    public static ConfigInfo getConfig(TileComponentConfig component, TransmissionType type) {
        ConfigInfo info = component.getConfig(type);
        if (info != null) MACHINES.put(info, new java.lang.ref.WeakReference<>(component));
        return info;
    }

    public static void setDataType(ConfigInfo info, DataType type, RelativeSide[] sides) {
        for (RelativeSide side : sides) info.setDataType(type, side);
    }

    public static Set<Direction> getSides(ConfigInfo info, Predicate<DataType> which) {
        var known = MACHINES.get(info);
        TileComponentConfig component = known == null ? null : known.get();
        if (component == null) throw new IllegalStateException("The side configuration was not asked of a machine: which way it faces is not known");
        Direction facing = component.tile.getDirection();
        Set<Direction> sides = EnumSet.noneOf(Direction.class);
        for (var side : info.getSideConfig()) if (which.test(side.getValue())) sides.add(side.getKey().getDirection(facing));
        return sides;
    }

    public static Set<Direction> getSidesForData(ConfigInfo info, DataType type) {
        return getSides(info, each -> each == type);
    }

    // ---- chemicals

    public static Holder<Chemical> holder(Chemical chemical) {
        return MekanismAPI.CHEMICAL_REGISTRY.wrapAsHolder(chemical);
    }

    /** {@code ChemicalUtil.getFilledVariant(stack, amount, chemical)}; 10.7's tank holds no more than its own capacity. */
    public static ItemStack getFilledVariant(ItemStack stack, long amount, IChemicalProvider chemical) {
        var handler = ContainerType.CHEMICAL.createHandler(stack);
        List<IChemicalTank> tanks = handler == null ? List.of() : handler.getChemicalTanks(null);
        if (!tanks.isEmpty()) tanks.get(0).setStack(new ChemicalStack(chemical.getChemical(), Math.min(amount, tanks.get(0).getCapacity())));
        return stack;
    }

    /** Whole joules for one with decimals, no less: a fuel or a cost below one joule is not nothing. */
    public static long joules(FloatingLong energy) {
        return EnergyCompat.up(energy);
    }

    public static LongSupplier joules(FloatingLongSupplier energy) {
        return () -> EnergyCompat.up(energy.get());
    }

    /**
     * How long a fuel burns. 10.7 divides its energy into whole joules for each tick and refuses a fuel that comes to none, so one below a joule a tick gives
     * a joule in each of fewer ticks: the energy of the fuel stays what it was.
     */
    public static int burnTicks(int burnTicks, FloatingLong energy) {
        if (burnTicks <= 0) throw new IllegalArgumentException("Fuel attributes must burn for at least one tick! Burn Ticks: " + burnTicks);
        return energy.isZero() ? burnTicks : (int) Math.min(burnTicks, EnergyCompat.up(energy));
    }

    public static IntSupplier burnTicks(IntSupplier burnTicks, FloatingLongSupplier energy) {
        return () -> {
            FloatingLong each = energy.get();
            return each.isZero() ? burnTicks.getAsInt() : (int) Math.min(burnTicks.getAsInt(), EnergyCompat.up(each));
        };
    }

    public static FloatingLong getEnergyPerTick(ChemicalAttributes.Fuel fuel) {
        return FloatingLong.create(fuel.getEnergyPerTick());
    }

    public static FloatingLongSupplier energyCost(ICustomModule.ModuleDamageAbsorbInfo info) {
        LongSupplier cost = info.energyCost();
        return () -> FloatingLong.create(cost.getAsLong());
    }
}
