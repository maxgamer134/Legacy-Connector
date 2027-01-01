package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.junit.jupiter.api.Test;

/** A level without vanilla strongholds is answered before the method that places them, which ModernFix wraps with a saved list. */
class StructureStateStrongholds1165MixinTest {
    private static final HolderOwner<StructureSet> OWNER = new HolderOwner<>() {};

    @Test
    void onlyTheVanillaStrongholdsOfSuchALevelHaveNoPlaces() throws ReflectiveOperationException {
        var handler = StructureStateStrongholdsLegacy1165Mixin.class.getDeclaredMethod("legacyconnector$noVanillaRings1165", ChunkGeneratorStructureState.class, Holder.class,
                ConcentricRingsStructurePlacement.class, Operation.class);
        handler.setAccessible(true);
        var wrap = handler.getAnnotation(WrapOperation.class);
        assertTrue(java.util.Arrays.stream(ChunkGeneratorStructureState.class.getDeclaredMethods()).anyMatch(m -> m.getName().equals(wrap.method()[0])),
                "the caller, not generateRingPositions itself");
        assertNotEquals("generateRingPositions", wrap.method()[0]);
        assertTrue(wrap.at()[0].target().contains(";generateRingPositions("));

        var mixin = new StructureStateStrongholdsLegacy1165Mixin() {};
        CompletableFuture<List<ChunkPos>> saved = CompletableFuture.completedFuture(List.of(new ChunkPos(1, 2)));
        int[] asked = {0};
        Operation<CompletableFuture<List<ChunkPos>>> game = args -> {
            asked[0]++;
            return saved;
        };
        Holder<StructureSet> strongholds = Holder.Reference.createStandAlone(OWNER, BuiltinStructureSets.STRONGHOLDS);
        Holder<StructureSet> villages = Holder.Reference.createStandAlone(OWNER, BuiltinStructureSets.VILLAGES);
        assertSame(saved, handler.invoke(mixin, null, strongholds, null, game));
        mixin.legacyconnector$withoutStrongholds1165();
        assertSame(saved, handler.invoke(mixin, null, villages, null, game));
        assertEquals(2, asked[0]);
        assertEquals(List.of(), ((CompletableFuture<?>) handler.invoke(mixin, null, strongholds, null, game)).join());
        assertEquals(2, asked[0], "nothing asked, so nothing saved");
    }
}
