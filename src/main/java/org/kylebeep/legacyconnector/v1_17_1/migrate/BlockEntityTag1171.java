package org.kylebeep.legacyconnector.v1_17_1.migrate;

import java.lang.invoke.MethodType;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;

/** The first data of a block entity as 1.17.1 and before sent it. */
public final class BlockEntityTag1171 {
    private BlockEntityTag1171() {}

    /**
     * {@code super.getUpdateTag()}: what the parent answers now, with the kind and the place, which every block entity of the game wrote up to 1.17.1
     * ({@code saveMetadata}) and none since 1.18.
     */
    public static CompoundTag superUpdateTag(BlockEntity entity) {
        CompoundTag tag;
        try {
            tag = (CompoundTag) SuperCalls.superMethod(entity, SuperCalls.superCaller(entity, "getUpdateTag()Lnet/minecraft/nbt/CompoundTag;"), "getUpdateTag",
                    MethodType.methodType(CompoundTag.class, HolderLookup.Provider.class)).invokeExact(MiddleCompat.providerOf(entity));
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
        var kind = BlockEntityType.getKey(entity.getType());
        if (kind != null) tag.putString("id", kind.toString());
        var at = entity.getBlockPos();
        tag.putInt("x", at.getX());
        tag.putInt("y", at.getY());
        tag.putInt("z", at.getZ());
        return tag;
    }
}
