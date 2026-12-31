package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod of 1.20.1 or before is told 64 by what has no limit of its own; the game's containers keep their 99. */
class StackLimits1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static SimpleContainer limited(int limit) {
        return new SimpleContainer(1) {
            @Override
            public int getMaxStackSize() {
                return limit;
            }
        };
    }

    @Test
    void theGamesOwn() {
        SimpleContainer container = new SimpleContainer(1);
        assertEquals(99, container.getMaxStackSize(), "what 1.21.1 answers itself");
        assertEquals(64, StackLimits1201.ofContainer(container));
        assertEquals(64, StackLimits1201.ofSlot(new Slot(container, 0, 0, 0)));
        ItemStackHandler handler = new ItemStackHandler(1);
        assertEquals(99, handler.getSlotLimit(0), "what NeoForge answers itself");
        assertEquals(64, StackLimits1201.ofHandler(handler, 0));
        assertEquals(64, StackLimits1201.ofSlot(new SlotItemHandler(handler, 0, 0, 0)));
        assertEquals(64, StackLimits1201.ofHandler(new InvWrapper(container), 0));
    }

    @Test
    void aLimitSomebodyWrote() {
        for (int limit : new int[] {1, 16, 99, 1024}) {
            assertEquals(limit, StackLimits1201.ofContainer(limited(limit)));
            assertEquals(limit, StackLimits1201.ofSlot(new Slot(limited(limit), 0, 0, 0)));
            assertEquals(limit, StackLimits1201.ofHandler(new InvWrapper(limited(limit)), 0));
            Slot own = new Slot(new SimpleContainer(1), 0, 0, 0) {
                @Override
                public int getMaxStackSize() {
                    return limit;
                }
            };
            assertEquals(limit, StackLimits1201.ofSlot(own));
        }
    }

    @Test
    void aSlotAskedForAStack() {
        Slot slot = new Slot(new SimpleContainer(1), 0, 0, 0);
        assertEquals(64, StackLimits1201.ofSlot(slot, new ItemStack(Items.STONE)));
        assertEquals(16, StackLimits1201.ofSlot(slot, new ItemStack(Items.ENDER_PEARL)));
        assertEquals(1, slot.getMaxStackSize(ItemStack.EMPTY), "what 1.21.1 answers itself");
        assertEquals(64, StackLimits1201.ofSlot(slot, ItemStack.EMPTY), "an empty stack stacked to 64");
        assertEquals(16, StackLimits1201.ofSlot(new Slot(limited(16), 0, 0, 0), ItemStack.EMPTY));
        ItemStack many = new ItemStack(Items.STONE);
        many.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 99);
        assertEquals(99, slot.getMaxStackSize(many));
        assertEquals(64, StackLimits1201.ofSlot(slot, many));
        Slot own = new Slot(new SimpleContainer(1), 0, 0, 0) {
            @Override
            public int getMaxStackSize(ItemStack stack) {
                return 1;
            }
        };
        assertEquals(1, StackLimits1201.ofSlot(own, ItemStack.EMPTY), "the mod's own answer");
    }

    @Test
    void aSuperCallsAnswer() {
        assertEquals(64, StackLimits1201.above(99));
        assertEquals(1, StackLimits1201.above(1));
        assertEquals(64, StackLimits1201.containerDefault(null));
        assertEquals(64, StackLimits1201.handlerDefault(null, 0));
    }

    /** {@code VertexConsumer.color(float, float, float, float)} of 1.20.1 cut the fraction off as well: the beam is drawn in the same colour. */
    @Test
    void aBeaconBeamsColourIsCutAsTheGameDrewIt() {
        assertEquals(0xFF7F3F00, RemovedCalls1201.beamColor(new float[] {0.5F, 0.25F, 0.0F}));
        assertEquals(0xFFFF7F00, RemovedCalls1201.beaconColorInt(new float[] {1.0F, 0.4999F, 0.003F}));
    }
}
