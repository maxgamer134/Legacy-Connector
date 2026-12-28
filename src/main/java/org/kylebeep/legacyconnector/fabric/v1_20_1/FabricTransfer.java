package org.kylebeep.legacyconnector.fabric.v1_20_1;

import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Fabric's transfer API with the NBT of 1.20.1: an item variant's tag is the tag view of its stack, a fluid variant's tag is its custom data.
 */
public final class FabricTransfer {
    private FabricTransfer() {}

    public static FluidVariant fluid(Fluid fluid, CompoundTag nbt) {
        return FluidVariant.of(fluid, patch(nbt));
    }

    /** A fluid's tag as components. */
    public static DataComponentPatch patch(CompoundTag nbt) {
        return nbt == null || nbt.isEmpty() ? DataComponentPatch.EMPTY : DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(nbt)).build();
    }

    public static ItemVariant item(ItemLike item, CompoundTag nbt) {
        if (nbt == null) return ItemVariant.of(item);
        ItemStack stack = new ItemStack(item);
        if (stack.isEmpty()) return ItemVariant.blank();
        ItemStackNbt.setTag(stack, nbt.copy());
        return ItemVariant.of(stack);
    }

    /** The variant's tag (a copy: 1.20.1 forbade changing it), or null. */
    public static CompoundTag getNbt(TransferVariant<?> variant) {
        if (!variant.hasComponents()) return null;
        if (variant instanceof ItemVariant item) return ItemStackNbt.getTagCopy(item.toStack(), MigrateContext.provider());
        CustomData data = variant.getComponentMap().get(DataComponents.CUSTOM_DATA);
        return data == null || data.isEmpty() ? null : data.copyTag();
    }

    public static boolean hasNbt(TransferVariant<?> variant) {
        return getNbt(variant) != null;
    }

    public static boolean nbtMatches(TransferVariant<?> variant, CompoundTag other) {
        return Objects.equals(getNbt(variant), other);
    }

    public static CompoundTag copyOrCreateNbt(TransferVariant<?> variant) {
        CompoundTag nbt = getNbt(variant);
        return nbt == null ? new CompoundTag() : nbt;
    }

    /** The saved form of 1.20.1, so that a mod's own storage keeps its format. */
    public static CompoundTag toNbt(TransferVariant<?> variant) {
        CompoundTag out = new CompoundTag();
        if (variant.getObject() instanceof Fluid fluid) out.putString("fluid", BuiltInRegistries.FLUID.getKey(fluid).toString());
        else if (variant.getObject() instanceof Item item) out.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
        CompoundTag nbt = getNbt(variant);
        if (nbt != null) out.put("tag", nbt);
        return out;
    }

    public static FluidVariant fluidFromNbt(CompoundTag nbt) {
        Identifier id = Identifier.tryParse(nbt.getStringOr("fluid", ""));
        return id == null ? FluidVariant.blank() : fluid(BuiltInRegistries.FLUID.getValue(id), nbt.contains("tag") ? nbt.getCompoundOrEmpty("tag") : null);
    }

    public static ItemVariant itemFromNbt(CompoundTag nbt) {
        Identifier id = Identifier.tryParse(nbt.getStringOr("item", ""));
        return id == null ? ItemVariant.blank() : item(BuiltInRegistries.ITEM.getValue(id), nbt.contains("tag") ? nbt.getCompoundOrEmpty("tag") : null);
    }

    public static void toPacket(TransferVariant<?> variant, FriendlyByteBuf buf) {
        buf.writeNbt(toNbt(variant));
    }

    public static FluidVariant fluidFromPacket(FriendlyByteBuf buf) {
        CompoundTag nbt = buf.readNbt();
        return nbt == null ? FluidVariant.blank() : fluidFromNbt(nbt);
    }

    public static ItemVariant itemFromPacket(FriendlyByteBuf buf) {
        CompoundTag nbt = buf.readNbt();
        return nbt == null ? ItemVariant.blank() : itemFromNbt(nbt);
    }

    // ---- Storage: default methods that moved to StorageUtil or went

    public static <T> long simulateInsert(Storage<T> storage, T resource, long maxAmount, TransactionContext transaction) {
        return StorageUtil.simulateInsert(storage, resource, maxAmount, transaction);
    }

    public static <T> long simulateExtract(Storage<T> storage, T resource, long maxAmount, TransactionContext transaction) {
        return StorageUtil.simulateExtract(storage, resource, maxAmount, transaction);
    }

    /** A view of the storage that holds this resource, or null. */
    public static <T> StorageView<T> exactView(Storage<T> storage, T resource) {
        for (StorageView<T> view : storage.nonEmptyViews()) if (view.getResource().equals(resource)) return view;
        return null;
    }

    // ---- ContainerItemContext.withInitial: a slot that starts with the stack and takes whatever it becomes; what overflows is dropped

    public static ContainerItemContext withInitial(ItemStack stack) {
        return withInitial(ItemVariant.of(stack), stack.getCount());
    }

    public static ContainerItemContext withInitial(ItemVariant variant, long amount) {
        StoragePreconditions.notNegative(amount);
        return new Initial(variant, amount);
    }

    private static final class Initial implements ContainerItemContext {
        private final SingleVariantStorage<ItemVariant> slot = new SingleVariantStorage<>() {
            @Override
            protected ItemVariant getBlankVariant() {
                return ItemVariant.blank();
            }

            @Override
            protected long getCapacity(ItemVariant variant) {
                return Long.MAX_VALUE;
            }
        };

        Initial(ItemVariant variant, long amount) {
            slot.variant = variant;
            slot.amount = amount;
        }

        @Override
        public SingleSlotStorage<ItemVariant> getMainSlot() {
            return slot;
        }

        @Override
        public long insertOverflow(ItemVariant variant, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(variant, maxAmount);
            return maxAmount;
        }

        @Override
        public List<SingleSlotStorage<ItemVariant>> getAdditionalSlots() {
            return List.of();
        }
    }
}
