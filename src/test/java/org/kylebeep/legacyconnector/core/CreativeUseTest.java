package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** An old mod's item that counts itself down in a right click keeps its size and wear in creative. */
class CreativeUseTest {
    private RegistryAsItWas items;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void open() throws Exception {
        items = RegistryAsItWas.open(net.minecraft.core.registries.BuiltInRegistries.ITEM);
    }

    @AfterEach
    void close() throws Exception {
        items.restore();
    }

    private static AServerPlayer player(boolean creative) throws Exception {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()), creative ? GameType.CREATIVE : GameType.SURVIVAL);
        var abilities = new Abilities();
        abilities.instabuild = creative;
        Allocated.set(player, Player.class, "abilities", abilities);
        return player;
    }

    private static ItemStack of1710(int count, int maxDamage) {
        var legacy = new legacyconnector.v1_7_10.net.minecraft.item.Item();
        legacy.setMaxDamage(maxDamage);
        var host = new LegacyItemAdapter(legacy, 0, maxDamage > 0 ? new Item.Properties().durability(maxDamage + 1) : new Item.Properties());
        legacy.mcc$variants.put(0, host);
        return new ItemStack(Holder.direct(host), count);
    }

    @Test
    void theLastOneOfAnItemOf1710ComesBack() throws Exception {
        var stack = of1710(1, 0);
        var use = CreativeUse.before(player(true), stack);
        assertNotNull(use);
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$set$stackSize(view, 0);
        assertTrue(stack.isEmpty());
        use.giveBack(stack, 1, 0);
        assertEquals(1, stack.getCount());
        assertFalse(stack.isEmpty());
    }

    @Test
    void theWearOfAToolOf1710ComesBack() throws Exception {
        var stack = of1710(1, 50);
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        view.setItemDamage(7);
        int modern = stack.getDamageValue();
        var use = CreativeUse.before(player(true), stack);
        view.setItemDamage(12);
        use.giveBack(stack, 1, modern);
        assertEquals(7, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack).getItemDamage());
        assertEquals(modern, stack.getDamageValue());
    }

    /** As in the old game: another stack that came out of the use gets the old size. */
    @Test
    void whatCameOutInsteadGetsTheSize() throws Exception {
        var use = CreativeUse.before(player(true), of1710(5, 0));
        var out = new ItemStack(Items.BUCKET, 1);
        use.giveBack(out, 5, 0);
        assertEquals(5, out.getCount());
        use.giveBack(ItemStack.EMPTY, 5, 0);
        assertEquals(0, ItemStack.EMPTY.getCount());
    }

    @Test
    void nobodyElsesItem() throws Exception {
        assertNull(CreativeUse.before(player(false), of1710(1, 0)), "survival");
        assertNull(CreativeUse.before(player(true), new ItemStack(Items.SNOWBALL)), "the game's own");
        assertFalse(CreativeUse.knownFor("b1.7.3"));
        assertFalse(CreativeUse.knownFor("1.2.5"));
        for (String v : List.of("", "1.4.7", "1.5.2", "1.6.4", "1.7.2", "1.7.10")) assertTrue(CreativeUse.knownFor(v), v);
    }

    /** 1.13.2 to 1.20.1: the mod's item is an item of the game. */
    @Test
    @SuppressWarnings("unchecked")
    void anItemHostedInPlace() throws Exception {
        var field = LegacyCallers.class.getDeclaredField("IN_PLACE");
        field.setAccessible(true);
        var inPlace = (Map<String, Boolean>) field.get(null);
        Boolean was = inPlace.get("minecraft");
        try {
            inPlace.put("minecraft", true);
            var pearls = new ItemStack(Items.ENDER_PEARL, 3);
            var use = CreativeUse.before(player(true), pearls);
            pearls.shrink(3);
            use.giveBack(pearls, 3, 0);
            assertEquals(3, pearls.getCount());
            var rod = new ItemStack(Items.FISHING_ROD);
            rod.setDamageValue(4);
            use = CreativeUse.before(player(true), rod);
            rod.setDamageValue(9);
            use.giveBack(rod, 1, 4);
            assertEquals(4, rod.getDamageValue());
            inPlace.put("minecraft", false);
            assertNull(CreativeUse.before(player(true), rod), "a mod of today");
        } finally {
            if (was == null) inPlace.remove("minecraft"); else inPlace.put("minecraft", was);
        }
    }

    /** The places {@code CreativeUseMixin} goes by: one use; then size and wear are the first two numbers kept; the first question for an empty stack is behind the early answers. */
    @Test
    void theGameStillHasThePlaces() throws Exception {
        var node = new ClassNode();
        try (var in = CreativeUseTest.class.getClassLoader().getResourceAsStream("net/minecraft/server/level/ServerPlayerGameMode.class")) {
            new ClassReader(in).accept(node, 0);
        }
        var method = node.methods.stream().filter(m -> m.name.equals("useItem")).findFirst().orElseThrow();
        List<String> order = new ArrayList<>();
        String last = "";
        for (var i : method.instructions) {
            if (i instanceof MethodInsnNode c) {
                last = c.name;
                if (List.of("use", "isEmpty", "setItemInHand", "sendAllDataToRemote").contains(c.name)) order.add(c.name);
            } else if (i instanceof VarInsnNode v && v.getOpcode() == Opcodes.ISTORE) {
                order.add("int " + last);
            }
        }
        assertEquals(List.of("int getCount", "int getDamageValue", "use", "setItemInHand", "isEmpty", "setItemInHand", "sendAllDataToRemote"), order);
    }
}
