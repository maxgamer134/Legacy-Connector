package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** ATM7 run 84: a legacy mod's server config value read while the first data packs load (Thermal's trade handler) answers its default. */
class EarlyServerConfigs1201Test {
    @org.junit.jupiter.api.BeforeAll
    static void paths(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        // ConfigTracker's static init resolves the config folder
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
    }

    @Test
    void aLegacyModsServerConfigHoldsItsDefaultsBeforeTheWorldLoads() {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ModConfigSpec.BooleanValue trades = b.define("enableVillagerTrades", true);
        ModConfigSpec.IntValue range = b.worldRestart().defineInRange("range", 7, 0, 64);
        ModConfigSpec spec = b.build();
        ConfigTracker.INSTANCE.registerConfig(ModConfig.Type.SERVER, spec, container("lcearlycfgtest"));

        assertThrows(IllegalStateException.class, trades::get, "NeoForge throws before the config loads (the mixin is not applied in tests)");
        EarlyServerConfigs1201.preload(Set.of("someothermod"));
        assertThrows(IllegalStateException.class, trades::get, "no legacy mod has a server config: nothing is loaded");

        EarlyServerConfigs1201.preload(Set.of("lcearlycfgtest"));
        assertEquals(true, trades.get());
        assertEquals(7, range.get());
        // the world's files open next: the defaults go first, so the open does not warn that the config was already loaded
        ModConfig config = FacadeCompat.configSets(null).get(ModConfig.Type.SERVER).stream().filter(c -> c.getModId().equals("lcearlycfgtest")).findFirst()
                .orElseThrow();
        EarlyServerConfigs1201.beforeWorldConfigs();
        org.junit.jupiter.api.Assertions.assertNull(config.getLoadedConfig());
        EarlyServerConfigs1201.afterWorldConfigs();
        ConfigTracker.INSTANCE.unloadConfigs(ModConfig.Type.SERVER);
    }

    private static final String FILE = "rules-server.toml";

    /** A server config of a mod: one ranged number, 7 by default. */
    private static ModConfigSpec.IntValue rules(String id) {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ModConfigSpec.IntValue range = b.defineInRange("range", 7, 0, 64);
        ConfigTracker.INSTANCE.registerConfig(ModConfig.Type.SERVER, b.build(), container(id), id + "/" + FILE);
        return range;
    }

    private static ModConfig config(String id) {
        return FacadeCompat.configSets(null).get(ModConfig.Type.SERVER).stream().filter(c -> c.getModId().equals(id)).findFirst().orElseThrow();
    }

    /** The folder NeoForge reads the config from. */
    private static Object folder(String id, Path configs, Path world) throws Exception {
        var base = ConfigTracker.class.getDeclaredMethod("resolveBasePath", ModConfig.class, Path.class, Path.class);
        base.setAccessible(true);
        return base.invoke(null, config(id), configs, world);
    }

    /** Opens the config from there as NeoForge does, without its file watcher. */
    private static void open(String id, Path configs, Path world) throws Exception {
        var load = ConfigTracker.class.getDeclaredMethod("loadConfig", ModConfig.class, Path.class, java.util.function.Function.class);
        load.setAccessible(true);
        java.util.function.Function<ModConfig, net.neoforged.fml.event.config.ModConfigEvent> loading = net.neoforged.fml.event.config.ModConfigEvent.Loading::new;
        load.invoke(null, config(id), ((Path) folder(id, configs, world)).resolve(id + "/" + FILE), loading);
    }

    private static Path write(Path folder, String id, String text) throws Exception {
        Path file = folder.resolve(id + "/" + FILE);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }

