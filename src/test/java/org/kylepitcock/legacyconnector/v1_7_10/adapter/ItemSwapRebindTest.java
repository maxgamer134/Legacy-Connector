package org.kylepitcock.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.BiMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * A 1.7.10 add-on that writes its own item object over another mod's item in the item registry (any of the raw tables, {@code putObject},
 * {@code addObject}) has that object run in the original's modern items: every variant and item block is rebound ({@link LegacyItemBinding}), the
 * overrides are read again from the replacement's class, and modern stacks read back as the replacement.
 */
class ItemSwapRebindTest {
    private static org.kylepitcock.legacyconnector.util.OpenItemRegistry items;

    @org.junit.jupiter.api.AfterAll
    static void closeItems() throws Exception {
        if (items != null) items.restore();
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        items = org.kylepitcock.legacyconnector.util.OpenItemRegistry.open();
    }

    /** The other mod's item: no own name. */
    static class Gem extends Item {}

    /** The add-on's extension: names its stacks itself. */
    static class NamedGem extends Gem {
        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            return "Named gem";
        }
    }

    static class Slab extends Block {
        Slab() {
            super(Material.rock);
        }
    }

    /** The add-on's own item block for the same block. */
    static class NamedSlabItem extends ItemBlock {
        NamedSlabItem(Block block) {
            super(block);
        }

        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            return "Named slab";
        }
    }

    private record Hosted(Gem original, LegacyItemAdapter meta0, LegacyItemAdapter meta1, RegistryNamespaced registry) {}

    private static Hosted hosted() {
        Gem original = new Gem();
        var meta0 = new LegacyItemAdapter(original, 0, new net.minecraft.world.item.Item.Properties());
        var meta1 = new LegacyItemAdapter(original, 1, new net.minecraft.world.item.Item.Properties());
        original.mcc$variants.put(0, meta0);
        original.mcc$variants.put(1, meta1);
        Map<String, Object> byName = new HashMap<>();
        byName.put("mod:gem", original);
        List<Object> byId = new ArrayList<>(List.of(new Object(), original));
        Map<Object, String> names = new IdentityHashMap<>();
        byName.forEach((n, o) -> names.put(o, n));
        RegistryNamespaced registry = new RegistryNamespaced(byName::get, names::get, id -> id >= 0 && id < byId.size() ? byId.get(id) : null,
                byId::indexOf, byId::iterator);
        return new Hosted(original, meta0, meta1, registry);
    }

    private static void swapVia(BiConsumer<Hosted, Item> path) {
        Hosted h = hosted();
        NamedGem replacement = new NamedGem();
        path.accept(h, replacement);
        assertSame(replacement, h.meta0().legacyItem(), "meta 0");
        assertSame(replacement, h.meta1().legacyItem(), "meta 1");
        assertSame(h.meta1(), replacement.mcc$variants.get(1), "the replacement's stacks are the original's modern items");
        assertSame(replacement, ItemBridge.legacyItemOf(new net.minecraft.world.item.ItemStack(h.meta0())), "modern stacks read back as the replacement");
        assertSame(replacement, ItemBridge.runningAs(h.original()));
    }

    @Test
    void swapThroughTheObjectToIdTable() {
        swapVia((h, r) -> h.registry().mcc$ids().field_148749_a.put(r, 1));
    }

    @Test
    void swapThroughTheIdToObjectList() {
        swapVia((h, r) -> h.registry().mcc$ids().field_148748_b.set(1, r));
    }

    @Test
    void swapThroughTheInverseBiMap() {
        swapVia((h, r) -> ((BiMap<Object, Object>) h.registry().field_148758_b).forcePut(r, "mod:gem"));
    }

    @Test
    void swapThroughPutObjectOverAnExistingName() {
        swapVia((h, r) -> h.registry().putObject("mod:gem", r));
    }

    @Test
    void swapThroughAddObjectOverAnExistingName() {
        swapVia((h, r) -> h.registry().addObject(1, "mod:gem", r));
    }

    @Test
    void overridesAreReadAgainFromTheReplacementsClass() {
        Hosted h = hosted();
        var stack = new net.minecraft.world.item.ItemStack(h.meta0());
        assertFalse(h.meta0().getName(stack).getString().contains("Named gem"));
        assertTrue(ItemBridge.adoptModItem(new NamedGem(), h.original()));
        assertEquals("Named gem", h.meta0().getName(stack).getString());
    }

    @Test
    void anItemBlockSwapRebindsTheBlockItemAndKeepsItsBlock() {
        Slab slab = new Slab();
        LegacyBlockAdapter host = LegacyBlockAdapter.create(slab);
        slab.mcc$modern = host.block();
        ItemBlock original = new ItemBlock(slab);
        var modern = new LegacyBlockItemAdapter(host, original, 0, new net.minecraft.world.item.Item.Properties());
        original.mcc$variants.put(0, modern);
        ItemBridge.aliasBlockItem(slab, original);
        NamedSlabItem replacement = new NamedSlabItem(slab);
        assertTrue(ItemBridge.adoptModItem(replacement, original));
        assertSame(replacement, modern.legacyItem());
        assertSame(host.block(), modern.getBlock(), "it still places the block");
        assertEquals("Named slab", modern.getName(new net.minecraft.world.item.ItemStack(modern)).getString());
    }

    /** A replacement whose constructor and modifiers differ: a smaller stack, and an attack damage modifier of its own. */
    static class HeavyGem extends Gem {
        HeavyGem() {
            setMaxStackSize(16);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public com.google.common.collect.Multimap getAttributeModifiers(ItemStack stack) {
            com.google.common.collect.Multimap map = com.google.common.collect.HashMultimap.create();
            map.put(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
                    new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier("Weapon modifier", 9.0, 0));
            return map;
        }
    }

    private static double attackDamage(net.minecraft.world.item.component.ItemAttributeModifiers modifiers) {
        double sum = 0;
        for (var e : modifiers.modifiers()) if (e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) sum += e.modifier().amount();
        return sum;
    }

    @Test
    void aSwapAfterTheDefaultsWereBuiltRebuildsThemAndOldStacksFollow() throws Exception {
        var built = ItemBridge.class.getDeclaredField("defaultsBuilt");
        built.setAccessible(true);
        boolean was = built.getBoolean(null);
        built.setBoolean(null, true); // NeoForge built the items' default components already (a loadComplete or in-game swap)
        try {
            Hosted h = hosted();
            var old = new net.minecraft.world.item.ItemStack(h.meta0()); // made before the swap: its own map holds the old defaults
            assertEquals(64, old.getMaxStackSize());
            assertEquals(0.0, attackDamage(old.getAttributeModifiers()), 1e-9);
            assertTrue(ItemBridge.adoptModItem(new HeavyGem(), h.original()));

            var components = h.meta0().components();
            assertEquals(16, components.get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE));
            assertEquals(9.0, attackDamage(components.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS)), 1e-9);
            assertEquals(16, new net.minecraft.world.item.ItemStack(h.meta1()).getMaxStackSize(), "new stacks");
            assertEquals(16, old.getMaxStackSize(), "a stack made before the swap");

            var event = new net.neoforged.neoforge.event.ItemAttributeModifierEvent(old,
                    old.getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY));
            ItemBridge.onAttributeModifiers(event);
            assertEquals(9.0, attackDamage(event.build()), 1e-9, "the old stack's modifiers are the replacement's");
        } finally {
            built.setBoolean(null, was);
        }
    }

    @Test
    void nothingToRebindIsNoSwap() {
        Gem unhosted = new Gem();
        assertFalse(ItemBridge.adoptModItem(new NamedGem(), unhosted), "the original has no modern item");
        Hosted h = hosted();
        NamedGem own = new NamedGem();
        own.mcc$variants.put(0, h.meta0());
        assertFalse(ItemBridge.adoptModItem(own, h.original()), "the replacement has modern items of its own");
        assertSame(h.original(), h.meta0().legacyItem());
    }
}
