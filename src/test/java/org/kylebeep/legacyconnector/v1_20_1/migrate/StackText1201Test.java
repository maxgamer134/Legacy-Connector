package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1's {@code ItemStack.toString()}: count and the item's registry path, the text mods key maps and dedupe by. */
class StackText1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aStackReadsAsCountAndItemPath() {
        assertEquals("3 iron_ingot", RoundCompat.stackName(new ItemStack(Items.IRON_INGOT, 3)));
        assertEquals("0 air", RoundCompat.stackName(ItemStack.EMPTY));
    }

    @Test
    void untypedCallsAndConcatenationGiveTheSameText() {
        Object stack = new ItemStack(Items.DIAMOND_PICKAXE);
        assertEquals("1 diamond_pickaxe", ObjectNames1201.objectName(stack));
        assertEquals("1 diamond_pickaxe", ObjectNames1201.stringOf(stack));
        assertEquals(true, ObjectNames1201.mayBeItem(ItemStack.class));
        assertEquals("x", ObjectNames1201.objectName("x"));
    }

    /** {@code "" + list}: java.util asks each stack itself, so the container's text is built here. */
    @Test
    void aContainerOfStacksReadsAsIn1201() throws Throwable {
        ItemStack two = new ItemStack(Items.IRON_INGOT, 2);
        assertEquals("[2 iron_ingot, null, x]", ObjectNames1201.objectName(java.util.Arrays.asList(two, null, "x")));
        assertEquals("[2 iron_ingot]", ObjectNames1201.stringOf(java.util.Collections.unmodifiableList(new java.util.ArrayList<>(List.of(two)))));
        assertEquals("[2 iron_ingot, 0 air]", ObjectNames1201.objectName(net.minecraft.core.NonNullList.of(ItemStack.EMPTY, two, ItemStack.EMPTY)));
        assertEquals("{a=[diamond]}", ObjectNames1201.objectName(Map.of("a", List.of(Items.DIAMOND))));
        assertEquals("Optional[2 iron_ingot]", ObjectNames1201.objectName(Optional.of(two)));
        assertEquals("got [2 iron_ingot]", ObjectNames1201.format("got %s", new Object[] {List.of(two)}));
        var type = java.lang.invoke.MethodType.methodType(String.class, List.class, Map.class);
        var site = ObjectNames1201.concat(java.lang.invoke.MethodHandles.lookup(), "makeConcatWithConstants", type, "\u0001 \u0001");
        assertEquals("[2 iron_ingot] {}", (String) site.getTarget().invokeExact((List) List.of(two), (Map) Map.of()));
    }

    /** The game hands rolled loot out as fastutil's list, which asks each stack itself, as java.util's do. */
    @Test
    void fastutilContainersOfStacksReadAsIn1201() {
        ItemStack two = new ItemStack(Items.IRON_INGOT, 2);
        var list = new it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack>();
        list.add(two);
        assertEquals("[2 iron_ingot]", ObjectNames1201.objectName(list));
        assertEquals("[2 iron_ingot]", ObjectNames1201.stringOf((Object) list));
        var set = new it.unimi.dsi.fastutil.objects.ObjectOpenHashSet<>(List.of(Items.DIAMOND));
        assertEquals("{diamond}", ObjectNames1201.objectName(set));
        var map = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<net.minecraft.world.item.Item>();
        map.put(Items.DIAMOND, 3);
        assertEquals("{diamond=>3}", ObjectNames1201.objectName(map));
        assertEquals("[a]", ObjectNames1201.objectName(new it.unimi.dsi.fastutil.objects.ObjectArrayList<>(new String[] {"a"})));
    }

    @Test
    void otherContainersKeepTheirOwnText() {
        List<Object> self = new java.util.ArrayList<>();
        self.add(self);
        assertEquals("[(this Collection)]", ObjectNames1201.objectName(self));
        self.add(new ItemStack(Items.IRON_INGOT));
        assertEquals("[(this Collection), 1 iron_ingot]", ObjectNames1201.objectName(self));
        assertEquals("[1, 2]", ObjectNames1201.objectName(List.of(1, 2)));
        assertEquals("mine", ObjectNames1201.objectName(new java.util.ArrayList<>(List.of(new ItemStack(Items.IRON_INGOT))) {
            @Override
            public String toString() {
                return "mine";
            }
        }));
    }
}
