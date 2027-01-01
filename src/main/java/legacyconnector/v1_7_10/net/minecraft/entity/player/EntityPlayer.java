package legacyconnector.v1_7_10.net.minecraft.entity.player;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.FoodStats;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

public abstract class EntityPlayer extends EntityLivingBase implements legacyconnector.v1_7_10.cpw.mods.fml.common.network.Player {
    /** Phantom: the cloak position of the last tick, x, the modern xCloakO (redirected to {@code mcc$get$field_71091_bM}; 1.7.10 named it only field_71091_bM). */
    @Deprecated
    public double field_71091_bM;
    /** Phantom: the cloak position of the last tick, y, the modern yCloakO (redirected to {@code mcc$get$field_71096_bN}; 1.7.10 named it only field_71096_bN). */
    @Deprecated
    public double field_71096_bN;
    /** Phantom: the cloak position of the last tick, z, the modern zCloakO (redirected to {@code mcc$get$field_71097_bO}; 1.7.10 named it only field_71097_bO). */
    @Deprecated
    public double field_71097_bO;
    /** Phantom: the cloak (chasing) position, x, the modern xCloak (redirected to {@code mcc$get$field_71094_bP}; 1.7.10 named it only field_71094_bP). */
    @Deprecated
    public double field_71094_bP;
    /** Phantom: the cloak (chasing) position, y, the modern yCloak (redirected to {@code mcc$get$field_71095_bQ}; 1.7.10 named it only field_71095_bQ). */
    @Deprecated
    public double field_71095_bQ;
    /** Phantom: the cloak (chasing) position, z, the modern zCloak (redirected to {@code mcc$get$field_71085_bR}; 1.7.10 named it only field_71085_bR). */
    @Deprecated
    public double field_71085_bR;
    /** Phantom: the walking bob of the camera, the modern {@code bob} (redirected to {@code mcc$get$cameraYaw}). */
    @Deprecated
    public float cameraYaw;
    /** Phantom: the walking bob of the last tick, the modern {@code oBob}. */
    @Deprecated
    public float prevCameraYaw;
    /** Phantom: redirected to {@link #mcc$get$eyeHeight}/{@link #mcc$set$eyeHeight} (Forge's field; mods change it, Thermal Dynamics' ducts). */
    @Deprecated
    public float eyeHeight;
    /** An eye height a mod set through {@link #eyeHeight}, or NaN for the default. */
    protected float mcc$eyeHeightOverride = Float.NaN;

    public static float mcc$get$eyeHeight(EntityPlayer p) {
        // the field held the default until a mod wrote it, on the server also while sneaking
        return Float.isNaN(p.mcc$eyeHeightOverride) ? p.getDefaultEyeHeight() : p.mcc$eyeHeightOverride;
    }

    public static void mcc$set$eyeHeight(EntityPlayer p, float v) {
        p.mcc$eyeHeightOverride = v;
        // The modern player takes the camera height from its dimensions. 1.7.10's field counts from the player's default (0.12 standing, set by
        // mods as default + change, Fisk's Heroes: (scale - 1) * 1.62 + getDefaultEyeHeight()); the modern height above the feet is 1.62 + that change.
        if (p.mcc$entity != null && !Float.isNaN(v)) {
            org.kylebeep.legacyconnector.core.LegacyEntitySizes.setEyeHeight(p.mcc$entity, 1.62F + (v - p.getDefaultEyeHeight()), true);
        }
    }

    /** Also gives the health back; the server owns it, so nothing happens to it on a client. */
    @Override
    public void preparePlayerToSpawn() {
        super.preparePlayerToSpawn();
        if (mcc$entity == null || mcc$entity.level().isClientSide()) return;
        setHealth(getMaxHealth());
        ((net.minecraft.world.entity.LivingEntity) mcc$entity).deathTime = 0;
    }

    /** The objects of the 1.0 to 1.4.7 player hook API for this player ({@code PlayerHooks.Bases}). */
    public Object mcc$hookBases;

    /**
     * How far the modern player's standing eye was moved for a mod's {@link #eyeHeight} (0 when no mod set one).
     */
    public float mcc$appliedEyeChange() {
        if (Float.isNaN(mcc$eyeHeightOverride) || mcc$entity == null) return 0.0F;
        return mcc$eyeHeightOverride - getDefaultEyeHeight();
    }

    /**
     * The eye above {@code posY}. A mod's {@link #eyeHeight} counts from 1.7.10's default (0.12); {@code posY} here is the feet (the client's own
     * player, whose posY is at eye level, answers in {@code EntityPlayerSP}), so the eye is the modern eye height plus the mod's change: the raw
     * field put projectiles fired from {@code posY + getEyeHeight()} at the feet. The modern eye height already holds that change.
     */
    @Override
    public float getEyeHeight() {
        return Float.isNaN(mcc$eyeHeightOverride) || mcc$entity != null ? super.getEyeHeight() : mcc$eyeHeightOverride;
    }
    /** The outcome of trying to sleep in a bed. */
    public enum EnumStatus {
        OK, NOT_POSSIBLE_HERE, NOT_POSSIBLE_NOW, TOO_FAR_AWAY, OTHER_PROBLEM, NOT_SAFE
    }

    public final InventoryPlayer inventory;
    public final PlayerCapabilities capabilities;
    /** Phantom: the legacy container behind the open menu (null for modern menus). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.inventory.Container openContainer;
    /** The container a fake player was given by {@code openContainer = ...} (no menu hosts it). */
    public legacyconnector.v1_7_10.net.minecraft.inventory.Container mcc$unhostedContainer;
    /** Phantom: the container of the player's own inventory (redirected to {@code mcc$get$inventoryContainer}). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.inventory.Container inventoryContainer;
    private legacyconnector.v1_7_10.net.minecraft.inventory.Container mcc$inventoryContainer;
    /** Phantom field {@code xpCooldown}: ticks before the player may pick up another orb. Backed by the modern {@code takeXpDelay}, which the game
     *  counts down every tick (a side-storage field would never decrease, so Thaumcraft vis orbs worked once). */
    @Deprecated
    public int xpCooldown;
    @Deprecated
    public int experienceLevel;
    @Deprecated
    public int experienceTotal;
    @Deprecated
    public float experience;
    private final FoodStats mcc$food;
    private ItemStack mcc$itemInUse;

    protected EntityPlayer(Player modern) {
        super(modern);
        this.inventory = new InventoryPlayer(this);
        this.capabilities = new PlayerCapabilities(modern);
        this.mcc$food = new FoodStats(modern.getFoodData());
    }

    /**
     * A player a mod subclasses directly as a stand-in actor ({@code new DummyChocolate(world, profile)} in Chocolate Quest,
     * which breaks blocks and fires events as a player): backed by NeoForge's fake player of that profile.
     */
    public EntityPlayer(World world, GameProfile profile) {
        this(mcc$fakeFor(world, profile));
        mcc$madeByMod();
    }

    /**
     * A stand-in player a mod constructs itself: the original's Entity constructor posted EntityConstructing for it, where mods attach their data
     * to every player. The view of a player that exists already (a coremod's class swap) gets the event from the bridge.
     */
    protected final void mcc$madeByMod() {
        boolean standIn = mcc$entity != null && mcc$entity == MCC_STAND_IN.get();
        if (standIn) MCC_STAND_IN.remove();
        else if (!(mcc$entity instanceof net.neoforged.neoforge.common.util.FakePlayer)) return;
        org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.bind(this, mcc$entity); // what the game answers for it is this object
        mcc$fireConstructing();
    }

    /** The player without a world made for the object under construction, from {@link #mcc$fakeFor} to {@link #mcc$madeByMod}. */
    private static final ThreadLocal<Player> MCC_STAND_IN = new ThreadLocal<>();

