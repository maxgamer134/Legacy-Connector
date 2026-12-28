package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The furnace stands for a hosted block: it has {@code facing} and {@code lit} today, and nothing called {@code normal} or {@code meta}. */
class ChosenBlockstatesTest {
    private static final Identifier FILE = Identifier.withDefaultNamespace("blockstates/furnace.json");
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @AfterEach
    void none() {
        ChosenPacks.replace(List.of());
    }

    private PackResources pack(String name, String state) throws IOException {
        Path file = dir.resolve(name).resolve("assets/minecraft/" + FILE.getPath());
        Files.createDirectories(file.getParent());
        Files.writeString(file, state);
        return new PathPackResources(new PackLocationInfo("file/" + name, Component.literal(name), PackSource.DEFAULT, Optional.empty()), dir.resolve(name));
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text.replace('\'', '"')).getAsJsonObject();
    }

    private static final String OWN = "{'variants':{'normal':{'model':'own'},'on':{'model':'own_on'}}}";

    @Test
    void withoutAPackTheModsFileStands() {
        JsonObject own = json(OWN);
        assertSame(own, ChosenBlockstates.over(FILE, own));
        assertNull(ChosenBlockstates.over(FILE, null));
        assertFalse(ChosenBlockstates.decides(FILE));
    }

    @Test
    void variantsOfHigherPacksReplaceThoseBelow() throws IOException {
        ChosenPacks.replace(List.of(pack("top", json("{'variants':{'normal':{'model':'top'}}}").toString()),
                pack("low", json("{'variants':{'normal':{'model':'low'},'off':{'model':'low_off'}}}").toString())));
        assertEquals(json("{'variants':{'normal':{'model':'top'},'on':{'model':'own_on'},'off':{'model':'low_off'}}}"), ChosenBlockstates.over(FILE, json(OWN)));
        assertTrue(ChosenBlockstates.decides(FILE));
    }

    @Test
    void multipartDropsTheVariantsBelow() throws IOException {
        String parts = "{'multipart':[{'when':{'north':'true'},'apply':{'model':'part'}}]}";
        ChosenPacks.replace(List.of(pack("parts", json(parts).toString())));
        assertEquals(json(parts), ChosenBlockstates.over(FILE, json(OWN)));
    }

    @Test
    void aFileOfTodaysFormStaysTheGames() throws IOException {
        ChosenPacks.replace(List.of(pack("today", json("{'variants':{'facing=north,lit=true':{'model':'x'},'':{'model':'y'}}}").toString())));
        JsonObject own = json(OWN);
        assertSame(own, ChosenBlockstates.over(FILE, own));
        assertFalse(ChosenBlockstates.decides(FILE));
    }

    @Test
    void forgesFormStandsAlone() throws IOException {
        String forge = "{'forge_marker':1,'variants':{'facing':{'north':{}}}}";
        ChosenPacks.replace(List.of(pack("forge", json(forge).toString())));
        assertEquals(json(forge), ChosenBlockstates.over(FILE, json(OWN)));
    }

    @Test
    void whatItsFilterHidesItServes() {
        Supplier<byte[]> file = () -> new byte[0];
        Identifier a = Identifier.parse("a:blockstates/x.json"), b = Identifier.parse("b:blockstates/y.json");
        var served = ChosenBlockstates.withHidden(Set.of(a, b), Map.of("assets/a/blockstates/x.json", file, "assets/b/blockstates/y.json", file,
                "assets/b/blockstates/x.json", file, "assets/a/blockstates/z.json", file));
        assertEquals(Set.of(a, b, Identifier.parse("b:blockstates/x.json")), served.keySet());
        var filter = ChosenBlockstates.filter(Set.of(a, b));
        assertTrue(filter.isNamespaceFiltered("a") && filter.isPathFiltered("blockstates/x.json"));
        assertFalse(filter.isPathFiltered("blockstates/xx.json"));
        assertNull(ChosenBlockstates.filter(Set.of()));
    }

    /** As the game reads them: listed (at a reload) and by name (models loaded on demand). */
    @Test
    void theGameSeesOnlyTheTranslation() throws IOException {
        ChosenBlockstates.publish(Map.of(FILE, () -> "{}".getBytes()));
        try {
            var own = new ChosenBlockstates(new PackLocationInfo("own", Component.literal("own"), PackSource.BUILT_IN, Optional.empty()));
            try (var manager = new net.minecraft.server.packs.resources.MultiPackResourceManager(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                    List.of(pack("old", json(OWN).toString()), own))) {
                assertEquals(List.of("own"), manager.getResourceStack(FILE).stream().map(r -> r.sourcePackId()).toList());
                var listed = manager.listResourceStacks("blockstates", id -> id.getPath().endsWith(".json"));
                assertEquals(List.of("own"), listed.get(FILE).stream().map(r -> r.sourcePackId()).toList());
            }
        } finally {
            ChosenBlockstates.publish(Map.of());
        }
    }

    @Test
    void itLiesRightAboveThePlayersPacks() {
        assertEquals(List.of("vanilla", "legacyconnector_legacy_assets", "file/a.zip", "file/b.zip", "legacyconnector_chosen_blockstates", "legacyconnector_forced_packs_1122"),
                GeneratedPackOrder.order(List.of("vanilla", "legacyconnector_legacy_assets", "legacyconnector_chosen_blockstates", "file/a.zip",
                        "legacyconnector_forced_packs_1122", "file/b.zip"), Function.identity()));
    }
}
