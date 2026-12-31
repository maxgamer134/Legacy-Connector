package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** A mod's bow is a bow where the game decides which hands it draws. */
class ModBowsTest {
    private static OpenItemRegistry items;
    private static Item bow1122, plain1122, bow1710, plain1710;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        bow1122 = new Legacy1122Item(new legacyconnector.v1_12_2.net.minecraft.item.ItemBow() {}, 0, new Item.Properties());
        plain1122 = new Legacy1122Item(new legacyconnector.v1_12_2.net.minecraft.item.Item() {}, 0, new Item.Properties());
        bow1710 = new LegacyItemAdapter(new legacyconnector.v1_7_10.net.minecraft.item.ItemBow() {}, 0, new Item.Properties());
        plain1710 = new LegacyItemAdapter(new legacyconnector.v1_7_10.net.minecraft.item.Item() {}, 0, new Item.Properties());
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    @Test
    void aBowOfAModCountsAsTheGames() {
        assertTrue(ModBows.isOldBow(bow1122));
        assertTrue(ModBows.isOldBow(bow1710));
        assertFalse(ModBows.isOldBow(plain1122));
        assertFalse(ModBows.isOldBow(plain1710));
        assertFalse(ModBows.isOldBow(Items.CROSSBOW));
    }

    @Test
    void onlyWhereABowIsAskedFor() {
        ItemStack held = new ItemStack(bow1122);
        assertTrue(ModBows.countsAs(held, Items.BOW));
        assertFalse(ModBows.countsAs(held, Items.CROSSBOW));
        assertFalse(ModBows.countsAs(new ItemStack(plain1122), Items.BOW));
        assertFalse(ModBows.countsAs(ItemStack.EMPTY, Items.BOW));
    }

    /** The names the hook gives are the methods in which the game asks for its bow, all of them. */
    @Test
    void theHookIsWhereTheGameAsks() throws Exception {
        var asking = new java.util.TreeSet<String>();
        for (var m : read("/net/minecraft/client/renderer/ItemInHandRenderer.class").methods) {
            for (var insn : m.instructions) {
                if (insn instanceof MethodInsnNode call && call.name.equals("is") && call.desc.equals("(Lnet/minecraft/world/item/Item;)Z")
                        && call.getPrevious() instanceof org.objectweb.asm.tree.FieldInsnNode f && f.name.equals("BOW")) asking.add(m.name);
            }
        }
        var hooked = new java.util.TreeSet<String>();
        for (var m : read("/org/kylebeep/legacyconnector/mixin/ItemInHandRendererModBowMixin.class").methods) {
            for (var list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (AnnotationNode a : list) if (a.desc.endsWith("/WrapOperation;")) for (Object name : (java.util.List<?>) a.values.get(a.values.indexOf("method") + 1)) hooked.add(name.toString());
            }
        }
        assertEquals(asking, hooked);
        assertEquals(2, hooked.size());
    }

    private static ClassNode read(String path) throws Exception {
        try (var in = ModBowsTest.class.getResourceAsStream(path)) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }
}
