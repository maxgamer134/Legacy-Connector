package org.kylebeep.legacyconnector.compat.jade;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.waila.ProviderCalls;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * Waila's synced tile and entity data for 1.7.10 mods: the legacy NBT providers (machine progress, owner, ...) run on the server. A class of its own, registered by
 * {@link LegacyConnectorJadeCommonPlugin}: it names no client class, so a dedicated server can load it.
 */
final class LegacyWailaData1710 implements IServerDataProvider<BlockAccessor> {
    /** Key of the synced legacy NBT in Jade's server data. */
    static final String DATA_KEY = "mcc_waila_1710";
    private static final ResourceLocation BLOCK_DATA = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_block_data");

    @Override
    public void appendServerData(net.minecraft.nbt.CompoundTag data, BlockAccessor accessor) {
        TileEntity te = tile(accessor);
        if (te == null) return;
        Block block = BlockBridge.legacyBlock(accessor.getBlockState());
        try {
            NBTTagCompound tag = new NBTTagCompound();
            te.writeToNBT(tag);
            World world = World.mcc$wrap(accessor.getLevel());
            EntityPlayerMP player = EntityBridge.wrap(accessor.getPlayer()) instanceof EntityPlayerMP p ? p : null;
            var pos = accessor.getPosition();
            for (var r : WailaBridge.INSTANCE.nbt) {
                if (!matches(r, block, te)) continue;
                NBTTagCompound before = tag;
                NBTTagCompound out = ProviderCalls.ask(r.provider(), null, () -> r.provider().getNBTData(player, te, before, world, pos.getX(), pos.getY(), pos.getZ()));
                if (out != null) tag = out;
            }
            data.put(DATA_KEY, tag.mcc$modern());
        } catch (RuntimeException | LinkageError e) {
            // a broken legacy provider sends nothing
        }
    }

    @Override
    public boolean shouldRequestData(BlockAccessor accessor) {
        if (WailaBridge.INSTANCE.nbt.isEmpty()) return false;
        TileEntity te = tile(accessor);
        if (te == null) return false;
        Block block = BlockBridge.legacyBlock(accessor.getBlockState());
        for (var r : WailaBridge.INSTANCE.nbt) if (matches(r, block, te)) return true;
        return false;
    }

    @Override
    public ResourceLocation getUid() {
        return BLOCK_DATA;
    }

    /** The same for entities ({@code registerNBTProvider(IWailaEntityProvider, Class)}). */
    static final class Entities implements IServerDataProvider<EntityAccessor> {
        private static final ResourceLocation ENTITY_DATA = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_entity_data");

        @Override
        public void appendServerData(net.minecraft.nbt.CompoundTag data, EntityAccessor accessor) {
            Entity entity = EntityBridge.wrap(accessor.getEntity());
            if (entity == null) return;
            try {
                NBTTagCompound tag = new NBTTagCompound();
                entity.writeToNBT(tag);
                World world = World.mcc$wrap(accessor.getLevel());
                EntityPlayerMP player = EntityBridge.wrap(accessor.getPlayer()) instanceof EntityPlayerMP p ? p : null;
                for (var r : WailaBridge.INSTANCE.entityNbt) {
                    if (!r.target().isInstance(entity)) continue;
                    NBTTagCompound before = tag, out = ProviderCalls.ask(r.provider(), null, () -> r.provider().getNBTData(player, entity, before, world));
                    if (out != null) tag = out;
                }
                data.put(DATA_KEY, tag.mcc$modern());
            } catch (RuntimeException | LinkageError e) {
                // a broken legacy provider sends nothing
            }
        }

        @Override
        public boolean shouldRequestData(EntityAccessor accessor) {
            if (WailaBridge.INSTANCE.entityNbt.isEmpty()) return false;
            Entity entity = EntityBridge.wrap(accessor.getEntity());
            for (var r : WailaBridge.INSTANCE.entityNbt) if (r.target().isInstance(entity)) return true;
            return false;
        }

        @Override
        public ResourceLocation getUid() {
            return ENTITY_DATA;
        }
    }

    /** The tile entity a 1.7.10 world names at the block: a mod's own, or the 1.7.10 view of one of the game's, for which mods register as well. */
    static TileEntity tile(BlockAccessor accessor) {
        if (accessor.getBlockEntity() instanceof LegacyBlockEntity be) return be.legacy();
        if (accessor.getBlockEntity() == null) return null;
        try {
            var pos = accessor.getPosition();
            World world = World.mcc$wrap(accessor.getLevel());
            return world == null ? null : world.getTileEntity(pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    static boolean matches(WailaBridge.Registration<?> r, Object block, Object te) {
        if (r.only() != null) return r.only() == block;
        return r.target() != null && (r.target().isInstance(block) || r.target().isInstance(te));
    }
}
