package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter;
import legacyconnector.v1_20_1.net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Questions of 1.20.1 that mods answer and 1.21.1 no longer asks, or asks elsewhere. */
class MoreOldAnswers1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Line extends ServerGamePacketListenerImpl {
        List<Packet<?>> sent;

        Line() {
            super(null, null, null, null);
        }

        @Override
        public void send(Packet<?> packet) {
            sent.add(packet);
        }
    }

    /** Leaves the traveller where it is and notes what it is asked. */
    private static final class Teleporter implements ITeleporter {
        final List<String> asked = new ArrayList<>();
        boolean sound, places = true;

        @Override
        public Entity placeEntity(Entity entity, ServerLevel from, ServerLevel to, float yaw, Function<Boolean, Entity> reposition) {
            asked.add("place");
            return places ? entity : null;
        }

        @Override
        public boolean playTeleportSound(ServerPlayer player, ServerLevel from, ServerLevel to) {
            asked.add("sound");
            return sound;
        }
    }

    @Test
    void theTeleporterDecidesAboutThePortalsSound() throws Exception {
        ServerLevel level = Allocated.of(ServerLevel.class);
        ServerPlayer player = Allocated.of(ServerPlayer.class);
        Line line = Allocated.of(Line.class);
        line.sent = new ArrayList<>();
        Allocated.set(player, Entity.class, "level", level);
        Allocated.set(player, Entity.class, "position", Vec3.ZERO);
        Allocated.set(player, ServerPlayer.class, "connection", line);
        Teleporter teleporter = new Teleporter();
        assertSame(player, DimensionTravel1201.changeDimension(player, level, teleporter));
        assertEquals(List.of("place", "sound"), teleporter.asked);
        assertEquals(List.of(), line.sent);
        teleporter.sound = true;
        DimensionTravel1201.changeDimension(player, level, teleporter);
        assertEquals(1, line.sent.size());
        ClientboundLevelEventPacket packet = (ClientboundLevelEventPacket) line.sent.get(0);
        assertEquals(1032, packet.getType());
        assertFalse(packet.isGlobalEvent());
        // nobody arrived
        teleporter.places = false;
        teleporter.asked.clear();
        DimensionTravel1201.changeDimension(player, level, teleporter);
        assertEquals(List.of("place"), teleporter.asked);
        // before Forge 36 a teleporter had no such question
        teleporter.places = true;
        teleporter.asked.clear();
        DimensionTravel1201.travel(player, level, level, teleporter, portal -> null);
        assertEquals(List.of("place"), teleporter.asked);
    }

    static class Charm extends Item implements LegacyVanishable {
        Charm() {
            super(new Properties());
        }
    }

    static class Idol extends Block implements LegacyVanishable {
        Idol() {
            super(Properties.of());
        }
    }

    @Test
    void anItemMarkedVanishableTakesTheCurse() throws Exception {
        assertTrue(LegacyEnchantmentCategory.VANISHABLE.canEnchant(Allocated.of(Charm.class)));
        BlockItem item = Allocated.of(BlockItem.class);
        Allocated.set(item, BlockItem.class, "block", Allocated.of(Idol.class));
        assertTrue(LegacyEnchantmentCategory.VANISHABLE.canEnchant(item));
        assertTrue(LegacyEnchantmentCategory.VANISHABLE.canEnchant(Items.IRON_PICKAXE));
        assertFalse(LegacyEnchantmentCategory.VANISHABLE.canEnchant(Items.STICK));
    }

    @Test
    void theForcedChunksOfALevelAreShownPerOwner() throws Exception {
        ForcedChunksSavedData data = new ForcedChunksSavedData();
        assertTrue(MemberGaps1201.blockForcedChunks(data).isEmpty());
        assertTrue(new ForgeChunkManager.TicketTracker<BlockPos>().getChunks().isEmpty());
        force(data, "a", new BlockPos(1, 2, 3), 7, false);
        force(data, "a", new BlockPos(1, 2, 3), 8, false);
        force(data, "b", new BlockPos(1, 2, 3), 9, true);
        ForgeChunkManager.TicketTracker<BlockPos> tracker = MemberGaps1201.blockForcedChunks(data);
        assertFalse(tracker.isEmpty());
        assertTrue(MemberGaps1201.entityForcedChunks(data).isEmpty());
        assertEquals(List.of(LongSet.of(7, 8)), List.copyOf(tracker.getChunks().values()));
        assertEquals(List.of(LongSet.of(9)), List.copyOf(tracker.getTickingChunks().values()));
        var a = tracker.getChunks().keySet().iterator().next();
        var b = tracker.getTickingChunks().keySet().iterator().next();
        assertEquals(LongSet.of(7, 8), MemberGaps1201.blockForcedChunks(data).getChunks().get(a), "an owner is found again");
        assertTrue(a.compareTo(b) < 0);
        assertFalse(a.equals(b));
    }

    /** What NeoForge does for a mod's ticket; its owner class and the method are its own. */
    private static void force(ForcedChunksSavedData data, String mod, BlockPos owner, long chunk, boolean ticking) throws ReflectiveOperationException {
        Class<?> type = Class.forName(ForcedChunkManager.class.getName() + "$TicketOwner");
        var made = type.getDeclaredConstructor(ResourceLocation.class, Comparable.class);
        made.setAccessible(true);
        var add = ForcedChunkManager.TicketTracker.class.getDeclaredMethod("add", type, long.class, boolean.class);
        add.setAccessible(true);
        add.invoke(data.getBlockForcedChunks(), made.newInstance(ResourceLocation.fromNamespaceAndPath(mod, "chunks"), owner), chunk, ticking);
    }
}
