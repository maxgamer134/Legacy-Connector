package legacyconnector.v1_20_1.net.minecraftforge.client.event;

import legacyconnector.v1_20_1.net.minecraftforge.client.textures.ITextureAtlasSpriteLoader;
import legacyconnector.v1_20_1.net.minecraftforge.client.textures.TextureAtlasSpriteLoaderManager;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;

/**
 * Forge 1.20.1's custom sprite loader registration (mod bus). Posted to each legacy mod on its own bus when NeoForge registers sprite source types, early in
 * client start, where Forge posted it, before the first atlas loads.
 */
public class RegisterTextureAtlasSpriteLoadersEvent extends Event implements IModBusEvent {
    private final String namespace;

    public RegisterTextureAtlasSpriteLoadersEvent(String namespace) {
        this.namespace = namespace;
    }

    public void register(String name, ITextureAtlasSpriteLoader loader) {
        Identifier key = Identifier.fromNamespaceAndPath(namespace != null ? namespace : legacyconnector.v1_20_1.ForgeApiTail1201.activeNamespace(net.neoforged.fml.ModLoadingContext.get()), name);
        if (!TextureAtlasSpriteLoaderManager.mcc$register(key, loader)) {
            throw new IllegalStateException("Duplicate texture atlas sprite loader registration " + key);
        }
    }
}
