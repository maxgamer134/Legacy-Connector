package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** The container registry of Forge 1.8 to 1.10: which filled item holds which fluid, and the empty item it leaves. Kept for mods of those versions. */
public final class FluidContainerRegistry {
    public static final int BUCKET_VOLUME = 1000;
    public static final ItemStack EMPTY_BUCKET = new ItemStack(Items.BUCKET);
    public static final ItemStack EMPTY_BOTTLE = new ItemStack(Items.GLASS_BOTTLE);

    private static final List<FluidContainerData> DATA = new ArrayList<>();
    private static boolean vanilla;

    private FluidContainerRegistry() {}

    /** One registered container: the fluid it holds, the filled and the empty item. */
    public static final class FluidContainerData {
        public final FluidStack fluid;
        public final ItemStack filledContainer;
        public final ItemStack emptyContainer;

        public FluidContainerData(FluidStack stack, ItemStack filledContainer, ItemStack emptyContainer) {
            this.fluid = stack;
            this.filledContainer = filledContainer;
            this.emptyContainer = emptyContainer;
        }

        public FluidContainerData copy() {
            return new FluidContainerData(fluid.copy(), filledContainer.copy(), emptyContainer.copy());
        }
    }

    private static synchronized void ensureVanilla() {
        if (vanilla) return;
        vanilla = true;
        try {
            Fluid water = FluidRegistry.getFluid("water");
            Fluid lava = FluidRegistry.getFluid("lava");
            if (water != null) DATA.add(new FluidContainerData(new FluidStack(water, BUCKET_VOLUME), new ItemStack(Items.WATER_BUCKET), EMPTY_BUCKET.copy()));
            if (lava != null) DATA.add(new FluidContainerData(new FluidStack(lava, BUCKET_VOLUME), new ItemStack(Items.LAVA_BUCKET), EMPTY_BUCKET.copy()));
        } catch (RuntimeException | LinkageError e) {
            // the vanilla buckets stay unregistered
        }
    }

    public static synchronized boolean registerFluidContainer(FluidContainerData data) {
        ensureVanilla();
        if (data == null || data.fluid == null || data.filledContainer == null || data.filledContainer.isEmpty()) return false;
        for (FluidContainerData d : DATA) {
            if (d.filledContainer.isItemEqual(data.filledContainer) && d.emptyContainer.isItemEqual(data.emptyContainer)) return false;
        }
        DATA.add(data.copy());
        return true;
    }

    public static boolean registerFluidContainer(FluidStack stack, ItemStack filledContainer, ItemStack emptyContainer) {
        return registerFluidContainer(new FluidContainerData(stack, filledContainer, emptyContainer));
    }

    public static boolean registerFluidContainer(FluidStack stack, ItemStack filledContainer) {
        return registerFluidContainer(stack, filledContainer, EMPTY_BUCKET.copy());
    }

    public static boolean registerFluidContainer(Fluid fluid, ItemStack filledContainer, ItemStack emptyContainer) {
        if (fluid != null && !FluidRegistry.isFluidRegistered(fluid)) FluidRegistry.registerFluid(fluid); // Forge did
        return registerFluidContainer(new FluidStack(fluid, BUCKET_VOLUME), filledContainer, emptyContainer);
    }

    public static boolean registerFluidContainer(Fluid fluid, ItemStack filledContainer) {
        if (fluid != null && !FluidRegistry.isFluidRegistered(fluid)) FluidRegistry.registerFluid(fluid); // Forge did
        return registerFluidContainer(new FluidStack(fluid, BUCKET_VOLUME), filledContainer, EMPTY_BUCKET.copy());
    }

    public static synchronized FluidStack getFluidForFilledItem(ItemStack container) {
        if (container == null || container.isEmpty()) return null;
        ensureVanilla();
        if (container.getItem() instanceof IFluidContainerItem item) return item.getFluid(container);
        for (FluidContainerData d : DATA) {
            if (d.filledContainer.isItemEqual(container)) return d.fluid.copy();
        }
        return null;
    }

    public static synchronized ItemStack fillFluidContainer(FluidStack fluid, ItemStack container) {
        if (container == null || container.isEmpty() || fluid == null) return null;
        ensureVanilla();
        for (FluidContainerData d : DATA) {
            if (d.fluid.isFluidEqual(fluid) && d.emptyContainer.isItemEqual(container) && fluid.amount >= d.fluid.amount) return d.filledContainer.copy();
        }
        return null;
    }

    public static synchronized ItemStack drainFluidContainer(ItemStack container) {
        if (container == null || container.isEmpty()) return null;
        ensureVanilla();
        for (FluidContainerData d : DATA) {
            if (d.filledContainer.isItemEqual(container)) return d.emptyContainer.copy();
        }
        return null;
    }

    public static boolean isEmptyContainer(ItemStack container) {
        if (container == null || container.isEmpty()) return false;
        ensureVanilla();
        synchronized (FluidContainerRegistry.class) {
            for (FluidContainerData d : DATA) {
                if (d.emptyContainer.isItemEqual(container)) return true;
            }
        }
        return false;
    }

    public static boolean isFilledContainer(ItemStack container) {
        return container != null && !container.isEmpty() && getFluidForFilledItem(container) != null;
    }

    public static boolean isContainer(ItemStack container) {
        return isEmptyContainer(container) || isFilledContainer(container);
    }

    public static boolean containsFluid(ItemStack container, FluidStack fluid) {
        if (container == null || container.isEmpty() || fluid == null) return false;
        ensureVanilla();
        synchronized (FluidContainerRegistry.class) {
            for (FluidContainerData d : DATA) {
                if (d.fluid.isFluidEqual(fluid) && d.filledContainer.isItemEqual(container)) return true;
            }
        }
        return false;
    }

    public static boolean isBucket(ItemStack container) {
        if (container == null || container.isEmpty()) return false;
        if (container.isItemEqual(EMPTY_BUCKET)) return true;
        ensureVanilla();
        synchronized (FluidContainerRegistry.class) {
            for (FluidContainerData d : DATA) {
                if (d.filledContainer.isItemEqual(container) && d.emptyContainer.isItemEqual(EMPTY_BUCKET)) return true;
            }
        }
        return false;
    }

    public static int getContainerCapacity(FluidStack fluid, ItemStack container) {
        if (container == null || container.isEmpty()) return 0;
        ensureVanilla();
        synchronized (FluidContainerRegistry.class) {
            for (FluidContainerData d : DATA) {
                if (d.filledContainer.isItemEqual(container) || fluid != null && d.fluid.isFluidEqual(fluid) && d.emptyContainer.isItemEqual(container)) return d.fluid.amount;
            }
        }
        return 0;
    }

    /** 1.8: what the container holds when full (an empty one: with the first fluid registered for it), 0 for none. */
    public static int getContainerCapacity(ItemStack container) {
        if (container == null || container.isEmpty()) return 0;
        ensureVanilla();
        synchronized (FluidContainerRegistry.class) {
            for (FluidContainerData d : DATA) {
                if (d.filledContainer.isItemEqual(container) || d.emptyContainer.isItemEqual(container)) return d.fluid.amount;
            }
        }
        return 0;
    }

    public static synchronized FluidContainerData[] getRegisteredFluidContainerData() {
        ensureVanilla();
        return DATA.toArray(new FluidContainerData[0]);
    }
}
