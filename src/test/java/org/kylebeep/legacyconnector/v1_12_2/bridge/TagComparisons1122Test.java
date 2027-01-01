package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.TagComparisons;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** A mod that compares the tags of two stacks itself tells two lodestone compasses apart as today's game does. */
class TagComparisons1122Test {
    public interface Asks {
        boolean same(ItemStack a, ItemStack b);
    }

    /** As Mekanism's StackUtils.equalsWildcardWithNBT: two stacks without a tag are the same before any tag is compared. */
    public static class AsksWhetherThereIsOne implements Asks {
        @Override
        public boolean same(ItemStack a, ItemStack b) {
            if (a.getItem() != b.getItem()) return false;
            return !a.hasTagCompound() && !b.hasTagCompound() || a.getTagCompound() == b.getTagCompound() || a.getTagCompound().equals(b.getTagCompound());
        }
    }

    /** As CoFH Core's ItemHelper.itemsIdentical. */
    public static class HandsBothOn implements Asks {
        @Override
        public boolean same(ItemStack a, ItemStack b) {
            return a.getItem() == b.getItem() && match(a.getTagCompound(), b.getTagCompound());
        }

        static boolean match(NBTTagCompound a, NBTTagCompound b) {
            return a == null && b == null || a != null && b != null && a.equals(b);
        }
    }

    /** As the key of Applied Energistics' item lists, AESharedItemStack.compareNBT: the order of two stacks is that of their tag objects. */
    public static class Sorts implements Asks, java.util.Comparator<ItemStack> {
        public static final NBTTagCompound LOW = new NBTTagCompound();

        @Override
        public boolean same(ItemStack a, ItemStack b) {
            return compare(a, b) == 0;
        }

        @Override
        public int compare(ItemStack a, ItemStack b) {
            if (a.getTagCompound() == b.getTagCompound()) return 0;
            if (a.getTagCompound() == LOW) return -1;
            if (b.getTagCompound() == LOW) return 1;
            return System.identityHashCode(a.getTagCompound()) - System.identityHashCode(b.getTagCompound());
        }
    }

    /** As Refined Storage for 1.11.2, API.getItemStackHashCode: the number is all a request names the stack by. */
    public static class Hashes implements Asks {
        @Override
        public boolean same(ItemStack a, ItemStack b) {
            return number(a) == number(b);
        }

        static int number(ItemStack a) {
            return a.getItem().hashCode() * (a.getItemDamage() + 1) * (a.hasTagCompound() ? a.getTagCompound().hashCode() : 1);
        }
    }

    /** As Thaumcraft's ContainerLogistics: a text with the tag in it is the key of a map. */
    public static class Writes2Text implements Asks {
        @Override
        public boolean same(ItemStack a, ItemStack b) {
            return text(a).equals(text(b));
        }

        static String text(ItemStack a) {
            return new StringBuilder().append(a.getItemDamage()).append(a.getTagCompound()).toString();
        }
    }

    /** Writes into what it takes: the tag must be the stack's own. */
    public static class Writes implements Asks {
        @Override
        public boolean same(ItemStack a, ItemStack b) {
            if (a.getTagCompound() != null) a.getTagCompound().setInteger("seen", 1);
            return a.getTagCompound() == null ? b.getTagCompound() == null : a.getTagCompound().equals(b.getTagCompound());
        }
    }

    private static int changed;

