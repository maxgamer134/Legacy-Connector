package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The model manager's own way to read the block state files, for {@link ModelBakeryBlockStateFiles1201Mixin} when somebody asks for them late. */
@Mixin(ModelManager.class)
public interface ModelManagerBlockStatesAccess {
    @Invoker("loadBlockStates")
    static CompletableFuture<Map<Identifier, List<BlockStateModelLoader.LoadedJson>>> legacyconnector$loadBlockStates(ResourceManager resources, Executor executor) {
        throw new AssertionError();
    }
}
