package legacyconnector.v1_7_10.net.minecraft.entity.projectile;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A thrown splash potion: everything alive within four blocks of where it breaks gets its effects, weaker and shorter with the distance. */
public class EntityPotion extends EntityThrowable {
    private ItemStack potionDamage;

    public EntityPotion(World world) {
        super(world);
    }

    public EntityPotion(World world, EntityLivingBase thrower, int damage) {
        this(world, thrower, new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem, 1, damage));
    }

    public EntityPotion(World world, EntityLivingBase thrower, ItemStack stack) {
        super(world, thrower);
        mcc$thrown(stack);
    }

    public EntityPotion(World world, double x, double y, double z, int damage) {
        this(world, x, y, z, new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem, 1, damage));
    }

    public EntityPotion(World world, double x, double y, double z, ItemStack stack) {
        super(world, x, y, z);
        mcc$thrown(stack);
    }

    private net.minecraft.world.entity.projectile.ThrownPotion mcc$games() {
        return mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.projectile.ThrownPotion t ? t : null;
    }

    /** The bottle thrown: the game's own potion holds it itself. */
    public ItemStack mcc$thrown() {
        var t = mcc$games();
        return t != null ? ItemStack.mcc$wrap(t.getItem()) : potionDamage;
    }

    private void mcc$thrown(ItemStack stack) {
        potionDamage = stack;
        var t = mcc$games();
        if (t != null) t.setItem(stack == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(stack).copy());
    }

    @Override
    protected float getGravityVelocity() {
        return 0.05F;
    }

    @Override
    protected float func_70182_d() {
        return 0.5F;
    }

    @Override
    protected float func_70183_g() {
        return -20.0F;
    }

    public int getPotionDamage() {
        ItemStack thrown = mcc$thrown();
        return thrown == null ? 0 : thrown.getItemDamage();
    }

    public void setPotionDamage(int damage) {
        var t = mcc$games();
        if (t != null && (t.getItem().is(net.minecraft.world.item.Items.POTION) || t.getItem().is(net.minecraft.world.item.Items.SPLASH_POTION))) {
            t.setItem(org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.withLegacyDamage(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem,
                    t.getItem().copy(), damage));
            return;
        }
        ItemStack thrown = mcc$thrown();
        if (thrown == null) thrown = new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem, 1, 0);
        thrown.setItemDamage(damage);
        mcc$thrown(thrown);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag) && tag.hasKey("Item")) return; // today's save; 1.7.10 wrote the bottle under another name
        if (tag.hasKey("Potion", 10)) mcc$thrown(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Potion")));
        else setPotionDamage(tag.getInteger("potionValue"));
        if (mcc$thrown() == null) setDead();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        ItemStack thrown = mcc$thrown();
        if (thrown != null) tag.setTag("Potion", thrown.writeToNBT(new NBTTagCompound()));
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        World world = mcc$world();
        if (world.isRemote) return;
        java.util.List<PotionEffect> effects = legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem.getEffects(mcc$thrown());
        if (effects != null && !effects.isEmpty()) {
            java.util.List<?> near = world.getEntitiesWithinAABB(EntityLivingBase.class, mcc$get$boundingBox(this).expand(4.0D, 2.0D, 4.0D));
            for (Object o : near) {
                EntityLivingBase living = (EntityLivingBase) o;
                double distance = getDistanceSqToEntity(living);
                if (distance >= 16.0D) continue;
                double strength = living == hit.entityHit ? 1.0D : 1.0D - Math.sqrt(distance) / 4.0D;
                for (PotionEffect effect : effects) {
                    int id = effect.getPotionID();
                    Potion potion = id >= 0 && id < Potion.potionTypes.length ? Potion.potionTypes[id] : null;
                    if (potion == null) continue;
                    if (potion.isInstant()) {
                        potion.affectEntity(getThrower(), living, effect.getAmplifier(), strength);
                    } else {
                        int duration = (int) (strength * effect.getDuration() + 0.5D);
                        if (duration > 20) living.addPotionEffect(new PotionEffect(id, duration, effect.getAmplifier()));
                    }
                }
            }
        }
        world.playAuxSFX(2002, (int) Math.round(mcc$get$posX(this)), (int) Math.round(mcc$get$posY(this)), (int) Math.round(mcc$get$posZ(this)), getPotionDamage());
        setDead();
    }
}