    private static Asks mod(Class<? extends Asks> type) throws Exception {
        ClassNode node = new ClassNode();
        try (var in = type.getResourceAsStream(type.getSimpleName().isEmpty() ? "" : type.getName().substring(type.getName().lastIndexOf('.') + 1) + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        changed = TagComparisons.apply(node);
        ClassWriter out = new ClassWriter(0);
        node.accept(out);
        byte[] bytes = out.toByteArray();
        var loader = new ClassLoader(type.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(type.getName())) return super.loadClass(name, resolve);
                Class<?> done = findLoadedClass(name);
                return done != null ? done : defineClass(name, bytes, 0, bytes.length);
            }
        };
        return (Asks) loader.loadClass(type.getName()).getConstructor().newInstance();
    }

    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static ItemStack compass(int x) {
        var stack = new net.minecraft.world.item.ItemStack(Items.COMPASS);
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(Level.NETHER, new BlockPos(x, 2, 3))), true));
        return Stacks1122.fromModern(stack);
    }

    private static ItemStack plain() {
        return new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS);
    }

    private static ItemStack tagged(ItemStack stack, int value) {
        stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound().setInteger("value", value);
        return stack;
    }

    private static void tellsApart(Class<? extends Asks> type) throws Exception {
        Asks mod = mod(type);
        assertFalse(mod.same(compass(1), compass(2)), "two places");
        assertFalse(mod.same(compass(1), plain()), "a place and none");
        assertFalse(mod.same(plain(), compass(1)), "none and a place");
        assertTrue(mod.same(compass(1), compass(1)), "one place");
        assertTrue(mod.same(plain(), plain()));
        assertTrue(mod.same(tagged(plain(), 1), tagged(plain(), 1)));
        assertFalse(mod.same(tagged(plain(), 1), tagged(plain(), 2)));
        assertFalse(mod.same(tagged(compass(1), 1), tagged(compass(2), 1)), "the same tag, two places");
        assertTrue(mod.same(tagged(compass(1), 1), tagged(compass(1), 1)));
        assertEquals(1, changed);
    }

    @Test
    void oneThatAsksWhetherThereIsATag() throws Exception {
        tellsApart(AsksWhetherThereIsOne.class);
    }

    @Test
    void oneThatHandsBothTagsOn() throws Exception {
        tellsApart(HandsBothOn.class);
    }

    @Test
    void oneThatMakesANumberOfTheTag() throws Exception {
        tellsApart(Hashes.class);
    }

    @Test
    void oneThatMakesATextOfTheTag() throws Exception {
        tellsApart(Writes2Text.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void oneThatSortsByTheTagObject() throws Exception {
        Asks mod = mod(Sorts.class);
        assertEquals(1, changed);
        assertFalse(mod.same(compass(1), compass(2)), "two places");
        assertFalse(mod.same(compass(1), plain()), "a place and none");
        assertFalse(mod.same(plain(), compass(1)), "none and a place");
        assertTrue(mod.same(compass(1), compass(1)), "one place");
        assertTrue(mod.same(plain(), plain()));
        ItemStack own = tagged(compass(1), 1);
        assertTrue(mod.same(own, own));
        assertFalse(mod.same(own, tagged(compass(1), 1)), "two tag objects are two, as in the old game");
        var list = new java.util.concurrent.ConcurrentSkipListMap<ItemStack, Integer>((java.util.Comparator<ItemStack>) mod);
        for (int place : new int[] {1, 2, 1, 3, 2, 1}) list.merge(compass(place), 1, Integer::sum);
        list.merge(plain(), 1, Integer::sum);
        System.gc();
        assertEquals(java.util.Arrays.asList(3, 2, 1, 1), java.util.Arrays.asList(list.get(compass(1)), list.get(compass(2)), list.get(compass(3)), list.get(plain())));
        ItemStack bound = compass(1);
        bound.setTagCompound((NBTTagCompound) mod.getClass().getField("LOW").get(null));
        assertTrue(((java.util.Comparator<ItemStack>) mod).compare(bound, compass(1)) < 0, "a mod's own mark is still known");
        assertNull(compass(1).getTagCompound());
    }

    @Test
    void oneThatWritesGetsTheStacksOwnTag() throws Exception {
        ItemStack stack = tagged(compass(1), 1);
        mod(Writes.class).same(stack, compass(1));
        assertEquals(0, changed);
        assertEquals(1, stack.getTagCompound().getInteger("seen"));
    }

    @Test
    void theStacksOwnTagStaysAsItWas() {
        ItemStack stack = compass(1);
        assertTrue(SentStacks1122.hasComparedTag(stack));
        assertFalse(stack.hasTagCompound());
        assertNull(stack.getTagCompound());
        ItemStack old = tagged(plain(), 1);
        assertSame(old.getTagCompound(), SentStacks1122.comparedTag(old));
        NBTTagCompound own = tagged(stack, 1).getTagCompound();
        assertFalse(SentStacks1122.comparedTag(stack).equals(own));
        assertEquals(1, own.getKeySet().size());
    }
}
