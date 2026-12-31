package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import testmod1122.MoreOverrides1122;

/** More overrides of 1.12.2 mods that nothing called, or only a part of the ways that did. */
class MoreOverrides1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);
    private static java.lang.reflect.Field type;
    private static Object before;
    private static int names;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        GameForTests.entities();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        for (var f : TileEntityBridge1122.class.getDeclaredFields()) {
            if (BlockEntityType.class.isAssignableFrom(f.getType())) type = f;
        }
        type.setAccessible(true);
        before = type.get(null);
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private static Legacy1122PlainBlock host(Block block) {
        block.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("more_overrides", "b" + names++));
        var modern = new Legacy1122PlainBlock(block, BlockBehaviour.Properties.of());
        block.mcc$modern = modern;
        return modern;
    }

    @Test
    void twoBlocksThatAnswerEachOtherEnd() throws Exception {
        var echo = new MoreOverrides1122.Echo();
        var state = host(echo).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state, AT.above(), state)).withWorldData().withServer();
        var properties = Allocated.of(net.minecraft.server.dedicated.DedicatedServerProperties.class);
        Allocated.set(properties, net.minecraft.server.dedicated.DedicatedServerProperties.class, "maxChainedNeighborUpdates", 1000);
        var settings = Allocated.of(net.minecraft.server.dedicated.DedicatedServerSettings.class);
        Allocated.set(settings, net.minecraft.server.dedicated.DedicatedServerSettings.class, "properties", properties);
        Allocated.set(level.getServer(), net.minecraft.server.dedicated.DedicatedServer.class, "settings", settings);
        WorldBridge1122.wrap((Level) level).updateObservingBlocksAt(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 65, 2), echo);
        assertEquals(1000, echo.told, "told until the server's limit");
    }

    private static CompoundTag facing(EnumFacing side) {
        var tag = new CompoundTag();
        tag.putInt("side", side.getIndex());
        return tag;
    }

    /** In a chunk being generated the machine is made later: it is turned then, also after the chunk was saved and read again. */
    @Test
    void aMachineOfAPlacedStructureTurnsWithIt() throws Exception {
        var block = host(new MoreOverrides1122.MachineBlock());
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, block).build(null));
        var state = block.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state));
        var placed = new Legacy1122BlockEntity(AT, state);
        placed.loadWithComponents(facing(EnumFacing.NORTH), level.registryAccess());
        placed.mcc$turned(Mirror.LEFT_RIGHT, Rotation.CLOCKWISE_90);
        assertNull(placed.mcc$legacyIfPresent());
        var read = new Legacy1122BlockEntity(AT, state);
        read.loadWithComponents(placed.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        for (var host : List.of(placed, read)) {
            host.setLevel(level);
            assertEquals(EnumFacing.WEST, ((MoreOverrides1122.Machine) host.legacy()).side); // north, mirrored south, turned west
        }
        // made and turned: saved as it stands, and not turned again
        var again = new Legacy1122BlockEntity(AT, state);
        again.loadWithComponents(read.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        again.setLevel(level);
        assertEquals(EnumFacing.WEST, ((MoreOverrides1122.Machine) again.legacy()).side);
        // in a level that is there already it turns at once
        again.mcc$turned(Mirror.NONE, Rotation.CLOCKWISE_180);
        assertEquals(EnumFacing.EAST, ((MoreOverrides1122.Machine) again.legacy()).side);
    }

    @Test
    void aFallingBlockHearsThatItLandedOrBroke() throws Exception {
        var lamp = new MoreOverrides1122.Lamp();
        var modern = host(lamp);
        var level = BlocksLevel.of(Map.of());
        var falling = new FallingBlockEntity(EntityType.FALLING_BLOCK, level);
        modern.onLand(level, AT, modern.defaultBlockState(), Blocks.WATER.defaultBlockState(), falling);
        modern.onBrokenAfterFall(level, AT, falling); // no room: 1.12.2 only dropped it
        Allocated.set(falling, FallingBlockEntity.class, "cancelDrop", true);
        modern.onBrokenAfterFall(level, AT, falling);
        assertEquals(List.of("landed 64 true true", "broke 64"), lamp.heard);
    }

    @Test
    void aBlockSaysWhetherTheChestUnderItOpens() throws Exception {
        for (boolean shut : new boolean[] {true, false}) {
            var modern = host(new MoreOverrides1122.Lid(shut));
            var level = BlocksLevel.of(Map.of(AT, modern.defaultBlockState()));
            assertEquals(shut, ((SolidFaces) modern).mcc$shutsChest(modern.defaultBlockState(), level, AT));
        }
        var plain = host(new Block(Material.ROCK));
        assertEquals(true, ((SolidFaces) plain).mcc$shutsChest(plain.defaultBlockState(), BlocksLevel.of(Map.of()), AT), "its solid bottom");
    }

    @Test
    void aBlockSaysWhetherItHoldsTheMaterial() throws Exception {
        var box = new AxisAlignedBB(1.2, 64.2, 2.2, 1.8, 64.8, 2.8);
        for (Boolean water : new Boolean[] {true, false, null}) {
            var modern = host(new MoreOverrides1122.Basin(water));
            var world = WorldBridge1122.wrap((Level) BlocksLevel.of(Map.of(AT, modern.defaultBlockState())).withServer());
            assertEquals(water != null && water, world.isMaterialInBB(box, Material.WATER));
            assertTrue(world.isMaterialInBB(box, Material.ROCK));
            assertFalse(world.isMaterialInBB(box, Material.LAVA));
        }
    }
}
