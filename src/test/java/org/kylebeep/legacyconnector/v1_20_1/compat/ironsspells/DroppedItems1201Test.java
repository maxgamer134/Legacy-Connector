package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The items the 1.21.1 build dropped: which are kept, for whom, and with which properties. The registration itself is checked in the game. */
class DroppedItems1201Test {
    @BeforeAll
    static void bootstrap() {
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack kept(Identifier id) {
        // not frozen again: that fails when another test of this process made an item it never registered
        ((MappedRegistry<Item>) BuiltInRegistries.ITEM).unfreeze();
        return new ItemStack(Registry.register(BuiltInRegistries.ITEM, id, DroppedItems1201.create(id)));
    }

    @Test
    void bothHaveTheDefaultPropertiesOfTheir1201Items() {
        for (ItemStack stack : List.of(kept(DroppedItems1201.SALVAGE), kept(DroppedItems1201.DEBRIS))) {
            assertEquals(64, stack.getMaxStackSize());
            assertEquals(Rarity.COMMON, stack.getRarity());
            assertFalse(stack.has(DataComponents.FIRE_RESISTANT));
        }
        assertEquals("item.irons_spellbooks.arcane_salvage", BuiltInRegistries.ITEM.getValue(DroppedItems1201.SALVAGE).getDescriptionId());
        assertEquals("block.irons_spellbooks.arcane_debris", BuiltInRegistries.ITEM.getValue(DroppedItems1201.DEBRIS).getDescriptionId());
    }

    /** The layer links this class at every start, with or without Iron's Spells. */
    @Test
    void theClassLinksWithoutTheMod() throws Exception {
        String name = DroppedItems1201.class.getName();
        ClassLoader without = new ClassLoader(DroppedItems1201Test.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (n.startsWith("io.redspace.")) throw new ClassNotFoundException(n);
                if (!n.startsWith(name)) return super.loadClass(n, resolve);
                Class<?> loaded = findLoadedClass(n);
                if (loaded != null) return loaded;
                try (var in = getResourceAsStream(n.replace('.', '/') + ".class")) {
                    byte[] b = in.readAllBytes();
                    return defineClass(n, b, 0, b.length);
                } catch (java.io.IOException e) {
                    throw new ClassNotFoundException(n, e);
                }
            }
        };
        assertEquals(without, Class.forName(name, true, without).getClassLoader());
    }

    @Test
    void theReportNamesEachItemAndTheModsThatNameIt() {
        Map<Identifier, List<String>> named = new TreeMap<>();
        DroppedItems1201.read(List.of("irons_spellbooks:arcane_salvage"), "one", named);
        DroppedItems1201.read(List.of("irons_spellbooks:arcane_debris", "irons_spellbooks:arcane_salvage", "irons_spellbooks:other", ""), "two", named);
        assertEquals("irons_spellbooks:arcane_debris (two); irons_spellbooks:arcane_salvage (one, two)", DroppedItems1201.line(named));
    }
}
