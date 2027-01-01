package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BorrowedTypeTiles1201;

/** The capability of {@code IStrictEnergyHandler}: the interface kept its name in 10.7, so 1.20.1's capability is 10.7's keys and needs no view. */
public final class EnergyCapability implements Supplier<Capability<IStrictEnergyHandler>> {
    @Override
    public Capability<IStrictEnergyHandler> get() {
        BlockCapability<IStrictEnergyHandler, ?> block = Capabilities.STRICT_ENERGY.block();
        EntityCapability<IStrictEnergyHandler, ?> entity = Capabilities.STRICT_ENERGY.entity();
        ItemCapability<IStrictEnergyHandler, ?> item = Capabilities.STRICT_ENERGY.item();
        return new Capability<>("mekanism/api/energy/IStrictEnergyHandler", block, entity, item);
    }

    /** {@code Capabilities.STRICT_ENERGY} of 10.4. */
    public static Capability<IStrictEnergyHandler> strictEnergy() {
        return CapabilityManager.get(new CapabilityToken<IStrictEnergyHandler>() {});
    }

    /**
     * 1.20.1 mods' blocks, items and entities answer 10.7's capability with the handler they have, as {@code Forge1201Runtime} does for items, fluids and
     * energy. Mekanism asks for its own kind of handler before any other energy; without this only a mod's Forge energy was seen, or nothing.
     */
    public static void register(RegisterCapabilitiesEvent event) {
        Set<String> mods = Forge1201Runtime.modIds();
        for (var entry : BuiltInRegistries.BLOCK_ENTITY_TYPE.entrySet()) {
            if (mods.contains(entry.getKey().location().getNamespace())) blocks(event, entry.getValue());
            else if (!mods.isEmpty()) borrowed(event, entry.getValue());
        }
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            if (mods.contains(entry.getKey().location().getNamespace()) && entry.getValue() instanceof Caps1201.InitCapabilities1201) items(event, entry.getValue());
        }
        for (var entry : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            if (mods.contains(entry.getKey().location().getNamespace())) entities(event, entry.getValue());
        }
    }

    static void blocks(RegisterCapabilitiesEvent event, BlockEntityType<?> type) {
        event.registerBlockEntity(Capabilities.STRICT_ENERGY.block(), type, (be, side) -> be instanceof ICapabilityProvider p ? handler(be, p, side) : null);
    }

    /** A mod's block entity under a type that is not the mod's ({@link BorrowedTypeTiles1201}). */
    static void borrowed(RegisterCapabilitiesEvent event, BlockEntityType<?> type) {
        event.registerBlockEntity(Capabilities.STRICT_ENERGY.block(), type, (be, side) -> {
            ICapabilityProvider p = BorrowedTypeTiles1201.own(be);
            return p == null ? null : handler(be, p, side);
        });
    }

    static void items(RegisterCapabilitiesEvent event, Item item) {
        event.registerItem(Capabilities.STRICT_ENERGY.item(), (stack, context) -> {
            ICapabilityProvider p = Caps1201.itemProvider(stack);
            return p == null ? null : handler(stack, p, null);
        }, item);
    }

    static void entities(RegisterCapabilitiesEvent event, EntityType<?> type) {
        event.registerEntity(Capabilities.STRICT_ENERGY.entity(), type,
                (entity, context) -> entity instanceof ICapabilityProvider p ? handler(entity, p, (Object) context instanceof Direction d ? d : null) : null);
    }

    private static IStrictEnergyHandler handler(Object owner, ICapabilityProvider provider, Direction side) {
        return Caps1201.bridged(owner, () -> provider.getCapability(strictEnergy(), side).resolve().orElse(null));
    }
}
