package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** Whether the first person hand goes down for a changed stack (#928): asked of a coremod's hook in ForgeHooksClient, else as the modern game asks. */
class HandQuestion1122Test {
    public static final class Hooks {
        static final List<String> ASKED = new ArrayList<>();

        /** The shape of a hook that replaces the whole method: two empty hands go down here, which Forge's own method never says. */
        public static boolean hand(ItemStack shown, ItemStack held, int slot) {
            ASKED.add(shown.isEmpty() + " " + held.isEmpty() + " " + slot);
            return shown.isEmpty() && held.isEmpty();
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    @SuppressWarnings("unchecked")
    @Test
    void theHookIsAskedWithBothStacksAndTheSlot() throws Exception {
        var site = CoremodSitesR8A1122.REEQUIP;
        var nothing = net.minecraft.world.item.ItemStack.EMPTY;
        var stone = new net.minecraft.world.item.ItemStack(Items.STONE);
        assertNull(CoremodSitesR8A1122.reequip(nothing, nothing, 0), "no hook: the game's own question stays");
        var mods = LegacyMods.class.getDeclaredField("MODS");
        var ready = CoremodSites.class.getDeclaredField("ready");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(mods, ready, list, hooks)) f.setAccessible(true);
        var all = (List<LegacyModRecord>) mods.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(all);
        Object readyBefore = ready.get(null);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.12.2", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        var constructor = Class.forName(CoremodSites.class.getName() + "$Listed").getDeclaredConstructor(String.class, String.class, String.class, String.class, String.class);
        constructor.setAccessible(true);
        String stack = "Lnet/minecraft/item/ItemStack;";
        Object hook = constructor.newInstance("net/minecraftforge/client/ForgeHooksClient.shouldCauseReequipAnimation(" + stack + stack + "I)Z#replace:func_77973_b()Lnet/minecraft/item/Item;",
                Hooks.class.getName().replace('.', '/'), "hand", "(" + stack + stack + "I)Z", "");
        try {
            all.clear();
            all.add(rec);
            ready.set(null, true);
            ((List<Object>) list.get(site)).add(hook);
            hooks.set(site, null);
            assertEquals(true, CoremodSitesR8A1122.reequip(nothing, nothing, -1), "both empty: down, and it stays down");
            assertEquals(false, CoremodSitesR8A1122.reequip(nothing, stone, 3));
            assertEquals(List.of("true true -1", "true false 3"), Hooks.ASKED);
        } finally {
            ((List<Object>) list.get(site)).remove(hook);
            hooks.set(site, null);
            ready.set(null, readyBefore);
            all.clear();
            all.addAll(previous);
        }
    }

    /** ItemInHandRenderer.tick asks for the main hand and for the off hand with one method: the mixin wraps both calls. */
    @Test
    void theHandRendererAsksTwice() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = net.minecraft.client.renderer.ItemInHandRenderer.class.getResourceAsStream("ItemInHandRenderer.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        int calls = 0;
        for (var m : node.methods) {
            if (!m.name.equals("tick")) continue;
            for (var insn : m.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals("net/neoforged/neoforge/client/ClientHooks")
                        && call.name.equals("shouldCauseReequipAnimation")
                        && call.desc.equals("(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;I)Z")) calls++;
            }
        }
        assertEquals(2, calls);
    }

    /** An item of the game asked through the old method answers as it does in the modern one; the old method of an item without a stack keeps Forge's rule. */
    @Test
    void anItemWithoutAnAnswerOfItsOwnAnswersAsToday() {
        var modern = new net.minecraft.world.item.ItemStack(Items.IRON_SWORD);
        var named = modern.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("other"));
        for (boolean moved : new boolean[] {false, true}) {
            for (var held : List.of(modern.copy(), named, new net.minecraft.world.item.ItemStack(Items.STONE))) {
                ItemStack old = Stacks1122.view(modern), now = Stacks1122.view(held);
                assertEquals(modern.getItem().shouldCauseReequipAnimation(modern, held, moved), old.getItem().shouldCauseReequipAnimation(old, now, moved), held + " " + moved);
            }
        }
        assertFalse(new Item().shouldCauseReequipAnimation(ItemStack.EMPTY, ItemStack.EMPTY, false));
        assertTrue(new Item().shouldCauseReequipAnimation(ItemStack.EMPTY, ItemStack.EMPTY, true));
    }

    /** ForgeHooksClient.shouldCauseBlockBreakReset hands the question to the item, as the original does. */
    @Test
    void theStartOverOfABlockIsTheItemsAnswer() {
        ItemStack sword = Stacks1122.view(new net.minecraft.world.item.ItemStack(Items.IRON_SWORD)), stone = Stacks1122.view(new net.minecraft.world.item.ItemStack(Items.STONE));
        assertEquals(sword.getItem().shouldCauseBlockBreakReset(sword, stone), ForgeHooksClient.shouldCauseBlockBreakReset(sword, stone));
        assertTrue(ForgeHooksClient.shouldCauseBlockBreakReset(sword, stone));
        assertFalse(ForgeHooksClient.shouldCauseBlockBreakReset(sword, sword));
    }
}
