package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The box a block entity is drawn in: its own answer, else Forge's default. */
class RenderBox1201Test {
    private static final BlockPos POS = new BlockPos(10, 20, 30);

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Machine extends BarrelBlockEntity implements RenderBox1201.Own {
        static final AABB BOX = new AABB(0, 0, 0, 5, 9, 5);

        Machine() {
            super(POS, Blocks.BARREL.defaultBlockState());
        }

        @Override
        public AABB getRenderBoundingBox() {
            return BOX;
        }
    }

    @Test
    void aMachinesOwnBoxIsTheRenderers() {
        assertSame(Machine.BOX, RenderBox1201.ofRenderer(null, new Machine()));
        assertEquals(new AABB(POS), RenderBox1201.standard(new Machine()), "super.getRenderBoundingBox() is the default, not the override");
    }

    /** A mod's chest under the game's chest renderer: LevelRenderer asked the block entity, never the renderer. */
    @Test
    void theTilesOwnBoxCountsWhateverRendererDrawsIt() throws java.io.IOException {
        AABB games = new AABB(POS);
        assertSame(Machine.BOX, RenderBox1201.seen(new Machine(), () -> games));
        assertSame(games, RenderBox1201.seen(new BarrelBlockEntity(POS, Blocks.BARREL.defaultBlockState()), () -> games));
        // the one place NeoForge asks, which the mixin wraps
        var hooks = new org.objectweb.asm.tree.ClassNode();
        try (var in = RenderBox1201Test.class.getClassLoader().getResourceAsStream("net/neoforged/neoforge/client/ClientHooks.class")) {
            new org.objectweb.asm.ClassReader(in).accept(hooks, 0);
        }
        long asked = hooks.methods.stream().filter(m -> m.name.equals("isBlockEntityRendererVisible")).flatMap(m -> java.util.stream.StreamSupport.stream(m.instructions.spliterator(), false))
                .filter(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals("net/minecraft/client/renderer/blockentity/BlockEntityRenderer")
                        && c.name.equals("getRenderBoundingBox") && c.desc.equals("(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/world/phys/AABB;")).count();
        assertEquals(1, asked);
    }

    @Test
    void theDefaultFollowsTheBlock() {
        assertEquals(new AABB(POS), RenderBox1201.of(new BarrelBlockEntity(POS, Blocks.BARREL.defaultBlockState())));
        assertEquals(new AABB(9, 20, 29, 12, 22, 32), RenderBox1201.of(new ChestBlockEntity(POS, Blocks.CHEST.defaultBlockState())));
        assertTrue(RenderBox1201.of(new SignBlockEntity(POS, Blocks.OAK_SIGN.defaultBlockState())).isInfinite(), "no collision shape: always drawn");
    }
}
