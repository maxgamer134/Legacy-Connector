package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's tab whose methods need the client costs nothing but its title, icon or look. */
class Tabs1192BuildTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class Throwing extends LegacyCreativeModeTab1192 {
        int asked;

        Throwing() {
            super("throwing");
        }

        private <T> T fail() {
            asked++;
            throw new RuntimeException("Attempted to load a client class for invalid dist DEDICATED_SERVER");
        }

        @Override
        public Component getDisplayName() {
            return fail();
        }

        @Override
        public ItemStack makeIcon() {
            return fail();
        }

        @Override
        public ResourceLocation getBackgroundImage() {
            return fail();
        }

        @Override
        public boolean hasSearchBar() {
            return fail();
        }

        @Override
        public void fillItemList(NonNullList<ItemStack> items) {
            fail();
        }
    }

    private static String key(CreativeModeTab tab) {
        return ((TranslatableContents) tab.getDisplayName().getContents()).getKey();
    }

    @Test
    void serverAsksTheTabNothing() {
        Throwing tab = new Throwing();
        CreativeModeTab made = Tabs1192.build(tab, ResourceLocation.fromNamespaceAndPath("mod", "throwing"), false);
        assertEquals("itemGroup.throwing", key(made));
        assertEquals(0, tab.asked);
    }

    @Test
    void clientKeepsTheTabWhenItsMethodsThrow() {
        Throwing tab = new Throwing();
        CreativeModeTab made = Tabs1192.build(tab, ResourceLocation.fromNamespaceAndPath("mod", "throwing"), true);
        assertEquals("itemGroup.throwing", key(made));
        assertTrue(made.getIconItem().isEmpty());
        assertTrue(Tabs1192.contents(tab).isEmpty());
        assertTrue(tab.asked > 0);
    }

    /** A tab that names enchantment kinds shows their books, each at its highest level. */
    @Test
    void aTabsEnchantmentKindsGiveItsBooks() {
        var all = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var tab = new Throwing();
        NonNullList<ItemStack> none = NonNullList.create();
        Tabs1192.books(tab, all.listElements().toList(), none);
        assertEquals(0, none.size());
        tab.setEnchantmentCategories(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.FISHING_ROD);
        NonNullList<ItemStack> books = NonNullList.create();
        Tabs1192.books(tab, all.listElements().toList(), books);
        var levels = new java.util.TreeMap<String, Integer>();
        for (ItemStack book : books) {
            assertTrue(book.is(net.minecraft.world.item.Items.ENCHANTED_BOOK));
            for (var e : book.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS).entrySet()) levels.put(e.getKey().unwrapKey().orElseThrow().location().getPath(), e.getIntValue());
        }
        assertEquals(Map.of("luck_of_the_sea", 3, "lure", 3), levels);
    }
}
