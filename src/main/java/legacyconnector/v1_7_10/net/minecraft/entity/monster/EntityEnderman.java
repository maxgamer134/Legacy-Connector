package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.util.Mth;

/** 1.7.10 enderman: the carried block id and metadata are in watcher slots 16 and 17, the screaming flag in slot 18. */
public class EntityEnderman extends EntityMob {
    /** The id of the speed modifier an angry enderman gets (vanilla's, so mods can find and remove it). */
    public static final java.util.UUID attackingSpeedBoostModifierUUID = java.util.UUID.fromString("020E0DFB-87AE-4653-9556-831010E291A0");
    /** 1.4.7-1.7.10: indexed by block id (4096 slots; the 1.6.4 and older arrays had 256, mods index it with Block ids). */
    public static final boolean[] carriableBlocks = new boolean[4096];
    /**
     * Forge 1.7.10's carriable set (a Forge-added field, so mods find it by this name at runtime: BetterStorage's Frienderman swaps it by
     * reflection while it picks a block up). {@link #setCarriable} and {@link #getCarriable} go through whatever map the field holds.
     */
    private static java.util.IdentityHashMap<Block, Boolean> carriable;

    static {
        carriable();
    }

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityEnderman(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityEnderman(World world) {
        super(world);
        mcc$kindSize(0.6F, 2.9F);
        if (!mcc$existingNativeView()) mcc$set$stepHeight(this, 1.0F);
    }

    /** Teleports to a random spot within 32 blocks, to ground it can stand on (the modern enderman's own teleport rules). */
    protected boolean teleportRandomly() {
        if (mcc$entity instanceof net.minecraft.world.entity.LivingEntity e) {
            var r = e.getRandom();
            return teleportTo(e.getX() + (r.nextDouble() - 0.5) * 64.0, e.getY() + (r.nextInt(64) - 32), e.getZ() + (r.nextDouble() - 0.5) * 64.0);
        }
        return false;
    }

    /** Teleports to the spot (or the ground below it) when the destination is free of blocks and liquid and no mod cancels the ender teleport event; false when it stays. */
    protected boolean teleportTo(double x, double y, double z) {
        return mcc$entity instanceof net.minecraft.world.entity.LivingEntity e && org.kylebeep.legacyconnector.core.EnderTeleports.teleport(e, x, y, z);
    }

    /** Which blocks endermen may pick up; mods add their own. */
    public static void setCarriable(Block block, boolean value) {
        if (block == null) return;
        carriable().put(block, value);
        int id = Block.getIdFromBlock(block);
        if (id >= 0 && id < carriableBlocks.length) carriableBlocks[id] = value;
    }

    public static boolean getCarriable(Block block) {
        if (block == null) return false;
        Boolean b = carriable().get(block);
        return b != null && b;
    }

    /** The current map, created with vanilla's carriable blocks on first use (Forge filled it in EntityEnderman's static initializer). */
    private static synchronized java.util.IdentityHashMap<Block, Boolean> carriable() {
        if (carriable == null) {
            carriable = new java.util.IdentityHashMap<>();
            Block[] vanilla = {legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass, legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt,
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.sand, legacyconnector.v1_7_10.net.minecraft.init.Blocks.gravel,
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower, legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower,
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.brown_mushroom, legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_mushroom,
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.tnt, legacyconnector.v1_7_10.net.minecraft.init.Blocks.cactus,
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.clay, legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin,
                    legacyconnector.v1_7_10.net.minecraft.init.Blocks.melon_block, legacyconnector.v1_7_10.net.minecraft.init.Blocks.mycelium};
            for (Block b : vanilla) {
                if (b == null) continue;
                carriable.put(b, true);
                int id = Block.getIdFromBlock(b);
                if (id >= 0 && id < carriableBlocks.length) carriableBlocks[id] = true;
            }
        }
        return carriable;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 0);
        dataWatcher.addObject(17, (byte) 0);
        dataWatcher.addObject(18, (byte) 0);
    }

