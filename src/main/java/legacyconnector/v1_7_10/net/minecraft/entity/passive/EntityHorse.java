package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;

/**
 * 1.7.10 horse: status flags in watcher slot 16 (bit 2 tame, bit 4 saddled, bit 8 chested), type in slot 19 (0 horse, 1 donkey,
 * 2 mule, 3 zombie, 4 skeleton), variant in slot 20 (colour | markings << 8), owner in 21, armor in 22 (0 none, 1 iron, 2 gold,
 * 3 diamond). A view of a modern horse, donkey, mule, llama or undead horse answers from the modern animal.
 */
public class EntityHorse extends EntityAnimal implements legacyconnector.v1_7_10.net.minecraft.inventory.IInvBasic {
    /** 1.7.10 {@code horseChest}: slot 0 saddle, slot 1 armor, slots 2-16 the chest of a donkey or mule. For a horse of the game it shows what that has. */
    public legacyconnector.v1_7_10.net.minecraft.inventory.AnimalChest horseChest;

    private static final String[] horseTextures = {"textures/entity/horse/horse_white.png", "textures/entity/horse/horse_creamy.png",
            "textures/entity/horse/horse_chestnut.png", "textures/entity/horse/horse_brown.png", "textures/entity/horse/horse_black.png",
            "textures/entity/horse/horse_gray.png", "textures/entity/horse/horse_darkbrown.png"};
    private static final String[] horseTextureAbbrev = {"hwh", "hcr", "hch", "hbr", "hbl", "hgr", "hdb"};
    private static final String[] horseMarkingTextures = {null, "textures/entity/horse/horse_markings_white.png",
            "textures/entity/horse/horse_markings_whitefield.png", "textures/entity/horse/horse_markings_whitedots.png",
            "textures/entity/horse/horse_markings_blackdots.png"};
    private static final String[] horseMarkingTexturesAbbrev = {"", "wo_", "wmo", "wdo", "bdo"};
    /** 1.7.10's private jump strength attribute (mods read it by reflection and set it on their mounts). */
    private static final legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttribute horseJumpStrength =
            new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.RangedAttribute("horse.jumpStrength", 0.7D, 0.0D, 2.0D)
                    .setDescription("Jump Strength").setShouldWatch(true);

    private static final String[] horseArmorTextures = {null, "textures/entity/horse/armor/horse_armor_iron.png",
            "textures/entity/horse/armor/horse_armor_gold.png", "textures/entity/horse/armor/horse_armor_diamond.png"};
    private static final String[] horseArmorTexturesAbbrev = {"", "meo", "goo", "dio"};

    private final String[] field_110280_bW = new String[3];
    private String field_110286_bQ;

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityHorse(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
        if (mcc$horse() != null) func_110226_cD();
    }

    public EntityHorse(World world) {
        super(world);
        mcc$kindSize(1.4F, 1.6F);
        func_110226_cD();
        mcc$vanillaTasks();
    }

    // ------------------------------------------------------------------ the horse chest (1.7.10 semantics)

    /** The size of the horse chest: 17 for a chested donkey or mule, 2 (saddle, armor) otherwise. */
    protected int func_110225_cC() {
        int type = getHorseType();
        return isChested() && (type == 1 || type == 2) ? 17 : 2;
    }

    /** (Re)creates the horse chest at the current size, keeping what fits, and listens to it. */
    protected void func_110226_cD() {
        if (mcc$horse() != null) { // the game's horse has its inventory, and makes room in it with the chest
            if (horseChest == null) horseChest = new GameChest();
            return;
        }
        var old = horseChest;
        horseChest = new legacyconnector.v1_7_10.net.minecraft.inventory.AnimalChest("HorseChest", func_110225_cC());
        horseChest.func_110133_a(getCommandSenderName());
        if (old != null) {
            old.func_110132_b(this);
            int n = Math.min(old.getSizeInventory(), horseChest.getSizeInventory());
            for (int i = 0; i < n; i++) {
                ItemStack stack = old.getStackInSlot(i);
                if (stack != null) horseChest.setInventorySlotContents(i, stack.copy());
            }
        }
        horseChest.func_110134_a(this);
        func_110232_cE();
    }

    private final class GameChest extends legacyconnector.v1_7_10.net.minecraft.inventory.AnimalChest {
        GameChest() {
            super("HorseChest", 2);
        }

        @Override
        protected net.minecraft.world.Container mcc$live() {
            var h = mcc$horse();
            return h == null ? null : new org.kylebeep.legacyconnector.core.HorseSlots(h);
        }

        @Override
        protected String mcc$liveName() {
            return getCommandSenderName();
        }
    }

    /** Applies the saddle and armor slots of the chest to the horse's flags. */
    protected void func_110232_cE() {
        if (horseChest == null || mcc$horse() != null || mcc$world().isRemote) return;
        setHorseSaddled(horseChest.getStackInSlot(0) != null);
        if (canWearArmor()) setHorseArmorStack(horseChest.getStackInSlot(1));
    }

