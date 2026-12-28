package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.HeldStackSwap;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * A gun held down (#184): its ammunition is in the tag, whether it is drawn and when it may fire again in a capability that is not saved. After each shot
 * the server sends the slot again, and the item carries the state over in {@code shouldCauseReequipAnimation(old, new, slotChanged)}. Ticks both sides of
 * such a gun as the game does and counts how often the client had to draw it.
 */
class HeldGun1122Test {
    private static final class State implements ICapabilityProvider {
        int active;
        int cooldown;

        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return true;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return (T) this;
        }
    }

    public static final class Gun extends Item {
        @Override
        public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
            return new State();
        }

        @Override
        public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
            if (!slotChanged) {
                state(newStack).active = state(oldStack).active;
                state(newStack).cooldown = state(oldStack).cooldown;
            }
            return slotChanged;
        }
    }

    private static State state(ItemStack stack) {
        return (State) stack.<Object>getCapability(null, null);
    }

    /** One side's player: the hand and the hotbar slot are the same slot. */
    private static final class Player implements LiveStacks1122.Slot {
        net.minecraft.world.item.ItemStack stack;
        int drawn;
        int shots;

        @Override
        public net.minecraft.world.item.ItemStack get() {
            return stack;
        }

        @Override
        public void set(net.minecraft.world.item.ItemStack s) {
            stack = s;
        }

        void tick(boolean trigger) {
            ItemStack held = LiveStacks1122.view(this, "hand", this);
            State s = state(held);
            if (s.active == 1 && s.cooldown <= 0) s.active = 2;
            if (trigger && s.active == 2 && s.cooldown <= 0) {
                s.cooldown += 100;
                shots++;
                held.getTagCompound().setInteger("Clip", held.getTagCompound().getInteger("Clip") - 1);
            }
            ItemStack carried = LiveStacks1122.view(this, LiveStacks1122.InventorySlot.key(0), this);
            s = state(carried);
            s.cooldown = Math.max(0, s.cooldown - 50);
            if (s.active == 0) {
                s.active = 1;
                s.cooldown = 750;
                drawn++;
            }
            Stacks1122.flushViews();
        }
    }

    private static OpenItemRegistry items;
    private static Gun gun;
    private static Legacy1122Item modernGun;

    @BeforeAll
    static void bootstrap() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        gun = new Gun();
        modernGun = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("testmod", "gun"),
                new Legacy1122Item(gun, 0, new net.minecraft.world.item.Item.Properties()));
        variants().put(gun, java.util.Map.of(0, modernGun));
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<Item, java.util.Map<Integer, net.minecraft.world.item.Item>> variants() throws Exception {
        var field = ItemBridge1122.class.getDeclaredField("VARIANTS");
        field.setAccessible(true);
        return (java.util.Map<Item, java.util.Map<Integer, net.minecraft.world.item.Item>>) field.get(null);
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
        if (gun != null) variants().remove(gun);
    }

    /** @param delay ticks a slot update takes to the client */
    private static void fire(int delay) {
        ItemStack made = new ItemStack(gun);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Clip", 1000);
        made.setTagCompound(tag);
        Player server = new Player(), client = new Player();
        server.stack = Stacks1122.toModern(made).copy();
        client.stack = server.stack.copy();
        var sent = server.stack.copy();
        var shown = client.stack;
        var onTheWay = new java.util.ArrayDeque<net.minecraft.world.item.ItemStack>();
        for (int t = 0; t < 200; t++) {
            // the server: ServerPlayer.tick sends what changed, then the player ticks
            if (!net.minecraft.world.item.ItemStack.matches(sent, server.stack)) {
                sent = server.stack.copy();
                onTheWay.add(sent.copy());
            } else onTheWay.add(net.minecraft.world.item.ItemStack.EMPTY);
            server.tick(client.shots > server.shots);
            LiveStacks1122.endServerTick();
            // the client: packets, the hand renderer, the player
            if (onTheWay.size() > delay) {
                var update = onTheWay.poll();
                if (!update.isEmpty()) client.stack = update;
            }
            var held = client.stack;
            if (!HeldStackSwap.hookSeesSwap(shown, held) && net.minecraft.world.item.ItemStack.matches(shown, held)) shown = held;
            if (!shown.getItem().shouldCauseReequipAnimation(shown, held, false)) shown = held;
            client.tick(true);
        }
        String result = "delay " + delay + ": client drew " + client.drawn + ", server drew " + server.drawn;
        assertEquals("delay " + delay + ": client drew 1, server drew 1", result, "shots " + client.shots + " and " + server.shots);
        assertEquals(true, client.shots >= 91 && server.shots >= 90, "shots " + client.shots + " and " + server.shots);
    }

    @Test
    void aGunStaysDrawnWhileItFires() {
        for (int delay = 0; delay < 4; delay++) fire(delay);
    }
}
