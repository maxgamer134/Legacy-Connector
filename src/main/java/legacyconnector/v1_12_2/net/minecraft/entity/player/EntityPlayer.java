package legacyconnector.v1_12_2.net.minecraft.entity.player;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** 1.12.2 player: a view over a modern player (inventory, abilities, food, experience, cooldowns). */
public abstract class EntityPlayer extends EntityLivingBase {
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> PLAYER_SCORE = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(12,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, EntityPlayer.class, 0,
            e -> e.getScore(),
            (e, score) -> e.setScore(score));
    protected static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Byte> MAIN_HAND = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(14,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, EntityPlayer.class, (byte) 1,
            e -> (byte) e.getPrimaryHand().ordinal(),
            (e, side) -> e.setPrimaryHand(side == 0 ? legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.LEFT : legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT));
    protected static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound> LEFT_SHOULDER_ENTITY = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(15,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.COMPOUND_TAG, EntityPlayer.class, null,
            e -> e.getLeftShoulderEntity(),
            (e, tag) -> e.setLeftShoulderEntity(tag));
    protected static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound> RIGHT_SHOULDER_ENTITY = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(16,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.COMPOUND_TAG, EntityPlayer.class, null,
            e -> e.getRightShoulderEntity(),
            (e, tag) -> e.setRightShoulderEntity(tag));

    /** Vanilla's absorption key: the modern player's absorption amount. */
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Float> ABSORPTION = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(11, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FLOAT, EntityPlayer.class, 0.0F, e -> e.mcc$living().getAbsorptionAmount(),
            (e, v) -> e.mcc$living().setAbsorptionAmount(v));

    /**
     * Vanilla's skin-parts key (bit mask of the shown model parts, id 13): read from the modern player's shown parts. Writes are the
     * client's own setting and are not applied.
     */
    protected static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Byte> PLAYER_MODEL_FLAG = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(13, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, EntityPlayer.class, (byte) 0, e -> {
        var player = e.mcc$living() instanceof net.minecraft.world.entity.player.Player p ? p : null;
        int mask = 0;
        if (player != null) for (var part : net.minecraft.world.entity.player.PlayerModelPart.values()) if (player.isModelPartShown(part)) mask |= part.getMask();
        return (byte) mask;
    }, null);

    /** Forge's block reach attribute (the modern block interaction range). */
    public static final IAttribute REACH_DISTANCE = new RangedAttribute(null, "generic.reachDistance", 5.0D, 0.0D, 1024.0D).setShouldWatch(true);

    @Deprecated
    public InventoryPlayer inventory;
    @Deprecated
    public PlayerCapabilities capabilities;
    @Deprecated
    public int experienceLevel;
    @Deprecated
    public int experienceTotal;
    @Deprecated
    public float experience;
    @Deprecated
    public float eyeHeight;
    @Deprecated
    public float cameraYaw;
    @Deprecated
    public float prevCameraYaw;
    @Deprecated
    public int xpCooldown;
    /** The distance walked until the next footstep sound (1.12 kept it in the entity; the modern game plays steps itself). */
    @Deprecated
    public double chasingPosX;
    @Deprecated
    public double chasingPosY;
    @Deprecated
    public double chasingPosZ;
    @Deprecated
    public double prevChasingPosX;
    @Deprecated
    public double prevChasingPosY;
    @Deprecated
    public double prevChasingPosZ;
    @Deprecated
    public float speedInAir;

    private InventoryPlayer mcc$inventory;
    private PlayerCapabilities mcc$capabilities;
    private legacyconnector.v1_12_2.net.minecraft.util.FoodStats mcc$food;
    private legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker mcc$cooldowns;

    /** Phantom: 1.12's double-tap-jump window for toggling flight, the modern player's {@code jumpTriggerTime}. */
    @Deprecated
    private int flyToggleTimer;

    public static int mcc$get$flyToggleTimer(EntityPlayer player) {
        return player.mcc$entity instanceof org.kylebeep.legacyconnector.mixin.PlayerJumpTriggerAccess p ? p.legacyconnector$jumpTriggerTime() : 0;
    }

    public static void mcc$set$flyToggleTimer(EntityPlayer player, int ticks) {
        if (player.mcc$entity instanceof org.kylebeep.legacyconnector.mixin.PlayerJumpTriggerAccess p) p.legacyconnector$setJumpTriggerTime(ticks);
    }

    public EntityPlayer(World world, GameProfile profile) {
        super(world);
        mcc$standIn(world, profile);
    }

    /** The profile a mod made this player with. It answers while there is no modern player, as for a figure drawn before a world is loaded. */
    private GameProfile mcc$profile;

    /**
     * A player a mod makes itself (BiblioCraft's armor stand renderer builds a dummy player to wear the armor on) is a view of a modern
     * player of its own: a remote player on the client, a fake player on the server. The entity host the base constructor adopted is not
     * a player, so nothing of the player API (inventory, profile) would work on it.
     */
    private void mcc$standIn(World world, GameProfile profile) {
        mcc$profile = profile;
        if (mcc$entity instanceof Player) return;
        var level = world == null ? null : world.mcc$level();
        if (level == null) { // a world of a mod's own: the player lives in the old fields alone, where 1.12.2 put it
            if (world == null) return;
            var spawn = world.getSpawnPoint();
            setLocationAndAngles(spawn.getX() + 0.5D, spawn.getY() + 1, spawn.getZ() + 0.5D, 0.0F, 0.0F);
            return;
        }
        GameProfile who = profile != null ? profile : new GameProfile(java.util.UUID.randomUUID(), "[Legacy]");
        try {
            Player stand = null;
            if (level instanceof net.minecraft.server.level.ServerLevel sl) stand = org.kylebeep.legacyconnector.core.LegacyFakePlayers.own(sl, who);
            else if (level.isClientSide) stand = org.kylebeep.legacyconnector.v1_12_2.client.Players1122.remote(level, who);
            if (stand != null) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(this, stand);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("No modern player for {}: {}", getClass().getName(), e.toString());
        }
    }

    protected EntityPlayer(Player modern) {
        super(modern);
    }

    public Player mcc$player() {
        return (Player) mcc$entity;
    }

    @Override
    public void mcc$left() {
        mcc$get$inventory(this).mcc$left();
        mcc$get$capabilities(this).mcc$left();
        getFoodStats().mcc$left();
        if (mcc$cooldowns != null) mcc$cooldowns.mcc$left();
        mcc$baubleSlots = null; // the handler stands on the player who left
        super.mcc$left();
    }

    // ------------------------------------------------------------------ phantom fields

    /** Phantom: the tick of the last level up sound. */
    @Deprecated
    public int lastXPSound;
    private int mcc$local_lastXPSound;

    public static int mcc$get$lastXPSound(EntityPlayer e) {
        var m = e.mcc$entity instanceof Player pl ? pl : null;
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_LAST_LEVEL_UP.getInt(m) : e.mcc$local_lastXPSound;
    }

    public static void mcc$set$lastXPSound(EntityPlayer e, int v) {
        var m = e.mcc$entity instanceof Player pl ? pl : null;
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PLAYER_LAST_LEVEL_UP.set(m, v);
        else e.mcc$local_lastXPSound = v;
    }

    /** Phantom field: {@link #mcc$get$xpSeed}. */
    @Deprecated
    protected int xpSeed;
    private int mcc$local_xpSeed;

    /** xpSeed: the seed of the enchanting table's offers (the modern enchantment seed). */
    public static int mcc$get$xpSeed(EntityPlayer p) {
        var m = p.mcc$entity instanceof Player pl ? pl : null;
        return m != null ? m.getEnchantmentSeed() : p.mcc$local_xpSeed;
    }

    public static void mcc$set$xpSeed(EntityPlayer p, int v) {
        if (p.mcc$entity instanceof Player pl && MCC$ENCHANTMENT_SEED != null) {
            try {
                MCC$ENCHANTMENT_SEED.setInt(pl, v);
                return;
            } catch (IllegalAccessException e) {
                // kept locally
            }
        }
        p.mcc$local_xpSeed = v;
    }

    private static final java.lang.reflect.Field MCC$ENCHANTMENT_SEED = mcc$enchantmentSeedField();

