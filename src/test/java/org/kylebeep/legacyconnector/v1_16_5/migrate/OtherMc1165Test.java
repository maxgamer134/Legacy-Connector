package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.math.Transformation;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Single 1.16 members ({@link OtherMc1165}), chunk statuses ({@link ChunkStatuses1165}), the shulker lid box and the recipe builder helpers. */
class OtherMc1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rightRotationIsACopy() {
        Quaternionf right = new Quaternionf().rotateY(1.0F);
        var t = new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1, 1, 1), right);
        Quaternionf got = OtherMc1165.getRightRot(t);
        assertTrue(got.equals(right, 1.0E-5F));
        got.set(0, 0, 0, 1);
        assertTrue(OtherMc1165.getRightRot(t).equals(right, 1.0E-5F), "the transformation keeps its own");
    }

    @Test
    void objectivesAreMadeOnce() {
        Scoreboard board = new Scoreboard();
        var made = OtherMc1165.getOrCreateObjective(board, "kills");
        assertSame(ObjectiveCriteria.DUMMY, made.getCriteria());
        assertEquals("kills", made.getDisplayName().getString());
        assertSame(made, OtherMc1165.getOrCreateObjective(board, "kills"));
    }

    @Test
    void fullCellsOfAShape() {
        VoxelShape half = Shapes.box(0, 0, 0, 0.5, 1, 1);
        assertTrue(OtherMc1165.isFullWide(half, 0.25, 0.5, 0.5));
        assertFalse(OtherMc1165.isFullWide(half, 0.75, 0.5, 0.5));
        VoxelShape stairs = Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0, 0.5, 1, 1));
        assertTrue(OtherMc1165.isFullWide(stairs, 0.75, 0.25, 0.5));
        assertFalse(OtherMc1165.isFullWide(stairs, 0.75, 0.75, 0.5));
        assertTrue(OtherMc1165.isFullWide(stairs, 0.25, 0.75, 0.5));
    }

    @Test
    void levelSettingsKeepTheirDataPacks() {
        var packs = new DataPackConfig(List.of("vanilla", "mod"), List.of());
        var settings = OtherMc1165.newLevelSettings("w", GameType.CREATIVE, false, Difficulty.HARD, true, new GameRules(), packs);
        assertEquals(GameType.CREATIVE, settings.gameType());
        assertEquals(List.of("vanilla", "mod"), settings.getDataConfiguration().dataPacks().getEnabled());
        assertNull(OtherMc1165.notSet(), "1.17's previous game mode when there is none");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void notSetAsAMapKey() {
        Map modes = new EnumMap<>(GameType.class);
        OtherMc1165.putNotSet(modes, GameType.SURVIVAL, "survival");
        assertNull(OtherMc1165.putNotSet(modes, OtherMc1165.notSet(), "survival"), "an EnumMap leaves NOT_SET out");
        assertEquals(Map.of(GameType.SURVIVAL, "survival"), modes);
        assertNull(modes.get(null));
        Map any = new HashMap<>();
        OtherMc1165.putNotSet(any, OtherMc1165.notSet(), "none");
        assertEquals("none", any.get(null), "a hash map keeps it as 1.16 kept the constant");
    }

    @Test
    void chunkStatusDistancesAroundAFullChunk() {
        assertEquals(0, ChunkStatuses1165.getDistance(ChunkStatus.FULL));
        assertSame(ChunkStatus.FULL, ChunkStatuses1165.getStatusAroundFullChunk(0));
        assertSame(ChunkStatus.FULL, ChunkStatuses1165.getStatusAroundFullChunk(-1));
        int max = ChunkStatuses1165.maxDistance();
        assertTrue(max > ChunkStatuses1165.getDistance(ChunkStatus.FEATURES));
        assertSame(ChunkStatus.EMPTY, ChunkStatuses1165.getStatusAroundFullChunk(max + 1));
        for (int d = 0; d < max; d++) {
            ChunkStatus status = ChunkStatuses1165.getStatusAroundFullChunk(d);
            assertTrue(ChunkStatuses1165.getDistance(status) >= d, "a status needed at distance " + d + " is needed that far");
        }
    }

    @Test
    void shulkerLidNeedsHalfTheNextBlock() {
        BlockPos pos = new BlockPos(10, 64, -3);
        assertEquals(new AABB(10, 65, -3, 11, 65.5, -2), ShulkerSharedHelper1165.openBoundingBox(pos, Direction.UP));
        assertEquals(new AABB(10, 63.5, -3, 11, 64, -2), ShulkerSharedHelper1165.openBoundingBox(pos, Direction.DOWN));
        assertEquals(new AABB(11, 64, -3, 11.5, 65, -2), ShulkerSharedHelper1165.openBoundingBox(pos, Direction.EAST));
    }

    @Test
    void shapelessBuilderTakesTagsAndCounts() {
        var builder = RecipeBuilders1165.newShapeless(net.minecraft.world.item.Items.STICK, 4);
        assertSame(builder, RecipeBuilders1165.requires(builder,
                org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171.of(net.minecraft.tags.ItemTags.PLANKS)));
        assertEquals(net.minecraft.world.item.Items.STICK, builder.getResult());
    }
}