    /** The modern enderman this is a view of (null for a mod's enderman, which keeps the legacy watcher). */
    private net.minecraft.world.entity.monster.EnderMan mcc$enderman() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.EnderMan e && !mcc$hosted() ? e : null;
    }

    /** The block it carries (air when none). */
    public void setCarriedBlock(Block block) {
        var e = mcc$enderman();
        if (e != null) {
            e.setCarriedBlock(block == null || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air ? null
                    : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, 0));
            return;
        }
        dataWatcher.updateObject(16, (byte) (Block.getIdFromBlock(block) & 255));
    }

    public Block getCarriedBlock() {
        var e = mcc$enderman();
        if (e != null) {
            var state = e.getCarriedBlock();
            return state == null ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(state);
        }
        return Block.getBlockById(dataWatcher.getWatchableObjectByte(16) & 255);
    }

    public void func_146081_a(Block block) {
        setCarriedBlock(block);
    }

    public Block func_146080_bZ() {
        return getCarriedBlock();
    }

    /** The carried block's metadata. */
    public void setCarryingData(int meta) {
        var e = mcc$enderman();
        if (e != null) {
            var state = e.getCarriedBlock();
            if (state != null) {
                e.setCarriedBlock(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(
                        org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(state), meta));
            }
            return;
        }
        dataWatcher.updateObject(17, (byte) (meta & 255));
    }

    public int getCarryingData() {
        var e = mcc$enderman();
        if (e != null) {
            var state = e.getCarriedBlock();
            return state == null ? 0 : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(state);
        }
        return dataWatcher.getWatchableObjectByte(17) & 255;
    }

    /** Whether it is screaming (angry at a player who looked at it). */
    public boolean isScreaming() {
        var e = mcc$enderman();
        if (e != null) return e.isCreepy();
        return dataWatcher.getWatchableObjectByte(18) > 0;
    }

    /** A mod's enderman screams; a modern one screams by its own target logic. */
    public void setScreaming(boolean screaming) {
        if (mcc$enderman() != null) return;
        dataWatcher.updateObject(18, (byte) (screaming ? 1 : 0));
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setShort("carried", (short) Block.getIdFromBlock(getCarriedBlock()));
        tag.setShort("carriedData", (short) getCarryingData());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag, "carried")) return;
        setCarriedBlock(Block.getBlockById(tag.getShort("carried")));
        setCarryingData(tag.getShort("carriedData"));
    }

    private static final AttributeModifier attackingSpeedBoostModifier = new AttributeModifier(attackingSpeedBoostModifierUUID, "Attacking speed boost", 6.199999809265137D, 0).setSaved(false);
    private int teleportDelay;
    /** How long the player it found has been looking at it. */
    private int stareTimer;
    private Entity lastEntityToAttack;
    private boolean isAggressive;

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(40.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.30000001192092896D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(7.0D);
    }

    /** A player within 64 blocks who keeps looking at it. */
    @Override
    protected Entity findPlayerToAttack() {
        World world = mcc$world();
        EntityPlayer player = world.getClosestVulnerablePlayerToEntity(this, 64.0D);
        if (player == null) return null;
        if (!shouldAttackPlayer(player)) {
            stareTimer = 0;
            return null;
        }
        isAggressive = true;
        if (stareTimer == 0) world.playSoundEffect(mcc$get$posX(player), mcc$get$posY(player), mcc$get$posZ(player), "mob.endermen.stare", 1.0F, 1.0F);
        if (stareTimer++ != 5) return null;
        stareTimer = 0;
        setScreaming(true);
        return player;
    }

    /** Whether the player looks it in the face, without a pumpkin on the head. */
    private boolean shouldAttackPlayer(EntityPlayer player) {
        var helmet = InventoryPlayer.mcc$get$armorInventory(player.inventory)[3];
        if (helmet != null && helmet.getItem() == Item.getItemFromBlock(Blocks.pumpkin)) return false;
        Vec3 look = player.getLook(1.0F).normalize();
        Vec3 to = Vec3.createVectorHelper(mcc$get$posX(this) - mcc$get$posX(player),
                mcc$get$boundingBox(this).minY + mcc$get$height(this) / 2.0F - (mcc$get$posY(player) + player.getEyeHeight()), mcc$get$posZ(this) - mcc$get$posZ(player));
        double distance = to.lengthVector();
        return look.dotProduct(to.normalize()) > 1.0D - 0.025D / distance && player.canEntityBeSeen(this);
    }

    /** Teleports up to 16 blocks towards the entity. */
    protected boolean teleportToEntity(Entity target) {
        Vec3 away = Vec3.createVectorHelper(mcc$get$posX(this) - mcc$get$posX(target),
                mcc$get$boundingBox(this).minY + mcc$get$height(this) / 2.0F - mcc$get$posY(target) + target.getEyeHeight(), mcc$get$posZ(this) - mcc$get$posZ(target)).normalize();
        double x = mcc$get$posX(this) + (rand.nextDouble() - 0.5D) * 8.0D - away.xCoord * 16.0D;
        double y = mcc$get$posY(this) + (rand.nextInt(16) - 8) - away.yCoord * 16.0D;
        double z = mcc$get$posZ(this) + (rand.nextDouble() - 0.5D) * 8.0D - away.zCoord * 16.0D;
        return teleportTo(x, y, z);
    }

    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) mcc$endermanUpdate(mcc$world());
        super.onLivingUpdate();
    }

    private void mcc$endermanUpdate(World world) {
        if (isWet()) attackEntityFrom(DamageSource.drown, 1.0F);
        if (lastEntityToAttack != entityToAttack) {
            var speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            speed.removeModifier(attackingSpeedBoostModifier);
            if (entityToAttack != null) speed.applyModifier(attackingSpeedBoostModifier);
        }
        lastEntityToAttack = entityToAttack;
        if (!world.isRemote && world.getGameRules().getGameRuleBooleanValue("mobGriefing")) mcc$moveBlocks(world);
        for (int i = 0; i < 2; i++) {
            world.spawnParticle("portal", mcc$get$posX(this) + (rand.nextDouble() - 0.5D) * mcc$get$width(this), mcc$get$posY(this) + rand.nextDouble() * mcc$get$height(this) - 0.25D,
                    mcc$get$posZ(this) + (rand.nextDouble() - 0.5D) * mcc$get$width(this), (rand.nextDouble() - 0.5D) * 2.0D, -rand.nextDouble(), (rand.nextDouble() - 0.5D) * 2.0D);
        }
        if (world.isDaytime() && !world.isRemote) {
            float light = getBrightness(1.0F);
            if (light > 0.5F && world.canBlockSeeTheSky(Mth.floor(mcc$get$posX(this)), Mth.floor(mcc$get$posY(this)), Mth.floor(mcc$get$posZ(this)))
                    && rand.nextFloat() * 30.0F < (light - 0.4F) * 2.0F) mcc$calmAndGo();
        }
        if (isWet() || isBurning()) mcc$calmAndGo();
        if (isScreaming() && !isAggressive && rand.nextInt(100) == 0) setScreaming(false);
        mcc$set$isJumping(this, false);
        if (entityToAttack != null) faceEntity(entityToAttack, 100.0F, 100.0F);
        if (world.isRemote || !isEntityAlive()) return;
        if (entityToAttack == null) {
            setScreaming(false);
            teleportDelay = 0;
        } else if (entityToAttack instanceof EntityPlayer player && shouldAttackPlayer(player)) {
            if (entityToAttack.getDistanceSqToEntity(this) < 16.0D) teleportRandomly();
            teleportDelay = 0;
        } else if (entityToAttack.getDistanceSqToEntity(this) > 256.0D && teleportDelay++ >= 30 && teleportToEntity(entityToAttack)) {
            teleportDelay = 0;
        }
    }

    private void mcc$calmAndGo() {
        entityToAttack = null;
        setScreaming(false);
        isAggressive = false;
        teleportRandomly();
    }

    /** Picks a block up near it, or sets the one it carries down on a full one. */
    private void mcc$moveBlocks(World world) {
        double px = mcc$get$posX(this), py = mcc$get$posY(this), pz = mcc$get$posZ(this);
        if (getCarriedBlock().getMaterial() == Material.air) {
            if (rand.nextInt(20) != 0) return;
            int x = Mth.floor(px - 2.0D + rand.nextDouble() * 4.0D), y = Mth.floor(py + rand.nextDouble() * 3.0D), z = Mth.floor(pz - 2.0D + rand.nextDouble() * 4.0D);
            Block block = world.getBlock(x, y, z);
            if (!getCarriable(block)) return;
            setCarriedBlock(block);
            setCarryingData(world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, Blocks.air);
        } else if (rand.nextInt(2000) == 0) {
            int x = Mth.floor(px - 1.0D + rand.nextDouble() * 2.0D), y = Mth.floor(py + rand.nextDouble() * 2.0D), z = Mth.floor(pz - 1.0D + rand.nextDouble() * 2.0D);
            Block block = world.getBlock(x, y, z), below = world.getBlock(x, y - 1, z);
            if (block.getMaterial() != Material.air || below.getMaterial() == Material.air || !below.renderAsNormalBlock()) return;
            world.setBlock(x, y, z, getCarriedBlock(), getCarryingData(), 3);
            setCarriedBlock(Blocks.air);
        }
    }

    /** It dodges whatever is shot at it by teleporting away. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        setScreaming(true);
        if (source instanceof EntityDamageSource && source.getEntity() instanceof EntityPlayer) isAggressive = true;
        if (source instanceof EntityDamageSourceIndirect) {
            isAggressive = false;
            for (int i = 0; i < 64; i++) if (teleportRandomly()) return true;
            if (Ids.idEraClass(getClass())) return false; // 1.6.4 and older: not hurt even when it found no place
        }
        return super.attackEntityFrom(source, amount);
    }

    @Override
    protected String getLivingSound() {
        return isScreaming() ? "mob.endermen.scream" : "mob.endermen.idle";
    }

    @Override
    protected String getHurtSound() {
        return "mob.endermen.hit";
    }

    @Override
    protected String getDeathSound() {
        return "mob.endermen.death";
    }

    @Override
    protected Item getDropItem() {
        return Items.ender_pearl;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Item item = getDropItem();
        if (item == null) return;
        int n = rand.nextInt(2 + looting);
        for (int i = 0; i < n; i++) dropItem(item, 1);
    }
}