    private static java.lang.reflect.Field mcc$enchantmentSeedField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(Player.class, "enchantmentSeed");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Phantom field: {@link #mcc$get$itemStackMainHand}. */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.item.ItemStack itemStackMainHand;
    private legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$local_itemStackMainHand = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    private static final java.lang.reflect.Field MCC$LAST_MAIN_HAND = mcc$lastMainHandField();

    private static java.lang.reflect.Field mcc$lastMainHandField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(Player.class, "lastItemInMainHand");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The main hand's stack at the last tick: when the held one differs, the player's tick starts the attack cooldown again. */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$get$itemStackMainHand(EntityPlayer p) {
        if (p.mcc$entity instanceof Player m && MCC$LAST_MAIN_HAND != null) {
            try {
                return Stacks1122.fromModern((net.minecraft.world.item.ItemStack) MCC$LAST_MAIN_HAND.get(m));
            } catch (IllegalAccessException e) {
                // the one kept here
            }
        }
        return p.mcc$local_itemStackMainHand;
    }

    public static void mcc$set$itemStackMainHand(EntityPlayer p, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var value = stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stack;
        if (p.mcc$entity instanceof Player m && MCC$LAST_MAIN_HAND != null) {
            try {
                MCC$LAST_MAIN_HAND.set(m, Stacks1122.toModern(value));
                return;
            } catch (IllegalAccessException e) {
                // the one kept here
            }
        }
        p.mcc$local_itemStackMainHand = value;
    }

    /** Opens the book in the hand: a written book's screen (the server resolves its text components and tells the client). */
    public void openBook(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        var m = mcc$entity instanceof Player pl ? pl : null;
        if (m == null || stack == null) return;
        var h = hand == null ? net.minecraft.world.InteractionHand.MAIN_HAND : hand.mcc$modern();
        m.openItemGui(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack), h);
    }

    @Override
    protected void damageArmor(float damage) {
        mcc$get$inventory(this).damageArmor(damage);
    }

    public static InventoryPlayer mcc$get$inventory(EntityPlayer p) {
        if (p.mcc$inventory == null) p.mcc$inventory = new InventoryPlayer(p);
        return p.mcc$inventory;
    }

    public static void mcc$set$inventory(EntityPlayer p, InventoryPlayer v) {
        if (v == null) return;
        p.mcc$slotsFrom(null); // Forge made the handlers with the player: they stay on the first inventory
        p.mcc$inventory = v;
    }

    public static PlayerCapabilities mcc$get$capabilities(EntityPlayer p) {
        if (p.mcc$capabilities == null) p.mcc$capabilities = new PlayerCapabilities(p);
        return p.mcc$capabilities;
    }

    public static int mcc$get$experienceLevel(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.experienceLevel : 0;
    }

    public static void mcc$set$experienceLevel(EntityPlayer p, int v) {
        if (p.mcc$entity instanceof Player m) m.experienceLevel = v;
    }

    public static int mcc$get$experienceTotal(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.totalExperience : 0;
    }

    public static void mcc$set$experienceTotal(EntityPlayer p, int v) {
        if (p.mcc$entity instanceof Player m) m.totalExperience = v;
    }

    public static float mcc$get$experience(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.experienceProgress : 0.0F;
    }

    public static void mcc$set$experience(EntityPlayer p, float v) {
        if (p.mcc$entity instanceof Player m) m.experienceProgress = v;
    }

    /**
     * 1.12.2's eyeHeight is the stored standing eye height that getEyeHeight() starts from (then lowers for sneaking and sleeping), not getEyeHeight()
     * itself: player classes that override getEyeHeight read this field, so asking getEyeHeight() here would call them back without end.
     */
    public static float mcc$get$eyeHeight(EntityPlayer p) {
        if (p.mcc$entity == null) return p.getDefaultEyeHeight();
        float stored = org.kylebeep.legacyconnector.core.LegacyEntitySizes.storedEyeHeight(p.mcc$entity);
        return Float.isNaN(stored) ? p.mcc$entity.getEyeHeight(net.minecraft.world.entity.Pose.STANDING) : stored;
    }

    public static void mcc$set$eyeHeight(EntityPlayer p, float v) {
        if (p.mcc$entity != null) org.kylebeep.legacyconnector.core.LegacyEntitySizes.setEyeHeight(p.mcc$entity, v);
    }

    public static int mcc$get$xpCooldown(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.takeXpDelay : 0;
    }

    public static void mcc$set$xpCooldown(EntityPlayer p, int v) {
        if (p.mcc$entity instanceof Player m) m.takeXpDelay = v;
    }

    public static float mcc$get$cameraYaw(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.bob : 0.0F;
    }

    public static void mcc$set$cameraYaw(EntityPlayer p, float v) {
        if (p.mcc$entity instanceof Player m) m.bob = v;
    }

    public static float mcc$get$prevCameraYaw(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.oBob : 0.0F;
    }

    public static void mcc$set$prevCameraYaw(EntityPlayer p, float v) {
        if (p.mcc$entity instanceof Player m) m.oBob = v;
    }

    public static double mcc$get$chasingPosX(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.xCloak : 0.0D;
    }

    public static double mcc$get$chasingPosY(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.yCloak : 0.0D;
    }

    public static double mcc$get$chasingPosZ(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.zCloak : 0.0D;
    }

    public static double mcc$get$prevChasingPosX(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.xCloakO : 0.0D;
    }

    public static double mcc$get$prevChasingPosY(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.yCloakO : 0.0D;
    }

    public static double mcc$get$prevChasingPosZ(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.zCloakO : 0.0D;
    }

    public static float mcc$get$speedInAir(EntityPlayer p) {
        return 0.02F;
    }

    public static void mcc$set$speedInAir(EntityPlayer p, float v) {
    }

    // ------------------------------------------------------------------ identity and game mode

    public GameProfile getGameProfile() {
        return mcc$entity instanceof Player player ? player.getGameProfile() : mcc$profile;
    }

    public static UUID getUUID(GameProfile profile) {
        UUID id = profile.getId();
        return id != null ? id : getOfflineUUID(profile.getName());
    }

