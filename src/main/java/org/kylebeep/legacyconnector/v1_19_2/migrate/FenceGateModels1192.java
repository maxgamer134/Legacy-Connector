package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.lang.reflect.Method;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.data.models.blockstates.BlockStateGenerator;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/** {@code BlockModelGenerators.createFenceGate} of 1.14 to 1.19.2; the method is package-private, so it is looked up on first use. */
public final class FenceGateModels1192 {
    private FenceGateModels1192() {
    }

    private static final class Target {
        static final Method METHOD;

        static {
            try {
                METHOD = BlockModelGenerators.class.getDeclaredMethod("createFenceGate", Block.class, Identifier.class, Identifier.class, Identifier.class,
                        Identifier.class, boolean.class);
                METHOD.setAccessible(true);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** The models in the original's order (open, closed, open in a wall, closed in a wall), their UVs locked. */
    public static BlockStateGenerator createFenceGate(Block gate, Identifier open, Identifier closed, Identifier wallOpen, Identifier wallClosed) {
        try {
            return (BlockStateGenerator) Target.METHOD.invoke(null, gate, open, closed, wallOpen, wallClosed, true);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
