package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's monster spawner tile entity: its {@link MobSpawnerBaseLogic} at this block. A game spawner is seen through a view of it. */
public class TileEntityMobSpawner extends TileEntity implements ITickable, org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable {
    private final MobSpawnerBaseLogic spawnerLogic;

    public TileEntityMobSpawner() {
        this.spawnerLogic = new Logic();
    }

    /** A view of a game spawner. */
    public TileEntityMobSpawner(net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner) {
        this.spawnerLogic = new Logic(spawner.getSpawner());
    }

    private final class Logic extends MobSpawnerBaseLogic {
        Logic() {
        }

        Logic(net.minecraft.world.level.BaseSpawner modern) {
            super(modern);
        }

        @Override
        public void broadcastEvent(int id) {
            if (world != null) world.addBlockEvent(pos, getBlockType(), id, 0);
        }

        @Override
        public World getSpawnerWorld() {
            return world;
        }

        @Override
        public BlockPos getSpawnerPosition() {
            return pos;
        }
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner)) return;
        spawnerLogic.mcc$show(spawner.getSpawner());
    }

    @Override
    public void mcc$refresh() {
        spawnerLogic.mcc$pull();
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        spawnerLogic.readFromNBT(compound);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        spawnerLogic.writeToNBT(compound);
        return compound;
    }

    @Override
    public void update() {
        spawnerLogic.updateSpawner();
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = writeToNBT(new NBTTagCompound());
        tag.removeTag("SpawnPotentials");
        return tag;
    }

    @Override
    public boolean receiveClientEvent(int id, int type) {
        return spawnerLogic.setDelayToMin(id) || super.receiveClientEvent(id, type);
    }

    @Override
    public boolean onlyOpsCanSetNbt() {
        return true;
    }

    public MobSpawnerBaseLogic getSpawnerBaseLogic() {
        return spawnerLogic;
    }

    /**
     * Vanilla's data walker of spawner tile entities: data older than 1.12.2 saved for the spawner tile class gets the entity fixes over its
     * {@code SpawnPotentials} entities and its {@code SpawnData}. The tile class compared with the data's id is a coremod hook place (a mod that
     * replaces the spawner tile names its own class, {@code CoremodSitesR8C1122.SPAWNER_DATA_CLASS}); registered on the layer's data fixer
     * when such a hook is listed (vanilla's own walkers are not needed otherwise, see {@code DataFixer}).
     */
    public static void registerFixesMobSpawner(legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer) {
        fixer.registerWalker(legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes.BLOCK_ENTITY, new legacyconnector.v1_12_2.net.minecraft.util.datafix.IDataWalker() {
            @Override
            @SuppressWarnings("unchecked")
            public NBTTagCompound process(legacyconnector.v1_12_2.net.minecraft.util.datafix.IDataFixer f, NBTTagCompound compound, int versionIn) {
                Class<?> type = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesR8C1122.spawnerDataClass(TileEntityMobSpawner.class); // coremod hook site (no-op unless listed)
                if (type == null || !TileEntity.class.isAssignableFrom(type)) return compound;
                legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key = TileEntity.getKey((Class<? extends TileEntity>) type);
                if (key == null || !key.equals(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(compound.getString("id")))) return compound;
                if (compound.hasKey("SpawnPotentials", 9)) {
                    legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList potentials = compound.getTagList("SpawnPotentials", 10);
                    for (int i = 0; i < potentials.tagCount(); i++) {
                        NBTTagCompound entry = potentials.getCompoundTagAt(i);
                        entry.setTag("Entity", f.process(legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes.ENTITY, entry.getCompoundTag("Entity"), versionIn));
                    }
                }
                compound.setTag("SpawnData", f.process(legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes.ENTITY, compound.getCompoundTag("SpawnData"), versionIn));
                return compound;
            }
        });
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 1, getUpdateTag());
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 1;
    }
}