    public static UUID getOfflineUUID(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override
    public String getName() {
        return org.kylebeep.legacyconnector.core.PlayerNames.of(mcc$entity instanceof Player player ? player.getGameProfile() : mcc$profile);
    }

    /** Whether the held item opens a locked container (an item renamed to the lock's code). */
    public boolean canOpen(legacyconnector.v1_12_2.net.minecraft.world.LockCode code) {
        if (code == null || code.isEmpty()) return true;
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack = getHeldItemMainhand();
        return !stack.isEmpty() && stack.hasDisplayName() && stack.getDisplayName().equals(code.getLock());
    }

    /** The name NameFormat handlers left, without the team's parts, the prefixes and the suffixes. */
    public String getDisplayNameString() {
        if (mcc$ownName()) {
            if (mcc$displayname == null) refreshDisplayName();
            return mcc$displayname;
        }
        return org.kylebeep.legacyconnector.core.LegacyText.of(org.kylebeep.legacyconnector.core.PlayerNames.shown(mcc$player()));
    }

    private String mcc$displayname;

    /** Whether a mod's player is named otherwise than its profile (its own getName): the modern player knows nothing of that name. */
    private boolean mcc$ownName() {
        GameProfile profile = mcc$entity instanceof Player player ? player.getGameProfile() : null;
        return profile == null || !java.util.Objects.equals(getName(), profile.getName());
    }

    public boolean isUser() {
        return false;
    }

    public boolean isSpectator() {
        if (mcc$entity == null) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.SPECTATOR)) {
            return mcc$player().isSpectator();
        }
    }

    public boolean isCreative() {
        if (mcc$entity == null) return false;
        return mcc$player().isCreative();
    }

    public boolean isAllowEdit() {
        return mcc$player().getAbilities().mayBuild;
    }

    public boolean canPlayerEdit(BlockPos pos, EnumFacing facing, ItemStack stack) {
        if (isAllowEdit()) return true;
        if (stack == null || stack.isEmpty()) return false;
        var modern = Stacks1122.toModern(stack);
        return modern.canPlaceOnBlockInAdventureMode(new net.minecraft.world.level.block.state.pattern.BlockInWorld(mcc$player().level(),
                pos.offset(facing.getOpposite()).mcc$modern(), false));
    }

    public boolean canUseCommandBlock() {
        return PlayerCapabilities.mcc$get$isCreativeMode(mcc$get$capabilities(this)) && canUseCommand(2, "");
    }

    @Override
    protected boolean isPlayer() {
        return true;
    }

    /** What a dying player leaves behind: seven points a level, at most a hundred. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        if (mcc$get$world(this).getGameRules().getBoolean("keepInventory") || isSpectator()) return 0;
        return Math.min(mcc$get$experienceLevel(this) * 7, 100);
    }

    /** Ticks before a player can use a portal again (1.12.2: 10; other entities 300). */
    @Override
    public int getPortalCooldown() {
        return 10;
    }

    /** Ticks a player stands in a portal before it takes them: 1 when damage is off (creative), else 80. */
    @Override
    public int getMaxInPortalTime() {
        return PlayerCapabilities.mcc$get$disableDamage(mcc$get$capabilities(this)) ? 1 : 80;
    }

    public boolean canAttackPlayer(EntityPlayer other) {
        return other != null && mcc$player().canHarmPlayer(other.mcc$player());
    }

    public void sendStatusMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message, boolean actionBar) {
        if (message != null) mcc$player().displayClientMessage(message.mcc$modern(), actionBar);
    }

    @Override
    public void sendMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component) {
        if (component != null) mcc$player().sendSystemMessage(component.mcc$modern());
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        var out = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("");
        for (var prefix : getPrefixes()) out.appendSibling(prefix);
        out.appendSibling(new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(
                legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName(getTeam(), getDisplayNameString())));
        for (var suffix : getSuffixes()) out.appendSibling(suffix);
        out.getStyle().setClickEvent(new legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent(legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent.Action.SUGGEST_COMMAND, "/msg " + getName() + " "));
        out.getStyle().setHoverEvent(getHoverEvent());
        out.getStyle().setInsertion(getName());
        return out;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        return legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.PLAYERS;
    }

    /** Plays a sound for everyone else (the player plays it locally; on the server every listener but the player hears it). */
    @Override
    public void playSound(legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, float volume, float pitch) {
        if (sound == null) return;
        var event = sound.mcc$event();
        if (event != null) mcc$player().playSound(event, volume, pitch);
    }

    @Override
    public float getEyeHeight() {
        if (mcc$entity == null) return getDefaultEyeHeight();
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.EYE_HEIGHT)) {
            return mcc$player().getEyeHeight();
        }
    }

    public float getDefaultEyeHeight() {
        return 1.62F;
    }

    // ------------------------------------------------------------------ inventory and items

    @Override
    public ItemStack getItemStackFromSlot(EntityEquipmentSlot slot) {
        return super.getItemStackFromSlot(slot);
    }

    /** A mod's armour is heard when it is put on; the modern player only does that for items that name their sound themselves. */
    @Override
    public void setItemStackToSlot(EntityEquipmentSlot slot, ItemStack stack) {
        if (slot != null && slot.getSlotType() == EntityEquipmentSlot.Type.ARMOR && stack != null && !stack.isEmpty()
                && net.minecraft.world.item.Equipable.get(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack)) == null) {
            playEquipSound(stack);
        }
        super.setItemStackToSlot(slot, stack);
    }

    public boolean addItemStackToInventory(ItemStack stack) {
        return mcc$get$inventory(this).addItemStackToInventory(stack);
    }

    /** Throws one item of the held stack, or all of it, with the toss event; null with an empty hand, when the item refuses or when a mod cancels it. */
    public EntityItem dropItem(boolean dropAll) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesClicks.dropRefused(this, dropAll)) return null;
        var p = mcc$player();
        var held = p.getInventory().getSelected();
        if (held.isEmpty() || !held.onDroppedByPlayer(p)) return null;
        return legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onPlayerTossEvent(this, Stacks1122.view(p.getInventory().removeFromSelected(dropAll)), true);
    }

    /** Throws the stack out, with the toss event. */
    public EntityItem dropItem(ItemStack stack, boolean unused) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onPlayerTossEvent(this, stack, false);
    }

    public EntityItem dropItem(ItemStack stack, boolean dropAround, boolean traceItem) {
        if (stack == null || stack.isEmpty()) return null;
        var dropped = mcc$player().drop(Stacks1122.toModern(stack), dropAround, traceItem);
        return dropped == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(dropped) instanceof EntityItem e ? e : null;
    }

    public ItemStack dropItemAndGetStack(EntityItem item) {
        if (item != null) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.spawn(mcc$world(), item);
        return item == null ? ItemStack.EMPTY : item.getItem();
    }

    public void closeScreen() {
        if (!(this instanceof EntityPlayerMP mp && mp.mcc$closeUnhosted())) mcc$player().closeContainer();
    }

    /** Opens a mod's GUI (FML's IGuiHandler); the GUI bridge does the opening. */
    public void openGui(Object mod, int modGuiId, World world, int x, int y, int z) {
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.FMLNetworkHandler.openGui(this, mod, modGuiId, world, x, y, z);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.FoodStats getFoodStats() {
        if (mcc$food == null) mcc$food = legacyconnector.v1_12_2.net.minecraft.util.FoodStats.mcc$of(mcc$player().getFoodData());
        return mcc$food;
    }

    /** A table of cooldowns of its own (a player's is the view {@link #getCooldownTracker} gives). */
    protected legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker createCooldownTracker() {
        return new legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker();
    }

    /** What is cursed to vanish is gone from the inventory (before the rest drops). */
    protected void destroyVanishingCursedItems() {
        for (int i = 0; i < mcc$get$inventory(this).getSizeInventory(); ++i) {
            var stack = mcc$get$inventory(this).getStackInSlot(i);
            if (!stack.isEmpty() && legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.hasVanishingCurse(stack)) mcc$get$inventory(this).removeStackFromSlot(i);
        }
    }

    /** The size of the pose the player is in (the modern player picks the pose, and with it the room it needs, itself). */
    protected void updateSize() {
        if (mcc$player() != null) mcc$player().refreshDimensions();
    }

    public legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker getCooldownTracker() {
        if (mcc$cooldowns == null) mcc$cooldowns = legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker.mcc$of(mcc$player().getCooldowns());
        return mcc$cooldowns;
    }

    public boolean canEat(boolean ignoreHunger) {
        return mcc$player().canEat(ignoreHunger);
    }

    public boolean shouldHeal() {
        return getHealth() > 0.0F && getHealth() < getMaxHealth();
    }

    public void addExhaustion(float exhaustion) {
        mcc$player().causeFoodExhaustion(exhaustion);
    }

    public void addExperience(int amount) {
        mcc$player().giveExperiencePoints(amount);
    }

    public void addExperienceLevel(int levels) {
        mcc$player().giveExperienceLevels(levels);
    }

    /** 1.8 to 1.10: takes levels away. */
    public void removeExperienceLevel(int levels) {
        addExperienceLevel(-levels);
    }

    public void onEnchant(ItemStack stack, int levels) {
        mcc$player().onEnchantmentPerformed(Stacks1122.toModern(stack), levels);
    }

    public int xpBarCap() {
        return mcc$player().getXpNeededForNextLevel();
    }

    public int getXPSeed() {
        return mcc$player().getEnchantmentSeed();
    }

    public int getScore() {
        return mcc$player().getScore();
    }

    public void setScore(int score) {
        mcc$player().setScore(score);
    }

    public void addScore(int score) {
        mcc$player().increaseScore(score);
    }

    public float getCooledAttackStrength(float adjustTicks) {
        return mcc$player().getAttackStrengthScale(adjustTicks);
    }

    public float getCooldownPeriod() {
        return mcc$player().getCurrentItemAttackStrengthDelay();
    }

    public void resetCooldown() {
        mcc$player().resetAttackStrengthTicker();
    }

    public float getLuck() {
        return mcc$player().getLuck();
    }

    public void sendPlayerAbilities() {
        mcc$player().onUpdateAbilities();
    }

    public void attackTargetEntityWithCurrentItem(Entity target) {
        // coremod hook site (no-op unless listed): the sweep check of the game's attack (PlayerGame1122Mixin, CoremodSitesGame1122.SWEEPS)
        if (target != null && target.mcc$target() != null) mcc$player().attack(target.mcc$target());
    }

    public void onCriticalHit(Entity target) {
        if (target != null && target.mcc$target() != null) mcc$player().crit(target.mcc$target());
    }

    public void onEnchantmentCritical(Entity target) {
        if (target != null && target.mcc$target() != null) mcc$player().magicCrit(target.mcc$target());
    }

    public void spawnSweepParticles() {
        mcc$player().sweepAttack();
    }

    /** A hit may put the raised shield away for five seconds: one in four, more with Efficiency, and surely for a sprinting attacker. */
    public void disableShield(boolean always) {
        float chance = 0.25F + legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getEfficiencyModifier(this) * 0.05F;
        if (always) chance += 0.75F;
        if (getRNG().nextFloat() < chance) mcc$player().disableShield();
    }

    /** 1.8: a right click on an entity; whether anything happened. */
    public boolean interactWith(Entity entity) {
        return interactOn(entity, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND) == legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult interactOn(Entity entity, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (entity == null || entity.mcc$target() == null) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        var r = org.kylebeep.legacyconnector.core.PlayerCalls.Asked.clicking(entity.mcc$target(), () -> mcc$player().interactOn(entity.mcc$target(), mcc$hand(hand)));
        return r.consumesAction() ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS
                : r == net.minecraft.world.InteractionResult.FAIL ? legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL
                : legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }

    public float getDigSpeed(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return getDigSpeed(state, null);
    }

    public float getDigSpeed(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, BlockPos pos) {
        // a refused BreakSpeed event is -1, which the old method answered as 0
        return Math.max(0.0F, mcc$player().getDigSpeed(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state), pos == null ? null : pos.mcc$modern()));
    }

    /** What the held stack says, then the mods' harvest check. */
    public boolean canHarvestBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.doPlayerHarvestCheck(this, state, mcc$get$inventory(this).canHarvestBlock(state));
    }

    // ------------------------------------------------------------------ sleeping and spawn

    @Override
    public boolean isPlayerSleeping() {
        return mcc$player().isSleeping();
    }

    public boolean isPlayerFullyAsleep() {
        return mcc$player().isSleepingLongEnough();
    }

    public int getSleepTimer() {
        return mcc$player().getSleepTimer();
    }

    public void wakeUpPlayer(boolean immediately, boolean updateWorldFlag, boolean setSpawn) {
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.WAKE)) {
            org.kylebeep.legacyconnector.core.HostedBeds.waking(setSpawn, () -> mcc$player().stopSleepInBed(immediately, updateWorldFlag));
        }
    }

    public BlockPos getBedLocation() {
        return mcc$entity == null ? null : getBedLocation(mcc$get$dimension(this));
    }

    /** The player's spawn point in that dimension, or null. */
    public BlockPos getBedLocation(int dimension) {
        var point = mcc$spawnPoint(dimension);
        return point == null ? null : BlockPos.mcc$of(point.pos());
    }

    private org.kylebeep.legacyconnector.core.SpawnPoints.Point mcc$spawnPoint(int dimension) {
        return mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp
                ? org.kylebeep.legacyconnector.core.SpawnPoints.of(sp, dimension, key -> org.kylebeep.legacyconnector.v1_12_2.bridge.DimensionHooks1122.number(sp.server, key)) : null;
    }

    public boolean isSpawnForced() {
        return mcc$entity != null && isSpawnForced(mcc$get$dimension(this));
    }

    /** Whether the spawn point of that dimension holds without a bed. */
    public boolean isSpawnForced(int dimension) {
        var point = mcc$spawnPoint(dimension);
        return point != null && point.forced();
    }

    /** The spawn point of the dimension the player is in, after the handlers were asked. */
    public void setSpawnPoint(BlockPos pos, boolean forced) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        if (org.kylebeep.legacyconnector.core.SpawnPoints.refused(sp, pos == null ? null : pos.mcc$modern(), forced)) return;
        setSpawnChunk(pos, forced, mcc$get$dimension(this));
    }

    public void setSpawnChunk(BlockPos pos, boolean forced, int dimension) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        var level = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.levelOf(sp.server, dimension);
        if (level != null) org.kylebeep.legacyconnector.core.SpawnPoints.set(sp, level.dimension(), pos == null ? null : pos.mcc$modern(), forced);
    }

    // ------------------------------------------------------------------ capabilities (the player's own item handler, then mods')

    @Override
    protected boolean mcc$equipmentCap() {
        return false;
    }

    @Override
    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability, EnumFacing facing) {
        if (capability != null && capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return true;
        if (capability != null && mcc$baubles(capability)) return true;
        return super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability, EnumFacing facing) {
        if (capability != null && capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return (T) mcc$slotsFrom(facing);
        }
        T fromMods = super.getCapability(capability, facing);
        if (fromMods != null) return fromMods;
        if (capability != null && mcc$baubles(capability)) return (T) legacyconnector.v1_12_2.baubles.api.BaublesApi.getBaublesHandler(this);
        return null;
    }

    private legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler mcc$mainSlots;
    private legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler mcc$wornSlots;
    private legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler mcc$allSlots;

    /** Forge's rule (EntityPlayer, 1.9 to 1.12.2): no side = all 41 slots, above and below = the 36 main ones, the four sides = armour (boots first), then the off hand. */
    private legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler mcc$slotsFrom(EnumFacing facing) {
        if (mcc$allSlots == null) {
            var inventory = mcc$get$inventory(this);
            mcc$mainSlots = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.PlayerMainInvWrapper(inventory);
            mcc$wornSlots = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.CombinedInvWrapper(
                    new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.PlayerArmorInvWrapper(inventory),
                    new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.PlayerOffhandInvWrapper(inventory));
            mcc$allSlots = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.PlayerInvWrapper(inventory);
        }
        return facing == null ? mcc$allSlots : facing.getAxis().isVertical() ? mcc$mainSlots : mcc$wornSlots;
    }

    private Object mcc$baubleSlots;

    /** The player's one handler of Baubles' slots, made at the first call: what a mod sets on it (blocked events) holds until it is set back. */
    @SuppressWarnings("unchecked")
    public <T> T mcc$baubleSlots(java.util.function.Function<EntityPlayer, T> make) {
        if (mcc$baubleSlots == null) mcc$baubleSlots = make.apply(this);
        return (T) mcc$baubleSlots;
    }

    /** Baubles' slots, answered from Curios; without it a player has empty ones, as every player had slots in Baubles (Super Sound Muffler reads them unchecked). */
    private static boolean mcc$baubles(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability) {
        return capability != null && capability == legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities.CAPABILITY_BAUBLES;
    }

    // ------------------------------------------------------------------ hooks

    @Override
    public void setDead() {
        // the connected player stays in its world until the game takes it out: 1.12.2 dropped it from the ticking list at once, still connected
        super.setDead();
        mcc$get$inventoryContainer(this).onContainerClosed(this);
        var open = mcc$get$openContainer(this);
        if (open != null) open.onContainerClosed(this);
    }

    @Override
    public boolean isPushedByWater() {
        return !mcc$player().getAbilities().flying;
    }

    @Override
    public boolean isEntityInsideOpaqueBlock() {
        return !mcc$player().isSleeping() && super.isEntityInsideOpaqueBlock();
    }

    @Override
    public double getYOffset() {
        return -0.35D;
    }

    public void respawnPlayer() {
    }

    /** Also gives the health back; the server owns it, so nothing happens to it on a client. */
    @Override
    public void preparePlayerToSpawn() {
        super.preparePlayerToSpawn();
        if (mcc$entity == null || mcc$entity.level().isClientSide()) return;
        setHealth(getMaxHealth());
        ((net.minecraft.world.entity.LivingEntity) mcc$entity).deathTime = 0;
    }

    public boolean hasReducedDebug() {
        return mcc$player().isReducedDebugInfo();
    }

    public void setReducedDebug(boolean reduced) {
        mcc$player().setReducedDebugInfo(reduced);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide getPrimaryHand() {
        return mcc$player().getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.LEFT
                : legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT;
    }

    public void setPrimaryHand(legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide side) {
        mcc$player().setMainArm(side == legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.LEFT ? net.minecraft.world.entity.HumanoidArm.LEFT
                : net.minecraft.world.entity.HumanoidArm.RIGHT);
    }

    /** Forge: refreshes the display name (after a NameFormat handler changed). */
    public void refreshDisplayName() {
        if (mcc$ownName()) mcc$displayname = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.getPlayerDisplayName(this, getName());
        else mcc$player().refreshDisplayName();
    }

    /** The scoreboard of the player's world. */
    public legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard getWorldScoreboard() {
        return legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard.mcc$of(mcc$player().level().getScoreboard());
    }

    /** Opens the sign editor for a sign of the game (front text). */
    public void openEditSign(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign sign) {
        var modern = sign == null ? null : sign.mcc$modern();
        if (modern != null) mcc$own(org.kylebeep.legacyconnector.core.PlayerCalls.Asked.SIGN, () -> mcc$player().openTextEdit(modern, true));
    }

    // ------------------------------------------------------------------ containers, GUIs and statistics (area E, 1.12.2)

    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.inventory.Container openContainer;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.inventory.Container inventoryContainer;
    @Deprecated
    public BlockPos bedLocation;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.FoodStats foodStats;
    @Deprecated
    public int sleepTimer;
    /** Client render offsets while sleeping (only legacy renderers read them). */
    /** Phantom: where a sleeping player is drawn, seen from the bed's pillow ({@link #mcc$get$renderOffsetX}, {@link #mcc$get$renderOffsetZ}). */
    @Deprecated
    public float renderOffsetX;
    public float renderOffsetY;
    @Deprecated
    public float renderOffsetZ;
    private legacyconnector.v1_12_2.net.minecraft.inventory.InventoryEnderChest mcc$enderChest;

    /** The container the player has open: a legacy container, a view of a vanilla menu, or the inventory container. */
    public static legacyconnector.v1_12_2.net.minecraft.inventory.Container mcc$get$openContainer(EntityPlayer p) {
        Player m = p.mcc$player();
        if (m == null) return null;
        if (p instanceof EntityPlayerMP mp && mp.mcc$unhostedContainer != null) return mp.mcc$unhostedContainer;
        if (m.containerMenu == null || m.containerMenu == m.inventoryMenu) return mcc$get$inventoryContainer(p);
        return org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122.of(m.containerMenu);
    }

    /** Mods reset {@code openContainer} to the inventory container after closing their own; a hosted container becomes the open menu. */
    public static void mcc$set$openContainer(EntityPlayer p, legacyconnector.v1_12_2.net.minecraft.inventory.Container v) {
        Player m = p.mcc$player();
        if (m == null) return;
        var menu = org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122.modern(v);
        if (p instanceof EntityPlayerMP mp) mp.mcc$unhostedContainer = m instanceof net.neoforged.neoforge.common.util.FakePlayer && v != null && menu == null ? v : null;
        if (v == null || menu == m.inventoryMenu) m.containerMenu = m.inventoryMenu;
        else if (menu != null) m.containerMenu = menu;
        else if (p instanceof EntityPlayerMP mp && m instanceof net.minecraft.server.level.ServerPlayer sp) {
            // a container the mod made and opens by hand (its own packet showed the GUI on the client): the server hosts it in a menu under the window id the mod counted
            org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122.openManual(sp, mp.mcc$windowCounter, v);
        } else if (m.level() != null && m.level().isClientSide && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            // the client half of a container opened by hand: the mod's messages name the window id of the open container
            org.kylebeep.legacyconnector.v1_12_2.client.ClientGui1122.assignContainer(m, v);
        }
    }

    /** Containers mods put in place of a player's inventory container (the modern inventory menu is final). */
    private static final java.util.Map<Player, legacyconnector.v1_12_2.net.minecraft.inventory.Container> INVENTORY_CONTAINERS =
            new com.google.common.collect.MapMaker().weakKeys().makeMap(); // by identity: both sides' objects of a player are equal (same id)

    static {
        // a container holds its player
        org.kylebeep.legacyconnector.core.ViewSweeper.register("1.12.2 inventory container", INVENTORY_CONTAINERS, org.kylebeep.legacyconnector.core.ViewLiveness::entityGone);
    }

    public static legacyconnector.v1_12_2.net.minecraft.inventory.Container mcc$get$inventoryContainer(EntityPlayer p) {
        Player m = p.mcc$player();
        if (m == null) return null;
        var own = INVENTORY_CONTAINERS.isEmpty() ? null : INVENTORY_CONTAINERS.get(m);
        return own != null ? own : org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122.of(m.inventoryMenu);
    }

    /** A mod's own container is what legacy code reads as the player's inventory container from then on (null restores the menu's). */
    public static void mcc$set$inventoryContainer(EntityPlayer p, legacyconnector.v1_12_2.net.minecraft.inventory.Container v) {
        Player m = p.mcc$player();
        if (m == null) return;
        if (v == null || v == org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122.of(m.inventoryMenu)) INVENTORY_CONTAINERS.remove(m);
        else INVENTORY_CONTAINERS.put(m, v);
    }

    /** The place a mod wrote as the bed of a player that is awake. */
    private BlockPos mcc$bed;

    /** Where the player sleeps (a bed asks this for its sleeper); awake, the last place written, else the spawn point set by the last bed. */
    public static BlockPos mcc$get$bedLocation(EntityPlayer p) {
        Player m = p.mcc$player();
        var sleeping = m == null ? null : m.getSleepingPos().orElse(null);
        if (sleeping != null) return BlockPos.mcc$of(sleeping);
        return p.mcc$bed != null ? p.mcc$bed : p.getBedLocation();
    }

    /** Moves the bed a sleeping player lies in. Not the spawn point: that one is setSpawnPoint's. */
    public static void mcc$set$bedLocation(EntityPlayer p, BlockPos v) {
        p.mcc$bed = v;
        Player m = p.mcc$player();
        if (v != null && m != null && m.isSleeping()) m.setSleepingPos(v.mcc$modern());
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.FoodStats mcc$get$foodStats(EntityPlayer p) {
        return p.getFoodStats();
    }

    /** A mod's own food stats become the player's food data (keeping the current levels), as 1.12's field write did. */
    public static void mcc$set$foodStats(EntityPlayer p, legacyconnector.v1_12_2.net.minecraft.util.FoodStats v) {
        Player m = p.mcc$player();
        if (v == null || m == null || !(m instanceof org.kylebeep.legacyconnector.mixin.PlayerFoodDataAccess access)) return;
        var data = v.mcc$modern();
        if (data != m.getFoodData()) {
            net.minecraft.nbt.CompoundTag now = new net.minecraft.nbt.CompoundTag();
            m.getFoodData().addAdditionalSaveData(now);
            data.readAdditionalSaveData(now);
            access.legacyconnector$setFoodData(data);
        }
        p.mcc$food = v;
    }

    public static int mcc$get$sleepTimer(EntityPlayer p) {
        return p.getSleepTimer();
    }

    /** The modern player's sleep counter (mods reset it to keep a player asleep or to wake them sooner). */
    public static void mcc$set$sleepTimer(EntityPlayer p, int v) {
        org.kylebeep.legacyconnector.core.InPlaceSleep.setTimer(p.mcc$player(), v);
    }

    /** Awards a statistic (vanilla statistics count as their modern ones; a mod's own statistic has no modern counter). */
    public void addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatBase stat) {
        addStat(stat, 1);
    }

    public void addStat(legacyconnector.v1_12_2.net.minecraft.stats.StatBase stat, int amount) {
        // a 1.11.2 mod's achievement: recorded and its generated advancement awarded
        if (stat instanceof legacyconnector.v1_12_2.net.minecraft.stats.Achievement achievement) {
            // Forge: a server player's achievement is announced each time, earned before or not; a handler that cancels it withholds it
            if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer && legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AchievementEvent(this, achievement))) return;
            org.kylebeep.legacyconnector.v1_11_2.bridge.Achievements1112.earn(mcc$player(), achievement);
            return;
        }
        var modern = stat == null ? null : stat.mcc$modern();
        if (modern != null && mcc$player() != null) mcc$player().awardStat(modern, amount);
        else if (modern == null && stat != null && mcc$player() instanceof net.minecraft.server.level.ServerPlayer) {
            // a mod's own statistic has no modern counterpart: counted on the player (read back through the stat file)
            legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager.mcc$add(mcc$player(), stat, amount);
        }
    }

    public void takeStat(legacyconnector.v1_12_2.net.minecraft.stats.StatBase stat) {
        var modern = stat == null ? null : stat.mcc$modern();
        if (modern != null && mcc$player() != null) mcc$player().resetStat(modern);
        else if (modern == null && stat != null && mcc$player() instanceof net.minecraft.server.level.ServerPlayer) {
            legacyconnector.v1_12_2.net.minecraft.stats.StatisticsManager.mcc$reset(mcc$player(), stat);
        }
    }

    /** The body of one of these methods, which a mod's override may have called as its super: the game does not ask the override again. */
    final void mcc$own(String what, Runnable body) {
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.own(mcc$player(), what, () -> {
            body.run();
            return null;
        });
    }

    /** Opens a chest-like GUI on an inventory (server side; the client is told to show it). */
    public void displayGUIChest(legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventory) {
        mcc$own(org.kylebeep.legacyconnector.core.PlayerCalls.Asked.WINDOW, () -> org.kylebeep.legacyconnector.v1_12_2.entity.PlayerGuis1122.displayGUIChest(this, inventory));
    }

    public void displayGui(legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject guiOwner) {
        mcc$own(org.kylebeep.legacyconnector.core.PlayerCalls.Asked.WINDOW, () -> org.kylebeep.legacyconnector.v1_12_2.entity.PlayerGuis1122.displayGui(this, guiOwner));
    }

    public void displayVillagerTradeGui(legacyconnector.v1_12_2.net.minecraft.entity.IMerchant merchant) {
        mcc$own(org.kylebeep.legacyconnector.core.PlayerCalls.Asked.WINDOW, () -> org.kylebeep.legacyconnector.v1_12_2.entity.PlayerGuis1122.displayVillagerTradeGui(this, merchant));
    }

    /** Phantom: the ender chest inventory ({@link #getInventoryEnderChest}). */
    @Deprecated
    protected legacyconnector.v1_12_2.net.minecraft.inventory.InventoryEnderChest enderChest;

    public static legacyconnector.v1_12_2.net.minecraft.inventory.InventoryEnderChest mcc$get$enderChest(EntityPlayer p) {
        return p.getInventoryEnderChest();
    }

    public static void mcc$set$enderChest(EntityPlayer p, legacyconnector.v1_12_2.net.minecraft.inventory.InventoryEnderChest v) {
        if (v != null) p.mcc$enderChest = v;
    }

    public legacyconnector.v1_12_2.net.minecraft.inventory.InventoryEnderChest getInventoryEnderChest() {
        if (mcc$enderChest == null) mcc$enderChest = new legacyconnector.v1_12_2.net.minecraft.inventory.InventoryEnderChest(mcc$player().getEnderChestInventory());
        return mcc$enderChest;
    }

    /** Whether the player shows a skin layer (the client's skin customisation). */
    public boolean isWearing(EnumPlayerModelParts part) {
        // coremod hook site (no-op unless listed): the game's isModelPartShown (PlayerGame1122Mixin, CoremodSitesGame1122.MODEL_PART_SHOWN)
        return part != null && mcc$player().isModelPartShown(part.mcc$modern());
    }

    /** Lies down in the bed at {@code pos} (server: the modern sleep rules and Forge's sleep events); the 1.12 result. */
    public SleepResult trySleep(BlockPos pos) {
        if (pos == null) return SleepResult.OTHER_PROBLEM;
        var result = org.kylebeep.legacyconnector.core.HostedBeds.asked(() -> mcc$player().startSleepInBed(pos.mcc$modern()));
        return result.right().isPresent() ? SleepResult.OK : switch (result.left().get()) {
            case NOT_POSSIBLE_HERE -> SleepResult.NOT_POSSIBLE_HERE;
            case NOT_POSSIBLE_NOW -> SleepResult.NOT_POSSIBLE_NOW;
            case TOO_FAR_AWAY -> SleepResult.TOO_FAR_AWAY;
            case NOT_SAFE -> SleepResult.NOT_SAFE;
            default -> SleepResult.OTHER_PROBLEM;
        };
    }

    /** The yaw a sleeping player faces in its bed (1.12: south 90, north 270, east 180, west 0). */
    public float getBedOrientationInDegrees() {
        net.minecraft.core.Direction d;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.BED_ORIENTATION)) {
            d = mcc$player().getBedOrientation();
        }
        if (d == null) return 0.0F;
        return switch (d) {
            case SOUTH -> 90.0F;
            case NORTH -> 270.0F;
            case EAST -> 180.0F;
            default -> 0.0F;
        };
    }

    public void setRenderOffsetForSleep(EnumFacing facing) {
        mcc$local_renderOffsetX = -1.8F * facing.getXOffset();
        mcc$local_renderOffsetZ = -1.8F * facing.getZOffset();
    }

    /**
     * Where a player whose spawn point is {@code pos} would respawn: next to the bed there (the modern stand-up search), at {@code pos}
     * itself when the spawn is forced and the two blocks there are free, otherwise null.
     */
    public static BlockPos getBedSpawnLocation(World world, BlockPos pos, boolean forceSpawn) {
        if (world == null || pos == null || world.mcc$liveLevel() == null) return null;
        var level = world.mcc$liveLevel();
        var modernPos = pos.mcc$modern();
        var state = level.getBlockState(modernPos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
            var found = net.minecraft.world.level.block.BedBlock.findStandUpPosition(net.minecraft.world.entity.EntityType.PLAYER, level, modernPos,
                    state.getValue(net.minecraft.world.level.block.BedBlock.FACING), 0.0F);
            return found.map(v -> new BlockPos(v.x, v.y, v.z)).orElse(null);
        }
        if (!forceSpawn) return null;
        boolean free = !level.getBlockState(modernPos).isSolid() && !level.getBlockState(modernPos.above()).isSolid();
        return free ? pos : null;
    }

    /** Where {@link #setSpawnDimension} is kept: in the player's own data, so it is saved with the player and gone with a new one after death, as in 1.12. */
    private static final String MCC$SPAWN_DIMENSION = "legacyconnector:spawn_dimension";

    /** Forge: the dimension a mod chose for the player to come back in where nobody can respawn; the overworld when none was chosen. */
    public int getSpawnDimension() {
        return hasSpawnDimension() ? mcc$player().getPersistentData().getInt(MCC$SPAWN_DIMENSION) : 0;
    }

    /** Whether a mod chose a dimension with {@link #setSpawnDimension}; a bed does not. */
    public boolean hasSpawnDimension() {
        return mcc$player() != null && mcc$player().getPersistentData().contains(MCC$SPAWN_DIMENSION, 3);
    }

    /** Chooses the dimension {@link #getSpawnDimension} answers; null takes the choice back. The player's beds stay as they are. */
    public void setSpawnDimension(Integer dimension) {
        if (mcc$player() == null) return;
        if (dimension == null) mcc$player().getPersistentData().remove(MCC$SPAWN_DIMENSION);
        else mcc$player().getPersistentData().putInt(MCC$SPAWN_DIMENSION, dimension);
    }

    /** Whether the player is on this scoreboard team. */
    public boolean isOnScoreboardTeam(legacyconnector.v1_12_2.net.minecraft.scoreboard.Team team) {
        var own = getTeam();
        return own != null && own.isSameTeam(team);
    }

    public float getArmorVisibility() {
        return mcc$player().getArmorCoverPercentage();
    }

    private static java.lang.reflect.Method mcc$shoulderSetter(String name) {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Player.class, name, net.minecraft.nbt.CompoundTag.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final java.lang.reflect.Method MCC$SET_LEFT = mcc$shoulderSetter("setShoulderEntityLeft");
    private static final java.lang.reflect.Method MCC$SET_RIGHT = mcc$shoulderSetter("setShoulderEntityRight");

    private void mcc$setShoulder(java.lang.reflect.Method setter, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (setter == null) return;
        try {
            setter.invoke(mcc$player(), tag == null ? new net.minecraft.nbt.CompoundTag() : org.kylebeep.legacyconnector.v1_12_2.entity.SavedName1122.toModern(tag.mcc$modern()));
        } catch (ReflectiveOperationException e) {
            // keeps the current shoulder entity
        }
    }

    /** Puts the saved form of an entity (a parrot) on the left shoulder (an empty tag clears it). */
    protected void setLeftShoulderEntity(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        mcc$setShoulder(MCC$SET_LEFT, tag);
    }

    protected void setRightShoulderEntity(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        mcc$setShoulder(MCC$SET_RIGHT, tag);
    }

    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getLeftShoulderEntity() {
        return new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(org.kylebeep.legacyconnector.v1_12_2.entity.SavedName1122.toLegacy(mcc$player().getShoulderEntityLeft(), mcc$player().registryAccess()));
    }

    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getRightShoulderEntity() {
        return new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(org.kylebeep.legacyconnector.v1_12_2.entity.SavedName1122.toLegacy(mcc$player().getShoulderEntityRight(), mcc$player().registryAccess()));
    }

    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        if (type != null && mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) sp.setGameMode(type.mcc$modern());
    }

    /** Counts the distance of a move in the movement statistics (walked, swum, climbed, fallen...) the way the modern player does. */
    public void addMovementStat(double dx, double dy, double dz) {
        var p = mcc$player();
        if (p == null || isRiding()) return;
        int cm = Math.round((float) Math.sqrt(dx * dx + dz * dz) * 100.0F);
        int far = Math.round((float) Math.sqrt(dx * dx + dy * dy + dz * dz) * 100.0F); // with the height: under water and gliding
        if (p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
            if (far > 0) {
                p.awardStat(net.minecraft.stats.Stats.WALK_UNDER_WATER_ONE_CM, far);
                p.causeFoodExhaustion(0.01F * far * 0.01F);
            }
        } else if (p.isInWater()) {
            if (cm > 0) {
                p.awardStat(net.minecraft.stats.Stats.SWIM_ONE_CM, cm);
                p.causeFoodExhaustion(0.01F * cm * 0.01F);
            }
        } else if (p.onClimbable()) {
            if (dy > 0.0D) p.awardStat(net.minecraft.stats.Stats.CLIMB_ONE_CM, (int) Math.round(dy * 100.0D));
        } else if (p.onGround()) {
            if (cm > 0) {
                p.awardStat(p.isSprinting() ? net.minecraft.stats.Stats.SPRINT_ONE_CM
                        : p.isCrouching() ? net.minecraft.stats.Stats.CROUCH_ONE_CM : net.minecraft.stats.Stats.WALK_ONE_CM, cm);
                p.causeFoodExhaustion((p.isSprinting() ? 0.1F : 0.0F) * cm * 0.01F);
            }
        } else if (p.isFallFlying()) {
            p.awardStat(net.minecraft.stats.Stats.AVIATE_ONE_CM, far);
        } else if (cm > 25) {
            p.awardStat(net.minecraft.stats.Stats.FLY_ONE_CM, cm);
        }
    }

    /** Forge: a component shown before the player's name. It goes to the modern player's own prefixes, so the game and mods of every version show it. */
    public void addPrefix(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent prefix) {
        if (prefix != null) getPrefixes().add(prefix); // null failed when the name was shown
    }

    /** Forge: a component shown after the player's name. */
    public void addSuffix(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent suffix) {
        if (suffix != null) getSuffixes().add(suffix);
    }

    private java.util.Collection<net.minecraft.network.chat.MutableComponent> mcc$prefixes;
    private java.util.Collection<net.minecraft.network.chat.MutableComponent> mcc$suffixes;

    /** The texts before or after the name of a player without a modern one. */
    private java.util.Collection<net.minecraft.network.chat.MutableComponent> mcc$around(boolean before) {
        if (mcc$prefixes == null) {
            mcc$prefixes = new java.util.LinkedList<>();
            mcc$suffixes = new java.util.LinkedList<>();
        }
        return before ? mcc$prefixes : mcc$suffixes;
    }

    /** The modern player's prefixes, live. Each is a copy: one a mod changes after adding it stays as it was. */
    public java.util.Collection<legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent> getPrefixes() {
        return new org.kylebeep.legacyconnector.v1_12_2.bridge.TextList1122(mcc$entity instanceof Player player ? player.getPrefixes() : mcc$around(true));
    }

    public java.util.Collection<legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent> getSuffixes() {
        return new org.kylebeep.legacyconnector.v1_12_2.bridge.TextList1122(mcc$entity instanceof Player player ? player.getSuffixes() : mcc$around(false));
    }

    /** Puts a parrot's saved form on a free shoulder; false while the player rides, flies, swims or has both shoulders taken. */
    public boolean addShoulderEntity(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        var p = mcc$player();
        if (p == null || tag == null || p.isPassenger() || !p.onGround() || p.isInWater()) return false;
        if (p.getShoulderEntityLeft().isEmpty()) {
            setLeftShoulderEntity(tag);
            return true;
        }
        if (p.getShoulderEntityRight().isEmpty()) {
            setRightShoulderEntity(tag);
            return true;
        }
        return false;
    }

    /**
     * Opens a command block's screen: a server player's client gets the block's data first, a client's own player gets the screen. A tile entity of a mod
     * that extends this one is no block of the game, whose screen edits only those: its own update packet is still sent (see {@link EntityPlayerMP}).
     */
    public void displayGuiCommandBlock(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock commandBlock) {
        var p = mcc$player();
        var be = commandBlock == null ? null : commandBlock.mcc$commandBlock();
        if (p != null && be != null) mcc$own(org.kylebeep.legacyconnector.core.PlayerCalls.Asked.COMMAND_BLOCK, () -> p.openCommandBlock(be));
    }

    /** Opens the screen of a command block minecart, on the client whose player this is; the game's screen edits only the game's own carts. */
    public void displayGuiEditCommandCart(legacyconnector.v1_12_2.net.minecraft.tileentity.CommandBlockBaseLogic commandBlock) {
        var p = mcc$player();
        var logic = commandBlock == null ? null : commandBlock.mcc$modern();
        if (p != null && logic != null) p.openMinecartCommandBlock(logic);
    }

    /** Opens the inventory of a horse; only a server player does it ({@link EntityPlayerMP}). */
    public void openGuiHorseInventory(legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse horse,
            legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventoryIn) {
    }

    /** Opens the editor of a structure block (the game's structure block screen; it only exists on the client of that player). */
    public void openEditStructure(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityStructure structure) {
        var p = mcc$player();
        if (p == null || structure == null) return;
        var be = structure.mcc$structureBlock();
        if (be != null && p.level().isClientSide) p.openStructureBlock(be);
    }

    /** Unlocks the recipes of these names in the recipe book. */
    public void unlockRecipes(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation[] ids) {
        if (ids == null || !(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        java.util.List<net.minecraft.resources.ResourceLocation> list = new java.util.ArrayList<>();
        for (var id : ids) if (id != null) list.add(id.mcc$modern());
        sp.awardRecipesByKey(list);
    }

    /** Takes recipes out of the recipe book again (the modern recipes of the same names). */
    public void resetRecipes(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> recipes) {
        if (recipes == null || !(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        var manager = sp.server.getRecipeManager();
        java.util.List<net.minecraft.world.item.crafting.RecipeHolder<?>> holders = new java.util.ArrayList<>();
        for (var r : recipes) {
            if (r == null || r.getRegistryName() == null) continue;
            manager.byKey(r.getRegistryName().mcc$modern()).ifPresent(holders::add);
        }
        sp.resetRecipes(holders);
    }

    /** Sends the client the "combat started" message of the death screen's combat log. */
    @Override
    public void sendEnterCombat() {
        if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp && sp.connection != null) {
            sp.connection.send(net.minecraft.network.protocol.game.ClientboundPlayerCombatEnterPacket.INSTANCE);
        }
    }

    /** Sends the client the "combat ended" message with the combat's length. */
    @Override
    public void sendEndCombat() {
        if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp && sp.connection != null) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatEndPacket(sp.getCombatTracker()));
        }
    }

    @Deprecated
    protected boolean sleeping;

    public static boolean mcc$get$sleeping(EntityPlayer p) {
        return p.isPlayerSleeping();
    }

    /**
     * A mod puts the player to sleep without a bed (a sleeping mat) or wakes it by the flag alone: it lies down where it stands. Whether it may go on
     * is asked every tick through SleepingLocationCheckEvent, as in 1.12.
     */
    public static void mcc$set$sleeping(EntityPlayer p, boolean v) {
        Player m = p.mcc$player();
        if (m == null) return;
        var bed = m.getSleepingPos().orElse(null);
        org.kylebeep.legacyconnector.core.InPlaceSleep.set(m, v);
        if (!v && bed != null) p.mcc$bed = BlockPos.mcc$of(bed);
    }

    /** Unlocks recipes in the player's recipe book (the modern recipes of the same names). */
    public void unlockRecipes(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe> recipes) {
        if (recipes == null || !(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        java.util.List<net.minecraft.resources.ResourceLocation> ids = new java.util.ArrayList<>();
        for (var r : recipes) {
            if (r != null && r.getRegistryName() != null) ids.add(r.getRegistryName().mcc$modern());
        }
        sp.awardRecipesByKey(ids);
    }

    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook fishEntity;

    /** The hook a mod's own class made for this player; the game's is {@code Player.fishing}. */
    private legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook mcc$fishEntity;

    /** The player's fishing bobber (a mod's own or the modern one), or null. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook mcc$get$fishEntity(EntityPlayer p) {
        if (p.mcc$fishEntity != null) return p.mcc$fishEntity;
        Player m = p.mcc$player();
        return m == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(m.fishing)
                instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook h ? h : null;
    }

    public static void mcc$set$fishEntity(EntityPlayer p, legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook v) {
        Player m = p.mcc$player();
        var game = v != null && v.mcc$entity instanceof net.minecraft.world.entity.projectile.FishingHook h ? h : null;
        p.mcc$fishEntity = game == null ? v : null;
        if (m != null) m.fishing = game;
    }

    /** Which chat messages a player sees (the client's chat option). */
    public enum EnumChatVisibility {
        FULL(0, "options.chat.visibility.full"),
        SYSTEM(1, "options.chat.visibility.system"),
        HIDDEN(2, "options.chat.visibility.hidden");

        private final int chatVisibility;
        private final String resourceKey;

        EnumChatVisibility(int id, String resourceKey) {
            this.chatVisibility = id;
            this.resourceKey = resourceKey;
        }

        public int getChatVisibility() {
            return chatVisibility;
        }

        public static EnumChatVisibility getEnumChatVisibility(int id) {
            for (EnumChatVisibility v : values()) if (v.chatVisibility == id) return v;
            return FULL;
        }

        public String getResourceKey() {
            return resourceKey;
        }

        public net.minecraft.world.entity.player.ChatVisiblity mcc$modern() {
            return net.minecraft.world.entity.player.ChatVisiblity.byId(chatVisibility);
        }

        public static EnumChatVisibility mcc$of(net.minecraft.world.entity.player.ChatVisiblity modern) {
            return modern == null ? FULL : getEnumChatVisibility(modern.getId());
        }
    }

    /** Sleep results of trySleep. */
    public enum SleepResult {
        OK, NOT_POSSIBLE_HERE, NOT_POSSIBLE_NOW, TOO_FAR_AWAY, OTHER_PROBLEM, NOT_SAFE
    }

    // ------------------------------------------------------------------ 1.8 names of the item in use

    public boolean isUsingItem() {
        return isHandActive();
    }

    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getItemInUse() {
        return getActiveItemStack();
    }

    public int getItemInUseDuration() {
        return getItemInUseMaxCount();
    }

    public void stopUsingItem() {
        stopActiveHand();
    }

    public void clearItemInUse() {
        resetActiveHand();
    }

    /** 1.8 name of the main hand's stack. */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getCurrentEquippedItem() {
        return getHeldItemMainhand();
    }

    /** 1.8: the held item broke. */
    public void destroyCurrentEquippedItem() {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack held = getHeldItemMainhand();
        setHeldItem(legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onPlayerDestroyItem(this, held, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND);
    }

    /** 1.8 asked with the block. */
    public boolean canHarvestBlock(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        return canHarvestBlock(block.getDefaultState());
    }

    /** Whether the player stands close enough to a bed to use it: within 3 blocks sideways and 2 up or down of its head or its foot. */
    public boolean bedInRange(BlockPos head, EnumFacing facing) {
        return mcc$nearBed(head) || facing != null && mcc$nearBed(head.offset(facing.getOpposite()));
    }

    private boolean mcc$nearBed(BlockPos part) {
        return Math.abs(mcc$x() - part.getX()) <= 3.0D && Math.abs(mcc$y() - part.getY()) <= 2.0D && Math.abs(mcc$z() - part.getZ()) <= 3.0D;
    }

    /** A hit lets down what sits on the shoulders, at once in 1.12.2; the game waits until it has sat there for a second. */
    @Override
    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        var p = mcc$player();
        if (hurt && p != null && !(p.getShoulderEntityLeft().isEmpty() && p.getShoulderEntityRight().isEmpty())) spawnShoulderEntities();
        return hurt;
    }

    /** Lets the entities on both shoulders (parrots) down next to the player; the modern player holds them. */
    protected void spawnShoulderEntities() {
        var p = mcc$player();
        if (p == null || !(p.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var left = p.getShoulderEntityLeft().copy();
        var right = p.getShoulderEntityRight().copy();
        setLeftShoulderEntity(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        setRightShoulderEntity(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        mcc$letDown(p, level, left);
        mcc$letDown(p, level, right);
    }

    private static void mcc$letDown(Player player, net.minecraft.server.level.ServerLevel level, net.minecraft.nbt.CompoundTag saved) {
        if (saved.isEmpty()) return;
        net.minecraft.world.entity.EntityType.create(saved, level).ifPresent(e -> {
            if (e instanceof net.minecraft.world.entity.TamableAnimal pet) pet.setOwnerUUID(player.getUUID());
            e.setPos(player.getX(), player.getY() + 0.7D, player.getZ());
            level.addWithUUID(e);
        });
    }

    /** 1.12.2's player keys, for a mod that saves a player itself; the layer's own save leaves them to the modern player. */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$player() == null || mcc$ownTag(tag)) return;
        tag.setInteger("DataVersion", 1343);
        var inv = mcc$get$inventory(this);
        tag.setTag("Inventory", inv.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList()));
        tag.setInteger("SelectedItemSlot", InventoryPlayer.mcc$get$currentItem(inv));
        tag.setBoolean("Sleeping", mcc$get$sleeping(this));
        tag.setShort("SleepTimer", (short) mcc$get$sleepTimer(this));
        tag.setFloat("XpP", mcc$get$experience(this));
        tag.setInteger("XpLevel", mcc$get$experienceLevel(this));
        tag.setInteger("XpTotal", mcc$get$experienceTotal(this));
        tag.setInteger("XpSeed", mcc$get$xpSeed(this));
        tag.setInteger("Score", getScore());
        if (getBedLocation(0) != null) {
            var home = getBedLocation(0);
            tag.setInteger("SpawnX", home.getX());
            tag.setInteger("SpawnY", home.getY());
            tag.setInteger("SpawnZ", home.getZ());
            tag.setBoolean("SpawnForced", isSpawnForced(0));
        }
        var spawns = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (int away : mcc$spawnDimensions()) {
            var home = getBedLocation(away);
            var spawn = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            spawn.setInteger("Dim", away);
            spawn.setInteger("SpawnX", home.getX());
            spawn.setInteger("SpawnY", home.getY());
            spawn.setInteger("SpawnZ", home.getZ());
            spawn.setBoolean("SpawnForced", isSpawnForced(away));
            spawns.appendTag(spawn);
        }
        tag.setTag("Spawns", spawns);
        tag.setBoolean("HasSpawnDimensionSet", hasSpawnDimension());
        if (hasSpawnDimension()) tag.setInteger("SpawnDimension", getSpawnDimension());
        getFoodStats().writeNBT(tag);
        mcc$get$capabilities(this).writeCapabilitiesToNBT(tag);
        tag.setTag("EnderItems", getInventoryEnderChest().saveInventoryToNBT());
        if (!getLeftShoulderEntity().isEmpty()) tag.setTag("ShoulderEntityLeft", getLeftShoulderEntity());
        if (!getRightShoulderEntity().isEmpty()) tag.setTag("ShoulderEntityRight", getRightShoulderEntity());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$player() == null || mcc$ownTag(tag)) return;
        var inv = mcc$get$inventory(this);
        inv.readFromNBT(tag.getTagList("Inventory", 10));
        InventoryPlayer.mcc$set$currentItem(inv, tag.getInteger("SelectedItemSlot"));
        setSpawnDimension(tag.getBoolean("HasSpawnDimensionSet") ? tag.getInteger("SpawnDimension") : null);
        mcc$set$experience(this, tag.getFloat("XpP"));
        mcc$set$experienceLevel(this, tag.getInteger("XpLevel"));
        mcc$set$experienceTotal(this, tag.getInteger("XpTotal"));
        int seed = tag.getInteger("XpSeed");
        mcc$set$xpSeed(this, seed != 0 ? seed : rand.nextInt());
        setScore(tag.getInteger("Score"));
        if (tag.getBoolean("Sleeping")) wakeUpPlayer(true, true, false); // whoever was asleep wakes, there as here
        var spawns = tag.getTagList("Spawns", 10);
        for (int i = 0; i < spawns.tagCount(); i++) {
            var spawn = spawns.getCompoundTagAt(i);
            setSpawnChunk(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(spawn.getInteger("SpawnX"), spawn.getInteger("SpawnY"), spawn.getInteger("SpawnZ")), spawn.getBoolean("SpawnForced"), spawn.getInteger("Dim"));
        }
        if (tag.hasKey("SpawnX", 99) && tag.hasKey("SpawnY", 99) && tag.hasKey("SpawnZ", 99)) {
            setSpawnChunk(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(tag.getInteger("SpawnX"), tag.getInteger("SpawnY"), tag.getInteger("SpawnZ")), tag.getBoolean("SpawnForced"), 0);
        }
        getFoodStats().readNBT(tag);
        mcc$get$capabilities(this).readCapabilitiesFromNBT(tag);
        if (tag.hasKey("EnderItems", 9)) getInventoryEnderChest().loadInventoryFromNBT(tag.getTagList("EnderItems", 10));
        if (tag.hasKey("ShoulderEntityLeft", 10)) setLeftShoulderEntity(tag.getCompoundTag("ShoulderEntityLeft"));
        if (tag.hasKey("ShoulderEntityRight", 10)) setRightShoulderEntity(tag.getCompoundTag("ShoulderEntityRight"));
    }

    /** The dimensions other than the overworld the player has a spawn point in. */
    private java.util.Set<Integer> mcc$spawnDimensions() {
        var out = new java.util.TreeSet<Integer>();
        if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) {
            for (var key : org.kylebeep.legacyconnector.core.SpawnPoints.dimensions(sp)) out.add(org.kylebeep.legacyconnector.v1_12_2.bridge.DimensionHooks1122.number(sp.server, key));
        }
        out.remove(0);
        out.removeIf(away -> getBedLocation(away) == null);
        return out;
    }

    /** The game rule of the overworld. */
    @Override
    public boolean sendCommandFeedback() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_SENDCOMMANDFEEDBACK);
    }

    /** How far a sleeping player's model moves along the bed, from the pillow to the feet; 0 awake. */
    private static float mcc$bedOffset(EntityPlayer e, boolean alongX) {
        var m = e.mcc$entity instanceof Player p && p.isSleeping() ? p.getBedOrientation() : null;
        return m == null ? 0.0F : -1.8F * (alongX ? m.getStepX() : m.getStepZ());
    }

    private float mcc$local_renderOffsetX;

    public static float mcc$get$renderOffsetX(EntityPlayer e) {
        float bed = mcc$bedOffset(e, true);
        return bed != 0.0F ? bed : e.mcc$local_renderOffsetX;
    }

    public static void mcc$set$renderOffsetX(EntityPlayer e, float v) {
        e.mcc$local_renderOffsetX = v;
    }

    private float mcc$local_renderOffsetZ;

    public static float mcc$get$renderOffsetZ(EntityPlayer e) {
        float bed = mcc$bedOffset(e, false);
        return bed != 0.0F ? bed : e.mcc$local_renderOffsetZ;
    }

    public static void mcc$set$renderOffsetZ(EntityPlayer e, float v) {
        e.mcc$local_renderOffsetZ = v;
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$sound(net.minecraft.sounds.SoundEvent sound) {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(sound);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getHurtSound(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        return mcc$sound(source == legacyconnector.v1_12_2.net.minecraft.util.DamageSource.ON_FIRE ? net.minecraft.sounds.SoundEvents.PLAYER_HURT_ON_FIRE
                : source == legacyconnector.v1_12_2.net.minecraft.util.DamageSource.DROWN ? net.minecraft.sounds.SoundEvents.PLAYER_HURT_DROWN : net.minecraft.sounds.SoundEvents.PLAYER_HURT);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getDeathSound() {
        return mcc$sound(net.minecraft.sounds.SoundEvents.PLAYER_DEATH);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getFallSound(int height) {
        return mcc$sound(height > 4 ? net.minecraft.sounds.SoundEvents.PLAYER_BIG_FALL : net.minecraft.sounds.SoundEvents.PLAYER_SMALL_FALL);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSwimSound() {
        return mcc$sound(net.minecraft.sounds.SoundEvents.PLAYER_SWIM);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getSplashSound() {
        return mcc$sound(net.minecraft.sounds.SoundEvents.PLAYER_SPLASH);
    }
}
