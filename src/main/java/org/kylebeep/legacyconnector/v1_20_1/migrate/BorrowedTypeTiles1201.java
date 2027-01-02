package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.util.Optional;
import java.util.Set;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * A 1.20.1 mod's block entity class that runs under a type of the game or of another mod (its own barrel with {@code BlockEntityType.BARREL}). Forge asked the
 * object, {@code blockEntity.getCapability(cap, side)}; NeoForge asks what is registered for the type, which knows the game's class only, so a handler of
 * the mod's own (its filters and slot rules) was passed over by hoppers and pipes. An object whose class has a {@code getCapability} of its own is asked first.
 */
public final class BorrowedTypeTiles1201 {
    private static final ClassValue<Optional<MethodHandle>> OWN = OwnMethods1201.own("getCapability", LazyOptional.class, Capability.class, Direction.class);

    private BorrowedTypeTiles1201() {}

    /** Registered first in line. Where the mod's object has no answer the type's own provider follows, as Forge's hopper then used the container itself. */
    public static void register(RegisterCapabilitiesEvent event) {
        Set<String> mods = Forge1201Runtime.modIds();
        if (mods.isEmpty()) return;
        for (var entry : BuiltInRegistries.BLOCK_ENTITY_TYPE.entrySet()) {
            if (!mods.contains(entry.getKey().location().getNamespace())) provide(event, entry.getValue());
        }
    }

    static void provide(RegisterCapabilitiesEvent event, BlockEntityType<?> type) {
        bridge(event, type, Capabilities.ItemHandler.BLOCK, ForgeCapabilities.ITEM_HANDLER);
        bridge(event, type, Capabilities.FluidHandler.BLOCK, ForgeCapabilities.FLUID_HANDLER);
        bridge(event, type, Capabilities.EnergyStorage.BLOCK, ForgeCapabilities.ENERGY);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bridge(RegisterCapabilitiesEvent event, BlockEntityType type, BlockCapability neo, Capability forge) {
        event.registerBlockEntity(neo, type, (be, side) -> {
            ICapabilityProvider p = own((BlockEntity) be);
            return p == null ? null : Caps1201.bridged(be, () -> p.getCapability(forge, (Direction) side).resolve().filter(forge::mcc$fits).orElse(null));
        });
    }

    /** The block entity as its own provider, when its class is a mod's and answers for itself; else null. */
    public static ICapabilityProvider own(BlockEntity be) {
        return be instanceof ICapabilityProvider p && OWN.get(be.getClass()).isPresent() ? p : null;
    }
}
