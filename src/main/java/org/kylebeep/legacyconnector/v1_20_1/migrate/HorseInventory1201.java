package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.kylebeep.legacyconnector.v1_20_1.LegacyHorseSlots1201;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * {@code AbstractHorse.inventory} as mods up to 1.20.1 know it: the saddle in slot 0, the armour in slot 1, the chest from slot 2. In 1.21.1 the armour is
 * the body slot and the chest begins at slot 1, so a mod's horse that puts its armour into slot 1 fails (or overwrites the first chest slot) and one that
 * saves its chest from slot 2 loses an item. Mods read and write the field through this class and get a view with the old slots.
 */
public final class HorseInventory1201 {
    /** The number of the armour's slot in {@code getSlot}, up to 1.20.1. */
    public static final int ARMOUR_SLOT = 401;

    private HorseInventory1201() {}

    /** 1.20.1's {@code AbstractHorse.getSlot(401)}: takes nothing or what the horse calls armour; none for a horse that wears none. */
    public static SlotAccess armourSlot(AbstractHorse horse) {
        if (!horse.canUseSlot(EquipmentSlot.BODY)) return SlotAccess.NULL;
        return new SlotAccess() {
            @Override
            public ItemStack get() {
                return inventory(horse).getItem(1);
            }

            @Override
            public boolean set(ItemStack stack) {
                if (!stack.isEmpty() && !horse.isBodyArmorItem(stack)) return false;
                inventory(horse).setItem(1, stack);
                ((LegacyHorseSlots1201) horse).lc$updateContainerEquipment();
                return true;
            }
        };
    }

    public static SimpleContainer inventory(AbstractHorse horse) {
        return ((LegacyHorseSlots1201) horse).lc$legacyInventory();
    }

    /** The mod's {@code createInventory} made a new inventory with the old slots. */
    public static void setInventory(AbstractHorse horse, SimpleContainer inventory) {
        LegacyHorseSlots1201 slots = (LegacyHorseSlots1201) horse;
        if (inventory == null || inventory instanceof View) {
            slots.lc$setModernInventory(inventory == null ? null : ((View) inventory).modern);
            return;
        }
        SimpleContainer modern = new SimpleContainer(Math.max(1, inventory.getContainerSize() - 1));
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            if (i == 1) horse.setBodyArmorItem(stack);
            else modern.setItem(i == 0 ? 0 : i - 1, stack);
        }
        slots.lc$setModernInventory(modern);
    }

    public static int inventorySize(AbstractHorse horse) {
        return ((LegacyHorseSlots1201) horse).lc$legacyInventorySize();
    }

    /** A new view of a horse's inventory. */
    public static SimpleContainer view(AbstractHorse horse, SimpleContainer modern) {
        return new View(horse, modern);
    }

    public static boolean isViewOf(SimpleContainer view, SimpleContainer modern) {
        return view instanceof View v && v.modern == modern;
    }

    /** {@code getClass()} where a mod compares it with {@code SimpleContainer.class}: a horse's inventory was exactly that. */
    public static Class<?> classOf(Object o) {
        return o instanceof View ? SimpleContainer.class : o.getClass();
    }

    /** The game's own inventory behind a view, for its menu and its check whether the inventory is still the horse's. */
    public static Container modern(Container container) {
        return container instanceof View v ? v.modern : container;
    }

    /**
     * Up to 1.20.1 new armour changed the inventory, which told the horse ({@code containerChanged}). A mod's horse that adds the armour's protection itself
     * would have it twice, as 1.21.1's armour adds it too: its own stays.
     */
    public static void onArmour(LivingEquipmentChangeEvent event) {
        if (event.getSlot() != EquipmentSlot.BODY || !(event.getEntity() instanceof AbstractHorse horse) || LoadGuard1201.hostedModOf(horse.getClass()) == null) return;
        SimpleContainer modern = ((LegacyHorseSlots1201) horse).lc$modernInventory();
        MinecraftServer server = horse.getServer();
        if (modern == null || server == null) return;
        horse.containerChanged(modern);
        server.tell(new TickTask(server.getTickCount(), () -> dropSecondBonus(horse)));
    }

    private static void dropSecondBonus(AbstractHorse horse) {
        AttributeInstance armour = horse.getAttribute(Attributes.ARMOR);
        if (armour == null) return;
        List<AttributeModifier> native_ = new ArrayList<>();
        horse.getBodyArmorItem().forEachModifier(EquipmentSlot.BODY, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ARMOR)) native_.add(modifier);
        });
        for (AttributeModifier modifier : native_) {
            for (AttributeModifier other : armour.getModifiers()) {
                if (other.id().equals(modifier.id()) || other.operation() != modifier.operation() || other.amount() != modifier.amount()) continue;
                armour.removeModifier(modifier.id());
                break;
            }
        }
    }

    private static final class View extends SimpleContainer {
        private final AbstractHorse horse;
        private final SimpleContainer modern;

        View(AbstractHorse horse, SimpleContainer modern) {
            super(modern.getContainerSize() + 1);
            this.horse = horse;
            this.modern = modern;
        }

        private static int slot(int index) {
            return index <= 0 ? index : index - 1;
        }

        @Override
        public ItemStack getItem(int index) {
            return index == 1 ? horse.getBodyArmorItem() : modern.getItem(slot(index));
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (index != 1) {
                modern.setItem(slot(index), stack);
                return;
            }
            horse.setBodyArmorItem(stack);
            modern.setChanged();
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            if (index != 1) return modern.removeItem(slot(index), count);
            ItemStack armour = horse.getBodyArmorItem();
            if (armour.isEmpty() || count <= 0) return ItemStack.EMPTY;
            ItemStack left = armour.copy();
            ItemStack taken = left.split(count);
            setItem(1, left);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            if (index != 1) return modern.removeItemNoUpdate(slot(index));
            ItemStack armour = horse.getBodyArmorItem();
            horse.setBodyArmorItem(ItemStack.EMPTY);
            return armour;
        }

        @Override
        public NonNullList<ItemStack> getItems() {
            NonNullList<ItemStack> items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
            for (int i = 0; i < items.size(); i++) items.set(i, getItem(i));
            return items;
        }

        @Override
        public List<ItemStack> removeAllItems() {
            List<ItemStack> items = new ArrayList<>(getItems());
            items.removeIf(ItemStack::isEmpty);
            clearContent();
            return items;
        }

        @Override
        public boolean canAddItem(ItemStack stack) {
            for (ItemStack item : getItems()) {
                if (item.isEmpty() || ItemStack.isSameItemSameComponents(item, stack) && item.getCount() < item.getMaxStackSize()) return true;
            }
            return false;
        }

        @Override
        public boolean isEmpty() {
            return modern.isEmpty() && horse.getBodyArmorItem().isEmpty();
        }

        @Override
        public void clearContent() {
            horse.setBodyArmorItem(ItemStack.EMPTY);
            modern.clearContent();
        }

        @Override
        public void fillStackedContents(StackedContents contents) {
            for (ItemStack item : getItems()) contents.accountStack(item);
        }

        @Override
        public void setChanged() {
            modern.setChanged();
        }

        @Override
        public void addListener(ContainerListener listener) {
            modern.addListener(listener);
        }

        @Override
        public void removeListener(ContainerListener listener) {
            modern.removeListener(listener);
        }
    }
}
