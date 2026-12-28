package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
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
        public Identifier getBackgroundImage() {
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
        CreativeModeTab made = Tabs1192.build(tab, Identifier.fromNamespaceAndPath("mod", "throwing"), false);
        assertEquals("itemGroup.throwing", key(made));
        assertEquals(0, tab.asked);
    }

    @Test
    void clientKeepsTheTabWhenItsMethodsThrow() {
        Throwing tab = new Throwing();
        CreativeModeTab made = Tabs1192.build(tab, Identifier.fromNamespaceAndPath("mod", "throwing"), true);
        assertEquals("itemGroup.throwing", key(made));
        assertTrue(made.getIconItem().isEmpty());
        assertTrue(Tabs1192.contents(tab).isEmpty());
        assertTrue(tab.asked > 0);
    }
}
