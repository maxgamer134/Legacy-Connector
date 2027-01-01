package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** The hooks 1.12.2 coremods put where a changed slot is noticed: Container.detectAndSendChanges and InventoryPlayer.setInventorySlotContents. */
public class ChangedSlotHook1122Test {
    static final List<String> HEARD = new ArrayList<>();
    static Container last;

    /** The shape coremods use: the container, the slot, the stack before, the stack now. */
    public static void changed(Container container, int slot, ItemStack before, ItemStack now) {
        last = container;
        HEARD.add(slot + ": " + before.getCount() + " -> " + now.getCount());
    }

    public static void set(InventoryPlayer inventory, int slot, ItemStack stack) {
        HEARD.add("set " + slot + ": " + stack.getCount());
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static void with(CoremodSites.Site site, String method, String desc, Class<?>[] offered, Runnable run) throws Exception {
        with(ChangedSlotHook1122Test.class, site, method, desc, offered, null, run);
    }

    /** Runs with the hook of {@code mod} bound to the site, as a jar's coremod would be, and takes it away again. */
    @SuppressWarnings("unchecked")
    static void with(Class<?> mod, CoremodSites.Site site, String method, String desc, Class<?>[] offered, Class<?> result, Runnable run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        var previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.12.2", "test", mod.getName(), null, null, meta);
        rec.mainClass = mod;
        Class<?> listedType = Class.forName(CoremodSites.class.getName() + "$Listed");
        var make = listedType.getDeclaredConstructors()[0];
        make.setAccessible(true);
        Object listed = make.newInstance("x#head", mod.getName().replace('.', '/'), method, desc, "");
        var bind = CoremodSites.class.getDeclaredMethod("bind", listedType, Class[].class, boolean.class, Class.class, String.class);
        bind.setAccessible(true);
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(list, any, hooks)) f.setAccessible(true);
        try {
            mods.clear();
            mods.add(rec);
            Object bound = bind.invoke(null, listed, offered, false, result, null);
            Object array = java.lang.reflect.Array.newInstance(bound.getClass(), 1);
            java.lang.reflect.Array.set(array, 0, bound);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, array);
            HEARD.clear();
            run.run();
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, false);
            hooks.set(site, null);
            mods.clear();
            mods.addAll(previous);
        }
    }

    @Test
    void aChangedSlotIsHeardOnce() throws Exception {
        var inventory = new InventoryBasic("test", false, 2);
        var container = new Container() {
            {
                addSlotToContainer(new Slot(inventory, 0, 0, 0));
                addSlotToContainer(new Slot(inventory, 1, 0, 0));
            }

            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        with(CoremodSitesGame1122b.CONTAINER_CHANGE, "changed", "(Lnet/minecraft/inventory/Container;ILnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;)V",
                new Class<?>[] {Container.class, int.class, ItemStack.class, ItemStack.class}, () -> {
                    container.detectAndSendChanges();
                    assertEquals(List.of(), HEARD);
                    var item = new Item();
                    inventory.setInventorySlotContents(1, new ItemStack(item, 2));
                    container.detectAndSendChanges();
                    container.detectAndSendChanges();
                    inventory.setInventorySlotContents(1, new ItemStack(item, 5));
                    container.detectAndSendChanges();
                    inventory.setInventorySlotContents(1, ItemStack.EMPTY);
                    container.detectAndSendChanges();
                    assertEquals(List.of("1: 0 -> 2", "1: 2 -> 5", "1: 5 -> 0"), HEARD);
                    assertSame(container, last);
                });
        inventory.setInventorySlotContents(0, new ItemStack(new Item(), 1));
        container.detectAndSendChanges();
        assertEquals(3, HEARD.size());
    }

    /** The other place takes a hook of the shape coremods use there; the modern inventory calls it. */
    @Test
    void aSetSlotIsOffered() throws Exception {
        with(CoremodSitesGame1122b.PLAYER_SLOT_SET, "set", "(Lnet/minecraft/entity/player/InventoryPlayer;ILnet/minecraft/item/ItemStack;)V",
                new Class<?>[] {InventoryPlayer.class, int.class, ItemStack.class}, () -> {
                    CoremodSitesGame1122b.PLAYER_SLOT_SET.fire(null, 4, new ItemStack(new Item(), 3));
                    assertEquals(List.of("set 4: 3"), HEARD);
                });
    }
}
