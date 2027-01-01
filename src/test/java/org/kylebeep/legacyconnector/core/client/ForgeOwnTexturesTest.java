package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.pack.GeneratedPackOrder;

/** Forge's own pictures answer to the name mods of 1.13 to 1.20.1 draw them by ({@code forge:textures/gui/icons.png}). */
class ForgeOwnTexturesTest {
    private static Resource file(String pack, String content) {
        PackLocationInfo info = new PackLocationInfo(pack, Component.literal(pack), PackSource.BUILT_IN, Optional.empty());
        PackResources source = (PackResources) Proxy.newProxyInstance(ForgeOwnTexturesTest.class.getClassLoader(), new Class<?>[] {PackResources.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "packId" -> pack;
                    case "location" -> info;
                    default -> null;
                });
        return new Resource(source, () -> new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
    }

    /** Files by id, the topmost pack last. */
    private static ResourceManager manager(Map<String, List<Resource>> files) {
        return (ResourceManager) Proxy.newProxyInstance(ForgeOwnTexturesTest.class.getClassLoader(), new Class<?>[] {ResourceManager.class}, (proxy, method, args) -> {
            List<Resource> found = files.getOrDefault(String.valueOf(args[0]), List.of());
            return switch (method.getName()) {
                case "getResourceStack" -> found;
                case "getResource" -> found.isEmpty() ? Optional.empty() : Optional.of(found.getLast());
                default -> throw new UnsupportedOperationException(method.getName());
            };
        });
    }

    private static String icons(Map<String, List<Resource>> files) {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        ForgeOwnTextures.contribute(out, () -> manager(files));
        Supplier<byte[]> icons = out.get("assets/forge/textures/gui/icons.png");
        assertNotNull(icons, "the sheet has no answer under its old name");
        return new String(icons.get(), StandardCharsets.UTF_8);
    }

    @Test
    void theOldNameGivesTodaysFile() {
        Map<String, List<Resource>> files = new HashMap<>();
        files.put("neoforge:textures/gui/icons.png", List.of(file("neoforge", "loader"), file("a resource pack", "repainted")));
        // the generated pack's own entry is in the stack as well and must not be asked again
        files.put("forge:textures/gui/icons.png", List.of(file(GeneratedPackOrder.ASSETS, "itself")));
        assertEquals("repainted", icons(files));
    }

    @Test
    void aFileOfTheOldNameIsKept() {
        Map<String, List<Resource>> files = new HashMap<>();
        files.put("neoforge:textures/gui/icons.png", List.of(file("neoforge", "loader")));
        files.put("forge:textures/gui/icons.png", List.of(file("a mod", "lower"), file("another mod", "the mod's"), file(GeneratedPackOrder.ASSETS, "itself")));
        assertEquals("the mod's", icons(files));
    }

    @Test
    void theLoaderShipsEveryFile() throws IOException {
        List<String> missing = new ArrayList<>();
        for (String path : ForgeOwnTextures.PATHS) {
            try (InputStream in = ForgeOwnTexturesTest.class.getResourceAsStream("/assets/neoforge/" + path)) {
                if (in == null) missing.add(path);
            }
        }
        assertEquals(List.of(), missing);
    }

    /** The coordinates are Forge 1.20.1's: a server's mark is 16 x 16 at (0, 0) when its mods fit and at (0, 16) when they do not. */
    @Test
    void theMarksLieWhereForgesDid() throws IOException {
        try (InputStream in = ForgeOwnTexturesTest.class.getResourceAsStream("/assets/neoforge/textures/gui/icons.png")) {
            var sheet = javax.imageio.ImageIO.read(in);
            assertArrayEquals(new int[] {256, 256}, new int[] {sheet.getWidth(), sheet.getHeight()});
            for (int top : new int[] {0, 16}) {
                int drawn = 0;
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if (sheet.getRGB(x, top + y) >>> 24 != 0) drawn++;
                assertEquals(true, drawn > 20, "no mark at 0," + top);
            }
        }
    }
}
