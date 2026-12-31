package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 spawner minecart. The game's spawns by itself; a mod's subclass carries its own spawner. */
public class EntityMinecartMobSpawner extends EntityMinecart {
    private final MobSpawnerBaseLogic mobSpawnerLogic;

    private final class Logic extends MobSpawnerBaseLogic {
        Logic() {
        }

        Logic(net.minecraft.world.level.BaseSpawner modern) {
            super(modern);
        }

        @Override
        public void broadcastEvent(int id) {
            World at = getSpawnerWorld();
            if (at != null) at.setEntityState(EntityMinecartMobSpawner.this, (byte) id);
        }

        @Override
        public World getSpawnerWorld() {
            return mcc$get$world(EntityMinecartMobSpawner.this);
        }

        @Override
        public BlockPos getSpawnerPosition() {
            return new BlockPos(EntityMinecartMobSpawner.this);
        }

        @Override
        public Entity getSpawnerEntity() {
            return EntityMinecartMobSpawner.this;
        }
    }

    public EntityMinecartMobSpawner(World world) {
        super(world);
        mobSpawnerLogic = new Logic();
    }

    public EntityMinecartMobSpawner(World world, double x, double y, double z) {
        super(world, x, y, z);
        mobSpawnerLogic = new Logic();
    }

    protected EntityMinecartMobSpawner(net.minecraft.world.entity.Entity modern) {
        super(modern);
        mobSpawnerLogic = modern instanceof net.minecraft.world.entity.vehicle.MinecartSpawner cart ? new Logic(cart.getSpawner()) : new Logic();
    }

    /** The spawner the cart carries, with the settings the game's cart has now. */
    public MobSpawnerBaseLogic mcc$logic() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.MinecartSpawner) mobSpawnerLogic.mcc$pull();
        return mobSpawnerLogic;
    }

    public static void registerFixesMinecartMobSpawner(legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer) {}

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDefaultDisplayTile() {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.MOB_SPAWNER.getDefaultState();
    }

    @Override
    public Type getType() {
        return Type.SPAWNER;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        // a cart saved before its spawner was kept has nothing of one to read: it stays at the default
        if (mcc$cart() == null && tag.hasKey("Delay", 99)) mobSpawnerLogic.readFromNBT(tag);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$cart() == null) mobSpawnerLogic.writeToNBT(tag);
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (mcc$cart() == null) mobSpawnerLogic.setDelayToMin(id);
        else super.handleStatusUpdate(id);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$cart() == null) mobSpawnerLogic.updateSpawner();
    }
}
