package org.kylebeep.legacyconnector.core.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.pack.GeneratedPackOrder;

/**
 * Forge's own pictures and shader under the names they had up to 1.20.1 ({@code forge:textures/gui/icons.png}). NeoForge ships them as {@code neoforge:...},
 * so a mod that draws one by its old name got the missing texture. Served from the generated asset pack as today's file (resource packs included), unless
 * another pack or mod brings a file of the old name: that one is used.
 *
 * <p>The list is the files of Forge 1.14.4, 1.15.2, 1.16.5, 1.18.2, 1.19.2 and 1.20.1 that NeoForge 21.1.268 has with the same bytes in every version that had
 * them; the shader's {@code .json} differs by the namespace of the two programs it names. Forge's models have files of their own in {@code assets/forge/models}. Gone
 * without a successor: {@code textures/gui/forge.png}, and 1.14.4's {@code textures/items/bucket_fluid.png} and {@code vanilla_bucket_cover_mask.png}.
 */
public final class ForgeOwnTextures {
    static final List<String> PATHS = List.of("textures/gui/icons.png", "textures/gui/version_check_icons.png", "textures/gui/experimental_warning.png",
            "textures/white.png", "textures/block/milk_still.png", "textures/block/milk_still.png.mcmeta", "textures/block/milk_flowing.png",
            "textures/block/milk_flowing.png.mcmeta", "textures/item/mask/bucket_fluid.png", "textures/item/mask/bucket_fluid_cover.png",
            "textures/item/mask/bucket_fluid_drip.png", "textures/item/mask/bucket_fluid_cover_drip.png",
            "shaders/core/rendertype_entity_unlit_translucent.json", "shaders/core/rendertype_entity_unlit_translucent.vsh",
            "shaders/core/rendertype_entity_unlit_translucent.fsh");

    private ForgeOwnTextures() {}

    public static void register() {
        GeneratedPack.addLateContributor((type, out) -> {
            if (type == PackType.CLIENT_RESOURCES) contribute(out, () -> Minecraft.getInstance().getResourceManager());
        });
    }

    static void contribute(Map<String, Supplier<byte[]>> out, Supplier<ResourceManager> resources) {
        for (String path : PATHS) out.putIfAbsent("assets/forge/" + path, () -> read(resources.get(), path));
    }

    static byte[] read(ResourceManager resources, String path) {
        // the generated pack lies above the mods' jars, so their own file of this name has to be asked for here; the last of the stack is the topmost
        List<Resource> own = resources.getResourceStack(ResourceLocation.fromNamespaceAndPath("forge", path));
        for (int i = own.size() - 1; i >= 0; i--) {
            if (!own.get(i).sourcePackId().equals(GeneratedPackOrder.ASSETS)) return bytes(own.get(i));
        }
        ResourceLocation now = ResourceLocation.fromNamespaceAndPath("neoforge", path);
        return bytes(resources.getResource(now).orElseThrow(() -> new UncheckedIOException(new java.io.FileNotFoundException(now.toString()))));
    }

    private static byte[] bytes(Resource resource) {
        try (InputStream in = resource.open()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
