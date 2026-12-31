package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesClicks;

/** Coremods that keep a slot locked put their question at the start of Container.slotClick and of EntityPlayer.dropItem(boolean). */
public class LockedSlotHooksTest {
    static final List<String> asked = new ArrayList<>();

    public static boolean locked(Object container, Object slot) {
        asked.add("click " + slot);
        return (int) slot == 36;
    }

    public static boolean kept(Object all) {
        asked.add("drop " + all);
        return true;
    }

    private static final class Real extends Player {
        Real() throws ReflectiveOperationException {
            super(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 7), "Somebody"));
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    private static final class Box extends Container {
        void add(Slot slot) {
            addSlotToContainer(slot);
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    /** Puts a hook at a place as if the loader had listed it there. */
    private static void hook(CoremodSites.Site site, String name, int... values) throws ReflectiveOperationException {
        MethodHandle handle = null;
        if (name != null) {
            var type = MethodType.methodType(boolean.class, java.util.Collections.nCopies(values.length, Object.class));
            handle = MethodHandles.lookup().findStatic(LockedSlotHooksTest.class, name, type).asSpreader(Object[].class, values.length)
                    .asType(MethodType.methodType(Object.class, Object[].class));
        }
        Class<?> bound = Class.forName(CoremodSites.class.getName() + "$Bound");
        var make = bound.getDeclaredConstructors()[0];
        make.setAccessible(true);
        Object hooks = java.lang.reflect.Array.newInstance(bound, name == null ? 0 : 1);
        if (name != null) java.lang.reflect.Array.set(hooks, 0, make.newInstance(name, handle, values, new Class<?>[values.length], new Object[values.length], false, null, null, ""));
        var listed = CoremodSites.Site.class.getDeclaredField("listed");
        listed.setAccessible(true);
        @SuppressWarnings("unchecked") var list = (List<Object>) listed.get(site);
        list.clear();
        if (name != null) list.add(new CoremodSites.Listed("test", "test", name, "", ""));
        Allocated.set(site, CoremodSites.Site.class, "any", name != null);
        Allocated.set(site, CoremodSites.Site.class, "hooks", name == null ? null : hooks);
    }

    @BeforeEach
    void coremod() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        asked.clear();
        hook(CoremodSitesClicks.SLOT_CLICK, "locked", 0, 1);
        hook(CoremodSitesClicks.DROP_HELD, "kept", 1);
    }

    @AfterEach
    void none() throws Exception {
        hook(CoremodSitesClicks.SLOT_CLICK, null);
        hook(CoremodSitesClicks.DROP_HELD, null);
    }

    @Test
    void theGamesOwnInventoryWindow() throws Exception {
        var player = new Real();
        assertTrue(CoremodSitesClicks.clickRefused(player.inventoryMenu, 36, 0, ClickType.PICKUP, player));
        assertFalse(CoremodSitesClicks.clickRefused(player.inventoryMenu, 37, 0, ClickType.PICKUP, player));
        assertEquals(List.of("click 36", "click 37"), asked);
    }

    @Test
    void aContainerWithoutAWindow() throws Exception {
        var modern = new Real();
        var player = (EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
        var box = new Box();
        var inventory = new InventoryBasic("box", false, 37);
        for (int i = 0; i < 37; i++) box.add(new Slot(inventory, i, 0, 0));
        inventory.setInventorySlotContents(36, new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, 5));
        assertTrue(box.slotClick(36, 0, legacyconnector.v1_12_2.net.minecraft.inventory.ClickType.PICKUP, player).isEmpty());
        assertEquals(5, inventory.getStackInSlot(36).getCount());
    }

    @Test
    void theHeldStack() throws Exception {
        var modern = new Real();
        modern.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(Items.STICK, 5));
        assertTrue(CoremodSitesClicks.dropRefused(modern, true));
        var player = (EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
        assertEquals(null, player.dropItem(false));
        assertEquals(5, modern.getInventory().getItem(0).getCount());
        assertEquals(List.of("drop true", "drop false"), asked);
    }
}
