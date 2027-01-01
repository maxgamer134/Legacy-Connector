package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's local difficulty counts how long players have been in the chunk, also when the game hands the chunk out under its read-only cover. */
class LocalDifficultyInhabited1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static float difficultyOf(Difficulty difficulty) throws Exception {
        LevelChunk modern = Allocated.of(LevelChunk.class);
        Allocated.set(modern, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        modern.setInhabitedTime(3600000L);
        ImposterProtoChunk handed = Allocated.of(ImposterProtoChunk.class);
        Allocated.set(handed, ImposterProtoChunk.class, "wrapped", modern);
        LevelAccessor level = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getChunk" -> handed;
                    case "getDifficulty" -> difficulty;
                    default -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
                });
        World world = new World(level) {
            @Override
            public float getCurrentMoonPhaseFactor() {
                return 0.0F;
            }
        };
        return world.func_147473_B(3, 64, 5);
    }

    @Test
    void aChunkLivedInForFiftyHoursCountsInFull() throws Exception {
        assertEquals(1.0F, difficultyOf(Difficulty.HARD), 0.0001F);
        assertEquals(0.75F, difficultyOf(Difficulty.NORMAL), 0.0001F);
        assertEquals(0.375F, difficultyOf(Difficulty.EASY), 0.0001F);
    }
}
