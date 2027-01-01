package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;

/** What clients are told about a tile entity: getUpdatePacket on a block update, getUpdateTag with the chunk (both 1.9.4 to 1.12.2), 1.8.9's one packet for both. */
class TileUpdates1122Test {
    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private static final BlockPos AT = new BlockPos(3, 64, 5);

    /** Saves something and tells nobody. */
    private static class Neither extends TileEntity {
        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            tag.setInteger("secret", 7);
            return super.writeToNBT(tag);
        }
    }

    private static class OnlyTag extends Neither {
        @Override
        public NBTTagCompound getUpdateTag() {
            return writeToNBT(new NBTTagCompound());
        }
    }

    private static class OnlyPacket extends Neither {
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("shown", 3);
            return new SPacketUpdateTileEntity(pos, 5, tag);
        }
    }

    private static class Failing extends Neither {
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() {
            throw new IllegalStateException("on purpose");
        }
    }

    /** As the loader leaves a 1.8.9 tile entity: its getDescriptionPacket has this name. */
    private static class Of189 extends Neither {
        @Override
        public legacyconnector.v1_12_2.net.minecraft.network.Packet mcc$getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("shown", 4);
            return new SPacketUpdateTileEntity(pos, 0, tag);
        }
    }

    private static Legacy1122BlockEntity host(TileEntity te) {
        var host = new Legacy1122BlockEntity(AT, Blocks.STONE.defaultBlockState());
        host.mcc$setLegacy(te);
        try {
            host.setLevel(org.kylebeep.legacyconnector.BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState())).withWorldData());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return host;
    }

    private static CompoundTag chunkTag(TileEntity te) {
        return host(te).getUpdateTag(net.minecraft.core.RegistryAccess.EMPTY).getCompound("legacy");
    }

    @Test
    void withNeitherOnlyThePlaceGoesWithTheChunkAndNothingAfterwards() {
        CompoundTag tag = chunkTag(new Neither());
        assertFalse(tag.contains("secret"), tag.toString());
        assertEquals(3, tag.getInt("x"));
        assertEquals(64, tag.getInt("y"));
        assertEquals(5, tag.getInt("z"));
        assertNull(host(new Neither()).getUpdatePacket());
    }

    @Test
    void whatForgeKeepsWithItGoesToo() {
        var te = new Neither();
        te.getTileData().setInteger("mine", 2);
        assertEquals(2, chunkTag(te).getCompound("ForgeData").getInt("mine"));
    }

    @Test
    void theTagIsForTheChunkOnly() {
        assertEquals(7, chunkTag(new OnlyTag()).getInt("secret"));
        assertNull(host(new OnlyTag()).getUpdatePacket());
    }

    @Test
    void thePacketIsForBlockUpdatesOnly() {
        assertFalse(chunkTag(new OnlyPacket()).contains("secret"));
        assertFalse(chunkTag(new OnlyPacket()).contains("shown"));
        assertEquals(3, sent(host(new OnlyPacket()).getUpdatePacket()).getInt("shown"));
    }

    @Test
    void onePacketThatFailsSendsNothing() {
        assertNull(host(new Failing()).getUpdatePacket());
    }

    private static CompoundTag sent(Object packet) {
        return assertInstanceOf(ClientboundBlockEntityDataPacket.class, packet).getTag().getCompound("mcc$packet");
    }

    /** 1.8.9 sent the same packet after the chunk. */
    @Test
    void aTileOf189SendsItsPacketAfterTheChunk() throws ReflectiveOperationException {
        assertTrue(host(new Of189()).getUpdateTag(net.minecraft.core.RegistryAccess.EMPTY).isEmpty(), "nothing in the chunk itself");
        assertEquals(4, sent(host(new Of189()).getUpdatePacket()).getInt("shown"));
        var packets = Class.forName("org.kylebeep.legacyconnector.v1_8_9.bridge.TileDescriptions189").getDeclaredMethod("packets", java.util.Collection.class);
        packets.setAccessible(true);
        List<?> after = (List<?>) packets.invoke(null, List.of(host(new Of189()), host(new Neither()), host(new OnlyPacket())));
        assertEquals(1, after.size(), "later versions send theirs on block updates only");
        assertEquals(4, sent(after.get(0)).getInt("shown"));
    }

    /** The game's own kinds that show what they save say so themselves. */
    @Test
    void beaconGatewayAndStructureBlockSendWhatTheySave() {
        for (TileEntity te : List.of(new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon(),
                new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndGateway(), new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityStructure())) {
            assertEquals(te.writeToNBT(new NBTTagCompound()), te.getUpdateTag(), te.getClass().getSimpleName());
            assertTrue(te.getUpdateTag().getKeySet().size() > 3, te.getClass().getSimpleName());
        }
    }
}