    /** Settings a player or a pack made in the config folder are the ones the mod reads in a world played before, and the config folder's file stays untouched. */
    @Test
    void aWorldPlayedBeforeTakesTheSettingsOver(@TempDir Path dir) throws Exception {
        String id = "lcworldcfgold";
        ModConfigSpec.IntValue range = rules(id);
        Path configs = dir.resolve("config"), defaults = dir.resolve("defaultconfigs"), world = dir.resolve("world/serverconfig");
        String mine = "#my own note\nrange = 9\n";
        Path used = write(configs, id, mine);
        Files.setLastModifiedTime(used, java.nio.file.attribute.FileTime.fromMillis(1_700_000_000_000L));
        write(defaults, id, "range = 5\n");
        assertEquals(configs, folder(id, configs, world), "NeoForge alone reads the config folder");

        String said = EarlyServerConfigs1201.intoWorld(configs, defaults, world, false, Set.of(id));
        assertEquals(mine, Files.readString(world.resolve(id + "/" + FILE)));
        assertEquals(world, folder(id, configs, world));
        open(id, configs, world);
        assertEquals(9, range.get(), "the player's value, neither the mod's default nor the pack's default config");

        assertEquals(mine, Files.readString(used));
        assertEquals(1_700_000_000_000L, Files.getLastModifiedTime(used).toMillis());
        try (var files = Files.list(used.getParent())) {
            assertEquals(1, files.count(), "no backup beside it either");
        }
        assertTrue(said.contains(world.toAbsolutePath().normalize().toString()) && said.contains("1 files copied from the config folder"), said);
        assertNull(EarlyServerConfigs1201.intoWorld(configs, defaults, world, false, Set.of(id)), "one line for a world, not one for each start");
    }

    /** Forge gave a new world the default configs' file, else the mod's defaults. */
    @Test
    void aNewWorldStartsFromTheDefaultConfigs(@TempDir Path dir) throws Exception {
        String id = "lcworldcfgnew";
        ModConfigSpec.IntValue range = rules(id);
        Path configs = dir.resolve("config"), defaults = dir.resolve("defaultconfigs"), empty = dir.resolve("none"), world = dir.resolve("world/serverconfig");
        write(configs, id, "range = 9\n");
        Path given = write(defaults, id, "range = 5\n");
        EarlyServerConfigs1201.intoWorld(configs, defaults, world, true, Set.of(id));
        open(id, configs, world);
        assertEquals(5, range.get());
        assertEquals("range = 5\n", Files.readString(given));

        Path second = dir.resolve("second/serverconfig"), third = dir.resolve("third/serverconfig");
        EarlyServerConfigs1201.intoWorld(configs, empty, second, true, Set.of(id));
        assertEquals("range = 9\n", Files.readString(second.resolve(id + "/" + FILE)), "no default config: settings made in the config folder are not lost");
        String said = EarlyServerConfigs1201.intoWorld(empty, empty, third, true, Set.of(id));
        assertTrue(Files.readString(third.resolve(id + "/" + FILE)).contains("range = 7"));
        assertTrue(said.contains("1 with the mods' defaults"), said);
    }

    @Test
    void aWorldsOwnFileAndNewerModsStay(@TempDir Path dir) throws Exception {
        rules("lcworldcfgown");
        rules("amodernmod");
        Path configs = dir.resolve("config"), world = dir.resolve("world/serverconfig");
        write(configs, "lcworldcfgown", "range = 9\n");
        write(configs, "amodernmod", "range = 9\n");
        Path own = write(world, "lcworldcfgown", "range = 3\n");
        assertNull(EarlyServerConfigs1201.intoWorld(configs, configs, world, false, Set.of("lcworldcfgown")));
        assertEquals("range = 3\n", Files.readString(own));
        assertFalse(Files.exists(world.resolve("amodernmod")), "a modern mod's stays where NeoForge has it");
        assertEquals(configs, folder("amodernmod", configs, world));
    }

    private static ModContainer container(String id) {
        IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class}, (p, m, a) -> switch (m.getName()) {
            case "getModId", "getNamespace", "getDisplayName" -> id;
            case "toString" -> id;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> m.getReturnType() == boolean.class ? false : m.getReturnType() == java.util.List.class ? java.util.List.of()
                    : m.getReturnType() == java.util.Map.class ? java.util.Map.of() : m.getReturnType() == java.util.Optional.class ? java.util.Optional.empty() : null;
        });
        return new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return BusBuilder.builder().build();
            }
        };
    }
}
