package org.kylebeep.legacyconnector.fabric.v1_16_5;

import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.fabric.v1_20_1.LegacyPacketContext;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ToolType1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/** Calls of Fabric API 1.16.5 that were gone by 1.18.2, common side. */
public final class FabricObjects1165 {
    private FabricObjects1165() {}

    // ---- mining: a block's tool and level became tags (Harvest1165 writes them, as for a Forge mod's harvestTool)

    public static FabricBlockSettings breakByTool(FabricBlockSettings settings, Tag1171<Item> tag) {
        return breakByTool(settings, tag, 0);
    }

    public static FabricBlockSettings breakByTool(FabricBlockSettings settings, Tag1171<Item> tag, int level) {
        ToolType1165 type = LegacyToolTags.type(tag);
        if (type != null) {
            Harvest1165.harvestTool(settings, type);
            Harvest1165.harvestLevel(settings, level);
        }
        return settings;
    }

    /** {@code build()} of the first {@code FabricBlockSettings}: the settings themselves. */
    public static net.minecraft.world.level.block.state.BlockBehaviour.Properties build(FabricBlockSettings settings) {
        return settings;
    }

    /** {@code breakByHand(false)}: only the right tool gets a drop, which 1.21.1 says with the block's own requirement. */
    public static FabricBlockSettings breakByHand(FabricBlockSettings settings, boolean byHand) {
        if (!byHand) settings.requiresCorrectToolForDrops();
        return settings;
    }

    // ---- BlockEntityClientSerializable: what Fabric's mixins did (the receiver as Object: mc-defaults.tsv)

    public static Packet<?> updatePacket(Object self) {
        return ClientboundBlockEntityDataPacket.create((BlockEntity) self, (be, registries) -> clientTag(be));
    }

    public static CompoundTag updateTag(Object self, HolderLookup.Provider registries) {
        return clientTag((BlockEntity) self);
    }

    public static void handleUpdateTag(Object self, CompoundTag tag, HolderLookup.Provider registries) {
        ((ClientSerializable) self).fromClientTag(tag);
    }

    public static void dataPacket(Object self, Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        ((ClientSerializable) self).fromClientTag(packet.getTag());
    }

    private static CompoundTag clientTag(BlockEntity be) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType())));
        tag.putInt("x", be.getBlockPos().getX());
        tag.putInt("y", be.getBlockPos().getY());
        tag.putInt("z", be.getBlockPos().getZ());
        return ((ClientSerializable) be).toClientTag(tag);
    }

    // ---- PlayerStream (deprecated for PlayerLookup in 1.16)

    public static Stream<ServerPlayer> all(MinecraftServer server) {
        return PlayerLookup.all(server).stream();
    }

    @SuppressWarnings("unchecked")
    public static Stream<Player> world(Level level) {
        return (Stream<Player>) level.players().stream();
    }

    public static Stream<Player> watching(Level level, ChunkPos pos) {
        return level instanceof ServerLevel server ? PlayerLookup.tracking(server, pos).stream().map(p -> p) : world(level);
    }

    public static Stream<Player> watching(Entity entity) {
        return entity.level() instanceof ServerLevel ? PlayerLookup.tracking(entity).stream().map(p -> p) : world(entity.level());
    }

    public static Stream<Player> watching(BlockEntity be) {
        return watching(be.getLevel(), be.getBlockPos());
    }

    public static Stream<Player> watching(Level level, BlockPos pos) {
        return watching(level, new ChunkPos(pos));
    }

    public static Stream<Player> around(Level level, Vec3 pos, double radius) {
        return world(level).filter(p -> p.distanceToSqr(pos) <= radius * radius);
    }

    public static Stream<Player> around(Level level, BlockPos pos, double radius) {
        return world(level).filter(p -> p.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) <= radius * radius);
    }

    // ---- the interface Fabric API 1.16's registry sync put on every registry

    /**
     * {@code ((FabricRegistry) registry).build(attributes)}: the attributes said whether the ids are sent to clients and saved with the world, which
     * NeoForge decides for the registries it knows. A mod's registry keeps working as a registry without them.
     */
    public static void buildRegistry(net.minecraft.core.Registry<?> registry, java.util.Set<?> attributes) {}

    /** {@code PacketContext.getPacketEnvironment}: the side the message arrived on. */
    public static Object packetEnvironment(Object context) {
        try {
            Class<?> type = Class.forName("net.fabricmc.api.EnvType", false, FabricObjects1165.class.getClassLoader());   // Fabric Loader's, not compiled against
            return side(type, ((LegacyPacketContext) context).getPlayer() instanceof ServerPlayer);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    static Object side(Class<?> type, boolean server) {
        for (Object side : type.getEnumConstants()) {
            if (((Enum<?>) side).name().equals(server ? "SERVER" : "CLIENT")) return side;
        }
        throw new IllegalStateException("No side in " + type);
    }
}
