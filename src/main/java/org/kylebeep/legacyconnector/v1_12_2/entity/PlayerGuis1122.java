package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.IMerchant;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The vanilla GUIs 1.12.2 players open directly (not through FML's IGuiHandler): {@code displayGUIChest} on an inventory, {@code displayGui}
 * on an interaction object (crafting table, anvil, enchanting table by GUI id) and {@code displayVillagerTradeGui} on a merchant, as the
 * matching modern menus. Server side only, as in 1.12 (the client opened them when the server told it to).
 */
public final class PlayerGuis1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Gui");
    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private PlayerGuis1122() {}

    /** The modern container behind a legacy inventory (the viewed one, or a modern view of a mod's own inventory). */
    private static net.minecraft.world.Container modernContainer(IInventory inv) {
        if (inv instanceof org.kylebeep.legacyconnector.v1_12_2.gui.ModernInventory1122 m) return m.mcc$modern();
        return org.kylebeep.legacyconnector.v1_12_2.gui.LegacyInventory1122.of(inv);
    }

    private static ServerPlayer server(EntityPlayer player) {
        return player != null && player.mcc$entity instanceof ServerPlayer sp ? sp : null;
    }

    /** The inventory's display name as a modern title (its name, translated unless custom, when it gives none). */
    static Component displayName(IInventory inventory) {
        try {
            var shown = inventory.getDisplayName();
            if (shown != null) return shown.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").debug("getDisplayName of {} failed: {}", inventory.getClass().getName(), e.toString());
        }
        return title(inventory.getName(), inventory.hasCustomName());
    }

    private static Component title(String name, boolean custom) {
        if (name == null) return Component.empty();
        return custom ? Component.literal(name) : Component.translatable(name);
    }

    /** {@code EntityPlayer.displayGUIChest}: the window over the inventory ({@link Windows1122}), unless it is locked for the player. */
    public static void displayGUIChest(EntityPlayer player, IInventory inventory) {
        ServerPlayer sp = server(player);
        if (sp == null || inventory == null || Windows1122.refused(sp, player, inventory)) return;
        // the window that was open closes first, also when the new one turns out to be locked
        if (sp.containerMenu != sp.inventoryMenu) sp.closeContainer();
        if (Windows1122.locked(sp, player, inventory)) return;
        if (inventory instanceof IInteractionObject io) {
            displayGui(player, io);
            return;
        }
        openInventory(sp, player, inventory, "minecraft:container");
    }

    private static void openInventory(ServerPlayer sp, EntityPlayer player, IInventory inventory, String id) {
        // the game's own chest, furnace, hopper: its own window (it rolls its loot and gives its experience itself)
        if (inventory instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity tile
                && tile.mcc$host instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity own) {
            sp.openMenu(own);
            return;
        }
        Windows1122.loot(player, inventory);
        if (org.kylebeep.legacyconnector.v1_12_2.gui.OwnWindow1122.open(sp, player, inventory, id, displayName(inventory))) return;
        net.minecraft.world.Container modern = Windows1122.gameChests(inventory, sp);
        if (modern == null) modern = modernContainer(inventory);
        // 1.12's displayGUIChest sent the inventory's getDisplayName (which a tile entity or a mod's inventory may override)
        sp.openMenu(new SimpleMenuProvider(Windows1122.window(id, inventory, modern, player), displayName(inventory)));
    }

    /** A container of {@code size} slots over a smaller one (the extra slots hold nothing and take nothing). */
    static net.minecraft.world.Container padded(net.minecraft.world.Container inner, int size) {
        return new net.minecraft.world.Container() {
            public int getContainerSize() {
                return size;
            }

            public boolean isEmpty() {
                return inner.isEmpty();
            }

            public net.minecraft.world.item.ItemStack getItem(int slot) {
                return slot < inner.getContainerSize() ? inner.getItem(slot) : net.minecraft.world.item.ItemStack.EMPTY;
            }

            public net.minecraft.world.item.ItemStack removeItem(int slot, int amount) {
                return slot < inner.getContainerSize() ? inner.removeItem(slot, amount) : net.minecraft.world.item.ItemStack.EMPTY;
            }

            public net.minecraft.world.item.ItemStack removeItemNoUpdate(int slot) {
                return slot < inner.getContainerSize() ? inner.removeItemNoUpdate(slot) : net.minecraft.world.item.ItemStack.EMPTY;
            }

            public void setItem(int slot, net.minecraft.world.item.ItemStack stack) {
                if (slot < inner.getContainerSize()) inner.setItem(slot, stack);
            }

            public boolean canPlaceItem(int slot, net.minecraft.world.item.ItemStack stack) {
                return slot < inner.getContainerSize() && inner.canPlaceItem(slot, stack);
            }

            public void setChanged() {
                inner.setChanged();
            }

            public boolean stillValid(net.minecraft.world.entity.player.Player player) {
                return inner.stillValid(player);
            }

            public void startOpen(net.minecraft.world.entity.player.Player player) {
                inner.startOpen(player);
            }

            public void stopOpen(net.minecraft.world.entity.player.Player player) {
                inner.stopOpen(player);
            }

            public void clearContent() {
                inner.clearContent();
            }
        };
    }

    /**
     * {@code EntityPlayer.displayGui}: the vanilla GUI its id names. The workbench, anvil and enchanting table become their modern menus
     * (valid wherever the player is, as a portable crafting table's interface was); an inventory gets its window by the id ({@link Windows1122}), other
     * objects are logged.
     */
    public static void displayGui(EntityPlayer player, IInteractionObject object) {
        ServerPlayer sp = server(player);
        if (sp == null || object == null || Windows1122.refused(sp, player, object)) return;
        String id = object.getGuiID() == null ? "" : object.getGuiID();
        Component title = object.getDisplayName() != null ? object.getDisplayName().mcc$modern() : title(object.getName(), object.hasCustomName());
        // The vanilla menus run their crafting, repair and enchanting, and hand the grid back when closed, only through a real level access
        // (ContainerLevelAccess.NULL never runs them: results never showed and the grid's items were lost on close). Their own validity check
        // wants the vanilla block at the position, so a mod's table (its own block, legacy ContainerWorkbench subclass) is checked as 1.12 did:
        // by the legacy container's canInteractWith.
        var at = interactionPos(object, sp);
        legacyconnector.v1_12_2.net.minecraft.inventory.Container[] own = {null};
        net.minecraft.world.inventory.MenuConstructor menu = switch (id) {
            case "minecraft:crafting_table", "minecraft:anvil", "minecraft:enchanting_table" -> {
                var access = ContainerLevelAccess.create(sp.level(), at);
                var validity = own[0] = legacyContainer(object, player);
                EntityPlayer legacyPlayer = player;
                yield switch (id) {
                    case "minecraft:crafting_table" -> (w, inv, p) -> new net.minecraft.world.inventory.CraftingMenu(w, inv, access) {
                        @Override
                        public boolean stillValid(net.minecraft.world.entity.player.Player who) {
                            return stillValidLegacy(validity, legacyPlayer);
                        }
                    };
                    case "minecraft:anvil" -> (w, inv, p) -> new net.minecraft.world.inventory.AnvilMenu(w, inv, access) {
                        @Override
                        public boolean stillValid(net.minecraft.world.entity.player.Player who) {
                            return stillValidLegacy(validity, legacyPlayer);
                        }
                    };
                    default -> (w, inv, p) -> new net.minecraft.world.inventory.EnchantmentMenu(w, inv, access) {
                        @Override
                        public boolean stillValid(net.minecraft.world.entity.player.Player who) {
                            return stillValidLegacy(validity, legacyPlayer);
                        }
                    };
                };
            }
            case "minecraft:beacon" -> object instanceof IInventory beacon ? beaconMenu(sp, player, object, beacon, at) : null;
            default -> null;
        };
        rollLoot(object, player);
        if (menu != null) {
            net.minecraft.world.MenuProvider provider = new SimpleMenuProvider(menu, title);
            // a mod's own slots in 1.12.2's enchanting container are there for a portable table as for the placed one (#717)
            if (id.equals("minecraft:enchanting_table")) {
                provider = org.kylebeep.legacyconnector.v1_12_2.gui.EnchantingTable1122.provider(provider, sp.level(), at, own[0]);
            }
            sp.openMenu(provider);
            return;
        }
        if (object instanceof IInventory inventory && !id.equals("minecraft:beacon")) {
            openInventory(sp, player, inventory, id);
            return;
        }
        if (WARNED.add(id)) LOG.warn("displayGui with the GUI id {} ({}) has no modern counterpart; mods open their own GUIs with openGui", id,
                object.getClass().getName());
    }

    /** The beacon's screen: the game's own for one of its beacons; over the three fields of the inventory (level, effects) for a mod's. */
    private static net.minecraft.world.inventory.MenuConstructor beaconMenu(ServerPlayer sp, EntityPlayer player, IInteractionObject object, IInventory beacon,
            net.minecraft.core.BlockPos at) {
        if (object instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity tile
                && tile.mcc$host instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity own) {
            return own;
        }
        var access = ContainerLevelAccess.create(sp.level(), at);
        return (window, inventory, who) -> new OwnBeacon(window, inventory, beacon, player, access);
    }

    /** The beacon window over a mod's beacon. The payment lies in the beacon's own slot, where a pipe may have put it; closing the window drops it, as in 1.12.2. */
    static final class OwnBeacon extends net.minecraft.world.inventory.BeaconMenu {
        private final IInventory beacon;
        private final EntityPlayer player;
        private final BeaconFields fields;
        private final net.minecraft.world.inventory.Slot payment;

        OwnBeacon(int window, net.minecraft.world.entity.player.Inventory inventory, IInventory beacon, EntityPlayer player, ContainerLevelAccess access) {
            this(window, inventory, beacon, player, access, new BeaconFields(beacon));
        }

        private OwnBeacon(int window, net.minecraft.world.entity.player.Inventory inventory, IInventory beacon, EntityPlayer player, ContainerLevelAccess access,
                BeaconFields fields) {
            super(window, inventory, fields, access);
            this.beacon = beacon;
            this.player = player;
            this.fields = fields;
            var given = slots.get(0);
            this.payment = new net.minecraft.world.inventory.Slot(modernContainer(beacon), 0, given.x, given.y) {
                @Override
                public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
                    var legacy = Stacks1122.fromModern(stack);
                    return !legacy.isEmpty() && legacy.getItem().isBeaconPayment(legacy);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            };
            payment.index = given.index;
            slots.set(0, payment);
        }

        @Override
        public boolean stillValid(net.minecraft.world.entity.player.Player viewer) {
            return beacon.isUsableByPlayer(player);
        }

        @Override
        public boolean hasPayment() {
            return payment.hasItem();
        }

        @Override
        public void updateEffects(java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> primary,
                java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> secondary) {
            if (!payment.hasItem()) return;
            payment.remove(1);
            fields.set(1, encodeEffect(primary.orElse(null)));
            fields.set(2, encodeEffect(secondary.orElse(null)));
        }

        @Override
        public void removed(net.minecraft.world.entity.player.Player viewer) {
            super.removed(viewer);
            if (viewer.level().isClientSide) return;
            var left = payment.remove(payment.getMaxStackSize());
            if (!left.isEmpty()) viewer.drop(left, false);
        }
    }

    /** A 1.12.2 beacon's fields as the modern menu's: 0 the level, 1 and 2 the effects, which the two games number differently. */
    record BeaconFields(IInventory beacon) implements net.minecraft.world.inventory.ContainerData {
        @Override
        public int get(int index) {
            int value = beacon.getField(index);
            if (index == 0) return value;
            var potion = legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionById(value);
            return net.minecraft.world.inventory.BeaconMenu.encodeEffect(potion == null ? null : potion.mcc$modern());
        }

        @Override
        public void set(int index, int value) {
            if (index != 0) {
                var effect = net.minecraft.world.inventory.BeaconMenu.decodeEffect(value);
                var potion = effect == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.legacyPotion(effect);
                value = potion == null ? 0 : legacyconnector.v1_12_2.net.minecraft.potion.Potion.getIdFromPotion(potion);
            }
            beacon.setField(index, value);
            beacon.markDirty();
        }

        @Override
        public int getCount() {
            return 3;
        }
    }

    /** The original's createContainer rolled the loot for the player who opens it; the first look into a slot has no player. */
    static void rollLoot(IInteractionObject object, EntityPlayer player) {
        if (object instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartContainer cart) cart.addLoot(player);
        else if (object instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityLockableLoot tile) tile.fillWithLoot(player);
    }

    /** Where an interaction object is (a tile entity's position; a block's interface object keeps it private: the player's position). */
    private static net.minecraft.core.BlockPos interactionPos(IInteractionObject object, ServerPlayer sp) {
        if (object instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te && te.getPos() != null) return te.getPos().mcc$modern();
        return sp.blockPosition();
    }

    /** The legacy container the object would have opened in 1.12, kept for its {@code canInteractWith}; null when it cannot be made. */
    private static legacyconnector.v1_12_2.net.minecraft.inventory.Container legacyContainer(IInteractionObject object, EntityPlayer player) {
        try {
            return object.createContainer(EntityPlayer.mcc$get$inventory(player), player);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("The container of {} could not be made for its validity check: {}", object.getClass().getName(), e.toString());
            return null;
        }
    }

    private static boolean stillValidLegacy(legacyconnector.v1_12_2.net.minecraft.inventory.Container container, EntityPlayer player) {
        if (container == null) return true;
        try {
            return container.canInteractWith(player);
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /**
     * {@code EntityPlayer.displayVillagerTradeGui}: the modern trading screen. A modern villager trades as itself; any other merchant
     * through {@link Merchant} over its legacy trade list.
     */
    public static void displayVillagerTradeGui(EntityPlayer player, IMerchant merchant) {
        ServerPlayer sp = server(player);
        if (sp == null || merchant == null) return;
        Component title = merchant.getDisplayName() == null ? Component.empty() : merchant.getDisplayName().mcc$modern();
        if (merchant instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity e && e.mcc$entity instanceof net.minecraft.world.entity.npc.AbstractVillager v
                && !(e.mcc$entity instanceof Host1122)) {
            v.setTradingPlayer(sp);
            v.openTradingScreen(sp, title, v instanceof net.minecraft.world.entity.npc.Villager villager ? villager.getVillagerData().getLevel() : 1);
            return;
        }
        Merchant modern = new Merchant(merchant, sp);
        merchant.setCustomer(player);
        modern.openTradingScreen(sp, title, 1);
    }

    /** A modern merchant over a legacy one: its offers are the legacy trade list's, a completed trade is the legacy {@code useRecipe}. */
    public static final class Merchant implements net.minecraft.world.item.trading.Merchant {
        private final IMerchant legacy;
        private net.minecraft.world.entity.player.Player trading;
        private net.minecraft.world.item.trading.MerchantOffers offers;
        private final java.util.List<legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipe> recipes = new java.util.ArrayList<>();

        public Merchant(IMerchant legacy, net.minecraft.world.entity.player.Player player) {
            this.legacy = legacy;
            this.trading = player;
        }

        /** The mod's trader. */
        public IMerchant legacy() {
            return legacy;
        }

        @Override
        public void setTradingPlayer(net.minecraft.world.entity.player.Player player) {
            this.trading = player;
            legacy.setCustomer(player == null ? null : EntityBridge1122.wrap(player) instanceof EntityPlayer p ? p : null);
        }

        @Override
        public net.minecraft.world.entity.player.Player getTradingPlayer() {
            return trading;
        }

        @Override
        public net.minecraft.world.item.trading.MerchantOffers getOffers() {
            if (offers == null) {
                offers = new net.minecraft.world.item.trading.MerchantOffers();
                recipes.clear();
                var list = legacy.getRecipes(trading == null ? null : EntityBridge1122.wrap(trading) instanceof EntityPlayer p ? p : null);
                if (list != null) {
                    for (var r : list) {
                        var offer = r.mcc$toModern();
                        if (offer == null) continue;
                        offers.add(offer);
                        recipes.add(r);
                    }
                }
            }
            return offers;
        }

        @Override
        public void overrideOffers(net.minecraft.world.item.trading.MerchantOffers offers) {
            this.offers = offers;
        }

        @Override
        public void notifyTrade(net.minecraft.world.item.trading.MerchantOffer offer) {
            offer.increaseUses();
            int i = offers == null ? -1 : offers.indexOf(offer);
            if (i >= 0 && i < recipes.size()) legacy.useRecipe(recipes.get(i));
        }

        @Override
        public void notifyTradeUpdated(net.minecraft.world.item.ItemStack stack) {
            legacy.verifySellingItem(Stacks1122.fromModern(stack));
        }

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {
        }

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public net.minecraft.sounds.SoundEvent getNotifyTradeSound() {
            return net.minecraft.sounds.SoundEvents.VILLAGER_YES;
        }

        @Override
        public boolean isClientSide() {
            return trading != null && trading.level().isClientSide();
        }
    }
}
