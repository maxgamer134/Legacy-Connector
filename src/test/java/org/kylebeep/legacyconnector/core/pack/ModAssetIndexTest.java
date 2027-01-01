package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The listing answers like asking every mod file in the order of the mod list. */
class ModAssetIndexTest {
    @TempDir Path dir;

    private void file(String jar, String path) throws IOException {
        Path p = dir.resolve(jar).resolve("assets").resolve(path);
        Files.createDirectories(p.getParent());
        Files.writeString(p, jar + ":" + path);
    }

    private ModAssetIndex.Index index(String... jars) {
        return ModAssetIndex.build(java.util.Arrays.stream(jars).map(j -> new ModAssetIndex.Root(j + ".jar", dir.resolve(j).resolve("assets"))).toList());
    }

    private static String text(ModAssetIndex.Held held) throws IOException {
        return held == null ? null : Files.readString(held.path());
    }

    @Test
    void theFirstModFileOfTheListWins() throws IOException {
        file("a", "other/x.png");
        file("b", "mod/x.png");
        file("c", "mod/x.png");
        assertEquals("b:mod/x.png", text(ModAssetIndex.first(index("a", "b", "c"), "mod", "x.png", "x.png")));
        assertEquals("c:mod/x.png", text(ModAssetIndex.first(index("c", "b", "a"), "mod", "x.png", "x.png")));
        assertEquals("c.jar", ModAssetIndex.first(index("c", "b", "a"), "mod", "x.png", "x.png").file());
        assertNull(ModAssetIndex.first(index("a", "b", "c"), "mod", "y.png", "y.png"));
        assertNull(ModAssetIndex.first(index("missing"), "mod", "x.png", "x.png"));
    }

    @Test
    void theNameAsWrittenWinsInOneFileButNotOverAnEarlierFile() throws IOException {
        file("a", "mod/structures/Ruin2.nbt");
        file("a", "mod/structures/ruin.nbt");
        file("b", "mod/structures/ruin2.nbt");
        assertEquals("a:mod/structures/Ruin2.nbt", text(ModAssetIndex.first(index("a", "b"), "mod", "structures/Ruin2.nbt", "structures/ruin2.nbt")));
        assertEquals("b:mod/structures/ruin2.nbt", text(ModAssetIndex.first(index("b", "a"), "mod", "structures/Ruin2.nbt", "structures/ruin2.nbt")));
        assertEquals("a:mod/structures/ruin.nbt", text(ModAssetIndex.first(index("a", "b"), "mod", "structures/Ruin.nbt", "structures/ruin.nbt")));
    }

    @Test
    void theAnimationBesideTheTextureIsItsOwn() throws IOException {
        file("a", "mod/x.png.mcmeta");
        file("b", "mod/x.png");
        file("c", "mod/x.png");
        file("c", "mod/x.png.mcmeta");
        assertNull(ModAssetIndex.first(index("a", "b"), "mod", "x.png", "x.png").meta());
        assertEquals("c:mod/x.png.mcmeta", Files.readString(ModAssetIndex.first(index("a", "c"), "mod", "x.png", "x.png").meta()));
        assertEquals("c:mod/x.png.mcmeta", Files.readString(ModAssetIndex.first(index("c"), "mod", "x.png", "x.png").meta()));
    }

