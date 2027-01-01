package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.tileentity.CommandBlockBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 command block minecart. */
public class EntityMinecartCommandBlock extends EntityMinecart {
    public EntityMinecartCommandBlock(World world) {
        super(world);
    }

    public EntityMinecartCommandBlock(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    protected EntityMinecartCommandBlock(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDefaultDisplayTile() {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.COMMAND_BLOCK.getDefaultState();
    }

    @Override
    public Type getType() {
        return Type.COMMAND_BLOCK;
    }

    private static final org.kylebeep.legacyconnector.core.entity.GameData<net.minecraft.network.chat.Component> MCC$SAID =
            new org.kylebeep.legacyconnector.core.entity.GameData<>(net.minecraft.world.entity.vehicle.MinecartCommandBlock.class, "DATA_ID_LAST_OUTPUT");
    private static final DataParameter<String> COMMAND =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityMinecartCommandBlock.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.STRING, net.minecraft.world.entity.vehicle.MinecartCommandBlock.class, "DATA_ID_COMMAND_NAME");
    private static final DataParameter<ITextComponent> LAST_OUTPUT =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityMinecartCommandBlock.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.TEXT_COMPONENT, net.minecraft.world.entity.vehicle.MinecartCommandBlock.class,
                    (v, m) -> org.kylebeep.legacyconnector.v1_12_2.bridge.Texts1122.legacy(MCC$SAID.get(m)),
                    (v, m, value) -> MCC$SAID.set(m, value.mcc$modern()));
    private CommandBlockBaseLogic commandBlockLogic;
    private int activatorRailCooldown;

    /** The cart's command: a game cart's own logic seen through 1.12.2's, a mod's cart its own. */
    public CommandBlockBaseLogic getCommandBlockLogic() {
        var game = mcc$entity instanceof net.minecraft.world.entity.vehicle.MinecartCommandBlock cart && !mcc$hosted() ? cart.getCommandBlock() : null;
        if (commandBlockLogic == null || commandBlockLogic.mcc$modern() != game) commandBlockLogic = new Logic(game);
        return commandBlockLogic;
    }

    private final class Logic extends CommandBlockBaseLogic {
        Logic(net.minecraft.world.level.BaseCommandBlock modern) {
            super(modern);
        }

        /** The clients are told the command and what it said. */
        @Override
        public void updateCommand() {
            if (mcc$modern() != null) {
                mcc$modern().onUpdated();
                return;
            }
            getDataManager().set(COMMAND, getCommand());
            getDataManager().set(LAST_OUTPUT, getLastOutput());
        }

        @Override
        public World getEntityWorld() {
            return mcc$get$world(EntityMinecartCommandBlock.this);
        }

        @Override
        public BlockPos getPosition() {
            var cart = EntityMinecartCommandBlock.this;
            return new BlockPos(mcc$get$posX(cart), mcc$get$posY(cart) + 0.5D, mcc$get$posZ(cart));
        }

        @Override
        public Vec3d getPositionVector() {
            var cart = EntityMinecartCommandBlock.this;
            return new Vec3d(mcc$get$posX(cart), mcc$get$posY(cart), mcc$get$posZ(cart));
        }

        @Override
        public Entity getCommandSenderEntity() {
            return EntityMinecartCommandBlock.this;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer getServer() {
            World world = getEntityWorld();
            return world == null ? null : world.getMinecraftServer();
        }
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataManager().register(COMMAND, "");
        getDataManager().register(LAST_OUTPUT, new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(""));
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        getCommandBlockLogic().readDataFromNBT(tag);
        getCommandBlockLogic().updateCommand();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        getCommandBlockLogic().writeToNBT(tag);
    }

    /** A powered activator rail runs the command, every four ticks at most (a game cart does it itself). */
    @Override
    public void onActivatorRailPass(int x, int y, int z, boolean receivingPower) {
        if (getCommandBlockLogic().mcc$modern() != null) {
            super.onActivatorRailPass(x, y, z, receivingPower);
            return;
        }
        int now = mcc$get$ticksExisted(this);
        if (!receivingPower || now - activatorRailCooldown < 4) return;
        getCommandBlockLogic().trigger(mcc$get$world(this));
        activatorRailCooldown = now;
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (commandBlockLogic == null && !LAST_OUTPUT.equals(key) && !COMMAND.equals(key) || getCommandBlockLogic().mcc$modern() != null) return;
        if (LAST_OUTPUT.equals(key)) getCommandBlockLogic().setLastOutput(getDataManager().get(LAST_OUTPUT));
        else if (COMMAND.equals(key)) getCommandBlockLogic().setCommand(getDataManager().get(COMMAND));
    }
}
