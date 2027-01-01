package legacyconnector.v1_12_2.net.minecraft.entity.passive;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 horse: coat colour and markings packed in one variant number (colour + markings * 256). */
public class EntityHorse extends AbstractHorse {
    public EntityHorse(World world) {
        super(world);
        mcc$kindSize(1.3964844F, 1.6F);
    }

    protected EntityHorse(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.horse.Horse mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.horse.Horse m ? m : null;
    }

    private static final DataParameter<Integer> HORSE_VARIANT =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityHorse.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.horse.Horse.class, "DATA_ID_TYPE_VARIANT");
    private static final DataParameter<Integer> HORSE_ARMOR =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityHorse.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.horse.Horse.class,
                    (v, m) -> v.getHorseArmorType().getOrdinal(),
                    (v, m, value) -> org.kylebeep.legacyconnector.core.entity.ArmourByNumber.horse(m, value));
    private static final DataParameter<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> HORSE_ARMOR_STACK =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.stack(EntityHorse.class, net.minecraft.world.entity.animal.horse.Horse.class, null, m -> m.getBodyArmorItem(),
                    (m, stack) -> m.setBodyArmorItem(stack));
    private static final java.util.UUID ARMOR_MODIFIER_UUID = java.util.UUID.fromString("556E1665-8B10-40C8-8F9D-CF9B1667F295");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(HORSE_VARIANT, 0);
        dataManager.register(HORSE_ARMOR, HorseArmorType.NONE.getOrdinal());
        dataManager.register(HORSE_ARMOR_STACK, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(getModifiedMaxHealth());
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(getModifiedMovementSpeed());
        getEntityAttribute(JUMP_STRENGTH).setBaseValue(getModifiedJumpStrength());
    }

    /** The coat colour a herd shares. */
    public static class GroupData implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData {
        public int variant;

        public GroupData(int variant) {
            this.variant = variant;
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        data = super.onInitialSpawn(difficulty, data);
        if (!mcc$hosted() && mcc$self() != null) return data; // the game's own chose its coat
        int colour;
        if (data instanceof GroupData herd) colour = herd.variant;
        else data = new GroupData(colour = getRNG().nextInt(7));
        setHorseVariant(colour | getRNG().nextInt(5) << 8);
        return data;
    }

    /** Feeding, the inventory for armour and saddle, or up on its back. */
    @Override
    public boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        var stack = player.getHeldItem(hand);
        if (!mcc$hosted() || mcc$spawnEgg(stack)) return super.processInteract(player, hand);
        if (!isChild()) {
            if (isTame() && player.isSneaking()) {
                openGUI(player);
                return true;
            }
            if (isBeingRidden()) return super.processInteract(player, hand);
        }
        if (!stack.isEmpty()) {
            if (handleEating(player, stack)) {
                if (!legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(EntityPlayer.mcc$get$capabilities(player))) stack.shrink(1);
                return true;
            }
            if (stack.interactWithEntity(player, this, hand)) return true;
            if (!isTame()) {
                makeMad();
                return true;
            }
            boolean saddle = !isChild() && !isHorseSaddled() && stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE;
            if (saddle || HorseArmorType.getByItemStack(stack) != HorseArmorType.NONE) {
                openGUI(player);
                return true;
            }
        }
        if (isChild()) return super.processInteract(player, hand);
        mountTo(player);
        return true;
    }

    /** Now and then a breath on top. */
    @Override
    protected void playGallopSound(legacyconnector.v1_12_2.net.minecraft.block.SoundType sound) {
        super.playGallopSound(sound);
        if (getRNG().nextInt(10) == 0) playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_BREATHE, sound.getVolume() * 0.6F, sound.getPitch());
    }

    @Override
    protected SoundEvent getAngrySound() {
        super.getAngrySound();
        return legacy(SoundEvents.HORSE_ANGRY);
    }

    /** The armour ticks on the horse. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        var armor = mcc$chestSlot(1);
        if (isArmor(armor)) armor.getItem().onHorseArmorTick(mcc$get$world(this), this, armor);
    }

    @Override
    public void onInventoryChanged(legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventory) {
        var before = mcc$hosted() ? getHorseArmorType() : null;
        super.onInventoryChanged(inventory);
        if (before == null) return;
        var now = getHorseArmorType();
        if (mcc$get$ticksExisted(this) > 20 && before != now && now != HorseArmorType.NONE) playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_ARMOR, 0.5F, 1.0F);
    }

    @Override
    protected void updateHorseSlots() {
        super.updateHorseSlots();
        if (mcc$hosted() && horseChest != null) setHorseArmorStack(horseChest.getStackInSlot(1));
    }

    @Override
    public boolean isArmor(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return HorseArmorType.isHorseArmor(stack);
    }

    /** The texture of what it wears, null without. */
    private String mcc$armorTexture() {
        var worn = dataManager.get(HORSE_ARMOR_STACK);
        return worn != null && !worn.isEmpty() ? worn.getItem().getHorseArmorTexture(this, worn) : getHorseArmorType().getTextureName();
    }

    public void setHorseVariant(int variant) {
        var h = mcc$self();
        if (h != null && !mcc$hosted()) {
            var tag = new net.minecraft.nbt.CompoundTag();
            h.saveWithoutId(tag);
            tag.putInt("Variant", variant);
            h.load(tag);
            return;
        }
        dataManager.set(HORSE_VARIANT, variant);
    }

    public int getHorseVariant() {
        var h = mcc$self();
        if (h != null && !mcc$hosted()) return h.getVariant().getId() & 255 | h.getMarkings().getId() << 8 & 65280;
        Integer v = dataManager.get(HORSE_VARIANT);
        return v == null ? 0 : v;
    }

    private static final String[] HORSE_BASE_TEXTURES = {"textures/entity/horse/horse_white.png", "textures/entity/horse/horse_creamy.png",
            "textures/entity/horse/horse_chestnut.png", "textures/entity/horse/horse_brown.png", "textures/entity/horse/horse_black.png",
            "textures/entity/horse/horse_gray.png", "textures/entity/horse/horse_darkbrown.png"};
    private static final String[] HORSE_MARKING_TEXTURES = {null, "textures/entity/horse/horse_markings_white.png", "textures/entity/horse/horse_markings_whitefield.png",
            "textures/entity/horse/horse_markings_whitedots.png", "textures/entity/horse/horse_markings_blackdots.png"};

    /** The texture layers of the horse's coat: base, markings (null for none) and armor (null for none), as resource paths. */
    /** The kind of armor the horse wears (NONE without). */
    public HorseArmorType getHorseArmorType() {
        var worn = HorseArmorType.getByItemStack(dataManager.get(HORSE_ARMOR_STACK));
        // the game's horse has the item only: its number is read from here
        if (worn != HorseArmorType.NONE || mcc$self() != null && !mcc$hosted()) return worn == null ? HorseArmorType.NONE : worn;
        Integer kind = dataManager.get(HORSE_ARMOR);
        return kind == null ? HorseArmorType.NONE : HorseArmorType.getByOrdinal(kind);
    }

    /** 1.8 (client): whether the variant's colour and markings have textures. */
    public boolean hasTexture() {
        int v = getHorseVariant();
        return (v & 255) < HORSE_BASE_TEXTURES.length && ((v & 65280) >> 8) < HORSE_MARKING_TEXTURES.length;
    }

    public String[] getVariantTexturePaths() {
        int v = getHorseVariant();
        String[] paths = new String[3];
        paths[0] = HORSE_BASE_TEXTURES[(v & 255) % HORSE_BASE_TEXTURES.length];
        paths[1] = HORSE_MARKING_TEXTURES[((v & 65280) >> 8) % HORSE_MARKING_TEXTURES.length];
        if (mcc$hosted()) {
            paths[2] = mcc$armorTexture();
            return paths;
        }
        var armor = HorseArmorType.getByItemStack(getItemStackFromSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST));
        paths[2] = armor == null || armor == HorseArmorType.NONE ? null : armor.getTextureName();
        return paths;
    }

    private static final String[] HORSE_BASE_TEXTURES_ABBR = {"hwh", "hcr", "hch", "hbr", "hbl", "hgr", "hdb"};
    private static final String[] HORSE_MARKING_TEXTURES_ABBR = {"", "wo_", "wmo", "wdo", "bdo"};

    /** One name for the texture its coat, markings and armour make together. */
    public String getHorseTexture() {
        int v = getHorseVariant();
        return "horse/" + HORSE_BASE_TEXTURES_ABBR[(v & 255) % 7] + HORSE_MARKING_TEXTURES_ABBR[((v & 65280) >> 8) % 5] + getVariantTexturePaths()[2];
    }

    @Override
    public boolean wearsArmor() {
        return true;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        tag.setInteger("Variant", getHorseVariant());
        var armor = mcc$chestSlot(1);
        if (!armor.isEmpty()) tag.setTag("ArmorItem", armor.writeToNBT(new NBTTagCompound()));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        setHorseVariant(tag.getInteger("Variant"));
        if (tag.hasKey("ArmorItem", 10)) {
            var armor = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tag.getCompoundTag("ArmorItem"));
            if (!armor.isEmpty() && isArmor(armor)) mcc$chestSlot(1, armor);
        }
        updateHorseSlots();
    }

    /** Shows a stack as the horse's armour and counts its protection; a vanilla horse wears it as its body armor. */
    public void setHorseArmorStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack itemStackIn) {
        if (mcc$hosted()) {
            var kind = HorseArmorType.getByItemStack(itemStackIn);
            dataManager.set(HORSE_ARMOR, kind.getOrdinal());
            dataManager.set(HORSE_ARMOR_STACK, itemStackIn);
            if (mcc$get$world(this) == null || mcc$get$world(this).isRemote) return;
            var armor = getEntityAttribute(SharedMonsterAttributes.ARMOR);
            armor.removeModifier(ARMOR_MODIFIER_UUID);
            if (kind.getProtection() != 0) {
                armor.applyModifier(new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ARMOR_MODIFIER_UUID, "Horse armor bonus", kind.getProtection(), 0).setSaved(false));
            }
            return;
        }
        var h = mcc$self();
        if (h != null && !mcc$hosted()) h.setBodyArmorItem(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(itemStackIn));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (mcc$hosted()) super.getAmbientSound();
        return legacy(SoundEvents.HORSE_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        if (mcc$hosted()) super.getHurtSound(source);
        return legacy(SoundEvents.HORSE_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        if (mcc$hosted()) super.getDeathSound();
        return legacy(SoundEvents.HORSE_DEATH);
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        return other != this && (other instanceof EntityDonkey || other instanceof EntityHorse) && canMate() && ((AbstractHorse) other).canMate();
    }

    /** A mule with a donkey, else a foal with the coat of a parent or, now and then, one of its own. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        AbstractHorse child;
        if (ageable instanceof EntityDonkey) {
            child = new EntityMule(mcc$get$world(this));
        } else {
            var other = (EntityHorse) ageable;
            var foal = new EntityHorse(mcc$get$world(this));
            var random = getRNG();
            int pick = random.nextInt(9);
            int coat = pick < 4 ? getHorseVariant() & 255 : pick < 8 ? other.getHorseVariant() & 255 : random.nextInt(7);
            pick = random.nextInt(5);
            coat |= pick < 2 ? getHorseVariant() & 65280 : pick < 4 ? other.getHorseVariant() & 65280 : random.nextInt(5) << 8 & 65280;
            foal.setHorseVariant(coat);
            child = foal;
        }
        setOffspringAttributes(ageable, child);
        return child;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/horse");
    }

    /**
     * Up to 1.10.2 this class was every horse, donkey, mule and undead horse (the kind was a data value); 1.11 split it. Whether an entity was one
     * then ({@code Horses1102} asks this for {@code instanceof EntityHorse} in jars of those versions). A mod's own horse is what it is.
     */
    public static boolean mcc$isAnyHorse(Object entity) {
        return entity instanceof EntityHorse || entity instanceof AbstractHorse h && !h.mcc$hosted() && h.mcc$horse() != null;
    }

    /** The object a cast to this class gave up to 1.10.2: a donkey or mule as an {@code EntityHorse} on the same modern animal; everything else as it is. */
    public static Object mcc$anyHorse(Object entity) {
        return !(entity instanceof EntityHorse) && mcc$isAnyHorse(entity) ? ((AbstractHorse) entity).mcc$anyHorse() : entity;
    }

    /** A donkey, mule or undead horse as the one class of 1.10.2. What a mod attached to the entity stays with the entity's own view. */
    static final class AnyHorse extends EntityHorse {
        private final AbstractHorse own;

        AnyHorse(AbstractHorse own) {
            super((net.minecraft.world.entity.LivingEntity) own.mcc$entity);
            this.own = own;
            mcc$sync();
        }

        /** Follows the entity (its kind may have been changed: a new modern animal) and its inventory object. */
        void mcc$sync() {
            mcc$entity = own.mcc$entity;
            horseChest = own.horseChest;
        }

        /** The entity's own view. */
        AbstractHorse own() {
            return own;
        }

        @Override
        public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            return own.hasCapability(capability, facing);
        }

        @Override
        public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            return own.getCapability(capability, facing);
        }

        /** Only the plain horse shows its coat; the value of the other kinds was 0. */
        @Override
        public int getHorseVariant() {
            return mcc$self() == null ? 0 : super.getHorseVariant();
        }

        /** Only a horse has a coat; donkeys, mules and the undead ones have no such field any more, and the value is dropped. */
        @Override
        public void setHorseVariant(int variant) {
            if (mcc$self() != null) super.setHorseVariant(variant);
        }
    }

    /** The entity's own view behind an {@link #mcc$anyHorse}; any other object as it is. */
    public static Object mcc$ownView(Object horse) {
        return horse instanceof AnyHorse a ? a.own() : horse;
    }
}
