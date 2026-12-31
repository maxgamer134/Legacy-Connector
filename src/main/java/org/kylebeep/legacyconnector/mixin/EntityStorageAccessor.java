package org.kylebeep.legacyconnector.mixin;

import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the entities read from disk wait to be made on the server thread ({@code v1_7_10/bridge/EntityLoading}). */
@Mixin(EntityStorage.class)
public interface EntityStorageAccessor {
    @Accessor("entityDeserializerQueue")
    ProcessorMailbox<Runnable> legacyconnector$deserializer();
}
