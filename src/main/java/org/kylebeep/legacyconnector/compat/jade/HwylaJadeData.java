package org.kylebeep.legacyconnector.compat.jade;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.compat.hwyla.HwylaRegistrar;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaCommonRegistration;

/** The server half of the Waila plugins of 1.13.2 to 1.16.5 mods ({@link HwylaRegistrar}). Names no client class: a dedicated server loads it. */
final class HwylaJadeData {
    /** Key of the synced data in Jade's server data. */
    static final String DATA_KEY = "mcc_hwyla";

    private HwylaJadeData() {}

    static void register(IWailaCommonRegistration registration) {
        HwylaRegistrar.runPlugins();
        registration.registerBlockDataProvider(new Blocks(), net.minecraft.world.level.block.entity.BlockEntity.class);
        registration.registerEntityDataProvider(new Entities(), net.minecraft.world.entity.Entity.class);
    }

    private static final class Blocks implements IServerDataProvider<BlockAccessor> {
        private static final Identifier UID = Identifier.fromNamespaceAndPath("legacyconnector", "hwyla_block_data");

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            var be = accessor.getBlockEntity();
            if (be == null || !(accessor.getPlayer() instanceof ServerPlayer player)) return;
            data.put(DATA_KEY, HwylaRegistrar.INSTANCE.blockData(player, accessor.getLevel(), accessor.getBlock(), be));
        }

        @Override
        public boolean shouldRequestData(BlockAccessor accessor) {
            return accessor.getBlockEntity() != null && HwylaRegistrar.INSTANCE.concerns(accessor.getBlock(), accessor.getBlockEntity());
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }

    private static final class Entities implements IServerDataProvider<EntityAccessor> {
        private static final Identifier UID = Identifier.fromNamespaceAndPath("legacyconnector", "hwyla_entity_data");

        @Override
        public void appendServerData(CompoundTag data, EntityAccessor accessor) {
            if (accessor.getEntity() == null || !(accessor.getPlayer() instanceof ServerPlayer player)) return;
            data.put(DATA_KEY, HwylaRegistrar.INSTANCE.entityData(player, accessor.getLevel(), accessor.getEntity()));
        }

        @Override
        public boolean shouldRequestData(EntityAccessor accessor) {
            return HwylaRegistrar.INSTANCE.concerns(accessor.getEntity());
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
