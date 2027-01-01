package legacyconnector.v1_12_2.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's data key of the shown skin layers: id 13, a byte of the layers' masks. */
class PlayerModelFlag1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    @SuppressWarnings("unchecked")
    void theKeyReadsTheShownSkinLayers() throws Exception {
        assertEquals(13, EntityPlayer.PLAYER_MODEL_FLAG.getId());
        assertEquals(DataSerializers.BYTE, EntityPlayer.PLAYER_MODEL_FLAG.getSerializer());
        var modern = AServerPlayer.of(BlocksLevel.of(java.util.Map.of()), GameType.SURVIVAL);
        var field = Player.class.getDeclaredField("DATA_PLAYER_MODE_CUSTOMISATION");
        field.setAccessible(true);
        var key = (EntityDataAccessor<Byte>) field.get(null);
        var player = new EntityPlayerMP(modern);
        modern.getEntityData().set(key, (byte) 0);
        assertEquals((byte) 0, player.getDataManager().get(EntityPlayer.PLAYER_MODEL_FLAG).byteValue());
        modern.getEntityData().set(key, (byte) 0x41);
        assertEquals((byte) 0x41, player.getDataManager().get(EntityPlayer.PLAYER_MODEL_FLAG).byteValue(), "cape and hat");
    }
}