    /** A mod's code reads the animation as the mod wrote it; one that cannot be read as it is gives way to the game's mended copy. */
    @Test
    void theSectionsAreTheModsOwnText() throws IOException {
        file("a", "mod/x.png");
        file("a", "mod/x.png.mcmeta");
        var held = ModAssetIndex.first(index("a"), "mod", "x.png", "x.png");
        assertEquals("a:mod/x.png.mcmeta", new String(ModAssetIndex.sections(held, "mod", "x.png"), java.nio.charset.StandardCharsets.UTF_8));
        Path written = dir.resolve("a/legacyconnector_written/assets/mod/x.png.mcmeta");
        Files.createDirectories(written.getParent());
        Files.writeString(written, "{\"animation\": {\"width\": 1}}");
        assertEquals("{\"animation\": {\"width\": 1}}", new String(ModAssetIndex.sections(held, "mod", "x.png"), java.nio.charset.StandardCharsets.UTF_8));
        Files.writeString(written, "{\"animation\": {}}\n}");
        assertEquals("a:mod/x.png.mcmeta", new String(ModAssetIndex.sections(held, "mod", "x.png"), java.nio.charset.StandardCharsets.UTF_8));
        assertNull(ModAssetIndex.sections(null, dir.resolve("none")));
    }

    @Test
    void aPathOfTwoFilesIsSharedForTheClassLoader() throws IOException {
        for (String jar : List.of("a", "b", "c")) file(jar, "mod/x.png");
        file("b", "mod/y.png");
        var files = index("a", "b", "c").files();
        assertTrue(files.get("assets/mod/x.png").shared());
        assertFalse(files.get("assets/mod/y.png").shared());
    }

    /** Up to 1.12.2 the mod loaded last lay on top, every mod over the game. */
    @Test
    void oldModsLieOverTheGameTheLastOnTop() throws IOException {
        var order = ModAssetIndex.order(List.of("minecraft", "old1", "modern1", "old2", "modern2"), f -> f.startsWith("old"), f -> f.equals("minecraft"));
        assertEquals(List.of("old2", "old1", "modern1", "modern2", "minecraft"), order);
        for (String jar : List.of("minecraft", "old1", "old2")) file(jar, "minecraft/textures/gui/demo_background.png");
        file("minecraft", "minecraft/textures/gui/icons.png");
        file("modern1", "minecraft/textures/gui/own.png");
        var index = index(order.toArray(String[]::new));
        assertEquals("old2:minecraft/textures/gui/demo_background.png",
                text(ModAssetIndex.first(index, "minecraft", "textures/gui/demo_background.png", "textures/gui/demo_background.png")));
        assertEquals("minecraft:minecraft/textures/gui/icons.png", text(ModAssetIndex.first(index, "minecraft", "textures/gui/icons.png", "textures/gui/icons.png")));
        assertEquals(java.util.Set.of("textures/gui/demo_background.png"), ModAssetIndex.oldFiles(index, 2));
    }

    /** Something may ask for a picture before the mods are known: no answer then, and nothing kept that would stand for them later. */
    @Test
    void beforeTheModsAreKnownThereAreNone() throws Exception {
        file("old1", "minecraft/textures/gui/demo_background.png");
        var list = net.neoforged.fml.ModList.class.getDeclaredField("INSTANCE");
        var listed = ModAssetIndex.class.getDeclaredField("index");
        var kept = ModAssetIndex.class.getDeclaredField("ordered");
        for (var field : List.of(list, listed, kept)) field.setAccessible(true);
        Object mods = list.get(null), before = listed.get(null), order = kept.get(null);
        try {
            list.set(null, null);
            kept.set(null, null);
            listed.set(null, index("old1"));
            assertEquals(java.util.Set.of(), ModAssetIndex.ofOldModsInTheGamesNamespace());
            assertEquals(List.of(), ModAssetIndex.inOldOrder());
            assertNull(kept.get(null));
        } finally {
            list.set(null, mods);
            listed.set(null, before);
            kept.set(null, order);
        }
    }

    @Test
    void namesTheListingDoesNotHoldAsWritten() {
        assertTrue(ModAssetIndex.plain("textures/blocks/a.b.png"));
        assertTrue(ModAssetIndex.plain("textures/.hidden/..x"));
        for (String odd : List.of("", "/a", "a/", "a//b", "a/../b", "./a", "a/.", "..", "a\\b")) assertFalse(ModAssetIndex.plain(odd), odd);
    }
}
