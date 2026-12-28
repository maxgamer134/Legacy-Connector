package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.neoforge.client.event.RegisterPresetEditorsEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122;

/** The settings screens of mods' world types behind the game's "Customize" button. */
class WorldTypeEditorsTest {
    @Test
    void onlyATypeWithSettingsGetsAnEditorAlsoLongAfterTheEvent() {
        Map<ResourceKey<WorldPreset>, PresetEditor> table = new HashMap<>();
        var event = new RegisterPresetEditorsEvent(table);
        PresetEditor editor = (screen, context) -> screen;
        var with = Identifier.fromNamespaceAndPath("somemod", "islands");
        var without = Identifier.fromNamespaceAndPath("somemod", "plain");
        WorldTypeEditors.register(Map.of(with, new WorldTypeEditors.Type("islands", editor, null), without, new WorldTypeEditors.Type("plain", null, null)), event);
        assertSame(editor, table.get(ResourceKey.create(Registries.WORLD_PRESET, with)));
        assertFalse(table.containsKey(ResourceKey.create(Registries.WORLD_PRESET, without)));
    }

    @Test
    void theSettingsOfTheChosenTypesVersionCount() {
        assertEquals("new", WorldTypeEditors.chosen("new", List.of("old"), "old"), "changed after the world was made anew");
        assertEquals("", WorldTypeEditors.chosen("", List.of("old"), "old"), "emptied: what all started with does not come back");
        assertEquals("b", WorldTypeEditors.chosen("", java.util.Arrays.asList(null, "", "b"), null), "a mod of another version wrote it");
        assertEquals("old", WorldTypeEditors.chosen(null, List.of("old", "old"), "old"), "a type of the game");
        assertEquals("", WorldTypeEditors.chosen(null, List.of("", ""), null));
    }

    @Test
    void aSaveKeepsItsSettingsForAWorldMadeAnew(@TempDir Path save) throws java.io.IOException {
        assertEquals("", GeneratorOptions1122.saved(save));
        Files.writeString(save.resolve("legacyconnector-generator-options.txt"), "{\"size\":4}");
        assertEquals("{\"size\":4}", GeneratorOptions1122.saved(save));
    }
}
