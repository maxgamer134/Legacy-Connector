package org.kylebeep.legacyconnector.v1_14_4.curios;

import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.tuple.ImmutableTriple;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/** Curios 1.x's statics ({@code CuriosAPI}, {@code CapCurioItem}) over the installed Curios. */
public final class CuriosApi1144 {
    private CuriosApi1144() {}

    public static LazyOptional<Curio1144> getCurio(ItemStack stack) {
        return LazyOptional.ofNullable(CuriosApi.getCurio(stack).orElse(null) instanceof CurioAdapter1144 adapter ? adapter.curio : null);
    }

    public static LazyOptional<CurioHandler1144> getCuriosHandler(LivingEntity entity) {
        ICuriosItemHandler handler = CuriosApi.getCuriosInventory(entity).orElse(null);
        return LazyOptional.ofNullable(handler == null ? null : handler(handler, entity));
    }

    public static Optional<ImmutableTriple<String, Integer, ItemStack>> getCurioEquipped(Item item, LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity).flatMap(h -> h.findFirstCurio(item)).map(CuriosApi1144::triple);
    }

    public static Optional<ImmutableTriple<String, Integer, ItemStack>> getCurioEquipped(Predicate<ItemStack> filter, LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity).flatMap(h -> h.findFirstCurio(filter)).map(CuriosApi1144::triple);
    }

    /** 1.x played the break effect through this; Curios 9 does it from the slot the curio was worn in. */
    public static void onBrokenCurio(String identifier, int index, LivingEntity entity) {
        entity.level().broadcastEntityEvent(entity, (byte) 47);
    }

    public static ICapabilityProvider createProvider(Curio1144 curio) {
        return new ICapabilityProvider() {
            private final LazyOptional<Curio1144> held = LazyOptional.of(() -> curio);

            @Override
            @SuppressWarnings("unchecked")
            public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                return capability == (Object) CuriosCapability1144.ITEM ? (LazyOptional<T>) held : LazyOptional.empty();
            }
        };
    }

    private static ImmutableTriple<String, Integer, ItemStack> triple(SlotResult result) {
        return ImmutableTriple.of(result.slotContext().identifier(), result.slotContext().index(), result.stack());
    }

    private static CurioHandler1144 handler(ICuriosItemHandler worn, LivingEntity wearer) {
        return new CurioHandler1144() {
            @Override
            public SortedMap<String, CurioStacks1144> getCurioMap() {
                SortedMap<String, CurioStacks1144> out = new TreeMap<>();
                worn.getCurios().forEach((identifier, stacks) -> out.put(identifier, new CurioStacks1144(stacks.getStacks())));
                return out;
            }

            @Override
            public CurioStacks1144 getStackHandler(String identifier) {
                var stacks = worn.getCurios().get(identifier);
                return stacks == null ? new CurioStacks1144() : new CurioStacks1144(stacks.getStacks());
            }

            @Override
            public ItemStack getStackInSlot(String identifier, int index) {
                CurioStacks1144 stacks = getStackHandler(identifier);
                return index >= 0 && index < stacks.getSlots() ? stacks.getStackInSlot(index) : ItemStack.EMPTY;
            }

            @Override
            public void setStackInSlot(String identifier, int index, ItemStack stack) {
                CurioStacks1144 stacks = getStackHandler(identifier);
                if (index >= 0 && index < stacks.getSlots()) stacks.setStackInSlot(index, stack);
            }

            @Override
            public int getSlots() {
                return getCurioMap().values().stream().mapToInt(CurioStacks1144::getSlots).sum();
            }

            @Override
            public LivingEntity getWearer() {
                return wearer;
            }
        };
    }
}
