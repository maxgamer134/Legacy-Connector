package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * Whether a block was an {@code ITileEntityProvider} in Forge 36, and what its {@code newBlockEntity(world)} makes: what the defaults of Forge's
 * {@code hasTileEntity} and {@code createTileEntity} answer, which a mod reaches with a super call. The stage makes every block with a
 * {@code createTileEntity} an {@code EntityBlock}, so that interface does not tell, and its {@code newBlockEntity(pos, state)} leads back to the caller.
 */
final class TileProvider1165 {
    private TileProvider1165() {}

    /** {@code old}: the mod's {@code newBlockEntity(world)}; {@code placed}: the one of a game or newer library class, called on that class alone. */
    private record Provider(boolean is, MethodHandle old, MethodHandle placed) {}

    private static final ClassValue<Provider> PROVIDERS = new ClassValue<>() {
        @Override
        protected Provider computeValue(Class<?> type) {
            boolean stage = false;
            for (Class<?> c = type; c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) {
                MethodHandle old = old(c);
                if (old != null) return new Provider(true, old, null);
                if (OwnMethods1201.declared(c, "createTileEntity", BlockEntity.class, BlockState.class, BlockGetter.class) != null) {
                    stage = true; // its newBlockEntity(pos, state) is the stage's
                } else if (OwnMethods1201.declared(c, "newBlockEntity", BlockEntity.class, BlockPos.class, BlockState.class) != null) {
                    return new Provider(true, null, placed(c));
                }
            }
            return new Provider(!stage && EntityBlock.class.isAssignableFrom(type), null, null);
        }
    };

    private static MethodHandle old(Class<?> c) {
        if (!OwnMethods1201.belowTheGame(c)) return null;
        MethodHandle own = OwnMethods1201.declared(c, "newBlockEntity", BlockEntity.class, BlockGetter.class);
        if (own != null) return own;
        for (Class<?> i : c.getInterfaces()) {
            MethodHandle inherited = old(i);
            if (inherited != null) return inherited;
        }
        return null;
    }

    private static MethodHandle placed(Class<?> c) {
        try {
            return MethodHandles.privateLookupIn(c, MethodHandles.lookup()).findSpecial(c, "newBlockEntity",
                    MethodType.methodType(BlockEntity.class, BlockPos.class, BlockState.class), c);
        } catch (ReflectiveOperationException e) {
            return null; // abstract there: nothing to call
        }
    }

    static boolean is(Block block) {
        return PROVIDERS.get(block.getClass()).is();
    }

    static BlockEntity make(Block block, BlockState state, BlockGetter world) {
        Provider p = PROVIDERS.get(block.getClass());
        if (p.old() != null) return (BlockEntity) OwnMethods1201.invoke(p.old(), block, world);
        return p.placed() == null ? null : (BlockEntity) OwnMethods1201.invoke(p.placed(), block, BlockEntity1165.pos((Object) null), state);
    }
}
