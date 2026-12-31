package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.slf4j.LoggerFactory;

/** Textures the layer composes from the packs' art: composed on first use, and again after every resource reload (only those used). */
public final class ComposedSheets {
    /** null: not possible yet, the next use asks again. */
    public interface Composer {
        NativeImage compose() throws IOException;
    }

    private static final class Sheet {
        final Composer composer;
        volatile boolean registered;
        Sheet(Composer composer) { this.composer = composer; }
    }

    private static final Map<ResourceLocation, Sheet> SHEETS = new ConcurrentHashMap<>();
    private static BiConsumer<ResourceLocation, NativeImage> upload = ComposedSheets::upload;
    private static BooleanSupplier renderThread = RenderSystem::isOnRenderThread;

    private ComposedSheets() {}

    public static boolean onRenderThread() {
        return renderThread.getAsBoolean();
    }

    /** Whether {@code name} holds the composed picture; composes it on the first call on the render thread. */
    public static boolean ensure(ResourceLocation name, Composer composer) {
        Sheet sheet = SHEETS.get(name);
        if (sheet != null) return sheet.registered;
        return onRenderThread() && build(name, new Sheet(composer));
    }

    public static void forget(ResourceLocation name) {
        SHEETS.remove(name);
    }

    private static boolean build(ResourceLocation name, Sheet sheet) {
        try {
            NativeImage image = sheet.composer.compose();
            if (image == null) return sheet.registered;
            SHEETS.put(name, sheet);
            upload.accept(name, image);
            sheet.registered = true;
        } catch (IOException | RuntimeException | LinkageError e) {
            SHEETS.put(name, sheet); // tried again at the next reload, not at every bind
            LoggerFactory.getLogger("LegacyConnector/Textures").warn("Could not compose {}: {}", name, e.toString());
        }
        return sheet.registered;
    }

    static void reload() {
        for (var e : List.copyOf(SHEETS.entrySet())) build(e.getKey(), e.getValue());
    }

    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> reload());
    }

    /** Keeps the GL id: legacy code may hold it. */
    private static void upload(ResourceLocation name, NativeImage image) {
        var textures = Minecraft.getInstance().getTextureManager();
        if (textures.getTexture(name, null) instanceof DynamicTexture old) {
            old.setPixels(image);
            TextureUtil.prepareImage(old.getId(), image.getWidth(), image.getHeight());
            old.upload();
        } else {
            textures.register(name, new DynamicTexture(image));
        }
    }

    /** Unit tests (no GL): the calling thread counts as the render thread and uploads go to {@code sink}. */
    public static AutoCloseable forTests(BiConsumer<ResourceLocation, NativeImage> sink) {
        var oldUpload = upload;
        var oldThread = renderThread;
        SHEETS.clear();
        upload = sink;
        renderThread = () -> true;
        return () -> {
            SHEETS.clear();
            upload = oldUpload;
            renderThread = oldThread;
        };
    }

    /** Unit tests: what the reload listener runs. */
    public static void reloadForTests() {
        reload();
    }
}
