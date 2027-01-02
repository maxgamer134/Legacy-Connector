package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;

/** Forge 1.20.1's built-in capabilities, each tied to its NeoForge 1.21.1 counterpart. */
public final class ForgeCapabilities {
    private ForgeCapabilities() {
    }

    public static final Capability<IItemHandler> ITEM_HANDLER = CapabilityManager.builtin(IItemHandler.class.getName(),
            new Capability<>("net/minecraftforge/items/IItemHandler", Capabilities.ItemHandler.BLOCK, Capabilities.ItemHandler.ENTITY, Capabilities.ItemHandler.ITEM));
    public static final Capability<IFluidHandler> FLUID_HANDLER = CapabilityManager.builtin(IFluidHandler.class.getName(),
            new Capability<>("net/minecraftforge/fluids/capability/IFluidHandler", Capabilities.FluidHandler.BLOCK, Capabilities.FluidHandler.ENTITY, null));
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final Capability<IFluidHandlerItem> FLUID_HANDLER_ITEM = CapabilityManager.builtin(IFluidHandlerItem.class.getName(),
            new Capability("net/minecraftforge/fluids/capability/IFluidHandlerItem", null, null, Capabilities.FluidHandler.ITEM));
    public static final Capability<IEnergyStorage> ENERGY = CapabilityManager.builtin(IEnergyStorage.class.getName(),
            new Capability<>("net/minecraftforge/energy/IEnergyStorage", Capabilities.EnergyStorage.BLOCK, Capabilities.EnergyStorage.ENTITY, Capabilities.EnergyStorage.ITEM));

    static {
        ITEM_HANDLER.mcc$type(IItemHandler.class);
        FLUID_HANDLER.mcc$type(IFluidHandler.class);
        FLUID_HANDLER_ITEM.mcc$type(IFluidHandlerItem.class);
        ENERGY.mcc$type(IEnergyStorage.class);
        // Forge 36 (1.16.5) and older registered each of them with a storage and a default instance; later Forge versions never ask for either
        ITEM_HANDLER.mcc$registered(new ForgeStorages.Items(), () -> new net.neoforged.neoforge.items.ItemStackHandler(1));
        FLUID_HANDLER.mcc$registered(new ForgeStorages.Fluids<>(), () -> new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000));
        FLUID_HANDLER_ITEM.mcc$registered(new ForgeStorages.Fluids<>(), ForgeStorages::bucket);
        ENERGY.mcc$registered(new ForgeStorages.Energy(), () -> new net.neoforged.neoforge.energy.EnergyStorage(1000));
    }
}
