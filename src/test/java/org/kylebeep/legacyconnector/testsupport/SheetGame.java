package org.kylebeep.legacyconnector.testsupport;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.RunningGame;

/** A game whose packs answer every file with one solid 64x64 picture of {@link #colour} (NativeImage ABGR). */
public final class SheetGame implements AutoCloseable {
    public static final int RED = 0xFF0000FF, BLUE = 0xFFFF0000;
    public int colour = RED, reads;
    private final RunningGame game;

    public SheetGame() throws ReflectiveOperationException {
        game = new RunningGame();
        var packs = new ReloadableResourceManager(PackType.CLIENT_RESOURCES) {
            @Override
            public Optional<Resource> getResource(ResourceLocation location) {
                reads++;
                int c = colour;
                return Optional.of(new Resource(null, () -> new ByteArrayInputStream(picture(c))));
            }
        };
        Allocated.set(game.minecraft, Minecraft.class, "resourceManager", packs);
    }

    private static byte[] picture(int colour) throws java.io.IOException {
        try (NativeImage image = new NativeImage(64, 64, false)) {
            image.fillRect(0, 0, 64, 64, colour);
            return image.asByteArray();
        }
    }

    @Override
    public void close() throws ReflectiveOperationException {
        game.close();
    }
}
