package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.ICrafting;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** The slots of a machine and the player's, where Forestry 4 had them. */
public final class MachineContainer extends Container {
    static final int SOCKET = 0, LOCK = 1;

    final MachineTile machine;
    private int[] sent;
    /** The lower halves of numbers on their way: a window's number has 16 bits. */
    private final int[] low = new int[8];

    private static final class MachineSlot extends Slot {
        private final MachineTile machine;

        MachineSlot(MachineTile machine, int index, int x, int y) {
            super(machine, index, x, y);
            this.machine = machine;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return machine.takes(getSlotIndex(), stack);
        }
    }

    MachineContainer(InventoryPlayer player, MachineTile machine) {
        this.machine = machine;
        if (machine instanceof RainTankTile) {
            addSlotToContainer(new MachineSlot(machine, RainCore.IN, 116, 19));
            addSlotToContainer(new MachineSlot(machine, RainCore.OUT, 116, 55));
        } else if (machine instanceof GeneratorTile) {
            addSlotToContainer(new MachineSlot(machine, 0, 22, 38));
        } else {
            addSlotToContainer(new MachineSlot(machine, 0, 84, 53));
        }
        for (int row = 0; row < 3; row++) for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(player, i + row * 9 + 9, 8 + i * 18, 84 + row * 18));
        for (int i = 0; i < 9; i++) addSlotToContainer(new Slot(player, i, 8 + i * 18, 142));
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return machine.isUseableByPlayer(player) && machine.access.allowsViewing(player);
    }

    /** Who may only look into it moves nothing, in the own inventory neither. */
    @Override
    public ItemStack slotClick(int slot, int button, int mode, EntityPlayer player) {
        return machine.access.allowsAlteration(player) ? super.slotClick(slot, button, mode, player) : null;
    }

    /** The engine's socket is no slot: the window sends a click on it as a button, and so one on the lock. */
    @Override
    public boolean enchantItem(EntityPlayer player, int button) {
        if (button == LOCK) {
            machine.switchAccess(player);
            return true;
        }
        if (button != SOCKET || !(machine instanceof ElectricalEngineTile engine)) return false;
        engine.socket(player);
        detectAndSendChanges();
        return true;
    }

    @Override
    public void addCraftingToCrafters(ICrafting crafter) {
        super.addCraftingToCrafters(crafter);
        sent = null;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        int[] now = machine.shown();
        for (int i = 0; i < now.length; i++) {
            if (sent != null && sent[i] == now[i]) continue;
            for (Object crafter : crafters) {
                ((ICrafting) crafter).sendProgressBarUpdate(this, i * 2, now[i] & 0xFFFF);
                ((ICrafting) crafter).sendProgressBarUpdate(this, i * 2 + 1, now[i] >>> 16);
            }
        }
        sent = now;
    }

    @Override
    public void updateProgressBar(int id, int value) {
        if (id < 0 || id >= low.length * 2) return;
        if ((id & 1) == 0) low[id / 2] = value & 0xFFFF;
        else machine.show(id / 2, value << 16 | low[id / 2]);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!machine.access.allowsAlteration(player)) return null;
        Slot slot = (Slot) inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return null;
        ItemStack stack = slot.getStack(), before = stack.copy();
        int own = inventorySlots.size() - 36;
        if (index < own) {
            if (!mergeItemStack(stack, own, own + 36, true)) return null;
        } else {
            boolean moved = false;
            for (int i = 0; i < own && !moved; i++) moved = ((Slot) inventorySlots.get(i)).isItemValid(stack) && mergeItemStack(stack, i, i + 1, false);
            if (!moved) moved = index < own + 27 ? mergeItemStack(stack, own + 27, own + 36, false) : mergeItemStack(stack, own, own + 27, false);
            if (!moved) return null;
        }
        if (Containers.size(stack) == 0) slot.putStack(null);
        else slot.onSlotChanged();
        if (Containers.size(stack) == Containers.size(before)) return null;
        slot.onPickupFromSlot(player, stack);
        return before;
    }
}
