package legacyconnector.v1_7_10.net.minecraft;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.NewerSounds;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** What an old mod reads of a block that came after its game (#751). */
class LaterBlockTraits1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aSoundIsSortedByTheWordsOfItsName() {
        assertEquals(NewerSounds.Kind.WOOD, NewerSounds.ofSound("block.cherry_wood.break"));
        assertEquals(NewerSounds.Kind.SAND, NewerSounds.ofSound("block.soul_sand.break"));
        assertEquals(NewerSounds.Kind.STONE, NewerSounds.ofSound("block.mud_bricks.break"));
        assertEquals(NewerSounds.Kind.STONE, NewerSounds.ofSound("block.deepslate.break"));
        assertEquals(NewerSounds.Kind.METAL, NewerSounds.ofSound("block.netherite_block.break"));
        assertEquals(NewerSounds.Kind.CLOTH, NewerSounds.ofSound("block.wool.break"));
    }

    @Test
    void aLaterBlockSoundsAndSlidesAsItDoesToday() {
        Block planks = BlockBridge.legacyBlock(Blocks.CHERRY_PLANKS.defaultBlockState());
        assertSame(Block.soundTypeWood, planks.stepSound);
        assertEquals(0.6F, planks.slipperiness);
        Block ice = BlockBridge.legacyBlock(Blocks.BLUE_ICE.defaultBlockState());
        assertEquals(Blocks.BLUE_ICE.getFriction(), ice.slipperiness);
        assertSame(Block.soundTypeGlass, ice.stepSound);
    }
}
