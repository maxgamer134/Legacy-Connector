package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** What a mod's refusal of a chunk's animals leaves with the chunk. The events that lead to it: PopulationEvents1710Test, PopulationEvents1122Test. */
public class RefusedAnimalsTest {
    /** Refusals are kept while this is open, as in the game. */
    public interface Kept extends AutoCloseable {
        @Override void close();
    }

    private static AttachmentType<Boolean> registered;

    public static Kept keep() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        if (registered == null) registered = Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES, ResourceLocation.fromNamespaceAndPath("legacyconnector", "refused_animals"), RefusedAnimals.make());
        var before = RefusedAnimals.type;
        RefusedAnimals.type = () -> registered;
        return () -> RefusedAnimals.type = before;
    }

    @Test
    void aRefusalIsSavedWithTheChunkAndUsedOnce() throws Exception {
        try (var kept = keep()) {
            var region = GenRegionForTests.empty();
            RefusedAnimals.refuse(region, 1, 0);
            var saved = region.getChunk(1, 0).writeAttachmentsToNBT(RegistryAccess.EMPTY);
            var later = GenRegionForTests.empty().getChunk(1, 0);
            assertFalse(RefusedAnimals.take(later));
            later.readAttachmentsFromNBT(RegistryAccess.EMPTY, saved);
            assertTrue(RefusedAnimals.take(later));
            assertFalse(RefusedAnimals.take(later));
            assertFalse(RefusedAnimals.take(region.getChunk(0, 0)));
        }
    }

    /** The step that puts the animals into a new chunk. */
    @Test
    void theGamesStepIsLeftOutOnceForARefusedChunk() throws Exception {
        var step = Class.forName("org.kylebeep.legacyconnector.mixin.ChunkStatusTasksLegacyGuardMixin").getDeclaredMethod("legacyconnector$spawn",
                net.minecraft.world.level.chunk.ChunkGenerator.class, net.minecraft.server.level.WorldGenRegion.class,
                com.llamalad7.mixinextras.injector.wrapoperation.Operation.class);
        step.setAccessible(true);
        try (var kept = keep()) {
            var region = GenRegionForTests.empty();
            int[] ran = new int[1];
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> games = args -> {
                ran[0]++;
                return null;
            };
            RefusedAnimals.refuse(region, 0, 0);
            step.invoke(null, null, region, games);
            org.junit.jupiter.api.Assertions.assertEquals(0, ran[0]);
            step.invoke(null, null, region, games);
            org.junit.jupiter.api.Assertions.assertEquals(1, ran[0]);
        }
    }
}