    /** The AI of the 1.7.10 constructor: mods' subclasses inherit it (and some look the tasks up to replace them). */
    private void mcc$vanillaTasks() {
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIPanic(this, 1.2D));
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIRunAroundLikeCrazy(this, 1.2D));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 0.7D));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(horseJumpStrength);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(53.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.22499999403953552D);
    }

    @Override
    public void onInventoryChanged(legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic inventory) {
        int armor = func_110241_cb();
        boolean saddled = isHorseSaddled();
        func_110232_cE();
        if (mcc$get$ticksExisted(this) > 20 && armor != func_110241_cb()) playSound("mob.horse.armor", 0.5F, 1.0F);
        if (mcc$get$ticksExisted(this) > 20 && !saddled && isHorseSaddled()) playSound("mob.horse.leather", 0.5F, 1.0F);
    }

    /** Opens the horse inventory for the player (a tame horse without another rider). */
    public void openGUI(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$world().isRemote || !isTame()) return;
        var rider = mcc$get$riddenByEntity(this);
        if (rider != null && rider != player) return;
        var h = mcc$horse();
        if (h != null) { // the game's own window, on its own way to a player
            if (player.mcc$player() != null) h.openCustomInventoryScreen(player.mcc$player());
            return;
        }
        if (horseChest == null) return;
        horseChest.func_110133_a(getCommandSenderName());
        player.displayGUIHorse(this, horseChest);
    }

    /** Saves like 1.7.10: {@code ChestedHorse}, {@code Items} (slots 2+), {@code ArmorItem}, {@code SaddleItem}, type, variant, tame, owner. */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setBoolean("EatingHaystack", isEatingHaystack());
        tag.setBoolean("HasReproduced", getHasReproduced());
        tag.setBoolean("Bred", func_110205_ce());
        tag.setInteger("Temper", getTemper());
        tag.setBoolean("ChestedHorse", isChested());
        tag.setInteger("Type", getHorseType());
        tag.setInteger("Variant", getHorseVariant());
        tag.setBoolean("Tame", isTame());
        tag.setString("OwnerUUID", func_152119_ch());
        if (horseChest == null) return;
        if (isChested()) {
            var items = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
            for (int i = 2; i < horseChest.getSizeInventory(); i++) {
                ItemStack stack = horseChest.getStackInSlot(i);
                if (stack == null) continue;
                var entry = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
                entry.setByte("Slot", (byte) i);
                stack.writeToNBT(entry);
                items.appendTag(entry);
            }
            tag.setTag("Items", items);
        }
        if (horseChest.getStackInSlot(1) != null) tag.setTag("ArmorItem", horseChest.getStackInSlot(1).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()));
        if (horseChest.getStackInSlot(0) != null) tag.setTag("SaddleItem", horseChest.getStackInSlot(0).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()));
    }

    /** A donkey or mule is an animal of its own today, and only that one has a chest to read. */
    @Override
    protected void mcc$becomeSaved(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (tag.hasKey("Type", 99)) setHorseType(tag.getInteger("Type"));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$ownTag(tag) && !mcc$hosted()) {
            if (!mcc$hasRead(tag, "OwnerUUID", "Owner")) func_152120_b(tag.getString("OwnerUUID")); // the rest has the same names today
            return;
        }
        setEatingHaystack(tag.getBoolean("EatingHaystack"));
        func_110242_l(tag.getBoolean("Bred"));
        setHasReproduced(tag.getBoolean("HasReproduced"));
        if (tag.hasKey("Type")) setHorseType(tag.getInteger("Type"));
        if (tag.hasKey("Variant")) setHorseVariant(tag.getInteger("Variant"));
        if (tag.hasKey("ChestedHorse")) setChested(tag.getBoolean("ChestedHorse"));
        if (tag.hasKey("Temper")) setTemper(tag.getInteger("Temper"));
        if (tag.hasKey("Tame")) setHorseTamed(tag.getBoolean("Tame"));
        if (tag.hasKey("OwnerUUID")) func_152120_b(tag.getString("OwnerUUID"));
        // a horse that has the attribute of the first horse saves ("Speed") runs by a quarter of it
        var speed = getAttributeMap().getAttributeInstanceByName("Speed");
        if (speed != null) getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(speed.getBaseValue() * 0.25D);
        func_110226_cD(); // the size follows the chested flag and type just read
        if (horseChest == null) return;
        if (isChested()) {
            var items = tag.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                var entry = items.getCompoundTagAt(i);
                int slot = org.kylebeep.legacyconnector.core.OldStackTags.chestSlot(entry.mcc$modern());
                if (slot >= 2 && slot < horseChest.getSizeInventory()) horseChest.setInventorySlotContents(slot, ItemStack.loadItemStackFromNBT(entry));
            }
        }
        if (tag.hasKey("ArmorItem", 10)) {
            ItemStack armor = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("ArmorItem"));
            if (armor != null && func_146085_a(armor.getItem())) horseChest.setInventorySlotContents(1, armor);
        }
        if (tag.hasKey("SaddleItem", 10)) {
            ItemStack saddle = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("SaddleItem"));
            if (saddle != null && saddle.getItem() == Items.saddle) horseChest.setInventorySlotContents(0, saddle);
        } else if (tag.getBoolean("Saddle")) {
            horseChest.setInventorySlotContents(0, new ItemStack(Items.saddle));
        }
        func_110232_cE();
    }

    /** The modern horse this is a view of (null for a mod's horse, which keeps the legacy watcher). */
    private AbstractHorse mcc$horse() {
        return mcc$entity instanceof AbstractHorse h && !mcc$hosted() ? h : null;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, 0);
        dataWatcher.addObject(19, (byte) 0);
        dataWatcher.addObject(20, 0);
        dataWatcher.addObject(21, "");
        dataWatcher.addObject(22, 0);
    }

    /** A foal of two horses, a mule of a horse and a donkey; its coat is one parent's or a new one, its health, jump and speed lie between the parents' and a new roll. */
    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        EntityHorse other = (EntityHorse) mate, child = new EntityHorse(mcc$world());
        int mine = getHorseType(), its = other.getHorseType();
        int type = mine == its ? mine : mine == 0 && its == 1 || mine == 1 && its == 0 ? 2 : 0;
        if (type == 0) {
            int roll = rand.nextInt(9);
            int variant = roll < 4 ? getHorseVariant() & 255 : roll < 8 ? other.getHorseVariant() & 255 : rand.nextInt(7);
            roll = rand.nextInt(5);
            variant |= roll < 2 ? getHorseVariant() & 65280 : roll < 4 ? other.getHorseVariant() & 65280 : rand.nextInt(5) << 8 & 65280;
            child.setHorseVariant(variant);
        }
        child.setHorseType(type);
        double health = getEntityAttribute(SharedMonsterAttributes.maxHealth).getBaseValue() + mate.getEntityAttribute(SharedMonsterAttributes.maxHealth).getBaseValue()
                + func_110267_cL();
        child.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(health / 3.0D);
        child.mcc$setJumpBase((mcc$jumpBase() + other.mcc$jumpBase() + func_110245_cM()) / 3.0D);
        double speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed).getBaseValue()
                + mate.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getBaseValue() + func_110203_cN();
        child.getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(speed / 3.0D);
        return child;
    }

    /** The jump strength without modifiers: the 1.7.10 attribute of a mod's horse, the modern one of the game's. */
    private double mcc$jumpBase() {
        var h = mcc$horse();
        return h != null ? h.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) : getEntityAttribute(horseJumpStrength).getBaseValue();
    }

    private void mcc$setJumpBase(double strength) {
        var h = mcc$horse();
        if (h == null) getEntityAttribute(horseJumpStrength).setBaseValue(strength);
        else h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH).setBaseValue(strength);
    }

    /** A rolled maximum health. */
    private float func_110267_cL() {
        return 15.0F + rand.nextInt(8) + rand.nextInt(9);
    }

    /** A rolled jump strength. */
    private double func_110245_cM() {
        return 0.4000000059604645D + rand.nextDouble() * 0.2D + rand.nextDouble() * 0.2D + rand.nextDouble() * 0.2D;
    }

    /** A rolled speed. */
    private double func_110203_cN() {
        return (0.44999998807907104D + rand.nextDouble() * 0.3D + rand.nextDouble() * 0.3D + rand.nextDouble() * 0.3D) * 0.25D;
    }

    private boolean getHorseWatchableObjectIntAsBoolean(int bit) {
        return (dataWatcher.getWatchableObjectInt(16) & bit) != 0;
    }

    private void setHorseWatchableBoolean(int bit, boolean value) {
        int flags = dataWatcher.getWatchableObjectInt(16);
        dataWatcher.updateObject(16, value ? flags | bit : flags & ~bit);
    }

    public boolean isTame() {
        var h = mcc$horse();
        return h != null ? h.isTamed() : getHorseWatchableObjectIntAsBoolean(2);
    }

    public void setHorseTamed(boolean tamed) {
        var h = mcc$horse();
        if (h != null) h.setTamed(tamed);
        else setHorseWatchableBoolean(2, tamed);
    }

    public boolean isHorseSaddled() {
        var h = mcc$horse();
        return h != null ? h.isSaddled() : getHorseWatchableObjectIntAsBoolean(4);
    }

    /** 0 horse, 1 donkey (and llama), 2 mule, 3 zombie horse, 4 skeleton horse. */
    public int getHorseType() {
        return dataWatcher.getWatchableObjectByte(19);
    }

    /** The number of the game's animal. */
    public static int mcc$typeOf(AbstractHorse h) {
        if (h instanceof net.minecraft.world.entity.animal.horse.Mule) return 2;
        if (h instanceof AbstractChestedHorse) return 1;
        if (h instanceof net.minecraft.world.entity.animal.horse.ZombieHorse) return 3;
        if (h instanceof net.minecraft.world.entity.animal.horse.SkeletonHorse) return 4;
        return 0;
    }

    /** Makes the game's animal the one of that number; one it has none for stays what it is. */
    public final void mcc$become(AbstractHorse h, int type) {
        if (type < 0 || type > 4 || type == mcc$typeOf(h)) return;
        org.kylebeep.legacyconnector.core.EntityKinds.become(h, switch (type) {
            case 1 -> net.minecraft.world.entity.EntityType.DONKEY;
            case 2 -> net.minecraft.world.entity.EntityType.MULE;
            case 3 -> net.minecraft.world.entity.EntityType.ZOMBIE_HORSE;
            case 4 -> net.minecraft.world.entity.EntityType.SKELETON_HORSE;
            default -> net.minecraft.world.entity.EntityType.HORSE;
        }, e -> org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.bind(this, e));
    }

    /** Changes the type: a vanilla horse becomes the modern animal of that kind, a mod's own keeps the value. */
    public void setHorseType(int type) {
        dataWatcher.updateObject(19, (byte) type);
        if (mcc$horse() == null) resetTexturePrefix();
    }

    /** Coat colour (0-6) | markings (0-4) << 8. */
    public int getHorseVariant() {
        return dataWatcher.getWatchableObjectInt(20);
    }

    public void setHorseVariant(int variant) {
        dataWatcher.updateObject(20, Integer.valueOf(variant));
        resetTexturePrefix();
    }

    /** The owner's UUID as a string ("" when untamed). */
    public String func_152119_ch() {
        var h = mcc$horse();
        if (h != null) return h.getOwnerUUID() == null ? "" : h.getOwnerUUID().toString();
        return dataWatcher.getWatchableObjectString(21);
    }

    public void func_152120_b(String owner) {
        var h = mcc$horse();
        if (h != null) {
            try {
                h.setOwnerUUID(owner == null || owner.isEmpty() ? null : java.util.UUID.fromString(owner));
            } catch (IllegalArgumentException e) {
                // not a UUID (an old name): leave the owner
            }
            return;
        }
        dataWatcher.updateObject(21, owner == null ? "" : owner);
    }

    public boolean isChested() {
        var h = mcc$horse();
        if (h != null) return h instanceof AbstractChestedHorse c && c.hasChest();
        return getHorseWatchableObjectIntAsBoolean(8);
    }

    public void setChested(boolean chested) {
        var h = mcc$horse();
        if (h != null) {
            // with the chest the game makes room for what goes into it; without that there were no slots to put anything in
            if (h instanceof AbstractChestedHorse c && chested) c.getSlot(499).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST));
            else if (h instanceof AbstractChestedHorse c) c.setChest(false);
            return;
        }
        setHorseWatchableBoolean(8, chested);
    }

    /** Only donkeys and mules carry chests. */
    public boolean canCarryChest() {
        int type = getHorseType();
        return type == 1 || type == 2;
    }

    /** Makes the player its owner and the horse tame, whether it was before or not. */
    public boolean setTamedBy(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (player != null) func_152120_b(player.getUniqueID().toString());
        setHorseTamed(true);
        return true;
    }

    /** The most temper a horse can have before it is tamed (100). */
    public int getMaxTemper() {
        var h = mcc$horse();
        return h != null ? h.getMaxTemper() : 100;
    }

    /** Raises the temper (not above the maximum) and returns the new value (1.6.4 name). */
    public int increaseTemper(int amount) {
        var h = mcc$horse();
        int value = MathHelper.clamp_int(getTemper() + amount, 0, getMaxTemper());
        if (h == null) setTemper(value);
        else h.setTemper(value);
        return value;
    }

    /** The owner's player name ("" when untamed or offline; 1.6.4 stored the name, 1.7.10 the UUID). */
    public String getOwnerName() {
        var h = mcc$horse();
        if (h == null || h.getOwnerUUID() == null) return "";
        var owner = h.level().getPlayerByUUID(h.getOwnerUUID());
        return owner != null ? owner.getGameProfile().getName() : "";
    }

    private int mcc$temper;

    /** The horse's temper (how far it is from being tamed by riding; a mod's own horse keeps what its code set). */
    public int getTemper() {
        var h = mcc$horse();
        return h != null ? h.getTemper() : mcc$temper;
    }

    /** Sets the temper (0 to the maximum). */
    public void setTemper(int temper) {
        var h = mcc$horse();
        if (h != null) h.setTemper(Math.max(0, Math.min(h.getMaxTemper(), temper)));
        else mcc$temper = temper;
    }

    /** Mules and the undead cannot breed. */
    public boolean isSterile() {
        return isUndead() || getHorseType() == 2;
    }

    /** {@code func_110201_q}: how far the mouth is open (0-1), as {@link #getMouthOpennessAngle}. */
    public float func_110201_q(float partialTicks) {
        return getMouthOpennessAngle(partialTicks);
    }

    /** Whether a rider is making the horse jump (the charge bar); a modern horse keeps it as its own flag. */
    public void setHorseJumping(boolean jumping) {
        mcc$jumping = jumping;
        var h = mcc$horse();
        if (h != null) h.setIsJumping(jumping);
    }

    private boolean mcc$jumping;

    /** Whether the horse is in the middle of a charged jump. */
    public boolean isHorseJumping() {
        return mcc$jumping;
    }

    /** The charge of the rider's jump (0 to 100): a modern horse jumps with it. */
    public void setJumpPower(int power) {
        var h = mcc$horse();
        if (h != null) {
            h.onPlayerJump(power);
        } else if (isHorseSaddled()) {
            if (power < 0) {
                power = 0;
            } else {
                field_110294_bI = true;
                makeHorseRear();
            }
            jumpPower = power >= 90 ? 1.0F : 0.4F + 0.4F * power / 90.0F;
        }
    }

    /** The charge of the jump it is about to make (0: none). */
    protected float jumpPower;
    private boolean field_110294_bI;

    /** The type and variant a spawned horse is created with (the group the natural spawn carries). */
    public static class GroupData implements legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData {
        public int field_111107_a;
        public int field_111106_b;

        public GroupData(int type, int variant) {
            this.field_111107_a = type;
            this.field_111106_b = variant;
        }
    }

    private boolean hasReproduced;

    /** Whether the horse has bred already: modern horses do not track it, it is only kept. */
    public boolean getHasReproduced() {
        return hasReproduced;
    }

    public void setHasReproduced(boolean reproduced) {
        hasReproduced = reproduced;
    }

    /** Whether it was bred by its parents (flag 16, saved as "Bred"). */
    public boolean func_110205_ce() {
        return getHorseWatchableObjectIntAsBoolean(16);
    }

    public void func_110242_l(boolean breeding) {
        setHorseWatchableBoolean(16, breeding);
    }

    /** Whether the horse is eating (lowering its head to the grass). */
    public boolean isEatingHaystack() {
        var h = mcc$horse();
        return h != null ? h.isEating() : getHorseWatchableObjectIntAsBoolean(32);
    }

    /** Starts or stops the eating animation (head down to the grass). */
    public void setEatingHaystack(boolean eating) {
        var h = mcc$horse();
        if (h != null) h.setEating(eating);
        else setHorseWatchableBoolean(32, eating);
    }

    /** Rears the horse up on its hind legs or puts it down. */
    public void setRearing(boolean rearing) {
        var h = mcc$horse();
        if (h != null) {
            h.setStanding(rearing);
            return;
        }
        if (rearing) setEatingHaystack(false);
        setHorseWatchableBoolean(64, rearing);
    }

    /** Whether the horse is rearing (up on its hind legs). */
    public boolean isRearing() {
        var h = mcc$horse();
        return h != null ? h.isStanding() : getHorseWatchableObjectIntAsBoolean(64);
    }

    /** Rears up with the angry whinny. */
    public void makeHorseRearWithSound() {
        var h = mcc$horse();
        if (h != null) {
            h.makeMad();
            return;
        }
        makeHorseRear();
        String angry = getAngrySoundName();
        if (angry != null) playSound(angry, getSoundVolume(), getSoundPitch());
    }

    /** The horse's jump strength (0.4 - 1.0 in 1.7.10; the modern jump strength attribute has the same scale). */
    public double getHorseJumpStrength() {
        var h = mcc$horse();
        return h != null ? h.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH) : getEntityAttribute(horseJumpStrength).getAttributeValue();
    }

    /** Saddles the horse (or takes the saddle off). */
    public void setHorseSaddled(boolean saddled) {
        var h = mcc$horse();
        if (h != null) {
            if (saddled) h.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), net.minecraft.sounds.SoundSource.NEUTRAL);
            else h.getSlot(400).set(net.minecraft.world.item.ItemStack.EMPTY); // slot 400: the saddle
        } else {
            setHorseWatchableBoolean(4, saddled);
        }
    }

    /** Puts horse armor on (an empty stack takes it off). */
    public void setHorseArmorStack(ItemStack armor) {
        var h = mcc$horse();
        if (h != null) {
            h.setBodyArmorItem(armor == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(armor)); // dropped with its chest
        } else {
            int type = armor == null || armor.getItem() == null ? 0 : armor.getItem() == Items.iron_horse_armor ? 1 : armor.getItem() == Items.golden_horse_armor ? 2
                    : armor.getItem() == Items.diamond_horse_armor ? 3 : 0;
            dataWatcher.updateObject(22, type);
        }
    }

    /** Only horses wear armor. */
    public boolean canWearArmor() {
        return getHorseType() == 0;
    }

    /** The armor worn: 0 none, 1 iron, 2 gold, 3 diamond. */
    public int func_110241_cb() {
        return dataWatcher.getWatchableObjectInt(22);
    }

    /** Whether the item is horse armor. */
    public static boolean func_146085_a(Item item) {
        return item == Items.iron_horse_armor || item == Items.golden_horse_armor || item == Items.diamond_horse_armor;
    }

    /** Drops what the chest holds, then the chest itself. */
    public void dropChestItems() {
        var h = mcc$horse();
        if (h != null) {
            if (!mcc$world().isRemote && horseChest != null) {
                // all of it, saddle and armor too, and off the horse: the game drops what is still there when it dies
                for (int i = 0; i < horseChest.getSizeInventory(); i++) {
                    ItemStack stack = horseChest.getStackInSlotOnClosing(i);
                    if (stack != null) entityDropItem(stack, 0.0F);
                }
                horseChest.markDirty();
            }
        } else if (horseChest != null && !mcc$world().isRemote) {
            // a mod's horse: saddle, armor and what a chest holds
            for (int i = 0; i < horseChest.getSizeInventory(); i++) {
                ItemStack stack = horseChest.getStackInSlot(i);
                if (stack != null) entityDropItem(stack, 0.0F);
            }
        }
        dropChests();
    }

    /** Drops the chest (its contents stay) and takes it off. */
    public void dropChests() {
        if (!mcc$world().isRemote && isChested()) {
            entityDropItem(new ItemStack(Blocks.chest, 1), 0.0F);
            setChested(false);
        }
    }

    // ------------------------------------------------------------------ client textures (JourneyMap draws horse icons from them)

    private void resetTexturePrefix() {
        field_110286_bQ = null;
    }

    private void setHorseTexturePaths() {
        String prefix = "horse/";
        field_110280_bW[0] = null;
        field_110280_bW[1] = null;
        field_110280_bW[2] = null;
        int type = getHorseType();
        int variant = getHorseVariant();
        if (type == 0) {
            int colour = Math.min(variant & 255, horseTextures.length - 1);
            int markings = Math.min((variant & 65280) >> 8, horseMarkingTextures.length - 1);
            field_110280_bW[0] = horseTextures[colour];
            prefix += horseTextureAbbrev[colour];
            field_110280_bW[1] = horseMarkingTextures[markings];
            prefix += horseMarkingTexturesAbbrev[markings];
        } else {
            field_110280_bW[0] = "";
            prefix += "_" + type + "_";
        }
        int armor = Math.min(func_110241_cb(), horseArmorTextures.length - 1);
        field_110280_bW[2] = horseArmorTextures[armor];
        prefix += horseArmorTexturesAbbrev[armor];
        field_110286_bQ = prefix;
    }

    /** A key naming the combination of coat, markings and armor (the renderer caches layered textures by it). */
    public String getHorseTexture() {
        setHorseTexturePaths();
        return field_110286_bQ;
    }

    /** The coat, markings and armor texture paths (null where there is none). */
    public String[] getVariantTexturePaths() {
        setHorseTexturePaths();
        return field_110280_bW;
    }

    // ------------------------------------------------------------------ animation state read by the renderer and model

    /** Whether the horse is grown up. */
    public boolean isAdultHorse() {
        return !isChild();
    }

    /** Render scale: 1 for adults, 0.5 growing to 1 over a foal's 24000 ticks (1.7.10's formula). */
    public float getHorseSize() {
        int age = getGrowingAge();
        return age >= 0 ? 1.0F : 0.5F + (float) (-24000 - age) / -24000.0F * 0.5F;
    }

    /** How far the head is lowered to the grass (0-1). */
    public float getGrassEatingAmount(float partialTicks) {
        var h = mcc$horse();
        return h != null ? h.getEatAnim(partialTicks) : prevHeadLean + (headLean - prevHeadLean) * partialTicks;
    }

    /** How far the horse is up on its hind legs (0-1). */
    public float getRearingAmount(float partialTicks) {
        var h = mcc$horse();
        return h != null ? h.getStandAnim(partialTicks) : prevRearingAmount + (rearingAmount - prevRearingAmount) * partialTicks;
    }

    /** How far the mouth is open (0-1). */
    public float getMouthOpennessAngle(float partialTicks) {
        var h = mcc$horse();
        return h != null ? h.getMouthAnim(partialTicks) : prevMouthOpenness + (mouthOpenness - prevMouthOpenness) * partialTicks;
    }

    /** Whether the skin is composed of layers (coat, markings, armor) rather than one fixed texture. */
    public boolean func_110239_cn() {
        return getHorseType() == 0 || func_110241_cb() > 0;
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    // ------------------------------------------------------------------ a mod's own horse: what 1.7.10's class did itself

    private static final int[] armorValues = {0, 5, 7, 11};
    private int eatingHaystackCounter;
    private int openMouthCounter;
    private int jumpRearingCounter;
    public int field_110278_bp;
    public int field_110279_bq;
    private int gallopTime;
    private float headLean;
    private float prevHeadLean;
    private float rearingAmount;
    private float prevRearingAmount;
    private float mouthOpenness;
    private float prevMouthOpenness;
    /** The rider's jump key: whether it was down in the last tick, and for how many ticks. */
    private boolean mcc$jumpKey;
    private int mcc$jumpKeyTicks;

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || method.equals("updateRiderPosition") || method.equals("isOnLadder") || method.equals("isMovementBlocked")
                || super.mcc$answers(method);
    }

    /** Zombie and skeleton horses. */
    public boolean isUndead() {
        int type = getHorseType();
        return type == 3 || type == 4;
    }

    /** Whether it can be ridden: grown up. */
    public boolean func_110253_bW() {
        return isAdultHorse();
    }

    @Override
    public boolean allowLeashing() {
        return (!mcc$hosted() || !isUndead()) && super.allowLeashing();
    }

    @Override
    public void setScaleForAge(boolean child) {
        if (mcc$hosted()) setScale(child ? getHorseSize() : 1.0F);
        else super.setScaleForAge(child);
    }

    @Override
    public String getCommandSenderName() {
        if (!mcc$hosted()) return super.getCommandSenderName();
        if (hasCustomNameTag()) return getCustomNameTag();
        return StatCollector.translateToLocal(switch (getHorseType()) {
            case 1 -> "entity.donkey.name";
            case 2 -> "entity.mule.name";
            case 3 -> "entity.zombiehorse.name";
            case 4 -> "entity.skeletonhorse.name";
            default -> "entity.horse.name";
        });
    }

    /** Food heals, ages, calms and pairs it; armor, saddle, chest and a sneaking owner open its inventory; else the player gets on. */
    @Override
    protected boolean interact(EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (!mcc$hosted() || held != null && held.getItem() == Items.spawn_egg) return super.interact(player);
        if (!isTame() && isUndead()) return false;
        if (isTame() && isAdultHorse() && player.isSneaking()) {
            openGUI(player);
            return true;
        }
        if (func_110253_bW() && mcc$get$riddenByEntity(this) != null) return super.interact(player);
        if (held != null) {
            Item item = held.getItem();
            boolean used = false;
            if (canWearArmor() && func_146085_a(item)) {
                if (!isTame()) makeHorseRearWithSound();
                else openGUI(player);
                return true;
            }
            if (!isUndead()) {
                float heal = 0.0F;
                int growth = 0, temper = 0;
                if (item == Items.wheat) {
                    heal = 2.0F;
                    growth = 60;
                    temper = 3;
                } else if (item == Items.sugar) {
                    heal = 1.0F;
                    growth = 30;
                    temper = 3;
                } else if (item == Items.bread) {
                    heal = 7.0F;
                    growth = 180;
                    temper = 3;
                } else if (Block.getBlockFromItem(item) == Blocks.hay_block) {
                    heal = 20.0F;
                    growth = 180;
                } else if (item == Items.apple) {
                    heal = 3.0F;
                    growth = 60;
                    temper = 3;
                } else if (item == Items.golden_carrot) {
                    heal = 4.0F;
                    growth = 60;
                    temper = 5;
                } else if (item == Items.golden_apple) {
                    heal = 10.0F;
                    growth = 240;
                    temper = 10;
                }
                if ((item == Items.golden_carrot || item == Items.golden_apple) && isTame() && getGrowingAge() == 0) {
                    used = true;
                    func_146082_f(player);
                }
                if (getHealth() < getMaxHealth() && heal > 0.0F) {
                    heal(heal);
                    used = true;
                }
                if (!isAdultHorse() && growth > 0) {
                    addGrowth(growth);
                    used = true;
                }
                if (temper > 0 && (used || !isTame()) && temper < getMaxTemper()) {
                    used = true;
                    increaseTemper(temper);
                }
                if (used) func_110266_cB();
            }
            if (!isTame() && !used) {
                if (held.interactWithEntity(player, this)) return true;
                makeHorseRearWithSound();
                return true;
            }
            if (!used && canCarryChest() && !isChested() && item == Item.getItemFromBlock(Blocks.chest)) {
                setChested(true);
                playSound("mob.chickenplop", 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
                used = true;
                func_110226_cD();
            }
            if (!used && func_110253_bW() && !isHorseSaddled() && item == Items.saddle) {
                openGUI(player);
                return true;
            }
            if (used) {
                mcc$useOne(player, held);
                return true;
            }
        }
        if (!func_110253_bW() || mcc$get$riddenByEntity(this) != null) return super.interact(player);
        if (held != null && held.interactWithEntity(player, this)) return true;
        func_110237_h(player);
        return true;
    }

    /** The player gets on. */
    private void func_110237_h(EntityPlayer player) {
        mcc$set$rotationYaw(player, mcc$get$rotationYaw(this));
        mcc$set$rotationPitch(player, mcc$get$rotationPitch(this));
        setEatingHaystack(false);
        setRearing(false);
        if (!mcc$world().isRemote) player.mountEntity(this);
    }

    /** One in ten is a donkey, the rest are horses of any coat (a group has one coat with any markings); one in five is a foal. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        if (!mcc$hosted()) return data;
        int type, variant = 0;
        if (data instanceof GroupData group) {
            type = group.field_111107_a;
            variant = group.field_111106_b & 255 | rand.nextInt(5) << 8;
        } else {
            if (rand.nextInt(10) == 0) {
                type = 1;
            } else {
                int coat = rand.nextInt(7), markings = rand.nextInt(5);
                type = 0;
                variant = coat | markings << 8;
            }
            data = new GroupData(type, variant);
        }
        setHorseType(type);
        setHorseVariant(variant);
        if (rand.nextInt(5) == 0) setGrowingAge(-24000);
        IAttributeInstance health = getEntityAttribute(SharedMonsterAttributes.maxHealth), speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (type != 4 && type != 3) {
            health.setBaseValue(func_110267_cL());
            speed.setBaseValue(type == 0 ? func_110203_cN() : 0.17499999701976776D);
        } else {
            health.setBaseValue(15.0D);
            speed.setBaseValue(0.20000000298023224D);
        }
        getEntityAttribute(horseJumpStrength).setBaseValue(type != 2 && type != 1 ? func_110245_cM() : 0.5D);
        setHealth(getMaxHealth());
        return data;
    }

    @Override
    public int getMaxSpawnedInChunk() {
        return 6;
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        if (other == this || other.getClass() != getClass()) return false;
        EntityHorse mate = (EntityHorse) other;
        if (!canMate() || !mate.canMate()) return false;
        int mine = getHorseType(), its = mate.getHorseType();
        return mine == its || mine == 0 && its == 1 || mine == 1 && its == 0;
    }

    private boolean canMate() {
        return mcc$get$riddenByEntity(this) == null && mcc$get$ridingEntity(this) == null && isTame() && isAdultHorse() && !isSterile() && getHealth() >= getMaxHealth();
    }

    /** What a horse eats is seen to in {@code interact}. */
    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return !mcc$hosted() && super.isBreedingItem(stack);
    }

    private void openHorseMouth() {
        if (mcc$world().isRemote || !mcc$hosted()) return;
        openMouthCounter = 1;
        setHorseWatchableBoolean(128, true);
    }

    private void makeHorseRear() {
        if (mcc$world().isRemote || !mcc$hosted()) return;
        jumpRearingCounter = 1;
        setRearing(true);
    }

    /** It eats out of the hand. */
    private void func_110266_cB() {
        openHorseMouth();
        mcc$world().playSoundAtEntity(this, "eating", 1.0F, 1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.2F);
    }

    private String mcc$voice(String sound) {
        return switch (getHorseType()) {
            case 3 -> "mob.horse.zombie." + sound;
            case 4 -> "mob.horse.skeleton." + sound;
            case 1, 2 -> "mob.horse.donkey." + sound;
            default -> "mob.horse." + sound;
        };
    }

    @Override
    protected String getLivingSound() {
        if (!mcc$hosted()) return super.getLivingSound();
        openHorseMouth();
        if (rand.nextInt(10) == 0 && !isMovementBlocked()) makeHorseRear();
        return mcc$voice("idle");
    }

    @Override
    protected String getHurtSound() {
        if (!mcc$hosted()) return super.getHurtSound();
        openHorseMouth();
        if (rand.nextInt(3) == 0) makeHorseRear();
        return mcc$voice("hit");
    }

    @Override
    protected String getDeathSound() {
        if (!mcc$hosted()) return super.getDeathSound();
        openHorseMouth();
        return mcc$voice("death");
    }

    protected String getAngrySoundName() {
        openHorseMouth();
        makeHorseRear();
        return isUndead() ? null : mcc$voice("angry");
    }

    @Override
    protected float getSoundVolume() {
        return mcc$hosted() ? 0.8F : super.getSoundVolume();
    }

    @Override
    public int getTalkInterval() {
        return mcc$hosted() ? 400 : super.getTalkInterval();
    }

    /** Hooves: soft, on wood, and with a rider the gallop after the first five steps. */
    @Override
    protected void playStepSound(int x, int y, int z, Block block) {
        if (!mcc$hosted()) {
            super.playStepSound(x, y, z, block);
            return;
        }
        Block.SoundType sound = mcc$world().getBlock(x, y + 1, z) == Blocks.snow_layer ? Blocks.snow_layer.stepSound : block.stepSound;
        if (block.getMaterial().isLiquid()) return;
        int type = getHorseType();
        float volume = sound.getVolume(), pitch = sound.getPitch();
        if (mcc$get$riddenByEntity(this) != null && type != 1 && type != 2) {
            ++gallopTime;
            if (gallopTime > 5 && gallopTime % 3 == 0) {
                playSound("mob.horse.gallop", volume * 0.15F, pitch);
                if (type == 0 && rand.nextInt(10) == 0) playSound("mob.horse.breathe", volume * 0.6F, pitch);
            } else if (gallopTime <= 5) {
                playSound("mob.horse.wood", volume * 0.15F, pitch);
            }
        } else {
            playSound(sound == Block.soundTypeWood ? "mob.horse.wood" : "mob.horse.soft", volume * 0.15F, pitch);
        }
    }

    /** Six blocks do not hurt it; what hurts it hurts its rider too. */
    @Override
    protected void fall(float distance) {
        if (!mcc$hosted()) {
            super.fall(distance);
            return;
        }
        if (distance > 1.0F) playSound("mob.horse.land", 0.4F, 1.0F);
        int damage = MathHelper.ceiling_float_int(distance * 0.5F - 3.0F);
        if (damage <= 0) return;
        attackEntityFrom(DamageSource.fall, damage);
        Entity rider = mcc$get$riddenByEntity(this);
        if (rider != null) rider.attackEntityFrom(DamageSource.fall, damage);
        // the turn in the height is 1.7.10's own
        Block ground = mcc$world().getBlock(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$get$posY(this) - 0.2D - mcc$get$prevRotationYaw(this)),
                MathHelper.floor_double(mcc$get$posZ(this)));
        if (ground.getMaterial() == Material.air) return;
        Block.SoundType step = ground.stepSound;
        mcc$world().playSoundAtEntity(this, step.getStepResourcePath(), step.getVolume() * 0.5F, step.getPitch() * 0.75F);
    }

    /** Its rider cannot hurt it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$hosted()) {
            Entity rider = mcc$get$riddenByEntity(this);
            if (rider != null && rider.equals(source.getEntity())) return false;
        }
        return super.attackEntityFrom(source, amount);
    }

    @Override
    public int getTotalArmorValue() {
        return mcc$hosted() ? armorValues[func_110241_cb()] : super.getTotalArmorValue();
    }

    @Override
    public boolean isOnLadder() {
        return !mcc$hosted() && super.isOnLadder();
    }

    @Override
    public boolean canBePushed() {
        return mcc$hosted() ? mcc$get$riddenByEntity(this) == null : super.canBePushed();
    }

    /** Ridden with a saddle, eating or rearing it does not walk by itself. */
    @Override
    protected boolean isMovementBlocked() {
        if (!mcc$hosted()) return super.isMovementBlocked();
        return mcc$get$riddenByEntity(this) != null && isHorseSaddled() || isEatingHaystack() || isRearing();
    }

    @Override
    protected Item getDropItem() {
        if (!mcc$hosted()) return super.getDropItem();
        boolean none = rand.nextInt(4) == 0;
        int type = getHorseType();
        return type == 4 ? Items.bone : type == 3 ? none ? null : Items.rotten_flesh : Items.leather;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (mcc$hosted() && !mcc$world().isRemote) dropChestItems();
    }

    /** It heals and grazes now and then; a foal keeps to a grown horse. */
    @Override
    public void onLivingUpdate() {
        if (!mcc$hosted()) {
            super.onLivingUpdate();
            return;
        }
        if (rand.nextInt(200) == 0) field_110278_bp = 1;
        super.onLivingUpdate();
        if (mcc$world().isRemote) return;
        mcc$riderJumps();
        if (rand.nextInt(900) == 0 && mcc$get$deathTime(this) == 0) heal(1.0F);
        if (!isEatingHaystack() && mcc$get$riddenByEntity(this) == null && rand.nextInt(300) == 0
                && mcc$world().getBlock(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$get$posY(this)) - 1, MathHelper.floor_double(mcc$get$posZ(this))) == Blocks.grass) {
            setEatingHaystack(true);
        }
        if (isEatingHaystack() && ++eatingHaystackCounter > 50) {
            eatingHaystackCounter = 0;
            setEatingHaystack(false);
        }
        if (func_110205_ce() && !isAdultHorse() && !isEatingHaystack()) {
            EntityHorse grown = getClosestHorse(this, 16.0D);
            if (grown != null && getDistanceSqToEntity(grown) > 4.0D) setPathToEntity(mcc$world().getPathEntityToEntity(this, grown, 16.0F, true, false, false, true));
        }
    }

    /**
     * The player's client counted for how long the jump key was held on a horse and sent the charge when it was let go. The modern client does that for the game's
     * own horses only, so it is counted here (the bar above the hotbar does not show it).
     */
    private void mcc$riderJumps() {
        Entity rider = mcc$get$riddenByEntity(this);
        boolean down = rider instanceof EntityPlayer player && EntityLivingBase.mcc$get$isJumping(player);
        if (mcc$jumpKey && !down && rider instanceof EntityPlayer) {
            float charge = mcc$jumpKeyTicks < 10 ? mcc$jumpKeyTicks * 0.1F : 0.8F + 2.0F / (mcc$jumpKeyTicks - 9) * 0.1F;
            setJumpPower((int) (charge * 100.0F));
        }
        mcc$jumpKeyTicks = down && mcc$jumpKey ? mcc$jumpKeyTicks + 1 : 0;
        mcc$jumpKey = down;
    }

    /** On a lead that pulls it stops grazing. */
    protected void func_142017_o(float distance) {
        if (distance > 6.0F && isEatingHaystack()) setEatingHaystack(false);
    }

    /** The nearest horse with the "bred" flag. */
    protected EntityHorse getClosestHorse(Entity of, double distance) {
        double best = Double.MAX_VALUE;
        EntityHorse nearest = null;
        for (Object o : mcc$world().getEntitiesWithinAABBExcludingEntity(of, mcc$get$boundingBox(of).addCoord(distance, distance, distance))) {
            if (!(o instanceof EntityHorse horse) || !horse.func_110205_ce()) continue;
            double d = horse.getDistanceSq(mcc$get$posX(of), mcc$get$posY(of), mcc$get$posZ(of));
            if (d < best) {
                nearest = horse;
                best = d;
            }
        }
        return nearest;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        if (openMouthCounter > 0 && ++openMouthCounter > 30) {
            openMouthCounter = 0;
            setHorseWatchableBoolean(128, false);
        }
        if (!mcc$world().isRemote && jumpRearingCounter > 0 && ++jumpRearingCounter > 20) {
            jumpRearingCounter = 0;
            setRearing(false);
        }
        if (field_110278_bp > 0 && ++field_110278_bp > 8) field_110278_bp = 0;
        if (field_110279_bq > 0 && ++field_110279_bq > 300) field_110279_bq = 0;
        prevHeadLean = headLean;
        if (isEatingHaystack()) headLean = Math.min(1.0F, headLean + (1.0F - headLean) * 0.4F + 0.05F);
        else headLean = Math.max(0.0F, headLean + (0.0F - headLean) * 0.4F - 0.05F);
        prevRearingAmount = rearingAmount;
        if (isRearing()) {
            prevHeadLean = headLean = 0.0F;
            rearingAmount = Math.min(1.0F, rearingAmount + (1.0F - rearingAmount) * 0.4F + 0.05F);
        } else {
            field_110294_bI = false;
            rearingAmount = Math.max(0.0F, rearingAmount + (0.8F * rearingAmount * rearingAmount * rearingAmount - rearingAmount) * 0.6F - 0.05F);
        }
        prevMouthOpenness = mouthOpenness;
        if (getHorseWatchableObjectIntAsBoolean(128)) mouthOpenness = Math.min(1.0F, mouthOpenness + (1.0F - mouthOpenness) * 0.7F + 0.05F);
        else mouthOpenness = Math.max(0.0F, mouthOpenness + (0.0F - mouthOpenness) * 0.7F - 0.05F);
    }

    /** With a saddle it goes where its rider looks and steers, and jumps with the charge of the jump key. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (!mcc$hosted()) {
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
        if (!(mcc$get$riddenByEntity(this) instanceof EntityLivingBase rider) || !isHorseSaddled()) {
            mcc$set$stepHeight(this, 0.5F);
            mcc$set$jumpMovementFactor(this, 0.02F);
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
        float yaw = mcc$get$rotationYaw(rider);
        mcc$set$prevRotationYaw(this, yaw);
        mcc$set$rotationYaw(this, yaw);
        mcc$set$rotationPitch(this, mcc$get$rotationPitch(rider) * 0.5F);
        setRotation(yaw, mcc$get$rotationPitch(this));
        yaw = mcc$get$rotationYaw(this);
        mcc$set$rotationYawHead(this, yaw);
        mcc$set$renderYawOffset(this, yaw);
        strafe = mcc$get$moveStrafing(rider) * 0.5F;
        forward = mcc$get$moveForward(rider);
        if (forward <= 0.0F) {
            forward *= 0.25F;
            gallopTime = 0;
        }
        if (mcc$get$onGround(this) && jumpPower == 0.0F && isRearing() && !field_110294_bI) {
            strafe = 0.0F;
            forward = 0.0F;
        }
        if (jumpPower > 0.0F && !isHorseJumping() && mcc$get$onGround(this)) {
            double up = getHorseJumpStrength() * jumpPower;
            if (isPotionActive(Potion.jump)) up += (getActivePotionEffect(Potion.jump).getAmplifier() + 1) * 0.1F;
            mcc$set$motionY(this, up);
            setHorseJumping(true);
            mcc$set$isAirBorne(this, true);
            if (forward > 0.0F) {
                float sin = MathHelper.sin(yaw * 3.1415927F / 180.0F), cos = MathHelper.cos(yaw * 3.1415927F / 180.0F);
                mcc$set$motionX(this, mcc$get$motionX(this) + -0.4F * sin * jumpPower);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + 0.4F * cos * jumpPower);
                playSound("mob.horse.jump", 0.4F, 1.0F);
            }
            jumpPower = 0.0F;
            legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.onLivingJump(this);
        }
        mcc$set$stepHeight(this, 1.0F);
        mcc$set$jumpMovementFactor(this, getAIMoveSpeed() * 0.1F);
        if (!mcc$world().isRemote) {
            setAIMoveSpeed((float) getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue());
            super.moveEntityWithHeading(strafe, forward);
        }
        if (mcc$get$onGround(this)) {
            jumpPower = 0.0F;
            setHorseJumping(false);
        }
    }

    /** The rider leans back with a rearing horse. */
    @Override
    public void updateRiderPosition() {
        super.updateRiderPosition();
        if (!mcc$hosted() || prevRearingAmount <= 0.0F) return;
        Entity rider = mcc$get$riddenByEntity(this);
        if (rider == null) return;
        float body = mcc$get$renderYawOffset(this), sin = MathHelper.sin(body * 3.1415927F / 180.0F), cos = MathHelper.cos(body * 3.1415927F / 180.0F);
        float back = 0.7F * prevRearingAmount, up = 0.15F * prevRearingAmount;
        rider.setPosition(mcc$get$posX(this) + back * sin, mcc$get$posY(this) + getMountedYOffset() + rider.getYOffset() + up, mcc$get$posZ(this) - back * cos);
        if (rider instanceof EntityLivingBase living) mcc$set$renderYawOffset(living, body);
    }

    @Override
    public void handleHealthUpdate(byte state) {
        if (mcc$hosted() && (state == 7 || state == 6)) spawnHorseParticles(state == 7);
        else super.handleHealthUpdate(state);
    }

    /** Hearts when it was tamed, smoke when it threw its rider off. */
    protected void spawnHorseParticles(boolean tamed) {
        float width = mcc$get$width(this), height = mcc$get$height(this);
        for (int i = 0; i < 7; i++) {
            double mx = rand.nextGaussian() * 0.02D, my = rand.nextGaussian() * 0.02D, mz = rand.nextGaussian() * 0.02D;
            mcc$world().spawnParticle(tamed ? "heart" : "smoke", mcc$get$posX(this) + rand.nextFloat() * width * 2.0F - width,
                    mcc$get$posY(this) + 0.5D + rand.nextFloat() * height, mcc$get$posZ(this) + rand.nextFloat() * width * 2.0F - width, mx, my, mz);
        }
    }
}
