package legacyconnector.v1_20_1.net.minecraftforge.client.textures;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Forge 1.20.1's registry of custom sprite loaders, filled by {@code RegisterTextureAtlasSpriteLoadersEvent}. */
public final class TextureAtlasSpriteLoaderManager {
    private static final Map<ResourceLocation, ITextureAtlasSpriteLoader> LOADERS = new ConcurrentHashMap<>();

    private TextureAtlasSpriteLoaderManager() {}

    @Nullable
    public static ITextureAtlasSpriteLoader get(ResourceLocation id) {
        return LOADERS.get(id);
    }

    /** Layer: adds a loader; false when the id is taken. */
    public static boolean mcc$register(ResourceLocation id, ITextureAtlasSpriteLoader loader) {
        return LOADERS.putIfAbsent(id, loader) == null;
    }

    /** Layer: whether any legacy mod registered a loader (the atlas loading hook is skipped otherwise). */
    public static boolean mcc$any() {
        return !LOADERS.isEmpty();
    }
}
