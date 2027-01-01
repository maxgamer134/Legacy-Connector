package org.kylebeep.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Decorators a 1.17 mod builds on the game's counting and height bases: its count or height is asked, the rest is as 1.17.1 did it. */
class ModDecorators1171Test {
    private static final BlockPos AT = new BlockPos(5, 70, -9);

    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Times extends RepeatingDecorator1171<NoneDecoratorConfiguration1171> {
        private final int times;

        Times(int times) {
            super(NoneDecoratorConfiguration1171.CODEC);
            this.times = times;
        }

        @Override
        protected int count(Random random, NoneDecoratorConfiguration1171 config, BlockPos pos) {
            return pos.equals(AT) ? times : 99;
        }
    }

    private static final class Higher extends VerticalDecorator1171<NoneDecoratorConfiguration1171> {
        Higher() {
            super(NoneDecoratorConfiguration1171.CODEC);
        }

        @Override
        protected int y(DecorationContext1171 context, Random random, NoneDecoratorConfiguration1171 config, int y) {
            return y + 3;
        }
    }

    @Test
    void theSamePlaceAsOftenAsTheModCounts() {
        for (int times : new int[] {-1, 0, 1, 4}) {
            assertEquals(java.util.Collections.nCopies(Math.max(0, times), AT),
                    new Times(times).getPositions(null, new Random(1), NoneDecoratorConfiguration1171.INSTANCE, AT).toList());
        }
    }

    @Test
    void onlyTheHeightChanges() {
        assertEquals(List.of(new BlockPos(5, 73, -9)), new Higher().getPositions(null, new Random(1), NoneDecoratorConfiguration1171.INSTANCE, AT).toList());
    }

    @Test
    void runsAsTheModsOwnPlacement() {
        var modifiers = new Times(4).configured(NoneDecoratorConfiguration1171.INSTANCE).modifiers();
        assertEquals(1, modifiers.size());
        assertInstanceOf(Placements1171.ModDecorator.class, modifiers.get(0));
    }
}
