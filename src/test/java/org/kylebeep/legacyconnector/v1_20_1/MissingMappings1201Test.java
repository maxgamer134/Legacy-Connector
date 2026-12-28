package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201;

/** Forge 1.20.1's missing-mappings step on a world's registry snapshot: the event, remaps as aliases, and the aliases saved and taken off again. */
class MissingMappings1201Test {
    private static final Identifier OLD = Identifier.parse("lcmmtest:old_stick");
    private static final Identifier GONE = Identifier.parse("lcmmtest:gone");

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void closeWorld() {
        MissingMappings1201.clear();
    }

    private static CompoundTag forgeSnapshot(String... names) {
        ListTag ids = new ListTag();
        int id = 0;
        for (String n : names) {
            CompoundTag e = new CompoundTag();
            e.putString("K", n);
            e.putInt("V", id++);
            ids.add(e);
        }
        CompoundTag item = new CompoundTag();
        item.put("ids", ids);
        CompoundTag registries = new CompoundTag();
        registries.put("minecraft:item", item);
        return registries;
    }

    @Test
    void missingNamesArePostedAndRemapsBecomeAliases() {
        List<MissingMappingsEvent> posted = new ArrayList<>();
        MissingMappings1201.apply(forgeSnapshot("minecraft:stick", OLD.toString(), GONE.toString()), event -> {
            posted.add(event);
            assertTrue(event.getMappings(Registries.BLOCK, "lcmmtest").isEmpty(), "an item event answers nothing for blocks");
            for (MissingMappingsEvent.Mapping<net.minecraft.world.item.Item> m : event.getMappings(Registries.ITEM, "lcmmtest")) {
                if (m.getKey().equals(OLD)) m.remap(Items.STICK);
                else m.ignore();
            }
        });
        assertEquals(1, posted.size());
        assertEquals(Registries.ITEM, posted.get(0).getKey());
        assertEquals(2, posted.get(0).getAllMappings(Registries.ITEM).size(), "only the names the game lacks");
        assertSame(Items.STICK, BuiltInRegistries.ITEM.getValue(OLD), "lookups by the old name find the remapped item");
        assertSame(Items.AIR, BuiltInRegistries.ITEM.getValue(GONE), "an ignored name stays missing");
    }

    @Test
    void aModRenamedForItsReservedIdSavesTheNamesItsContentKeeps() {
        java.util.function.UnaryOperator<String> original = id -> id.equals("reserved_legacy") ? "reserved" : id.equals("lib_l1201") ? "lib" : id;
        assertEquals(Set.of("plain", "reserved_legacy", "reserved", "lib_l1201"),
                MissingMappings1201.contentNamespaces(Set.of("plain", "reserved_legacy", "lib_l1201"), original, "lib"::equals));
    }

    @Test
    void savedAliasesComeBackWithoutAnEventAndGoWhenTheWorldCloses() {
        MissingMappings1201.apply(forgeSnapshot(OLD.toString()), event -> {
            for (MissingMappingsEvent.Mapping<net.minecraft.world.item.Item> m : event.getMappings(Registries.ITEM, "lcmmtest")) m.remap(Items.STICK);
        });
        CompoundTag saved = MissingMappings1201.snapshot(Set.of("lcmmtest"));
        ListTag aliases = org.kylebeep.legacyconnector.core.OldNbt.list(saved.getCompoundOrEmpty("minecraft:item"), "aliases", 10);
        assertEquals(1, aliases.size());
        assertEquals(OLD.toString(), aliases.getCompoundOrEmpty(0).getStringOr("K", ""));
        assertEquals("minecraft:stick", aliases.getCompoundOrEmpty(0).getStringOr("V", ""));

        MissingMappings1201.clear();
        assertSame(Items.AIR, BuiltInRegistries.ITEM.getValue(OLD), "the alias comes off when the world closes");

        List<MissingMappingsEvent> posted = new ArrayList<>();
        CompoundTag reopened = forgeSnapshot(OLD.toString());
        reopened.getCompoundOrEmpty("minecraft:item").put("aliases", aliases);
        MissingMappings1201.apply(reopened, posted::add);
        assertTrue(posted.isEmpty(), "a saved alias answers the old name, so nothing is missing");
        assertSame(Items.STICK, BuiltInRegistries.ITEM.getValue(OLD));
    }
}
