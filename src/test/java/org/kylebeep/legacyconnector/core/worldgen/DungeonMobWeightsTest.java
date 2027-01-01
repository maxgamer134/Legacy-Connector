package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DungeonMobs1201;

/** What mods of each version change in Forge's list of dungeon mobs reaches the game's own monster rooms, all of it in one data map. */
class DungeonMobWeightsTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static ResourceLocation mob(String name) {
        return ResourceLocation.withDefaultNamespace(name);
    }

    @Test
    void theGamesListIsTheOneNeoForgeShips() throws Exception {
        try (var in = net.neoforged.neoforge.common.NeoForge.class.getResourceAsStream("/" + DungeonMobWeights.FILE)) {
            JsonObject values = JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("values");
            Map<ResourceLocation, Integer> shipped = new HashMap<>();
            for (var e : values.entrySet()) shipped.put(ResourceLocation.parse(e.getKey()), e.getValue().getAsJsonObject().get("weight").getAsInt());
            assertEquals(shipped, DungeonMobWeights.GAME);
        }
    }

    @Test
    void weightIsAddedToTheGamesOwn() {
        JsonObject json = DungeonMobWeights.dataMap(Map.of(mob("zombie"), 50, mob("witch"), 30, mob("skeleton"), -100, mob("spider"), 0));
        assertEquals("{\"minecraft:witch\":{\"weight\":30},\"minecraft:zombie\":{\"weight\":250}}", json.get("values").toString());
        assertEquals("[\"minecraft:skeleton\"]", json.get("remove").toString());
    }

    /** Each version's list has the game's mobs of its own: two that lose the spider do not take away what a third adds. */
    @Test
    void aMobIsTakenAwayOnce() {
        var changes = DungeonMobWeights.together(java.util.List.of(Map.of(mob("spider"), -100), Map.of(mob("spider"), -100, mob("witch"), 5), Map.of(mob("spider"), 50, mob("witch"), 6)));
        assertEquals("{\"minecraft:spider\":{\"weight\":50},\"minecraft:witch\":{\"weight\":11}}", DungeonMobWeights.dataMap(changes).get("values").toString());
    }

    @Test
    void nothingIsWrittenWithoutAChangeOrWhenNoMobWouldBeLeft() {
        assertNull(DungeonMobWeights.dataMap(Map.of()));
        assertNull(DungeonMobWeights.dataMap(Map.of(mob("zombie"), 0)));
        assertNull(DungeonMobWeights.dataMap(Map.of(mob("zombie"), -200, mob("skeleton"), -100, mob("spider"), -100)));
    }

    @Test
    void modsOfEveryVersionEndUpInTheSameFile() {
        var old = new Object() {
            Map<ResourceLocation, Integer> read(java.util.function.Consumer<Map<ResourceLocation, Integer>> layer) {
                Map<ResourceLocation, Integer> out = new HashMap<>();
                layer.accept(out);
                out.values().removeIf(w -> w == 0);
                return out;
            }
        };
        assertTrue(old.read(legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks::mcc$changes).isEmpty(), "1.7.10 before any mod");
        assertTrue(old.read(legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks::mcc$changes).isEmpty(), "1.12.2 before any mod");
        try (var own = new org.kylebeep.legacyconnector.EmptiedForTest().and(DungeonMobs1201.class, "WEIGHTS")) {
            legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks.addDungeonMob("Creeper", 40);
            legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks.addDungeonMob("Zombie", 10);
            legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.addDungeonMob(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("creeper"), 5);
            legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.addDungeonMob(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("zombie_pigman"), 7);
            assertEquals(100, legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.removeDungeonMob(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("spider")));
            assertEquals(Map.of(mob("creeper"), 40, mob("zombie"), 10), old.read(legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks::mcc$changes));
            assertEquals(Map.of(mob("creeper"), 5, mob("zombified_piglin"), 7, mob("spider"), -100),
                    old.read(legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks::mcc$changes));

            DungeonMobs1201.add(EntityType.VEX, 3);
            Map<String, Supplier<byte[]>> files = new HashMap<>();
            DungeonMobWeights.contribute(PackType.CLIENT_RESOURCES, files);
            assertTrue(files.isEmpty(), "no resource pack file");
            DungeonMobWeights.contribute(PackType.SERVER_DATA, files);
            JsonObject json = JsonParser.parseString(new String(files.get(DungeonMobWeights.FILE).get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("{\"minecraft:creeper\":{\"weight\":45},\"minecraft:vex\":{\"weight\":3},\"minecraft:zombie\":{\"weight\":210},\"minecraft:zombified_piglin\":{\"weight\":7}}", json.get("values").toString());
            assertEquals("[\"minecraft:spider\"]", json.get("remove").toString());
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks.removeDungeonMob("Creeper");
            legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks.removeDungeonMob("Zombie");
            legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks.addDungeonMob("Zombie", 200);
            for (String name : new String[] {"creeper", "zombie_pigman"}) {
                legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.removeDungeonMob(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
            }
            legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.addDungeonMob(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("spider"), 100);
        }
    }

    @Test
    void forge1201AnswersTheWholeWeight() {
        assertEquals(250f, DungeonMobs1201.add(EntityType.ZOMBIE, 50));
        assertEquals(250, DungeonMobs1201.remove(EntityType.ZOMBIE));
        assertEquals(0, DungeonMobs1201.remove(EntityType.ZOMBIE));
        assertEquals(200f, DungeonMobs1201.add(EntityType.ZOMBIE, 200));
        assertEquals(30f, DungeonMobs1201.add(EntityType.VEX, 30));
        assertEquals(30, DungeonMobs1201.remove(EntityType.VEX));
        Map<ResourceLocation, Integer> changes = new HashMap<>();
        DungeonMobs1201.changes(changes);
        assertEquals(0, changes.get(mob("zombie")));
        assertFalse(changes.containsKey(mob("vex")));
    }
}
