package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** A 1.12.2 coremod's hook on the enchantments of a stack, beside a mod that looks up enchantments while the stack is converted. */
public class EnchantmentLevelLoop1122Test {
    static int heard;
    static int converted;
    /** What happens while a stack is converted; the tests that do not set it are left alone. */
    static Runnable whileConverting;

    /** The shape coremods use: the map, the stack. */
    public static Map<?, ?> levels(Map<?, ?> map, ItemStack stack) {
        heard++;
        return map;
    }

    static final List<String> STARTS = new ArrayList<>();

    /** At the start of the method: told what is asked, answers nothing. */
    public static void start(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment enchantment, ItemStack stack) {
        STARTS.add(enchantment + " " + stack.getItem().getClass().getSimpleName());
        // a question of its own does not come back
        if (STARTS.size() < 5) CoremodSitesResults1122.legacyLevel(1, enchantment, stack);
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Stacks1122.addHook(new Stacks1122.Hook() {
            @Override
            public net.minecraft.world.item.ItemStack toModern(ItemStack legacy, net.minecraft.world.item.ItemStack made) {
                return made;
            }

            @Override
            public void fromModern(net.minecraft.world.item.ItemStack modern, ItemStack legacy) {
                if (whileConverting == null) return;
                converted++;
                whileConverting.run();
            }
        });
    }

    private static void with(CoremodSites.Site site, String method, String desc, Class<?>[] offered, Runnable run) throws Exception {
        with(EnchantmentLevelLoop1122Test.class, site, method, desc, offered, run);
    }

    /** Runs with the hook bound to the site, as a jar's coremod would be, and takes it away again. */
    @SuppressWarnings("unchecked")
    static void with(Class<?> hooksOf, CoremodSites.Site site, String method, String desc, Class<?>[] offered, Runnable run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        var previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.12.2", "test", hooksOf.getName(), null, null, meta);
        rec.mainClass = hooksOf;
        Class<?> listedType = Class.forName(CoremodSites.class.getName() + "$Listed");
        var make = listedType.getDeclaredConstructors()[0];
        make.setAccessible(true);
        Object listed = make.newInstance("x#head", hooksOf.getName().replace('.', '/'), method, desc, "");
        var bind = CoremodSites.class.getDeclaredMethod("bind", listedType, Class[].class, boolean.class, Class.class, String.class);
        bind.setAccessible(true);
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(list, any, hooks)) f.setAccessible(true);
        try {
            mods.clear();
            mods.add(rec);
            Object bound = bind.invoke(null, listed, offered, false, null, null);
            Object array = java.lang.reflect.Array.newInstance(bound.getClass(), 1);
            java.lang.reflect.Array.set(array, 0, bound);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, array);
            heard = 0;
            run.run();
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, false);
            hooks.set(site, null);
            mods.clear();
            mods.addAll(previous);
        }
    }

    private static void ask() {
        CoremodSitesResults1122.levels(new GetEnchantmentLevelEvent(new net.minecraft.world.item.ItemStack(Items.IRON_SWORD),
                new ItemEnchantments.Mutable(ItemEnchantments.EMPTY), null, null));
    }

    /** A hook that only wants to know that a level is asked for runs once for each question and leaves the level as it is. */
    @Test
    void theStartOfTheLevelQuestionIsTold() throws Exception {
        STARTS.clear();
        ItemStack sword = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_SWORD);
        assertEquals(3, CoremodSitesResults1122.legacyLevel(3, null, sword), "no hook");
        with(CoremodSitesResults1122.ENCHANTMENT_LEVEL_START, "start",
                "(Llegacyconnector/v1_12_2/net/minecraft/enchantment/Enchantment;Llegacyconnector/v1_12_2/net/minecraft/item/ItemStack;)V",
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class, ItemStack.class}, () -> {
                    assertEquals(3, CoremodSitesResults1122.legacyLevel(3, null, sword));
                    assertEquals(1, STARTS.size(), STARTS.toString());
                    CoremodSitesResults1122.legacyLevel(0, null, sword);
                    assertEquals(2, STARTS.size(), STARTS.toString());
                });
        CoremodSitesResults1122.legacyLevel(3, null, sword);
        assertEquals(2, STARTS.size(), "taken away again");
    }

    private static void hooked(Runnable run) throws Exception {
        converted = 0;
        try {
            with(CoremodSitesResults1122.ENCHANTMENT_MAP, "levels",
                    "(Ljava/util/Map;Llegacyconnector/v1_12_2/net/minecraft/item/ItemStack;)Ljava/util/Map;", new Class<?>[] {Map.class, ItemStack.class}, run);
        } finally {
            whileConverting = null;
        }
    }

    @Test
    void aLookupDuringTheConversionDoesNotComeBack() throws Exception {
        hooked(() -> {
            whileConverting = EnchantmentLevelLoop1122Test::ask;
            ask();
            assertEquals(1, converted, "one conversion for one question");
            assertEquals(1, heard, "the hook is asked once");
            ask();
            assertEquals(2, heard, "and again for the next question");
        });
    }

    @Test
    void aFailedConversionLeavesTheNextQuestionAnswered() throws Exception {
        hooked(() -> {
            whileConverting = () -> {
                throw new IllegalStateException("a mod's fault");
            };
            assertDoesNotThrow(EnchantmentLevelLoop1122Test::ask);
            assertEquals(0, heard);
            whileConverting = null;
            ask();
            assertEquals(1, heard);
        });
    }
}
