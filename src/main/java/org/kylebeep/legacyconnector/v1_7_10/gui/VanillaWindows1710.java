package org.kylebeep.legacyconnector.v1_7_10.gui;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.SlotFurnace;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge;

/**
 * The game's furnace, brewing, beacon and enchanting windows as 1.7.10's {@code EntityPlayer} opened them: for the game's own tile entity its own menu, for a mod's
 * subclass the same window over the mod's tile entity, with 1.7.10's rules for what goes in.
 */
public final class VanillaWindows1710 {
    private VanillaWindows1710() {}

    private static ServerPlayer server(EntityPlayer player) {
        return player != null && player.mcc$player() instanceof ServerPlayer sp ? sp : null;
    }

    private static Component title(boolean own, String name) {
        return own ? Component.literal(name) : Component.translatable(name);
    }

    public static void furnace(EntityPlayer player, TileEntityFurnace tile) {
        ServerPlayer sp = server(player);
        if (sp == null || tile == null) return;
        if (tile.mcc$host instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity game) org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, game);
        else org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new SimpleMenuProvider((id, inv, p) -> new Furnace(id, inv, tile), title(tile.hasCustomInventoryName(), tile.getInventoryName())));
    }

    public static void brewingStand(EntityPlayer player, TileEntityBrewingStand tile) {
        ServerPlayer sp = server(player);
        if (sp == null || tile == null) return;
        if (tile.mcc$host instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity game) org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, game);
        else org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new SimpleMenuProvider((id, inv, p) -> new Brewing(id, inv, tile), title(tile.hasCustomInventoryName(), tile.getInventoryName())));
    }

    public static void beacon(EntityPlayer player, TileEntityBeacon tile) {
        ServerPlayer sp = server(player);
        if (sp == null || tile == null) return;
        if (tile.mcc$host instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity game) org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, game);
        else org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new SimpleMenuProvider((id, inv, p) -> new Beacon(id, inv, tile), title(tile.hasCustomInventoryName(), tile.getInventoryName())));
    }

    /** Closes at once where no enchanting table of the game stands, as 1.7.10's container did. */
    public static void enchantingTable(EntityPlayer player, int x, int y, int z, String name) {
        ServerPlayer sp = server(player);
        if (sp == null) return;
        ContainerLevelAccess at = ContainerLevelAccess.create(sp.level(), new BlockPos(x, y, z));
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new SimpleMenuProvider((id, inv, p) -> new EnchantmentMenu(id, inv, at), title(name != null, name != null ? name : "container.enchant")));
    }

    /** The furnace window over a mod's tile entity. */
    static final class Furnace extends FurnaceMenu {
        Furnace(int id, Inventory inventory, TileEntityFurnace tile) {
            super(id, inventory, LegacyInventoryContainer.of(tile), new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case 0 -> tile.furnaceBurnTime;
                        case 1 -> tile.currentItemBurnTime;
                        case 2 -> tile.furnaceCookTime;
                        default -> 200;
                    };
                }

                @Override
                public void set(int index, int value) {
                    if (index == 0) tile.furnaceBurnTime = value;
                    else if (index == 1) tile.currentItemBurnTime = value;
                    else if (index == 2) tile.furnaceCookTime = value;
                }

                @Override
                public int getCount() {
                    return 4;
                }
            });
            Slot given = slots.get(RESULT_SLOT);
            Slot result = new Result(inventory.player, given);
            result.index = given.index;
            slots.set(RESULT_SLOT, result);
        }

        @Override
        protected boolean isFuel(net.minecraft.world.item.ItemStack stack) {
            return !stack.isEmpty() && TileEntityFurnace.isItemFuel(ItemStack.mcc$wrap(stack));
        }

        @Override
        protected boolean canSmelt(net.minecraft.world.item.ItemStack stack) {
            return !stack.isEmpty() && FurnaceRecipes.smelting().getSmeltingResult(ItemStack.mcc$wrap(stack)) != null;
        }

        /** The game's result slot pays experience out of its own furnace only; here 1.7.10's slot does it. */
        private static final class Result extends FurnaceResultSlot {
            private final Player player;
            private int taken;

            Result(Player player, Slot given) {
                super(player, given.container, given.getContainerSlot(), given.x, given.y);
                this.player = player;
            }

            @Override
            public net.minecraft.world.item.ItemStack remove(int amount) {
                if (hasItem()) taken += Math.min(amount, getItem().getCount());
                return super.remove(amount);
            }

            @Override
            protected void onQuickCraft(net.minecraft.world.item.ItemStack stack, int amount) {
                taken += amount;
                super.onQuickCraft(stack, amount);
            }

            @Override
            protected void checkTakeAchievements(net.minecraft.world.item.ItemStack stack) {
                int count = taken;
                taken = 0;
                if (EntityBridge.wrap(player) instanceof EntityPlayer who) {
                    SlotFurnace.mcc$experience(World.mcc$wrap(player.level()), who, ItemStack.mcc$wrap(stack), count);
                }
                super.checkTakeAchievements(stack);
            }
        }
    }

    /** The beacon window over a mod's tile entity. The payment lies in the tile entity and stays there when the window closes, as in 1.7.10. */
    static final class Beacon extends BeaconMenu {
        private final TileEntityBeacon tile;
        private final Slot payment;

        Beacon(int id, Inventory inventory, TileEntityBeacon tile) {
            super(id, inventory, new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case 0 -> tile.getLevels();
                        case 1 -> power(tile.getPrimaryEffect());
                        default -> power(tile.getSecondaryEffect());
                    };
                }

                @Override
                public void set(int index, int value) {
                    // the powers come through updateEffects
                }

                @Override
                public int getCount() {
                    return 3;
                }
            }, ContainerLevelAccess.NULL);
            this.tile = tile;
            Slot given = slots.get(0);
            this.payment = new Slot(LegacyInventoryContainer.of(tile), 0, given.x, given.y) {
                @Override
                public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
                    return !stack.isEmpty() && container.canPlaceItem(0, stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            };
            payment.index = given.index;
            slots.set(0, payment);
        }

        private static int power(int id) {
            return encodeEffect(id <= 0 ? null : PotionBridge.effectOrNull(id));
        }

        private static int id(Optional<Holder<MobEffect>> power) {
            return power.map(PotionBridge::idOf).orElse(0);
        }

        @Override
        public void updateEffects(Optional<Holder<MobEffect>> primary, Optional<Holder<MobEffect>> secondary) {
            if (!payment.hasItem()) return;
            payment.remove(1);
            tile.setPrimaryEffect(id(primary));
            tile.setSecondaryEffect(id(secondary));
            tile.markDirty();
        }

        @Override
        public boolean hasPayment() {
            return payment.hasItem();
        }

        @Override
        public boolean stillValid(Player player) {
            return payment.container.stillValid(player);
        }

        @Override
        public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return net.minecraft.world.item.ItemStack.EMPTY;
            net.minecraft.world.item.ItemStack stack = slot.getItem(), before = stack.copy();
            boolean moved;
            if (index == 0) moved = moveItemStackTo(stack, 1, 37, true);
            else if (!payment.hasItem() && payment.mayPlace(stack) && stack.getCount() == 1) moved = moveItemStackTo(stack, 0, 1, false);
            else if (index < 28) moved = moveItemStackTo(stack, 28, 37, false);
            else moved = moveItemStackTo(stack, 1, 28, false);
            if (!moved) return net.minecraft.world.item.ItemStack.EMPTY;
            if (stack.isEmpty()) slot.setByPlayer(net.minecraft.world.item.ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == before.getCount()) return net.minecraft.world.item.ItemStack.EMPTY;
            slot.onTake(player, stack);
            return before;
        }
    }

    /** The brewing window over a mod's tile entity: 1.7.10's stand has no fuel, so the fuel slot stays shut and the gauge full. */
    static final class Brewing extends BrewingStandMenu {
        private static final int INGREDIENT = 3, FUEL = 4;

        Brewing(int id, Inventory inventory, TileEntityBrewingStand tile) {
            super(id, inventory, new FourSlots(LegacyInventoryContainer.of(tile)), new ContainerData() {
                @Override
                public int get(int index) {
                    return index == 0 ? tile.getBrewTime() : 20;
                }

                @Override
                public void set(int index, int value) {
                    if (index == 0) tile.setBrewTime(value);
                }

                @Override
                public int getCount() {
                    return 2;
                }
            });
        }

        /** Called while the menu is built: the mod's tile entity says what its ingredient slot takes, not the game's recipes. */
        @Override
        protected Slot addSlot(Slot slot) {
            int at = slot.getContainerSlot();
            if (!(slot.container instanceof FourSlots) || at != INGREDIENT && at != FUEL) return super.addSlot(slot);
            return super.addSlot(new Slot(slot.container, at, slot.x, slot.y) {
                @Override
                public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
                    return container.canPlaceItem(getContainerSlot(), stack);
                }
            });
        }
    }

    /** A stand's four slots as the modern window's five: the last one, for fuel, is empty and takes nothing. */
    record FourSlots(LegacyInventoryContainer own) implements Container {
        private boolean has(int slot) {
            return slot < own.getContainerSize() && slot < Brewing.FUEL;
        }

        @Override
        public int getContainerSize() {
            return Brewing.FUEL + 1;
        }

        @Override
        public boolean isEmpty() {
            return own.isEmpty();
        }

        @Override
        public net.minecraft.world.item.ItemStack getItem(int slot) {
            return has(slot) ? own.getItem(slot) : net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        public net.minecraft.world.item.ItemStack removeItem(int slot, int amount) {
            return has(slot) ? own.removeItem(slot, amount) : net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        public net.minecraft.world.item.ItemStack removeItemNoUpdate(int slot) {
            return has(slot) ? own.removeItemNoUpdate(slot) : net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        public void setItem(int slot, net.minecraft.world.item.ItemStack stack) {
            if (has(slot)) own.setItem(slot, stack);
        }

        @Override
        public boolean canPlaceItem(int slot, net.minecraft.world.item.ItemStack stack) {
            return has(slot) && !stack.isEmpty() && own.canPlaceItem(slot, stack);
        }

        @Override
        public void setChanged() {
            own.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return own.stillValid(player);
        }

        @Override
        public void clearContent() {
            own.clearContent();
        }
    }
}
