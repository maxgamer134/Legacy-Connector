package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** What old mods read while the packs of a reload are being opened. */
class CurrentPacksTest {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("somemod", "textures/a.png");
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void none() {
        ChosenPacks.replace(List.of());
    }

    private PackResources pack(String id) throws IOException {
        Path root = dir.resolve(id.replace('/', '_'));
        Path file = root.resolve("assets/somemod/textures/a.png");
        Files.createDirectories(file.getParent());
        Files.writeString(file, id);
        return new PathPackResources(new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty()), root);
    }

    private static String text(InputStream in) throws IOException {
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theNewChoiceAnswersWhileTheGamesManagerStillHoldsTheOld() throws Exception {
        var before = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack("vanilla"), pack("file/old")));
        ChosenPacks.replace(List.of(pack("file/new")));
        // control: what the callers read before the repair
        assertEquals("file/old", text(before.getResource(FILE).orElseThrow().open()));
        assertEquals("file/new", new String(ChosenPacks.current(before, FILE, true).orElseThrow(), StandardCharsets.UTF_8));
        ChosenPacks.replace(List.of()); // the pack was switched off
        assertEquals("vanilla", new String(ChosenPacks.current(before, FILE, true).orElseThrow(), StandardCharsets.UTF_8));
    }

    /** A file no other pack has goes with its pack. */
    @Test
    void whatOnlyARemovedPackHasIsGoneWhileThePacksAreOpened() throws Exception {
        var before = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack("file/old")));
        ChosenPacks.replace(List.of());
        assertEquals("file/old", text(before.getResource(FILE).orElseThrow().open()));
        assertEquals(Optional.empty(), ChosenPacks.current(before, FILE, true));
        assertEquals("file/old", new String(ChosenPacks.current(before, FILE, false).orElseThrow(), StandardCharsets.UTF_8));
    }

    /** 1.12.2's resource manager: the animation beside a picture that stays belonged to the pack that was taken out. */
    @Test
    void theAnimationOfARemovedPackIsGoneToo() throws Exception {
        pack("file/old");
        Files.move(dir.resolve("file_old/assets/somemod/textures/a.png"), dir.resolve("file_old/assets/somemod/textures/a.png.mcmeta"));
        Files.writeString(dir.resolve("file_old/assets/somemod/textures/a.png.mcmeta"), "{\"animation\":{\"frametime\":7}}");
        var old = new PathPackResources(new PackLocationInfo("file/old", Component.literal("old"), PackSource.DEFAULT, Optional.empty()), dir.resolve("file_old"));
        var before = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack("vanilla"), old));
        var instance = net.neoforged.fml.ModList.class.getDeclaredField("INSTANCE");
        instance.setAccessible(true);
        Object mods = instance.get(null);
        try (var game = new RunningGame()) {
            Allocated.set(game.minecraft, Minecraft.class, "resourceManager", new ReloadableResourceManager(PackType.CLIENT_RESOURCES) {
                @Override
                public Optional<Resource> getResource(ResourceLocation id) {
                    return before.getResource(id);
                }

                @Override
                public List<Resource> getResourceStack(ResourceLocation id) {
                    return before.getResourceStack(id);
                }
            });
            instance.set(null, null);
            net.neoforged.fml.ModList.of(List.of(), List.of());
            var meta = new boolean[1];
            Runnable ask = () -> {
                try (var read = new legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager(null)
                        .getResource(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("somemod", "textures/a.png"))) {
                    meta[0] = read.hasMetadata();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            };
            ask.run();
            assertEquals(true, meta[0], "the running game still has the pack");
            GeneratedPack.whileBuilding(ask);
            assertEquals(false, meta[0]);
        } finally {
            instance.set(null, mods);
        }
    }

    /** In the running game its own manager is right, also about a pack that is in no list of packs. */
    @Test
    void outsideABuildTheGamesManagerAnswers() throws Exception {
        var game = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack("vanilla"), pack("another mod's own")));
        assertEquals("another mod's own", new String(ChosenPacks.current(game, FILE, false).orElseThrow(), StandardCharsets.UTF_8));
    }

    /** 1.12.2's TextureUtil, as a handler of the texture stitch event calls it while the packs are opened. */
    @Test
    void aTextureReadDuringTheBuildIsTheNewChoice() throws Exception {
        var before = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack("vanilla"), pack("file/old")));
        try (var game = new RunningGame()) {
            Allocated.set(game.minecraft, Minecraft.class, "resourceManager", new ReloadableResourceManager(PackType.CLIENT_RESOURCES) {
                @Override
                public Optional<Resource> getResource(ResourceLocation id) {
                    return before.getResource(id);
                }

                @Override
                public List<Resource> getResourceStack(ResourceLocation id) {
                    return before.getResourceStack(id);
                }
            });
            ChosenPacks.replace(List.of(pack("file/new")));
            var read = new String[1];
            GeneratedPack.whileBuilding(() -> {
                try {
                    read[0] = text(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureUtil.open(
                            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("somemod", "textures/a.png")));
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
            assertEquals("file/new", read[0]);
        }
    }
}
