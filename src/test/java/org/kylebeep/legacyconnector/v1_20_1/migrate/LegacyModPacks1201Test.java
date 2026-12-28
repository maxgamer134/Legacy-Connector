package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources;
import legacyconnector.v1_20_1.net.minecraftforge.resource.ResourceCacheManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Hosted Forge mods' own packs are Forge's path packs, opened at the game's location and carrying Forge's (never caching) cache manager. */
class LegacyModPacks1201Test {
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.util.function.Function<String, Object> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> answers.apply(m.getName()));
    }

    private static IModFileInfo fileOf(String modId) {
        IModInfo mod = proxy(IModInfo.class, n -> n.equals("getModId") ? modId : null);
        IModFile file = proxy(IModFile.class, n -> null);
        return proxy(IModFileInfo.class, n -> switch (n) {
            case "getMods" -> List.of(mod);
            case "getFile" -> file;
            default -> null;
        });
    }

    @Test
    void onlyFilesOfHostedModsAreOpenedThroughForgesMethod() {
        assertTrue(LegacyModPacks1201.hosted(fileOf("crystal"), Set.of("crystal", "lib")));
        assertFalse(LegacyModPacks1201.hosted(fileOf("native"), Set.of("crystal")));
        assertFalse(LegacyModPacks1201.hosted(fileOf("crystal"), Set.of()));
        assertFalse(LegacyModPacks1201.hosted(null, Set.of("crystal")));
    }

    @Test
    void aModPackKeepsTheGamesLocationAndHasForgesCacheManager(@TempDir Path root) throws Exception {
        Files.createDirectories(root.resolve("assets/crystal/models"));
        Files.writeString(root.resolve("assets/crystal/models/a.json"), "{}");
        PackLocationInfo where = new PackLocationInfo("mod/crystal", Component.literal("crystal"), PackSource.BUILT_IN, Optional.empty());
        try (PathPackResources pack = new PathPackResources(where, true, root)) {
            assertEquals("mod/crystal", pack.packId());
            assertEquals(root, pack.getSource());
            assertNotNull(pack.getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath("crystal", "models/a.json")));
            Field f = PathPackResources.class.getDeclaredField("cacheManager");
            f.setAccessible(true);
            ResourceCacheManager cache = (ResourceCacheManager) f.get(pack);
            assertNotNull(cache);
            assertFalse(ResourceCacheManager.shouldUseCache());
            assertFalse(cache.hasCached(PackType.CLIENT_RESOURCES, "crystal"));
            assertEquals(root.resolve("assets").resolve("crystal").toAbsolutePath(), cache.pathBuilder().apply(PackType.CLIENT_RESOURCES, "crystal"));
        }
        assertNull(LegacyModPacks1201.opening());
    }

    @Test
    void aLocationWithEmptyPathPartsFindsItsFileAsForgesPackDid(@TempDir Path root) throws Exception {
        Files.createDirectories(root.resolve("assets/crystal/icons"));
        Files.writeString(root.resolve("assets/crystal/icons/back.png"), "icon");
        PackLocationInfo where = new PackLocationInfo("mod/crystal", Component.literal("crystal"), PackSource.BUILT_IN, Optional.empty());
        try (PathPackResources pack = new PathPackResources(where, true, root)) {
            for (String path : List.of("icons/back.png", "/icons/back.png", "icons//back.png")) {
                var found = pack.getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath("crystal", path));
                assertNotNull(found, path);
                try (var in = found.get()) {
                    assertEquals("icon", new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            for (String path : List.of("/", "/icons/../icons/back.png", "/icons/none.png")) {
                assertNull(pack.getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath("crystal", path)), path);
            }
        }
    }
}
