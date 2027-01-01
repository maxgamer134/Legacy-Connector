package org.kylebeep.legacyconnector.mixin;

import java.io.Closeable;
import java.io.IOException;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Until 1.18.2 a resource was {@code Closeable}, and mods keep them in lists, maps and fields of that type and close them there, where no call names the
 * resource's own class (a list that closes what is in it casts each to {@code Closeable}). Since 1.19 a resource holds no open stream: there is nothing to
 * close, and a mod's own resource ({@code LegacyResource1182}) has its own {@code close()}.
 */
@Mixin(Resource.class)
public abstract class ResourceCloseable1182Mixin implements Closeable {
    @Override
    public void close() throws IOException {
    }
}