    private static Player mcc$fakeFor(World world, GameProfile profile) {
        // a coremod's class swap constructs a mod subclass of the player class as the view of the game's own player
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.takeViewBinding() instanceof Player bound) return bound;
        if (world != null && world.mcc$fullLevel() instanceof net.minecraft.server.level.ServerLevel s) {
            return org.kylebeep.legacyconnector.core.LegacyFakePlayers.own(s, profile); // the shared one is Forge's fake player, whose view is a FakePlayer
        }
        // A client level has no fake players: use the integrated server's overworld when there is one.
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return org.kylebeep.legacyconnector.core.LegacyFakePlayers.get(server.overworld(), profile);
        // a dedicated server that is still loading its mods has no world either: a mod that goes on until its player could be made (GregTech 4 tries bone meal
        // in a world of its own) went on for ever
        Player standIn = net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
                ? legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer.mcc$standIn(profile)
                : org.kylebeep.legacyconnector.core.PlacelessPlayer.of(profile);
        MCC_STAND_IN.set(standIn);
        return standIn;
    }

    /** A player's active items are the four armour pieces (boots first), without the held item a mob's have. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.ItemStack[] getLastActiveItems() {
        var out = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack[4];
        for (int i = 0; i < 4; i++) out[i] = getEquipmentInSlot(i + 1);
        return out;
    }

    /**
     * The name as chat shows it, one text: with the team's prefix and suffix, a click on it starts a message to the player. What the modern game gives a
     * name besides stays with it: the tooltip, and the parts newer Forge versions let mods put around it.
     */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IChatComponent getFormattedCommandSenderName() {
        String name = legacyconnector.v1_7_10.net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName(getTeam(), getDisplayName());
        var out = new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(org.kylebeep.legacyconnector.core.PlayerNames.around(mcc$player(), name));
        out.setChatStyle(legacyconnector.v1_7_10.net.minecraft.util.ChatStyle.mcc$of(mcc$player().getDisplayName().getStyle()));
        out.getChatStyle().setChatClickEvent(new legacyconnector.v1_7_10.net.minecraft.event.ClickEvent(
                legacyconnector.v1_7_10.net.minecraft.event.ClickEvent.Action.SUGGEST_COMMAND, "/msg " + getCommandSenderName() + " "));
        return out;
    }

    public Player mcc$player() {
        if (mcc$entity == null) mcc$goOn();
        return (Player) mcc$entity;
    }

    @Override
    public void mcc$left() {
        super.mcc$left();
        inventory.mcc$left();
        capabilities.mcc$left();
        mcc$food.mcc$left();
        mcc$inventoryContainer = null;
    }

    @Override
    protected void mcc$entered(net.minecraft.world.entity.Entity modern) {
        super.mcc$entered(modern);
        Player player = (Player) modern;
        inventory.mcc$entered(player.getInventory());
        capabilities.mcc$entered(player);
        mcc$food.mcc$entered(player.getFoodData());
    }

    // ------------------------------------------------------------------ cloak and camera bob (capes drawn by mods follow the player with these)

    /** The cloak of a player a mod made, which the game has no player for: where the mod says, else where the player is. */
    private double[] mcc$cloak;

    private double mcc$cloak(int part, double otherwise) {
        return mcc$cloak == null || Double.isNaN(mcc$cloak[part]) ? otherwise : mcc$cloak[part];
    }

    private void mcc$putCloak(int part, double v) {
        if (mcc$cloak == null) java.util.Arrays.fill(mcc$cloak = new double[6], Double.NaN);
        mcc$cloak[part] = v;
    }

    public static double mcc$get$field_71091_bM(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.xCloakO : p.mcc$cloak(0, mcc$get$prevPosX(p));
    }

    public static void mcc$set$field_71091_bM(EntityPlayer p, double v) {
        if (p.mcc$entity instanceof Player m) m.xCloakO = v;
        else p.mcc$putCloak(0, v);
    }

    public static double mcc$get$field_71096_bN(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.yCloakO : p.mcc$cloak(1, mcc$get$prevPosY(p));
    }

    public static void mcc$set$field_71096_bN(EntityPlayer p, double v) {
        if (p.mcc$entity instanceof Player m) m.yCloakO = v;
        else p.mcc$putCloak(1, v);
    }

    public static double mcc$get$field_71097_bO(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.zCloakO : p.mcc$cloak(2, mcc$get$prevPosZ(p));
    }

    public static void mcc$set$field_71097_bO(EntityPlayer p, double v) {
        if (p.mcc$entity instanceof Player m) m.zCloakO = v;
        else p.mcc$putCloak(2, v);
    }

    public static double mcc$get$field_71094_bP(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.xCloak : p.mcc$cloak(3, mcc$get$posX(p));
    }

    public static void mcc$set$field_71094_bP(EntityPlayer p, double v) {
        if (p.mcc$entity instanceof Player m) m.xCloak = v;
        else p.mcc$putCloak(3, v);
    }

    public static double mcc$get$field_71095_bQ(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.yCloak : p.mcc$cloak(4, mcc$get$posY(p));
    }

    public static void mcc$set$field_71095_bQ(EntityPlayer p, double v) {
        if (p.mcc$entity instanceof Player m) m.yCloak = v;
        else p.mcc$putCloak(4, v);
    }

    public static double mcc$get$field_71085_bR(EntityPlayer p) {
        return p.mcc$entity instanceof Player m ? m.zCloak : p.mcc$cloak(5, mcc$get$posZ(p));
    }

    public static void mcc$set$field_71085_bR(EntityPlayer p, double v) {
        if (p.mcc$entity instanceof Player m) m.zCloak = v;
        else p.mcc$putCloak(5, v);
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

    public static legacyconnector.v1_7_10.net.minecraft.inventory.Container mcc$get$inventoryContainer(EntityPlayer p) {
        if (p.mcc$inventoryContainer == null) {
            p.mcc$inventoryContainer = org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.of(p.mcc$player().inventoryMenu);
        }
        return p.mcc$inventoryContainer;
    }

    public static legacyconnector.v1_7_10.net.minecraft.inventory.Container mcc$get$openContainer(EntityPlayer p) {
        // As 1.7.10: with nothing open it is the player's own container, never null; one of the game's windows is the container 1.7.10 had for it.
        if (p.mcc$player().containerMenu instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu m) return m.legacy();
        // A player that cannot host a menu (a fake player) keeps the container the mod assigned, as the 1.7.10 field did.
        if (p.mcc$unhostedContainer != null) return p.mcc$unhostedContainer;
        // A container screen the client built itself from a mod's own packet (IC2's GUIs) is the open container until the server's menu id arrives.
        if (p.mcc$player().level().isClientSide && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            var detached = org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.detachedContainer(p.mcc$player());
            if (detached != null) return detached;
        }
        var menu = p.mcc$player().containerMenu;
        if (menu != null && menu != p.mcc$player().inventoryMenu) return org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.of(menu);
        return mcc$get$inventoryContainer(p);
    }

    public static void mcc$set$openContainer(EntityPlayer p, legacyconnector.v1_7_10.net.minecraft.inventory.Container c) {
        // One of the game's own windows put back by a mod that kept the container it had read here.
        if (c instanceof org.kylebeep.legacyconnector.v1_7_10.gui.ModernMenuView1710 view && p.mcc$entity instanceof Player m && !(c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerPlayer)) {
            m.containerMenu = view.mcc$modern();
            return;
        }
        // Legacy code assigned this when opening containers by hand (FML's openGui went through the GUI bridge): the server hosts it in a menu.
        if (p instanceof EntityPlayerMP mp && mp.mcc$entity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge.openManual(sp, mp.currentWindowId, c);
            mp.mcc$unhostedContainer = sp instanceof net.neoforged.neoforge.common.util.FakePlayer
                    && c != null && !(c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerPlayer) ? c : null;
        } else if (p.mcc$entity instanceof Player m && m.level() != null && m.level().isClientSide && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            // the client half of a container opened by hand: the mod's messages name the window id of the open container
            org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.assignContainer(m, c == p.mcc$inventoryContainer
                    || c instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerPlayer ? null : c);
        }
    }

    public static int mcc$get$experienceLevel(EntityPlayer p) {
        return p.mcc$player().experienceLevel;
    }

    public static void mcc$set$experienceLevel(EntityPlayer p, int v) {
        p.mcc$player().experienceLevel = v;
    }

    public static int mcc$get$experienceTotal(EntityPlayer p) {
        return p.mcc$player().totalExperience;
    }

    public static void mcc$set$experienceTotal(EntityPlayer p, int v) {
        p.mcc$player().totalExperience = v;
    }

    public static float mcc$get$experience(EntityPlayer p) {
        return p.mcc$player().experienceProgress;
    }

    public static void mcc$set$experience(EntityPlayer p, float v) {
        p.mcc$player().experienceProgress = v;
    }

    public GameProfile getGameProfile() {
        return mcc$entity instanceof Player player ? player.getGameProfile() : null;
    }

    public legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard getWorldScoreboard() {
        return mcc$entity == null ? null : legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard.mcc$wrap(mcc$entity.level().getScoreboard());
    }

    @Override
    public String getCommandSenderName() {
        String override = mcc$username;
        return override != null ? override : org.kylebeep.legacyconnector.core.PlayerNames.of(getGameProfile());
    }

    /** A name a pre-1.7 mod assigned to {@code player.username} (custom and fake players name themselves that way); null leaves the profile's. */
    public String mcc$username;

    /** The name NameFormat handlers left, without the team's parts. */
    public String getDisplayName() {
        if (mcc$ownName()) {
            if (mcc$displayname == null) refreshDisplayName();
            return mcc$displayname;
        }
        return org.kylebeep.legacyconnector.core.LegacyText.of(org.kylebeep.legacyconnector.core.PlayerNames.shown(mcc$player()));
    }

    private String mcc$displayname;

    /** Whether a mod's player is named otherwise than its profile (its own getCommandSenderName): the modern player knows nothing of that name. */
    private boolean mcc$ownName() {
        GameProfile profile = getGameProfile();
        return profile == null || !java.util.Objects.equals(getCommandSenderName(), profile.getName());
    }

    /** Forge: asks the NameFormat handlers again. */
    public void refreshDisplayName() {
        if (mcc$ownName()) mcc$displayname = legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.getPlayerDisplayName(this, getCommandSenderName());
        else mcc$player().refreshDisplayName();
    }

    public void addChatComponentMessage(IChatComponent message) {
        mcc$player().sendSystemMessage(mcc$player().level().isClientSide
                ? legacyconnector.v1_7_10.net.minecraft.util.ChatComponentStyle.mcc$line(message) : message.mcc$toModern()); // the client printed it itself
    }

    public ItemStack getCurrentEquippedItem() {
        return inventory.getCurrentItem();
    }

    public void destroyCurrentEquippedItem() {
        mcc$destroyCurrentEquippedItem(getCurrentEquippedItem());
    }

    /** {@link #destroyCurrentEquippedItem} of a stack that is known: once used up, the slot reads as empty and cannot name it any more. */
    public void mcc$destroyCurrentEquippedItem(ItemStack destroyed) {
        var modern = mcc$player();
        var original = destroyed == null ? net.minecraft.world.item.ItemStack.EMPTY : destroyed.mcc$asOne();
        modern.getInventory().setItem(modern.getInventory().selected, net.minecraft.world.item.ItemStack.EMPTY);
        // the game's own event: EventBridge1710 hands it to 1.7.10 mods, and the mods of the other versions hear it too
        if (!original.isEmpty()) net.neoforged.neoforge.event.EventHooks.onPlayerDestroyItem(modern, original, net.minecraft.world.InteractionHand.MAIN_HAND);
        if (modern.isUsingItem() && destroyed != null && destroyed.mcc$modern() == modern.getUseItem()) mcc$toldOf = modern.getUseItem();
    }

    /** The stack in use the mods were told of already; the game tells of it once more when the use ends (a bow's last shot), 1.7.10 did not. */
    private net.minecraft.world.item.ItemStack mcc$toldOf;

    public boolean mcc$toldOfUsedUp() {
        var told = mcc$toldOf;
        mcc$toldOf = null;
        return told != null && mcc$entity instanceof net.minecraft.world.entity.player.Player modern && modern.isUsingItem() && modern.getUseItem() == told;
    }

    public ItemStack getCurrentArmor(int slot) {
        return inventory.armorItemInSlot(slot);
    }

    public FoodStats getFoodStats() {
        return mcc$food;
    }

    public boolean canEat(boolean ignoreHunger) {
        return mcc$player().canEat(ignoreHunger);
    }

    public boolean shouldHeal() {
        return getHealth() > 0 && getHealth() < getMaxHealth();
    }

    public void addExhaustion(float amount) {
        // a swapped player's modern causeFoodExhaustion asks this method: the guard lets the base's call through to the vanilla rule
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.EXHAUSTION)) {
            mcc$player().causeFoodExhaustion(amount);
        }
    }

    public void addExperience(int amount) {
        mcc$player().giveExperiencePoints(amount);
    }

    public void addExperienceLevel(int levels) {
        mcc$player().giveExperienceLevels(levels);
    }

    public int xpBarCap() {
        return mcc$player().getXpNeededForNextLevel();
    }

    public void addScore(int score) {
        mcc$player().increaseScore(score);
    }

    public int getScore() {
        return mcc$player().getScore();
    }

    public void setScore(int score) {
        mcc$player().setScore(score);
    }

    /** Whether the spawn point of that dimension holds without a bed (a server player only). */
    public boolean isSpawnForced(int dimension) {
        var point = mcc$spawnPoint(dimension);
        return point != null && point.forced();
    }

    /** The angle (degrees) the view is turned to while sleeping: the bed's side the head lies on (0 when not in bed). */
    public float getBedOrientationInDegrees() {
        net.minecraft.core.Direction direction;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.BED_ORIENTATION)) {
            direction = mcc$player().getBedOrientation();
        }
        if (direction == null) return 0.0F;
        return switch (direction) {
            case SOUTH -> 90.0F;
            case NORTH -> 270.0F;
            case EAST -> 180.0F;
            default -> 0.0F;
        };
    }

    /** Opens the crafting window for the block at the position (it closes when that is no crafting table, as in 1.7.10). */
    public void displayGUIWorkbench(int x, int y, int z) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new net.minecraft.world.SimpleMenuProvider((id, inventory, p) -> new net.minecraft.world.inventory.CraftingMenu(id, inventory,
                net.minecraft.world.inventory.ContainerLevelAccess.create(sp.level(), pos)), net.minecraft.network.chat.Component.translatable("container.crafting")));
    }

    /** Opens the anvil window for the block at the position (a mod's own anvil block is accepted too). */
    public void displayGUIAnvil(int x, int y, int z) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new net.minecraft.world.SimpleMenuProvider((id, inventory, p) -> new net.minecraft.world.inventory.AnvilMenu(id, inventory,
                net.minecraft.world.inventory.ContainerLevelAccess.create(sp.level(), pos)) {
            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player player) {
                return true;
            }
        }, net.minecraft.network.chat.Component.translatable("container.repair")));
    }

    public boolean canPlayerEdit(int x, int y, int z, int side, ItemStack stack) {
        Direction d = side >= 0 && side < 6 ? Direction.from3DDataValue(side) : Direction.UP;
        return mcc$player().mayUseItemAt(new BlockPos(x, y, z), d, ItemStack.mcc$toModern(stack));
    }

    /** What the held stack says, then the mods' harvest check. */
    public boolean canHarvestBlock(Block block) {
        return legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.doPlayerHarvestCheck(this, block, mcc$player().hasCorrectToolForDrops(BlockBridge.toModern(block, 0)));
    }

    public float getCurrentPlayerStrVsBlock(Block block, boolean useTool) {
        return mcc$player().getDestroySpeed(BlockBridge.toModern(block, 0));
    }

    /** Forge: the digging speed at a position ({@code y} -1: none), which {@code PlayerEvent.BreakSpeed} tells its handlers. */
    /** The speed without a place: Forge's hooks are told y -1. */
    @Deprecated
    public float getBreakSpeed(Block block, boolean useTool, int meta) {
        return getBreakSpeed(block, useTool, meta, 0, -1, 0);
    }

    /** Only the client's own player asks for a respawn. */
    public void respawnPlayer() {
    }

    public float getBreakSpeed(Block block, boolean useTool, int meta, int x, int y, int z) {
        // a refused BreakSpeed event is -1, which the old method answered as 0
        return Math.max(0.0F, mcc$player().getDigSpeed(BlockBridge.toModern(block, meta), y == -1 ? null : new net.minecraft.core.BlockPos(x, y, z)));
    }

    /** The icon a held stack is drawn with now: the cast rod, the bow as far as it is drawn, else what the item answers for this player's use of it. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getItemIcon(ItemStack stack, int pass) {
        var item = stack.getItem();
        if (item == null) return super.getItemIcon(stack, pass);
        if (item == legacyconnector.v1_7_10.net.minecraft.init.Items.fishing_rod && mcc$get$fishEntity(this) != null
                && item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemFishingRod rod) return rod.func_94597_g();
        ItemStack using = getItemInUse();
        if (using != null && item == legacyconnector.v1_7_10.net.minecraft.init.Items.bow && item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBow bow) {
            int drawn = stack.getMaxItemUseDuration() - getItemInUseCount();
            var pulling = drawn > 0 ? bow.getItemIconForUseDuration(drawn >= 18 ? 2 : drawn > 13 ? 1 : 0) : null;
            if (pulling != null) return pulling;
        }
        return item.getIcon(stack, pass, this, using, using == null ? 0 : getItemInUseCount());
    }

    public float mcc$breakSpeed(Block block, int meta) {
        return mcc$player().getDestroySpeed(BlockBridge.toModern(block, meta));
    }

    public void setItemInUse(ItemStack stack, int duration) {
        mcc$itemInUse = stack;
        var p = mcc$player();
        // the hand that holds this stack (1.7.10 had only one); the main hand when it is in neither
        var modern = stack == null ? null : stack.mcc$modern();
        boolean off = modern != null && !modern.isEmpty() && p.getMainHandItem() != modern && p.getOffhandItem() == modern;
        org.kylebeep.legacyconnector.core.ItemUse.start(p, off ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND, duration);
    }

    public ItemStack getItemInUse() {
        return org.kylebeep.legacyconnector.client.ItemUseFrame.using(mcc$player()) ? ItemStack.mcc$wrap(mcc$player().getUseItem()) : null;
    }

    /** Phantom: the ticks left of the item use. */
    @Deprecated
    public int itemInUseCount;

    private static final java.lang.reflect.Field mcc$USE_LEFT = mcc$useLeft();

    private static java.lang.reflect.Field mcc$useLeft() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.LivingEntity.class, "useItemRemaining");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static int mcc$get$itemInUseCount(EntityPlayer p) {
        return p.getItemInUseCount();
    }

    /** Mods shorten or lengthen a use in progress this way. */
    public static void mcc$set$itemInUseCount(EntityPlayer p, int ticks) {
        try {
            if (mcc$USE_LEFT != null && p.mcc$player() != null) mcc$USE_LEFT.setInt(p.mcc$player(), ticks);
        } catch (IllegalAccessException e) {
            // keeps its length
        }
    }

    public int getItemInUseCount() {
        return org.kylebeep.legacyconnector.client.ItemUseFrame.remaining(mcc$player());
    }

    public boolean isUsingItem() {
        return org.kylebeep.legacyconnector.client.ItemUseFrame.using(mcc$player());
    }

    public int getItemInUseDuration() {
        return org.kylebeep.legacyconnector.client.ItemUseFrame.used(mcc$player());
    }

    public void stopUsingItem() {
        mcc$player().releaseUsingItem();
    }

    public void clearItemInUse() {
        mcc$player().stopUsingItem();
    }

    /** The sound and the crumbs of eating or drinking; the game makes its own for a use it counts itself, this is for one a mod counts. */
    protected void updateItemUse(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int particles) {
        if (stack != null) org.kylebeep.legacyconnector.core.entity.ItemUse.effects(mcc$player(), stack.mcc$modern(), particles);
    }

    /**
     * Finishes using the held item now (eats the food, drinks the potion): the item's result replaces it in the hand,
     * after the use-finish event (which the bridge also posts as the legacy {@code PlayerUseItemEvent.Finish}).
     */
    protected void onItemUseFinish() {
        org.kylebeep.legacyconnector.core.entity.ItemUse.complete(mcc$player());
    }

    public boolean isBlocking() {
        var p = mcc$player();
        return p.isBlocking() || org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.legacyBlocking(p); // a mod's sword held up, no shield to the game
    }

    /** Whether this player may hurt {@code other}: the server's player-versus-player setting, then the teams (friendly fire); never for a fake player. */
    public boolean canAttackPlayer(EntityPlayer other) {
        if (mcc$player() != null && other != null && other.mcc$player() != null) return mcc$player().canHarmPlayer(other.mcc$player());
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null || server.isPvpAllowed();
    }

    /** Plays the pickup animation of {@code entity} flying into this player. */
    public void onItemPickup(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int count) {
        if (entity != null && entity.mcc$entity != null) mcc$player().take(entity.mcc$entity, count);
    }

    /** 1.7.10: a server player's own sound is heard by everyone near but that player, whose client plays it itself; a client hears it locally. */
    @Override
    public void playSound(String name, float volume, float pitch) {
        if (mcc$entity == null) return;
        if (mcc$player().level().isClientSide()) super.playSound(name, volume, pitch);
        else mcc$world().playSoundToNearExcept(this, name, volume, pitch);
    }

    /**
     * Throws the stack out, with the toss event; Forge's 1.7.10 did not look at {@code randomly}. Up to 1.6.4 this name was the bare drop: the jars of those
     * versions reach {@link #func_146097_a} instead (forward/1.6.4/bridge-methods.tsv), and come here with {@code dropPlayerItem}.
     */
    public EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean randomly) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.onPlayerTossEvent(this, stack, false);
    }

    /** Throws one item of the held stack, or all of it, and returns the item entity (null with an empty hand, when the item refuses or when a mod cancels it). */
    public EntityItem dropOneItem(boolean wholeStack) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.dropRefused(this, wholeStack)) return null;
        var inventory = mcc$player().getInventory();
        var held = inventory.getSelected();
        if (held.isEmpty() || !held.onDroppedByPlayer(mcc$player())) return null;
        return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.onPlayerTossEvent(this, ItemStack.mcc$wrap(inventory.removeFromSelected(wholeStack)), true);
    }

    public void openGui(Object mod, int id, World world, int x, int y, int z) {
        legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLNetworkHandler.openGui(this, mod, id, world, x, y, z);
    }

    /**
     * Shows a chest-style window over {@code inventory} (what a vanilla chest or a mod's storage calls on a player).
     * As in {@code ContainerChest} it has as many full rows of nine as the inventory (40 slots are four rows); the modern chest menu has six at most.
     */
    public void displayGUIChest(legacyconnector.v1_7_10.net.minecraft.inventory.IInventory inventory) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) || inventory == null) return;
        int size = inventory.getSizeInventory();
        if (size < 9) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("displayGUIChest: cannot show an inventory of {} slots", size);
            return;
        }
        int rows = Math.min(6, size / 9);
        var view = org.kylebeep.legacyconnector.v1_7_10.gui.LegacyInventoryContainer.shown(inventory);
        var type = switch (rows) {
            case 1 -> net.minecraft.world.inventory.MenuType.GENERIC_9x1;
            case 2 -> net.minecraft.world.inventory.MenuType.GENERIC_9x2;
            case 3 -> net.minecraft.world.inventory.MenuType.GENERIC_9x3;
            case 4 -> net.minecraft.world.inventory.MenuType.GENERIC_9x4;
            case 5 -> net.minecraft.world.inventory.MenuType.GENERIC_9x5;
            default -> net.minecraft.world.inventory.MenuType.GENERIC_9x6;
        };
        String name = inventory.getInventoryName();
        net.minecraft.network.chat.Component title = name == null ? net.minecraft.network.chat.Component.empty()
                : net.minecraft.network.chat.Component.translatableWithFallback(name, name);
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new net.minecraft.world.SimpleMenuProvider(
                (windowId, inv, p) -> new net.minecraft.world.inventory.ChestMenu(type, windowId, inv, view, rows), title));
    }

    /**
     * Shows a dispenser's or dropper's nine slots (1.7.10 {@code func_146102_a}, 1.6.4 {@code displayGUIDispenser}). A mod's own tile that extends the
     * dispenser may stand anywhere: the window is over the tile itself, not over the block at its position.
     */
    public void func_146102_a(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser tile) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) || tile == null) return;
        if (tile.getSizeInventory() < 9) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("displayGUIDispenser: cannot show an inventory of {} slots", tile.getSizeInventory());
            return;
        }
        var view = org.kylebeep.legacyconnector.v1_7_10.gui.LegacyInventoryContainer.of(tile);
        String name = tile.getInventoryName();
        net.minecraft.network.chat.Component title = name == null ? net.minecraft.network.chat.Component.empty()
                : net.minecraft.network.chat.Component.translatableWithFallback(name, name);
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new net.minecraft.world.SimpleMenuProvider(
                (windowId, inv, p) -> new net.minecraft.world.inventory.DispenserMenu(windowId, inv, view), title));
    }

    /**
     * Shows a horse's inventory (1.7.10 {@code displayGUIHorse}). The window is the modern generic chest menu, so the slots are padded
     * to a multiple of nine; the padding takes nothing, slot 0 takes a saddle only and slot 1 horse armor only.
     */
    public void displayGUIHorse(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse horse,
            legacyconnector.v1_7_10.net.minecraft.inventory.IInventory inventory) {
        if (horse == null || inventory == null) return;
        // the game's horse with its own inventory has the game's window; a player no one sits behind has none
        if (inventory == horse.horseChest && !horse.mcc$hosted() && horse.mcc$entity instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h
                && mcc$player() instanceof net.minecraft.server.level.ServerPlayer p && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            p.openHorseInventory(h, h.getInventory());
            return;
        }
        displayGUIChest(new HorseWindow(inventory));
    }

    private static final class HorseWindow implements legacyconnector.v1_7_10.net.minecraft.inventory.IInventory {
        private final legacyconnector.v1_7_10.net.minecraft.inventory.IInventory real;
        private final int size;

        HorseWindow(legacyconnector.v1_7_10.net.minecraft.inventory.IInventory real) {
            this.real = real;
            this.size = Math.max(9, (real.getSizeInventory() + 8) / 9 * 9);
        }

        public int getSizeInventory() { return size; }
        public ItemStack getStackInSlot(int slot) { return slot < real.getSizeInventory() ? real.getStackInSlot(slot) : null; }
        public ItemStack decrStackSize(int slot, int n) { return slot < real.getSizeInventory() ? real.decrStackSize(slot, n) : null; }
        public ItemStack getStackInSlotOnClosing(int slot) { return slot < real.getSizeInventory() ? real.getStackInSlotOnClosing(slot) : null; }
        public void setInventorySlotContents(int slot, ItemStack stack) { if (slot < real.getSizeInventory()) real.setInventorySlotContents(slot, stack); }
        public String getInventoryName() { return real.getInventoryName(); }
        public boolean hasCustomInventoryName() { return real.hasCustomInventoryName(); }
        public int getInventoryStackLimit() { return real.getInventoryStackLimit(); }
        public void markDirty() { real.markDirty(); }
        public boolean isUseableByPlayer(EntityPlayer player) { return real.isUseableByPlayer(player); }
        public void openInventory() { real.openInventory(); }
        public void closeInventory() { real.closeInventory(); }

        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            if (slot >= real.getSizeInventory() || stack == null) return false;
            var item = stack.getItem();
            if (slot == 0) return item == legacyconnector.v1_7_10.net.minecraft.init.Items.saddle;
            if (slot == 1) return legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse.func_146085_a(item);
            return real.isItemValidForSlot(slot, stack);
        }
    }

    /** Shows the hopper window of a hopper cart (a vanilla one opens its own menu). */
    public void displayGUIHopperMinecart(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartHopper cart) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) || cart == null) return;
        if (cart.mcc$entity instanceof net.minecraft.world.entity.vehicle.MinecartHopper modern) {
            org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, modern);
            return;
        }
        var view = org.kylebeep.legacyconnector.v1_7_10.gui.LegacyInventoryContainer.of(cart);
        String name = cart.getInventoryName();
        net.minecraft.network.chat.Component title = net.minecraft.network.chat.Component.translatableWithFallback(name, name);
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new net.minecraft.world.SimpleMenuProvider((windowId, inv, p) -> new net.minecraft.world.inventory.HopperMenu(windowId, inv, view), title));
    }

    /** {@code func_146093_a}: shows a hopper's window (a vanilla one opens its own menu). */
    public void func_146093_a(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper hopper) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) || hopper == null) return;
        if (hopper.mcc$modernHopper() != null) {
            org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, hopper.mcc$modernHopper());
            return;
        }
        var view = org.kylebeep.legacyconnector.v1_7_10.gui.LegacyInventoryContainer.of(hopper);
        String name = hopper.getInventoryName();
        net.minecraft.network.chat.Component title = hopper.hasCustomInventoryName() ? net.minecraft.network.chat.Component.literal(name)
                : net.minecraft.network.chat.Component.translatable(name);
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.open(sp, new net.minecraft.world.SimpleMenuProvider((windowId, inv, p) -> new net.minecraft.world.inventory.HopperMenu(windowId, inv, view), title));
    }

    /** Spawns an item entity in this player's world (Forge: captured drops are joined to the world, as plain spawns). */
    public void joinEntityItemWithWorld(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem item) {
        if (item != null) mcc$world().spawnEntityInWorld(item);
    }

    /** Shows a book's screen. Only the client's own player does ({@code EntityPlayerSP}); on the server 1.7.10 did nothing here. */
    public void displayGUIBook(ItemStack book) {}

    /**
     * {@code func_146100_a} (MCP {@code displayGUIEditSign}): opens the sign editor (front text) of a vanilla sign. A mod's own sign block is hosted by a
     * block entity of its own type that the modern editor cannot edit, so nothing opens for those.
     */
    public void displayGUIEditSign(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity sign) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) || sign == null || sign.worldObj == null) return;
        var level = sign.worldObj.mcc$liveLevel();
        if (level == null) return;
        if (level.getBlockEntity(new net.minecraft.core.BlockPos(sign.xCoord, sign.yCoord, sign.zCoord)) instanceof net.minecraft.world.level.block.entity.SignBlockEntity modern) {
            org.kylebeep.legacyconnector.core.PlayerCalls.Asked.own(sp, org.kylebeep.legacyconnector.core.PlayerCalls.Asked.SIGN, () -> {
                sp.openTextEdit(modern, true);
                return null;
            });
        }
    }

    /** {@code func_146101_a}: shows the furnace window of a furnace, the game's or a mod's own tile entity. */
    public void func_146101_a(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace furnace) {
        org.kylebeep.legacyconnector.v1_7_10.gui.VanillaWindows1710.furnace(this, furnace);
    }

    /** {@code func_146098_a}: shows the brewing stand window. */
    public void func_146098_a(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand stand) {
        org.kylebeep.legacyconnector.v1_7_10.gui.VanillaWindows1710.brewingStand(this, stand);
    }

    /** Shows the enchanting window of the table at the position, with a name of its own or null. */
    public void displayGUIEnchantment(int x, int y, int z, String name) {
        org.kylebeep.legacyconnector.v1_7_10.gui.VanillaWindows1710.enchantingTable(this, x, y, z, name);
    }

    /** Shows the beacon window of a beacon, the game's or a mod's own tile entity. */
    public void func_146104_a(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon beacon) {
        org.kylebeep.legacyconnector.v1_7_10.gui.VanillaWindows1710.beacon(this, beacon);
    }

    public void closeScreen() {
        mcc$player().closeContainer();
    }

    /** Removes an effect on the client side only (the server tells the client). */
    public void removePotionEffectClient(int potionId) {
        removePotionEffect(potionId);
    }

    public ChunkCoordinates getBedLocation() {
        return mcc$entity == null ? null : getBedLocation(mcc$get$dimension(this));
    }

    /** Ticks the player has been asleep (0 when awake). */
    public int getSleepTimer() {
        return mcc$player().getSleepTimer();
    }

    public boolean isPlayerFullyAsleep() {
        return mcc$player().isSleepingLongEnough();
    }

    public boolean isSpectator() {
        return mcc$player().isSpectator();
    }

    public void triggerAchievement(legacyconnector.v1_7_10.net.minecraft.stats.StatBase stat) {
        addStat(stat, 1);
    }

    /** The record's key; the record itself is Achievements1710's (under PlayerPersisted, kept through death). */
    private static final String ACHIEVEMENTS_TAG = org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.RECORD_TAG;

    /** Achievements earned are remembered in the player's persistent data; other stats count in the modern statistics. */
    public boolean hasAchievementUnlocked(legacyconnector.v1_7_10.net.minecraft.stats.Achievement achievement) {
        if (achievement.mcc$advancement != null) {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.advancementDone(achievement.mcc$advancement,
                    mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null);
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.recorded(mcc$player(), achievement.statId)) return true;
        return mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp
                && Boolean.TRUE.equals(org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.vanillaUnlocked(sp, achievement));
    }

    /** Forge: a server player's achievement is announced each time, earned before or not; a handler that cancels it withholds it. */
    public void addStat(legacyconnector.v1_7_10.net.minecraft.stats.StatBase stat, int amount) {
        if (stat instanceof legacyconnector.v1_7_10.net.minecraft.stats.Achievement achievement && mcc$player() instanceof net.minecraft.server.level.ServerPlayer
                && legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                        new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.AchievementEvent(this, achievement))) return;
        mcc$count(stat, amount);
    }

    /** What the statistics file did for {@link #addStat}, without Forge's event. */
    public void mcc$count(legacyconnector.v1_7_10.net.minecraft.stats.StatBase stat, int amount) {
        if (!(stat instanceof legacyconnector.v1_7_10.net.minecraft.stats.Achievement achievement)) {
            if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) org.kylebeep.legacyconnector.v1_7_10.bridge.StatBridge1710.award(sp, stat, amount);
            return;
        }
        // an achievement needs its parent first, and is only earned once
        if (achievement.parentAchievement != null && !hasAchievementUnlocked(achievement.parentAchievement)) return;
        if (hasAchievementUnlocked(achievement)) {
            // Recorded in the player's data but possibly not in the advancements: the advancement progress was revoked or never
            // saved (the world was played before the advancement existed, /advancement revoke). The record alone made the
            // achievement show up only at the next login, when the login handler re-awards it. Awarding is idempotent.
            if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp
                    && org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.recordedOnly(sp, achievement)) {
                org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.award(sp, achievement);
            }
            return;
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.record(mcc$player(), achievement.statId);
        if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) {
            // the generated advancement announces it (vanilla toast and chat line), for one of the game's own achievements the game's advancement.
            // Only an achievement without an advancement keeps 1.7.10's line, in chat.
            if (!(org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.isVanilla(achievement)
                    ? org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.awardStep(sp, achievement.statId)
                    : org.kylebeep.legacyconnector.v1_7_10.bridge.Achievements1710.award(sp, achievement))) {
                sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("Achievement get! " + achievement.getStatName().getFormattedText()));
            }
        }
    }

    /** Forge's per-side default, what {@link #eyeHeight} starts from: 0.12 above the own client player's posY, 1.62 on the server, 1.82 for other players. */
    public float getDefaultEyeHeight() {
        return 0.12F;
    }

    @Override
    protected String func_146067_o(int damage) {
        return damage > 4 ? "game.player.hurt.fall.big" : "game.player.hurt.fall.small";
    }

    @Override
    protected String getHurtSound() {
        return "game.player.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "game.player.die";
    }

    /** Whether the player turned their cape off in the skin customisation options. */
    public boolean getHideCape() {
        return getHideCape(1);
    }

    /** Bit {@code bit} of 1.7.10's hidden-parts byte; only bit 1 (the cape) existed, read from the modern model-part settings. */
    protected boolean getHideCape(int bit) {
        return bit == 1 && mcc$entity != null && !mcc$player().isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.CAPE);
    }

    /** Players wait 80 ticks in a portal before travelling, or none when they cannot take damage (creative). */
    @Override
    public int getMaxInPortalTime() {
        return PlayerCapabilities.mcc$get$disableDamage(capabilities) ? 0 : 80;
    }

    /** The spawn point of that dimension alone; null takes it away. */
    public void setSpawnChunk(ChunkCoordinates coordinates, boolean forced, int dimension) {
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        var level = org.kylebeep.legacyconnector.v1_7_10.bridge.DimensionBridge.level(sp.server, dimension);
        if (level != null) org.kylebeep.legacyconnector.core.SpawnPoints.set(sp, level.dimension(), coordinates == null ? null : new BlockPos(coordinates.posX, coordinates.posY, coordinates.posZ), forced);
    }

    public void mcc$addStat(String name) {
    }

    public void sendPlayerAbilities() {
        mcc$player().onUpdateAbilities();
    }

    /** Whether the player may break this block: always, except in adventure mode without the right tool (1.7.10's rule by material and tool). */
    public boolean isCurrentToolAdventureModeExempt(int x, int y, int z) {
        if (mcc$player().getAbilities().mayBuild) return true;
        Block block = mcc$get$worldObj(this).getBlock(x, y, z);
        if (block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) return false;
        if (block.getMaterial().isAdventureModeExempt()) return true;
        ItemStack held = getCurrentEquippedItem();
        return held != null && (held.canItemHarvestBlock(block) || held.getStrVsBlock(block) > 1.0F);
    }

    /** Players use a portal again after 10 ticks. */
    @Override
    public int getPortalCooldown() {
        return 10;
    }

    /** Phantom field: ticks asleep, the modern sleep counter (mods reset it to keep a player asleep or raise it to pass the night). */
    @Deprecated
    protected int sleepTimer;

    public static int mcc$get$sleepTimer(EntityPlayer p) {
        return p.getSleepTimer();
    }

    public static void mcc$set$sleepTimer(EntityPlayer p, int v) {
        org.kylebeep.legacyconnector.core.InPlaceSleep.setTimer(p.mcc$player(), v);
    }

    /** Changes the player's game mode (server players; the client follows). */
    public void setGameType(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings.GameType type) {
        if (type == null || !(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        var mode = net.minecraft.world.level.GameType.byId(type.getID());
        if (type.getID() >= 0) sp.setGameMode(mode);
    }

    // ------------------------------------------------------------------ fishing

    /** Phantom: the player's fishing hook (a mod's legacy hook, or the vanilla hook the player cast), redirected to the accessors. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook fishEntity;
    private legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook mcc$fishEntity;

    public static legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook mcc$get$fishEntity(EntityPlayer p) {
        if (p.mcc$fishEntity != null) return p.mcc$fishEntity;
        var hook = p.mcc$entity instanceof Player player ? player.fishing : null;
        return hook != null && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(hook) instanceof legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook h
                ? h : null;
    }

    public static void mcc$set$fishEntity(EntityPlayer p, legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook hook) {
        p.mcc$fishEntity = hook;
    }

    // ------------------------------------------------------------------ sleeping and respawning

    /** Tries to sleep in the bed at the position (the modern checks: dimension, time, distance, monsters nearby). */
    public EnumStatus sleepInBedAt(int x, int y, int z) {
        var pos = new BlockPos(x, y, z);
        if (!(mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp)) {
            mcc$player().startSleeping(pos);
            return EnumStatus.OK;
        }
        var result = org.kylebeep.legacyconnector.core.HostedBeds.asked(() -> sp.startSleepInBed(pos));
        if (result.right().isPresent()) return EnumStatus.OK;
        return switch (result.left().get()) {
            case NOT_POSSIBLE_HERE -> EnumStatus.NOT_POSSIBLE_HERE;
            case NOT_POSSIBLE_NOW -> EnumStatus.NOT_POSSIBLE_NOW;
            case TOO_FAR_AWAY -> EnumStatus.TOO_FAR_AWAY;
            case NOT_SAFE -> EnumStatus.NOT_SAFE;
            default -> EnumStatus.OTHER_PROBLEM;
        };
    }

    /**
     * Gets out of bed. {@code immediately}: no wake-up delay; {@code updateWorld}: the level re-checks whether everyone sleeps;
     * {@code setSpawn}: a mod's bed becomes the spawn point (the modern game set its own beds when the player lay down).
     */
    public void wakeUpPlayer(boolean immediately, boolean updateWorld, boolean setSpawn) {
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.WAKE)) {
            if (mcc$player().isSleeping()) {
                org.kylebeep.legacyconnector.core.HostedBeds.waking(setSpawn, () -> mcc$player().stopSleepInBed(immediately, updateWorld));
            }
        }
    }

    /** Forge: the spawn point in the current dimension. */
    public void setSpawnChunk(ChunkCoordinates coordinates, boolean forced) {
        if (mcc$entity == null) return;
        setSpawnChunk(coordinates, forced, mcc$get$dimension(this));
    }

    /**
     * Where a player whose spawn point is {@code coordinates} respawns: beside the bed there, at the point itself when it is forced
     * and free (two blocks of non-solid, non-liquid space), or null.
     */
    public static ChunkCoordinates verifyRespawnCoordinates(World world, ChunkCoordinates coordinates, boolean forced) {
        if (world == null || coordinates == null) return null;
        var level = world.mcc$liveLevel(); // nobody comes back to life in a chunk that is being generated
        if (level == null) return null;
        var pos = new BlockPos(coordinates.posX, coordinates.posY, coordinates.posZ);
        var state = level.getBlockState(pos);
        if (state.isBed(level, pos, null)) {
            var spot = state.getRespawnPosition(net.minecraft.world.entity.EntityType.PLAYER, level, pos, 0.0F);
            if (spot.isEmpty()) return null;
            var v = spot.get().position();
            return new ChunkCoordinates((int) Math.floor(v.x), (int) Math.floor(v.y), (int) Math.floor(v.z));
        }
        var above = level.getBlockState(pos.above());
        boolean free = !state.isSolid() && !state.liquid() && !above.isSolid() && !above.liquid();
        return forced && free ? coordinates : null;
    }

    /** Copies what a respawned (or returning) player keeps from its previous entity (all of it when {@code keepEverything}). */
    public void clonePlayer(EntityPlayer old, boolean keepEverything) {
        if (old != null && mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp && old.mcc$player() instanceof net.minecraft.server.level.ServerPlayer o && sp != o) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(sp, org.kylebeep.legacyconnector.core.swap.SwapSlot.CLONE)) {
                sp.restoreFrom(o, keepEverything);
            }
        }
    }

    /** The UUID of a profile: its own, or the offline-mode UUID derived from the name. */
    public static java.util.UUID getUUID(GameProfile profile) {
        java.util.UUID id = profile.getId();
        return id != null ? id : net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(profile.getName());
    }

    // ------------------------------------------------------------------ interaction

    /** How much of the body armour covers (worn pieces / 4); mobs see a well-armoured invisible player more easily. */
    public float getArmorVisibility() {
        return mcc$player().getArmorCoverPercentage();
    }

    /** Right-clicks an entity with the held item (the entity's own interaction first, then the item's). */
    public boolean interactWith(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (entity == null || entity.mcc$target() == null) return false;
        return org.kylebeep.legacyconnector.core.PlayerCalls.Asked.clicking(entity.mcc$target(),
                () -> mcc$player().interactOn(entity.mcc$target(), net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction());
    }

    /** Attacks an entity with the held item (criticals, sweeping, knockback and enchantments included); a fake player's hit always has its full strength. */
    public void attackTargetEntityWithCurrentItem(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        if (target != null && target.mcc$target() != null) org.kylebeep.legacyconnector.core.FakePlayerAttacks.attack(mcc$player(), target.mcc$target());
    }

    /** Opens the trading screen of a merchant (a villager or a mod's trader). */
    public void displayGUIMerchant(legacyconnector.v1_7_10.net.minecraft.entity.IMerchant merchant, String name) {
        org.kylebeep.legacyconnector.core.PlayerCalls.Asked.own(mcc$player(), org.kylebeep.legacyconnector.core.PlayerCalls.Asked.WINDOW, () -> {
            org.kylebeep.legacyconnector.v1_7_10.bridge.MerchantBridge.open(this, merchant, name);
            return null;
        });
    }

    /** Client: the command block editor; the base player has no screen to show (the client player's own class opens it). */
    public void func_146095_a(legacyconnector.v1_7_10.net.minecraft.command.server.CommandBlockLogic logic) {
    }

    private legacyconnector.v1_7_10.net.minecraft.inventory.InventoryEnderChest mcc$enderChest;

    /** The player's ender chest contents (shared with vanilla ender chests). */
    public legacyconnector.v1_7_10.net.minecraft.inventory.InventoryEnderChest getInventoryEnderChest() {
        if (mcc$enderChest == null) mcc$enderChest = new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryEnderChest(mcc$player().getEnderChestInventory());
        return mcc$enderChest;
    }

    @Override
    public boolean isPushedByWater() {
        return !mcc$player().getAbilities().flying;
    }

    @Override
    protected boolean isPlayer() {
        return true;
    }

    /** What a dying player leaves behind: seven points a level, at most a hundred. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        if (mcc$world().getGameRules().getGameRuleBooleanValue("keepInventory")) return 0;
        return Math.min(mcc$get$experienceLevel(this) * 7, 100);
    }

    /** Players are offset half a block down when they ride (their legacy {@code yOffset} minus 0.5). */
    @Override
    public double getYOffset() {
        return mcc$posYShift - 0.5D;
    }

    @Override
    public void addToPlayerScore(legacyconnector.v1_7_10.net.minecraft.entity.Entity killed, int score) {
        // the game's own award: the score, the kill statistics and the scoreboard's kill criteria
        if (killed != null && killed.mcc$entity != null && mcc$player() instanceof net.minecraft.server.level.ServerPlayer player) {
            player.awardKillScore(killed.mcc$entity, score, player.damageSources().playerAttack(player));
        } else {
            addScore(score);
        }
    }

    @Override
    public boolean canCommandSenderUseCommand(int level, String command) {
        return mcc$player().hasPermissions(level);
    }

    @Override
    public ChunkCoordinates getPlayerCoordinates() {
        BlockPos p = mcc$player().blockPosition();
        // 1.7.10's server player answered half a block up (standing on a slab, it is in the block above)
        int y = mcc$player().level().isClientSide() ? p.getY() : net.minecraft.util.Mth.floor(mcc$player().getY() + 0.5D);
        return new ChunkCoordinates(p.getX(), y, p.getZ());
    }

    /** The particles of an enchanted hit around the target. */
    public void onEnchantmentCritical(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        if (mcc$entity != null && target != null && target.mcc$entity != null) mcc$player().magicCrit(target.mcc$entity);
    }

    /** The player's spawn point in that dimension, or null. */
    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getBedLocation(int dimension) {
        var point = mcc$spawnPoint(dimension);
        return point == null ? null : new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(point.pos().getX(), point.pos().getY(), point.pos().getZ());
    }

    private org.kylebeep.legacyconnector.core.SpawnPoints.Point mcc$spawnPoint(int dimension) {
        return mcc$entity instanceof net.minecraft.server.level.ServerPlayer sp
                ? org.kylebeep.legacyconnector.core.SpawnPoints.of(sp, dimension, legacyconnector.v1_7_10.net.minecraft.world.WorldProvider::dimensionId) : null;
    }

    /** The particles of a critical hit around the target. */
    public void onCriticalHit(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        if (mcc$entity != null && target != null && target.mcc$entity != null) mcc$player().crit(target.mcc$entity);
    }

    /** Drops a stack from the player (the legacy dropPlayerItem): thrown forward, or scattered when {@code scatter}. */
    public legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem func_146097_a(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, boolean scatter, boolean setThrower) {
        if (stack == null) return null;
        var modern = stack.mcc$modern();
        if (modern.isEmpty()) return null;
        var dropped = mcc$player().drop(modern, scatter, setThrower);
        if (dropped != null && !setThrower) mcc$countDrop();
        return dropped == null ? null : (legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(dropped);
    }

    /** Up to 1.7.10 every drop counted in the "items dropped" statistic; the game today counts only one that names its thrower. */
    public final void mcc$countDrop() {
        mcc$player().awardStat(net.minecraft.stats.Stats.DROP);
    }

    /** 1.7.10: a player walks with its movement speed attribute (sprinting and potions included). */
    @Override
    public float getAIMoveSpeed() {
        return mcc$entity instanceof net.minecraft.world.entity.LivingEntity l
                ? (float) l.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) : 0.1F;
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

    // Members125 batch 1

    private float mcc$local_portalTime;
    private float mcc$local_lastPortalTime;

    /** Phantom field {@code dimension} of 1.2.5's player (1.3 moved it to Entity). */
    public static int mcc$get$mcc125$dimension(EntityPlayer p) {
        return legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$dimension(p);
    }

    public static void mcc$set$mcc125$dimension(EntityPlayer p, int v) {
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$dimension(p, v);
    }

    /** By name: an {@code instanceof} on the client class would load it, which a dedicated server refuses. */
    private static boolean isLocalPlayer(Object o) {
        for (Class<?> c = o == null ? null : o.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals("net.minecraft.client.player.LocalPlayer")) return true;
        }
        return false;
    }

    /** Client-only access, loaded only once a local player was recognised. */
    private static final class LocalPortal {
        static float get(Object p, boolean last) {
            var l = (net.minecraft.client.player.LocalPlayer) p;
            return last ? l.oSpinningEffectIntensity : l.spinningEffectIntensity;
        }

        static void set(Object p, boolean last, float v) {
            var l = (net.minecraft.client.player.LocalPlayer) p;
            if (last) l.oSpinningEffectIntensity = v; else l.spinningEffectIntensity = v;
        }
    }

    /** Phantom field {@code portalTime} (1.3: {@code timeInPortal}): how far the nether portal overlay has faded in, 0 to 1. */
    public static float mcc$get$mcc125$portalTime(EntityPlayer p) {
        return isLocalPlayer(p.mcc$player()) ? LocalPortal.get(p.mcc$player(), false) : p.mcc$local_portalTime;
    }

    public static void mcc$set$mcc125$portalTime(EntityPlayer p, float v) {
        if (isLocalPlayer(p.mcc$player())) LocalPortal.set(p.mcc$player(), false, v);
        else p.mcc$local_portalTime = v;
    }

    /** Phantom field {@code lastPortalTime} (1.3: {@code prevTimeInPortal}): the value of {@code portalTime} one tick ago. */
    public static float mcc$get$mcc125$lastPortalTime(EntityPlayer p) {
        return isLocalPlayer(p.mcc$player()) ? LocalPortal.get(p.mcc$player(), true) : p.mcc$local_lastPortalTime;
    }

    public static void mcc$set$mcc125$lastPortalTime(EntityPlayer p, float v) {
        if (isLocalPlayer(p.mcc$player())) LocalPortal.set(p.mcc$player(), true, v);
        else p.mcc$local_lastPortalTime = v;
    }

    /** Phantom field: the bed the player sleeps in. */
    @Deprecated
    public ChunkCoordinates playerLocation;

    public static ChunkCoordinates mcc$get$playerLocation(EntityPlayer e) {
        var bed = e.mcc$entity instanceof Player m ? m.getSleepingPos().orElse(null) : null;
        return bed == null ? e.mcc$bed : new ChunkCoordinates(bed.getX(), bed.getY(), bed.getZ());
    }

    /** The place a mod wrote as the bed of a player that is awake. */
    private ChunkCoordinates mcc$bed;

    /** Moves the bed a sleeping player lies in. */
    public static void mcc$set$playerLocation(EntityPlayer e, ChunkCoordinates v) {
        e.mcc$bed = v;
        if (v != null && e.mcc$entity instanceof Player m && m.isSleeping()) m.setSleepingPos(new BlockPos(v.posX, v.posY, v.posZ));
    }

    /** Phantom field: 1.2.5's name of what {@link #getFoodStats} returns. */
    @Deprecated
    public FoodStats foodStats;

    public static FoodStats mcc$get$foodStats(EntityPlayer e) {
        return e.getFoodStats();
    }

    public static void mcc$set$foodStats(EntityPlayer e, FoodStats v) {
        // the food stays the game's
    }

    /** Phantom field: in bed. */
    @Deprecated
    public boolean sleeping;

    public static boolean mcc$get$sleeping(EntityPlayer e) {
        return e.mcc$entity instanceof Player m && m.isSleeping();
    }

    /** A mod puts the player to sleep where it stands, or wakes it by the flag alone. Without a bed there the game wakes it again on its next tick, as 1.7.10 did. */
    public static void mcc$set$sleeping(EntityPlayer e, boolean v) {
        if (!(e.mcc$entity instanceof Player m)) return;
        var bed = mcc$get$playerLocation(e);
        org.kylebeep.legacyconnector.core.InPlaceSleep.set(m, v);
        if (!v) e.mcc$bed = bed;
    }

    public static int mcc$get$xpCooldown(EntityPlayer p) {
        return p.mcc$player().takeXpDelay;
    }

    public static void mcc$set$xpCooldown(EntityPlayer p, int v) {
        p.mcc$player().takeXpDelay = v;
    }

    /** Phantom field {@code portalCooldown} (1.3: {@code timeUntilPortal}): ticks before the player may use a portal again. */
    public static int mcc$get$mcc125$portalCooldown(EntityPlayer p) {
        return legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$timeUntilPortal(p);
    }

    public static void mcc$set$mcc125$portalCooldown(EntityPlayer p, int v) {
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$timeUntilPortal(p, v);
    }

    /** 1.3.2 {@code EntityPlayer.dropItem()} (Feather name; MCP {@code dropOneItem}): throws one item of the held stack, with the toss event, and returns the dropped item entity. */
    public legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem mcc125$dropItem() {
        return dropOneItem(false);
    }

    /** The same method of 1.2.5, which had no toss event (the loader's Pre13Drops): the item may still refuse. */
    public legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem mcc125$dropHeld() {
        var inventory = mcc$player().getInventory();
        var held = inventory.getSelected();
        if (held.isEmpty() || !held.onDroppedByPlayer(mcc$player())) return null;
        return func_146097_a(ItemStack.mcc$wrap(inventory.removeFromSelected(false)), false, false);
    }

    /** 1.2.5 {@code EntityPlayer.pickUp(entity, count)}: plays the animation of {@code entity} flying into the player (1.3: {@code onItemPickup}). */
    public void mcc125$pickUp(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int count) {
        onItemPickup(entity, count);
    }

    /** 1.2.5 players were living entities with the mob look helper: turns the player's view towards {@code target}, at most the given degrees per call. */
    public void faceEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity target, float maxYawChange, float maxPitchChange) {
        double dx = target.mcc$x() - mcc$x();
        double dz = target.mcc$z() - mcc$z();
        double dy = target instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase l
                ? l.mcc$y() + l.getEyeHeight() - (mcc$y() + getEyeHeight())
                : target.mcc$y() - (mcc$y() + getEyeHeight());
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
        float pitch = (float) -(Math.atan2(dy, dist) * 180.0 / Math.PI);
        mcc$set$rotationPitch(this, mcc$stepAngle(mcc$get$rotationPitch(this), pitch, maxPitchChange));
        mcc$set$rotationYaw(this, mcc$stepAngle(mcc$get$rotationYaw(this), yaw, maxYawChange));
    }

    private static float mcc$stepAngle(float current, float target, float max) {
        float d = net.minecraft.util.Mth.wrapDegrees(target - current);
        if (d > max) d = max;
        if (d < -max) d = -max;
        return current + d;
    }

    // Members125 batch 2

    /** 1.2.5 {@code addMovementStat(dx, dy, dz)}: counts the distance walked, swum, climbed or flown into the statistics and adds the movement's exhaustion. */
    public void addMovementStat(double dx, double dy, double dz) {
        var p = mcc$player();
        if (p == null) return;
        // the statistics and exhaustion of vanilla 1.2.5: cm of horizontal travel by kind, exhaustion per metre
        int cm = Math.round((float) Math.sqrt(dx * dx + dz * dz) * 100.0F);
        if (p.isInWater()) {
            if (cm > 0) {
                p.awardStat(net.minecraft.stats.Stats.SWIM_ONE_CM, cm);
                p.causeFoodExhaustion(0.015F * cm * 0.01F);
            }
        } else if (p.onGround()) {
            if (cm > 0) {
                p.awardStat(p.isSprinting() ? net.minecraft.stats.Stats.SPRINT_ONE_CM : net.minecraft.stats.Stats.WALK_ONE_CM, cm);
                p.causeFoodExhaustion((p.isSprinting() ? 0.1F : 0.01F) * cm * 0.01F);
            }
        } else if (dy > 0.0D && cm > 0) {
            p.awardStat(net.minecraft.stats.Stats.CLIMB_ONE_CM, (int) Math.round(dy * 100.0D));
        } else if (cm > 25) {
            p.awardStat(net.minecraft.stats.Stats.FLY_ONE_CM, cm);
        }
    }

    // Members125 batch 3

    /** 1.2.5 {@code EntityPlayer.resetHeight()}: back to the standing height (mods that shrank the player to crawl restore it). */
    public void resetHeight() {
        if (mcc$player() != null) mcc$player().refreshDimensions();
    }

    /** 1.0 and 1.1 {@code dropPlayerItem}, which returned nothing and had no toss event. */
    public void mcc125$dropItem(ItemStack stack) {
        func_146097_a(stack, false, false);
    }

    /** 1.0 and 1.1 {@code dropPlayerItemWithRandomChoice}, which returned nothing and had no toss event. */
    public void mcc125$dropItem(ItemStack stack, boolean randomly) {
        func_146097_a(stack, randomly, false);
    }

    /** 1.7.10's player keys, for a mod that saves a player itself; the layer's own save leaves them to the modern player. */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        // coremod place at the head; the data a modern player writes pass it in the game's own method (PlayerDataHook1710Mixin)
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.PLAYER_WRITE.listed() && (mcc$player() == null || !mcc$ownTag(tag))) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.playerData(this, tag, true);
        super.writeEntityToNBT(tag);
        if (mcc$player() == null || mcc$ownTag(tag)) return;
        var inv = inventory;
        tag.setTag("Inventory", inv.writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList()));
        tag.setInteger("SelectedItemSlot", InventoryPlayer.mcc$get$currentItem(inv));
        tag.setBoolean("Sleeping", mcc$get$sleeping(this));
        tag.setShort("SleepTimer", (short) mcc$get$sleepTimer(this));
        tag.setFloat("XpP", mcc$get$experience(this));
        tag.setInteger("XpLevel", mcc$get$experienceLevel(this));
        tag.setInteger("XpTotal", mcc$get$experienceTotal(this));
        tag.setInteger("Score", getScore());
        if (getBedLocation(0) != null) {
            var home = getBedLocation(0);
            tag.setInteger("SpawnX", home.posX);
            tag.setInteger("SpawnY", home.posY);
            tag.setInteger("SpawnZ", home.posZ);
            tag.setBoolean("SpawnForced", isSpawnForced(0));
        }
        var spawns = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        for (int away : mcc$spawnDimensions()) {
            var home = getBedLocation(away);
            var spawn = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
            spawn.setInteger("Dim", away);
            spawn.setInteger("SpawnX", home.posX);
            spawn.setInteger("SpawnY", home.posY);
            spawn.setInteger("SpawnZ", home.posZ);
            spawn.setBoolean("SpawnForced", isSpawnForced(away));
            spawns.appendTag(spawn);
        }
        tag.setTag("Spawns", spawns);
        getFoodStats().writeNBT(tag);
        capabilities.writeCapabilitiesToNBT(tag);
        tag.setTag("EnderItems", getInventoryEnderChest().saveInventoryToNBT());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.PLAYER_READ.listed() && (mcc$player() == null || !mcc$ownTag(tag))) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.playerData(this, tag, false);
        super.readEntityFromNBT(tag);
        if (mcc$player() == null || mcc$ownTag(tag)) return;
        var inv = inventory;
        inv.readFromNBT(tag.getTagList("Inventory", 10));
        InventoryPlayer.mcc$set$currentItem(inv, tag.getInteger("SelectedItemSlot"));
        mcc$set$experience(this, tag.getFloat("XpP"));
        mcc$set$experienceLevel(this, tag.getInteger("XpLevel"));
        mcc$set$experienceTotal(this, tag.getInteger("XpTotal"));
        setScore(tag.getInteger("Score"));
        if (tag.getBoolean("Sleeping")) wakeUpPlayer(true, true, false); // whoever was asleep wakes, there as here
        var spawns = tag.getTagList("Spawns", 10);
        for (int i = 0; i < spawns.tagCount(); i++) {
            var spawn = spawns.getCompoundTagAt(i);
            setSpawnChunk(new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(spawn.getInteger("SpawnX"), spawn.getInteger("SpawnY"), spawn.getInteger("SpawnZ")), spawn.getBoolean("SpawnForced"), spawn.getInteger("Dim"));
        }
        if (tag.hasKey("SpawnX", 99) && tag.hasKey("SpawnY", 99) && tag.hasKey("SpawnZ", 99)) {
            setSpawnChunk(new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(tag.getInteger("SpawnX"), tag.getInteger("SpawnY"), tag.getInteger("SpawnZ")), tag.getBoolean("SpawnForced"), 0);
        }
        getFoodStats().readNBT(tag);
        capabilities.readCapabilitiesFromNBT(tag);
        if (tag.hasKey("EnderItems", 9)) getInventoryEnderChest().loadInventoryFromNBT(tag.getTagList("EnderItems", 10));
    }

    /** The dimensions other than the overworld the player has a spawn point in. */
    private java.util.Set<Integer> mcc$spawnDimensions() {
        var out = new java.util.TreeSet<Integer>();
        if (mcc$player() instanceof net.minecraft.server.level.ServerPlayer sp) {
            for (var key : org.kylebeep.legacyconnector.core.SpawnPoints.dimensions(sp)) out.add(legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.dimensionId(key));
        }
        out.remove(0);
        out.removeIf(away -> getBedLocation(away) == null);
        return out;
    }

    /** The worn armour takes its share of a hit (mods that work out their own damage call it). */
    @Override
    protected void damageArmor(float damage) {
        inventory.damageArmor(damage);
    }

    /** How far a sleeping player's model moves along the bed, from the pillow to the feet; 0 awake. */
    private static float mcc$bedOffset(EntityPlayer e, boolean alongX) {
        var m = e.mcc$entity instanceof Player p && p.isSleeping() ? p.getBedOrientation() : null;
        return m == null ? 0.0F : -1.8F * (alongX ? m.getStepX() : m.getStepZ());
    }

    private float mcc$local_field_71079_bU;

    /** Phantom: where a sleeping player is drawn, seen from the bed's pillow (no name in MCP). */
    @Deprecated
    public float field_71079_bU;

    public static float mcc$get$field_71079_bU(EntityPlayer e) {
        float bed = mcc$bedOffset(e, true);
        return bed != 0.0F ? bed : e.mcc$local_field_71079_bU;
    }

    public static void mcc$set$field_71079_bU(EntityPlayer e, float v) {
        e.mcc$local_field_71079_bU = v;
    }

    private float mcc$local_field_71089_bV;

    /** Phantom: where a sleeping player is drawn, seen from the bed's pillow (no name in MCP). */
    @Deprecated
    public float field_71089_bV;

    public static float mcc$get$field_71089_bV(EntityPlayer e) {
        float bed = mcc$bedOffset(e, false);
        return bed != 0.0F ? bed : e.mcc$local_field_71089_bV;
    }

    public static void mcc$set$field_71089_bV(EntityPlayer e, float v) {
        e.mcc$local_field_71089_bV = v;
    }

    /** Phantom: {@link #getItemInUse}. */
    @Deprecated
    public ItemStack itemInUse;

    public static ItemStack mcc$get$itemInUse(EntityPlayer e) {
        var m = e.mcc$player();
        return m != null && org.kylebeep.legacyconnector.client.ItemUseFrame.using(m) ? ItemStack.mcc$wrap(m.getUseItem()) : null;
    }
}
