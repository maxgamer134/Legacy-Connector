package legacyconnector.v1_12_2.net.minecraftforge.event;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.neoforged.neoforge.event.EventHooks;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * The hooks mods call to let other mods react to what their own blocks, items and entities do. Each fires the modern event the
 * game fires for the same thing (so modern mods, and legacy handlers through the layer's event bridges, see it) and returns
 * its answer.
 */
public class ForgeEventFactory {
    private ForgeEventFactory() {}

    /** Forge: a portal is about to be lit; true when a handler cancelled it. */
    public static boolean onTrySpawnPortal(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.block.BlockPortal.Size size) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.PortalSpawnEvent(world, pos, world.getBlockState(pos), size));
    }

    /** Forge: posts AttachCapabilitiesEvent for a world and wraps what handlers attached (null when none attached anything and there is no parent). */
    public static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(World world,
            legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider parent) {
        return mcc$gather(new AttachCapabilitiesEvent.World(world), parent);
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider parent) {
        return mcc$gather(new AttachCapabilitiesEvent.Item(stack.getItem(), stack), parent);
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        return mcc$gather(new AttachCapabilitiesEvent.Entity(entity), null);
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(legacyconnector.v1_12_2.net.minecraft.village.Village village) {
        return mcc$gather(new AttachCapabilitiesEvent<>(legacyconnector.v1_12_2.net.minecraft.village.Village.class, village), null);
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk) {
        return mcc$gather(new AttachCapabilitiesEvent<>(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.class, chunk), null);
    }

    private static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher mcc$gather(AttachCapabilitiesEvent<?> event,
            legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider parent) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getCapabilities().isEmpty() && parent == null ? null
                : new legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher(event.getCapabilities(), parent);
    }

    /** 1.8, for a tile entity: what handlers attach to it, null when nothing. */
    public static legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity tile) {
        return mcc$gather(new AttachCapabilitiesEvent.TileEntity(tile), null);
    }

    /** 1.8, without the clicked point. */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent onPlayerInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent.Action action, World world,
            BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing face) {
        return onPlayerInteract(player, action, world, pos, face, null);
    }

    /**
     * 1.8: asks the other mods about a click. A click on a block is the modern event of that kind (its handlers and the legacy ones both answer), a click
     * at nothing the one for using the held item.
     */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent onPlayerInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent.Action action, World world,
            BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing face, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d localPos) {
        if (action == legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            var event = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onRightClickBlock(player, EnumHand.MAIN_HAND, pos, face, localPos);
            // the original denied it before the handlers ran: what one of them chose stays
            if (face == null && event.getUseBlock() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT) event.setUseBlock(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
            return event;
        }
        if (action == legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
            var event = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onLeftClickBlock(player, pos, face, localPos);
            if (face == null && event.getUseBlock() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT) event.setUseBlock(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY);
            return event;
        }
        var p = player == null ? null : player.mcc$player();
        if (p == null) {
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent(player, action, pos, face, world, localPos);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
            return event;
        }
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, EnumHand.MAIN_HAND);
        var answer = net.neoforged.neoforge.common.CommonHooks.onItemRightClick(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        if (answer != null) {
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.mcc$of(answer));
        }
        return event;
    }

    private static net.minecraft.core.BlockPos pos(BlockPos p) {
        return new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ());
    }

    private static net.minecraft.world.level.block.state.BlockState state(IBlockState s) {
        var m = s == null ? null : StatesBridge1122.toModern(s);
        return m == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : m;
    }

    private static net.minecraft.world.entity.player.Player player(EntityPlayer p) {
        return p == null ? null : p.mcc$player();
    }

    /** Posts {@code HarvestDropsEvent}, whose handlers may change the list; the chance each drop is kept. */
    public static float fireBlockHarvesting(List<ItemStack> drops, World world, BlockPos pos, IBlockState state, int fortune, float dropChance,
            boolean silkTouch, EntityPlayer player) {
        // a block's own drop method, run for the list of its drops: the game posts the event over that list
        if (state != null && legacyconnector.v1_12_2.net.minecraft.block.Block.mcc$isListed(state.getBlock())) return dropChance;
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent(world, pos, state, fortune, dropChance, drops, player, silkTouch);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getDropChance();
    }

    /** Asks the handlers of {@code PlayerSleepInBedEvent} whether the player may sleep; null leaves it to the game. Called by code that lies a player down itself. */
    public static EntityPlayer.SleepResult onPlayerSleepInBed(EntityPlayer player, BlockPos pos) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerSleepInBedEvent(player, pos);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getResultStatus();
    }

    /** Whether an entity may change blocks (the mobGriefing rule, as other mods decide). */
    public static boolean getMobGriefingEvent(World world, Entity entity) {
        var level = world == null ? null : world.mcc$level();
        if (level == null) return true;
        return EventHooks.canEntityGrief(level, entity == null ? null : entity.mcc$modern());
    }

    public static int onArrowLoose(ItemStack stack, World world, EntityPlayer player, int charge, boolean hasAmmo) {
        var p = player(player);
        if (p == null || world == null) return charge;
        var bow = Stacks1122.toModern(stack);
        return org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.shooting(bow, stack, () -> EventHooks.onArrowLoose(bow, world.mcc$level(), p, charge, hasAmmo));
    }

    /** Null when nobody took over nocking the arrow, else the result to return from the bow's use. */
    public static ActionResult<ItemStack> onArrowNock(ItemStack item, World world, EntityPlayer player, EnumHand hand, boolean hasAmmo) {
        var p = player(player);
        if (p == null || world == null) return null;
        var result = EventHooks.onArrowNock(Stacks1122.toModern(item), world.mcc$level(), p, hand.mcc$modern(), hasAmmo);
        if (result == null) return null;
        return new ActionResult<>(EnumActionResult.mcc$of(result.getResult()), item);
    }

    public static void onPlayerDestroyItem(EntityPlayer player, ItemStack stack, EnumHand hand) {
        var p = player(player);
        if (p != null) EventHooks.onPlayerDestroyItem(p, Stacks1122.toModern(stack), hand == null ? null : hand.mcc$modern());
    }

    /** Whether an entity may break the block (withers, dragons and mods' mobs ask). */
    public static boolean onEntityDestroyBlock(EntityLivingBase entity, BlockPos pos, IBlockState state) {
        if (entity == null || !(entity.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity living)) return true;
        return EventHooks.onEntityDestroyBlock(living, pos(pos), state(state));
    }

    /** Posts the legacy event itself: a destroyed container item has no hand, and may have no player. */
    public static void mcc$postPlayerDestroyItem(EntityPlayer player, ItemStack stack) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDestroyItemEvent(player, stack, null));
    }

    /** True when the impact was canceled. */
    public static boolean onProjectileImpact(Entity entity, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ray) {
        if (entity == null || !(entity.mcc$modern() instanceof net.minecraft.world.entity.projectile.Projectile projectile) || ray == null) return false;
        return EventHooks.onProjectileImpact(projectile, ray.mcc$modern());
    }

    public static int getExperienceDrop(EntityLivingBase entity, EntityPlayer attackingPlayer, int originalExperience) {
        if (entity == null || !(entity.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity living)) return originalExperience;
        return EventHooks.getExperienceDrop(living, player(attackingPlayer), originalExperience);
    }

    /** -1 when bone meal use was canceled, 1 when another mod applied it, 0 to let the block grow as usual. */
    /** 1.11's form (1.12 added the hand). */
    public static int onApplyBonemeal(EntityPlayer player, World world, BlockPos pos, IBlockState state, ItemStack stack) {
        return onApplyBonemeal(player, world, pos, state, stack, null);
    }

    public static int onApplyBonemeal(EntityPlayer player, World world, BlockPos pos, IBlockState state, ItemStack stack, EnumHand hand) {
        if (world == null) return 0;
        var event = EventHooks.fireBonemealEvent(player(player), world.mcc$level(), pos(pos), state(state), Stacks1122.toModern(stack));
        if (event.isCanceled()) return -1;
        return event.isSuccessful() ? 1 : 0;
    }

    public static float getBreakSpeed(EntityPlayer player, IBlockState state, float original, BlockPos pos) {
        var p = player(player);
        return p == null ? original : EventHooks.getBreakSpeed(p, state(state), original, pos(pos));
    }

    public static int onItemUseTick(EntityLivingBase entity, ItemStack item, int duration) {
        if (entity == null || !(entity.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity living)) return duration;
        return EventHooks.onItemUseTick(living, Stacks1122.toModern(item), duration);
    }

    /** The state a fluid places when it flows into another (lava and water making stone, as mods change it). */
    public static IBlockState fireFluidPlaceBlockEvent(World world, BlockPos pos, BlockPos liquidPos, IBlockState state) {
        if (world == null) return state;
        var result = EventHooks.fireFluidPlaceBlockEvent(world.mcc$level(), pos(pos), pos(liquidPos), state(state));
        var legacy = StatesBridge1122.toLegacy(result);
        return legacy == null ? state : legacy;
    }

    /** Whether a mod wants the fluid to make a source block here (the fluid's own rule otherwise). */
    public static boolean canCreateFluidSource(World world, BlockPos pos, IBlockState state, boolean def) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.CreateFluidSourceEvent(world, pos, state);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        var result = event.getResult();
        return result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT ? def
                : result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
    }

    /**
     * Forge: a hoe (a mod's own hoe item) is used on a block. Posts {@code UseHoeEvent}: -1 when a handler cancelled it, 1 when a handler
     * tilled the block itself (result ALLOW; the hoe takes one damage), 0 when the hoe should till as usual.
     */
    public static int onHoeUse(ItemStack stack, EntityPlayer player, World worldIn, BlockPos pos) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.UseHoeEvent(player, stack, worldIn, pos);
        if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return -1;
        if (event.getResult() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW) {
            if (stack != null) stack.damageItem(1, player);
            return 1;
        }
        return 0;
    }

    // ---- area F: more hooks over the modern events

    private static net.minecraft.world.entity.LivingEntity living(Entity e) {
        return e != null && e.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
    }

    /** Fires the pickup check: -1 when a mod forbids the pickup, 1 when one forces it, 0 to pick up as usual. */
    public static int onItemPickup(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem entityItem, EntityPlayer player) {
        var p = player(player);
        if (p == null || entityItem == null) return 0;
        var modern = entityItem.mcc$modern();
        if (modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 || !(modern instanceof net.minecraft.world.entity.item.ItemEntity)) {
            // a mod's own item entity: the modern event passes hosts over (Pickups1122.ask), so the legacy listeners are asked here, after the modern ones
            var asked = modern instanceof net.minecraft.world.entity.item.ItemEntity own ? EventHooks.fireItemPickupPre(own, p).canPickup() : net.neoforged.neoforge.common.util.TriState.DEFAULT;
            if (asked.isFalse()) return -1;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.EntityItemPickupEvent(player, entityItem);
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return -1;
            return asked.isTrue() || event.getResult() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW ? 1 : 0;
        }
        var result = EventHooks.fireItemPickupPre((net.minecraft.world.entity.item.ItemEntity) modern, p).canPickup();
        return result == net.neoforged.neoforge.common.util.TriState.FALSE ? -1 : result == net.neoforged.neoforge.common.util.TriState.TRUE ? 1 : 0;
    }

    /** The extra ticks a mod gives an expiring item entity (a negative number lets it despawn). */
    public static int onItemExpire(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem entity, ItemStack item) {
        if (entity == null) return -1;
        var modern = entity.mcc$modern() instanceof net.minecraft.world.entity.item.ItemEntity i ? i : null;
        if (modern == null || entity.mcc$hosted()) {
            int life = item == null || item.isEmpty() ? 6000 : item.getItem().getEntityLifespan(item, entity.getEntityWorld());
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.item.ItemExpireEvent(entity, life);
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return event.getExtraLife();
            // modern listeners add ticks to an item's life; none added is "despawn" there
            int extra = modern == null ? 0 : EventHooks.onItemExpire(modern);
            return extra > 0 ? extra : -1;
        }
        int extra = EventHooks.onItemExpire(modern); // posts this version's event too
        return extra > 0 ? extra : -1;
    }

    /** True when a mod stops the taming. */
    public static boolean onAnimalTame(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal animal, EntityPlayer tamer) {
        var p = player(tamer);
        if (p == null || animal == null || !(animal.mcc$modern() instanceof net.minecraft.world.entity.animal.Animal modern)) return false;
        return EventHooks.onAnimalTame(modern, p);
    }

    public static ItemStack onItemUseFinish(EntityLivingBase entity, ItemStack item, int duration, ItemStack result) {
        var l = living(entity);
        if (l == null) return result;
        return Stacks1122.fromModern(EventHooks.onItemUseFinish(l, Stacks1122.toModern(item), duration, Stacks1122.toModern(result)));
    }

    /** True when a mod canceled stopping the use. */
    public static boolean onUseItemStop(EntityLivingBase entity, ItemStack item, int duration) {
        var l = living(entity);
        return l != null && EventHooks.onUseItemStop(l, Stacks1122.toModern(item), duration);
    }

    /** Whether the player can harvest the state (the harvest check event, after the block's own rule). */
    public static boolean doPlayerHarvestCheck(EntityPlayer player, IBlockState state, boolean success) {
        var p = player(player);
        if (p == null || state == null) return success;
        var event = new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(p, state(state), p.level(), p.blockPosition(), success);
        return org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.mcc$harvestAsked(event);
    }

    /** The burn time the item and the mods give the stack (-1: the game's own). */
    public static int getItemBurnTime(ItemStack itemStack) {
        if (itemStack == null || itemStack.isEmpty()) return 0;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Fuel1122.answer(itemStack, itemStack.getItem().getItemBurnTime(itemStack));
    }

    /** True when a mod stops the lightning bolt hitting the entity. */
    public static boolean onEntityStruckByLightning(Entity entity, legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
        if (entity == null || entity.mcc$modern() == null || bolt == null) return false;
        if (!(bolt.mcc$modern() instanceof net.minecraft.world.entity.LightningBolt modern)) { // a mod's own kind of bolt: the game has no event for it
            return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityStruckByLightningEvent(entity, bolt));
        }
        return EventHooks.onEntityStruckByLightning(entity.mcc$modern(), modern);
    }

    /** The neighbour notification event for a block change; returns the legacy event (canceled when a mod canceled the modern one). */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.NeighborNotifyEvent onNeighborNotify(World world, BlockPos pos,
            IBlockState state, java.util.EnumSet<legacyconnector.v1_12_2.net.minecraft.util.EnumFacing> notifiedSides, boolean forceRedstoneUpdate) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.NeighborNotifyEvent(world, pos, state, notifiedSides, forceRedstoneUpdate);
        var level = world == null ? null : world.mcc$level();
        if (level != null) {
            java.util.EnumSet<net.minecraft.core.Direction> sides = java.util.EnumSet.noneOf(net.minecraft.core.Direction.class);
            if (notifiedSides != null) for (var f : notifiedSides) sides.add(f.mcc$modern());
            if (EventHooks.onNeighborNotify(level, pos(pos), state(state), sides, forceRedstoneUpdate).isCanceled()) event.setCanceled(true);
        } else {
            // a world of the mod's own, which the game knows nothing of
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        }
        return event;
    }

    // ---- area F: placement and spawn events

    private static net.neoforged.neoforge.common.util.BlockSnapshot mcc$modernSnapshot(legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot snapshot) {
        if (snapshot == null) return null;
        var world = snapshot.getWorld();
        // EventHooks reads neighbouring blocks through the snapshot's level. Never give it the live level from a generation region.
        if (world == null || !(world.mcc$access() instanceof net.minecraft.world.level.Level level)) return null;
        if (snapshot.mcc$modern != null) return snapshot.mcc$modern;
        return net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), level, pos(snapshot.getPos()), snapshot.getFlag());
    }

    /** Posts a placement no modern event can stand for (no live level while a chunk generates) to the 1.12.2 handlers alone. */
    private static void mcc$postAlone(legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.EntityPlaceEvent event) {
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
    }

    /** 1.11.2's form without the hand (1.12 added it): the main hand, which 1.11 placed with. */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.PlaceEvent onPlayerBlockPlace(EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
        return onPlayerBlockPlace(player, blockSnapshot, direction, EnumHand.MAIN_HAND);
    }

    /** The placement event for a block a player placed (canceled when a mod canceled the placement). */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.PlaceEvent onPlayerBlockPlace(EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction,
            EnumHand hand) {
        var world = blockSnapshot.getWorld();
        var placedAgainst = world == null ? null : world.getBlockState(blockSnapshot.getPos().offset(direction.getOpposite()));
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.PlaceEvent(blockSnapshot, placedAgainst, player, hand);
        var modern = mcc$modernSnapshot(blockSnapshot);
        if (modern == null) mcc$postAlone(event);
        else if (EventHooks.onBlockPlace(player(player), modern, direction.mcc$modern())) event.setCanceled(true);
        return event;
    }

    /** The placement event of several blocks placed at once (beds, doors, mod multiblocks): canceled when a mod canceled it; the modern multi-place event is fired. */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.MultiPlaceEvent onPlayerMultiBlockPlace(EntityPlayer player,
            List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> blockSnapshots, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction,
            EnumHand hand) {
        var first = blockSnapshots.get(0);
        var world = first.getWorld();
        var placedAgainst = world == null ? null : world.getBlockState(first.getPos().offset(direction.getOpposite()));
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.MultiPlaceEvent(blockSnapshots, placedAgainst, player, hand);
        var modern = new java.util.ArrayList<net.neoforged.neoforge.common.util.BlockSnapshot>();
        for (var s : blockSnapshots) {
            var m = mcc$modernSnapshot(s);
            if (m != null) modern.add(m);
        }
        if (modern.size() != blockSnapshots.size()) mcc$postAlone(event);
        else if (EventHooks.onMultiBlockPlace(player(player), modern, direction.mcc$modern())) event.setCanceled(true);
        return event;
    }

    /** A loaded loot table goes through the LootTableLoadEvent: handlers edit or replace it, a canceled event leaves the empty table. */
    public static legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable loadLootTable(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name,
            legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable table, legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager manager) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent(name, table, manager);
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)
                ? legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable.EMPTY_LOOT_TABLE : event.getTable();
    }

    /** The placement event of a block placed by an entity (canceled when a mod canceled the placement; a modern placement event is fired). */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.EntityPlaceEvent onBlockPlace(Entity entity,
            legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
        var world = blockSnapshot.getWorld();
        var placedAgainst = world == null || direction == null ? null : world.getBlockState(blockSnapshot.getPos().offset(direction.getOpposite()));
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.EntityPlaceEvent(blockSnapshot, placedAgainst, entity);
        var modern = mcc$modernSnapshot(blockSnapshot);
        if (modern == null) {
            mcc$postAlone(event);
        } else if (EventHooks.onBlockPlace(entity == null ? null : entity.mcc$modern(), modern,
                direction == null ? net.minecraft.core.Direction.UP : direction.mcc$modern())) {
            event.setCanceled(true);
        }
        return event;
    }

    private static net.minecraft.world.entity.Mob mcc$mob(Object entity) {
        return entity instanceof Entity e && e.mcc$modern() instanceof net.minecraft.world.entity.Mob m ? m : null;
    }

    private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result mcc$positionCheck(Object entity, World world, boolean spawner) {
        var mob = mcc$mob(entity);
        var level = world == null ? null : world.mcc$access(); // the generation region while a mod generator populates a chunk (the real level would wait for it)
        if (mob == null || !(level instanceof net.minecraft.world.level.ServerLevelAccessor accessor)) {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT;
        }
        var event = new net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck(mob, accessor,
                spawner ? net.minecraft.world.entity.MobSpawnType.SPAWNER : net.minecraft.world.entity.MobSpawnType.NATURAL, null);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return switch (event.getResult()) {
            case SUCCEED -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
            case FAIL -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY;
            default -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT;
        };
    }

    /** Whether mods allow (ALLOW), forbid (DENY) or leave to the mob's own rules (DEFAULT) a spawn at the entity's position. */
    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result canEntitySpawn(
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z, boolean isSpawner) {
        return mcc$positionCheck(entity, world, isSpawner);
    }

    /** The older form without the spawner flag: a natural spawn. */
    @Deprecated
    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result canEntitySpawn(
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z) {
        return mcc$positionCheck(entity, world, false);
    }

    /**
     * The mobs that may spawn naturally here: mods' {@code WorldEvent.PotentialSpawns} listeners edit the list; null when one cancels
     * (nothing spawns).
     */
    public static List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry> getPotentialSpawns(
            legacyconnector.v1_12_2.net.minecraft.world.WorldServer world, legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType type, BlockPos pos,
            List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry> oldList) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.WorldEvent.PotentialSpawns(world, type, pos, oldList);
        if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return null;
        return event.getList();
    }

    public static boolean canEntitySpawnSpawner(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z) {
        var result = mcc$positionCheck(entity, world, true);
        if (result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT) {
            var mob = mcc$mob(entity);
            var level = world == null ? null : world.mcc$level();
            return mob == null || !(level instanceof net.minecraft.world.level.ServerLevelAccessor a)
                    || mob.checkSpawnRules(a, net.minecraft.world.entity.MobSpawnType.SPAWNER) && mob.checkSpawnObstruction(a);
        }
        return result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
    }

    /**
     * Fires the spawn finalization event: true when a mod took over (canceled it), and the caller then skips the mob's own
     * {@code onInitialSpawn}.
     */
    public static boolean doSpecialSpawn(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z) {
        var mob = mcc$mob(entity);
        var level = world == null ? null : world.mcc$level();
        if (mob == null || !(level instanceof net.minecraft.world.level.ServerLevelAccessor accessor)) return false;
        var event = new net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent(mob, accessor, x, y, z,
                mcc$difficulty(accessor, mob.blockPosition()), net.minecraft.world.entity.MobSpawnType.NATURAL, null, null);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    /** Whether mods force (ALLOW), forbid (DENY) or leave to the mob (DEFAULT) its despawning. */
    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result canEntityDespawn(
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity) {
        var mob = mcc$mob(entity);
        if (mob == null || !(mob.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT;
        }
        var event = net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.MobDespawnEvent(mob, level));
        return switch (event.getResult()) {
            case ALLOW -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
            case DENY -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY;
            default -> legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT;
        };
    }

    public static int getMaxSpawnPackSize(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity) {
        var mob = mcc$mob(entity);
        return mob == null ? 4 : EventHooks.getMaxSpawnClusterSize(mob);
    }

    // ---- area F: terrain, explosion, projectile, bucket, tooltip and sound hooks

    private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus mcc$bus() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
    }

    /** False when a mod replaced the chunk's biome blocks itself (DENY): the generator then skips its own surface pass. */
    public static boolean onReplaceBiomeBlocks(legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator gen, int x, int z,
            legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer primer, World world) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.ChunkGeneratorEvent.ReplaceBiomeBlocks(gen, x, z, primer, world);
        mcc$bus().post(event);
        return event.getResult() != legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY;
    }

    /** Lets handlers add and remove the collision boxes {@code outList} holds; true when none are left. */
    public static boolean gatherCollisionBoxes(World world, Entity entity, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB aabb,
            List<legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> outList) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.world.GetCollisionBoxesEvent(world, entity, aabb, outList));
        return outList.isEmpty();
    }

    /** The level an enchantment table shows for one of its rows, after handlers had their say. */
    public static int onEnchantmentLevelSet(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int enchantRow, int power, ItemStack itemStack,
            int level) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.enchanting.EnchantmentLevelSetEvent(world, pos, enchantRow, power, itemStack, level);
        mcc$bus().post(event);
        return event.getLevel();
    }

    /** Posts the population event before ({@code pre}) or after a mod generator populates a chunk. */
    public static void onChunkPopulate(boolean pre, legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator gen, World world, java.util.Random rand,
            int x, int z, boolean hasVillageGenerated) {
        mcc$bus().post(pre ? new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.PopulateChunkEvent.Pre(gen, world, rand, x, z, hasVillageGenerated)
                : new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.PopulateChunkEvent.Post(gen, world, rand, x, z, hasVillageGenerated));
    }

    /**
     * True when a mod canceled a mod's explosion before it happened. Mods' handlers see the mod's own explosion object (as in 1.12);
     * explosions the modern game carries out reach them through the event bridge instead.
     */
    public static boolean onExplosionStart(World world, legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.world.ExplosionEvent.Start(world, explosion));
    }

    /** Lets mods' handlers remove blocks (from the explosion's list) and entities (from {@code list}) a mod's explosion affects. */
    public static void onExplosionDetonate(World world, legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, List<Entity> list, double diameter) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.world.ExplosionEvent.Detonate(world, explosion, list));
    }

    /** True when a mod canceled the arrow's impact. */
    public static boolean onProjectileImpact(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow arrow,
            legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ray) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.Arrow(arrow, ray));
    }

    /** True when a mod canceled the fireball's impact. */
    public static boolean onProjectileImpact(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFireball fireball,
            legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ray) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.Fireball(fireball, ray));
    }

    /** True when a mod canceled the thrown entity's impact. */
    public static boolean onProjectileImpact(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable throwable,
            legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ray) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.Throwable(throwable, ray));
    }

    /** Spawn check of a mob at its position (a spawner's when {@code spawner} is not null). */
    public static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result canEntitySpawn(
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z,
            legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic spawner) {
        return mcc$positionCheck(entity, world, spawner != null);
    }

    public static boolean canEntitySpawnSpawner(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z,
            legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic spawner) {
        return canEntitySpawnSpawner(entity, world, x, y, z);
    }

    /**
     * Local difficulty for a spawn event. Off the server thread (a world generator populating a chunk on a worker thread, whose legacy
     * World wraps the real level) the chunk lookup of {@code getCurrentDifficultyAt} waits for the very chunk being generated and
     * deadlocks it, so the chunk-independent values are used there.
     */
    private static net.minecraft.world.DifficultyInstance mcc$difficulty(net.minecraft.world.level.ServerLevelAccessor accessor,
            net.minecraft.core.BlockPos pos) {
        var server = accessor.getServer();
        if (server == null || server.isSameThread()) return org.kylebeep.legacyconnector.core.LocalDifficulty.at(accessor, pos);
        var level = accessor.getLevel();
        return new net.minecraft.world.DifficultyInstance(level.getDifficulty(), level.getDayTime(), 0L, level.getMoonBrightness());
    }

    /** The spawn finalization of a mob a spawner made: true when a mod took over. */
    public static boolean doSpecialSpawn(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z,
            legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic spawner) {
        return mcc$specialSpawn(entity, world, x, y, z, spawner != null ? net.minecraft.world.entity.MobSpawnType.SPAWNER : net.minecraft.world.entity.MobSpawnType.NATURAL);
    }

    /** The same with what 1.21.1 asks besides, why the mob spawns: a mod of today that refuses natural spawns lets the mob of an egg be. */
    public static boolean mcc$specialSpawn(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving entity, World world, float x, float y, float z,
            net.minecraft.world.entity.MobSpawnType why) {
        var mob = mcc$mob(entity);
        var level = world == null ? null : world.mcc$access();
        if (mob == null || !(level instanceof net.minecraft.world.level.ServerLevelAccessor accessor)) return false;
        var event = new net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent(mob, accessor, x, y, z,
                mcc$difficulty(accessor, mob.blockPosition()), why, null, null);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    /**
     * A bucket used on the world: null when no mod handled it (the bucket then does its own thing), else the stack to hold
     * (FAIL when a mod canceled the use; SUCCESS with a mod's filled bucket, given to the player).
     */
    public static ActionResult<ItemStack> onBucketUse(EntityPlayer player, World world, ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult target) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.FillBucketEvent(player, stack, world, target);
        if (mcc$bus().post(event)) return new ActionResult<>(EnumActionResult.FAIL, stack);
        if (event.getResult() != legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW) return null;
        var p = player(player);
        if (p != null && p.getAbilities().instabuild) return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        stack.shrink(1);
        ItemStack filled = event.getFilledBucket();
        if (stack.isEmpty()) return new ActionResult<>(EnumActionResult.SUCCESS, filled);
        if (p != null && filled != null && !filled.isEmpty()) {
            var modern = Stacks1122.toModern(filled);
            if (!p.getInventory().add(modern)) p.drop(modern, false);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    /** Lets mods add lines to an item's tooltip (the list is the tooltip being built). */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemTooltipEvent onItemTooltip(ItemStack itemStack, EntityPlayer entityPlayer,
            List<String> toolTip, legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flags) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemTooltipEvent(itemStack, entityPlayer, toolTip,
                flags != null && flags.isAdvanced());
        org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.post(event); // a handler that fails does not end the screen the tooltip is for
        return event;
    }

    /**
     * An entity plays a sound: 1.12 handlers, then modern ones (sound mufflers and the like) may change or cancel it. The returned
     * event carries the sound to play.
     */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent onPlaySoundAtEntity(Entity entity,
            legacyconnector.v1_12_2.net.minecraft.util.SoundEvent name, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category,
            float volume, float pitch) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent(entity, name, category, volume, pitch);
        if (mcc$bus().post(event)) return event;
        var modern = entity == null ? null : entity.mcc$modern();
        var sound = event.getSound() == null ? null : event.getSound().mcc$event();
        if (modern == null || sound == null || event.getCategory() == null) return event;
        var holder = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        var result = org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.mcc$soundTold(modern, sound,
                () -> EventHooks.onPlaySoundAtEntity(modern, holder, event.getCategory().mcc$modern(), event.getVolume(), event.getPitch()));
        if (result.isCanceled() || result.getSound() == null) {
            event.setCanceled(true);
            return event;
        }
        if (result.getSound() != holder) {
            var id = result.getSound().unwrapKey().map(k -> k.location()).orElse(null);
            var legacy = id == null ? null : legacyconnector.v1_12_2.net.minecraft.util.SoundEvent.REGISTRY.getObject(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath()));
            if (legacy != null) event.setSound(legacy);
        }
        event.setCategory(legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.mcc$of(result.getSource()));
        event.setVolume(result.getNewVolume());
        event.setPitch(result.getNewPitch());
        return event;
    }

    /** The offers a merchant shows the player, after mods' {@code MerchantTradeOffersEvent} handlers (a copy; the merchant's own is kept). */
    public static legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList listTradeOffers(legacyconnector.v1_12_2.net.minecraft.entity.IMerchant merchant,
            EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList list) {
        legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList copy = null;
        if (list != null) {
            copy = new legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList();
            copy.addAll(list);
        }
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.village.MerchantTradeOffersEvent(merchant, player, copy);
        mcc$bus().post(event);
        return event.getList();
    }

    /** Posts the start of an item use; the returned duration (zero when cancelled) is the one the use runs for. */
    public static int onItemUseStart(EntityLivingBase entity, ItemStack item, int duration) {
        if (entity == null || !(entity.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity living)) return duration;
        return EventHooks.onItemUseStart(living, Stacks1122.toModern(item), duration);
    }

    /** A chat line the client is about to show: what handlers made of it, null when one cancelled it. */
    public static legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent onClientChat(legacyconnector.v1_12_2.net.minecraft.util.text.ChatType type,
            legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.client.event.ClientChatReceivedEvent(type, message);
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event) ? null : event.getMessage();
    }

    /** A chat line the player is about to send: what handlers made of it, empty when one cancelled it. */
    public static String onClientSendMessage(String message) {
        return net.neoforged.neoforge.client.ClientHooks.onClientSendMessage(message);
    }

    /**
     * Asks whether a brew may happen; true when a handler cancelled it. The handlers see copies of the stacks. After a cancelled one the stand takes what they
     * left in the event, and the brew counts as done (Post) when some place holds what it held before.
     */
    public static boolean onPotionAttemptBrew(legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> stacks) {
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> seen = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.withSize(stacks.size(), ItemStack.EMPTY);
        for (int i = 0; i < seen.size(); i++) seen.set(i, stacks.get(i).copy());
        if (!mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PotionBrewEvent.Pre(seen))) return false;
        boolean same = false;
        for (int i = 0; i < stacks.size(); i++) {
            same |= ItemStack.areItemStacksEqual(seen.get(i), stacks.get(i));
            stacks.set(i, seen.get(i));
        }
        if (same) onPotionBrewed(stacks);
        return true;
    }

    public static void onPotionBrewed(legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> stacks) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PotionBrewEvent.Post(stacks));
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.ZombieEvent.SummonAidEvent fireZombieSummonAid(
            legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie zombie, World world, int x, int y, int z,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase attacker, double summonChance) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.ZombieEvent.SummonAidEvent(zombie, world, x, y, z, attacker, summonChance);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /** Posts {@code PlayerEvent.NameFormat}: the name handlers want shown for the player. */
    public static String getPlayerDisplayName(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, String username) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.NameFormat(player, username);
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        return event.getDisplayname();
    }

    // The hooks below post the 1.12.2 event alone, as Forge's did: a mod calls them from its own copy of the game's code (its own player,
    // its own healing or drops), where the game itself has nothing to say.

    /** The placement event of several blocks an entity placed at once; canceled when a mod canceled it (the modern event is fired). */
    public static legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.EntityMultiPlaceEvent onMultiBlockPlace(Entity entity, List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> blockSnapshots,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
        var first = blockSnapshots.get(0);
        var world = first.getWorld();
        var placedAgainst = world == null ? null : world.getBlockState(first.getPos().offset(direction.getOpposite()));
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.EntityMultiPlaceEvent(blockSnapshots, placedAgainst, entity);
        var modern = new java.util.ArrayList<net.neoforged.neoforge.common.util.BlockSnapshot>();
        for (var s : blockSnapshots) {
            var m = mcc$modernSnapshot(s);
            if (m != null) modern.add(m);
        }
        if (modern.size() != blockSnapshots.size()) {
            mcc$postAlone(event);
        } else if (EventHooks.onMultiBlockPlace(entity == null ? null : entity.mcc$modern(), modern, direction.mcc$modern())) {
            event.setCanceled(true);
        }
        return event;
    }

    public static void onStartEntityTracking(Entity entity, EntityPlayer player) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.StartTracking(player, entity));
    }

    public static void onStopEntityTracking(Entity entity, EntityPlayer player) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.StopTracking(player, entity));
    }

    public static void firePlayerLoadingEvent(EntityPlayer player, java.io.File playerDirectory, String uuidString) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile(player, playerDirectory, uuidString));
    }

    public static void firePlayerSavingEvent(EntityPlayer player, java.io.File playerDirectory, String uuidString) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.SaveToFile(player, playerDirectory, uuidString));
    }

    public static boolean canEntityUpdate(Entity entity) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityEvent.CanUpdate(entity);
        mcc$bus().post(event);
        return event.getCanUpdate();
    }

    /** A dead player's drops: thrown into the world unless a handler canceled the event. */
    public static void onPlayerDrops(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.DamageSource cause,
            List<legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem> capturedDrops, boolean recentlyHit) {
        if (mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDropsEvent(player, cause, capturedDrops, recentlyHit))) return;
        for (var item : capturedDrops) player.dropItemAndGetStack(item);
    }

    /** False when a handler forbids mounting or dismounting; the rider is then put back where it is. */
    public static boolean canMountEntity(Entity entityMounting, Entity entityBeingMounted, boolean isMounting) {
        if (!mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityMountEvent(entityMounting, entityBeingMounted, Entity.mcc$get$world(entityMounting), isMounting))) return true;
        entityMounting.setPositionAndRotation(Entity.mcc$get$posX(entityMounting), Entity.mcc$get$posY(entityMounting), Entity.mcc$get$posZ(entityMounting),
                Entity.mcc$get$prevRotationYaw(entityMounting), Entity.mcc$get$prevRotationPitch(entityMounting));
        return false;
    }

    public static void onPlayerWakeup(EntityPlayer player, boolean wakeImmediately, boolean updateWorldFlag, boolean setSpawn) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerWakeUpEvent(player, wakeImmediately, updateWorldFlag, setSpawn));
    }

    public static void onPlayerFall(EntityPlayer player, float distance, float multiplier) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerFlyableFallEvent(player, distance, multiplier));
    }

    public static boolean onPlayerSpawnSet(EntityPlayer player, BlockPos pos, boolean forced) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerSetSpawnEvent(player, pos, forced));
    }

    public static void onPlayerClone(EntityPlayer player, EntityPlayer oldPlayer, boolean wasDeath) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.Clone(player, oldPlayer, wasDeath));
    }

    public static boolean onCreateWorldSpawn(World world, legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.world.WorldEvent.CreateSpawnPosition(world, settings));
    }

    /** The amount to heal (handlers may change it), 0 when one canceled the heal. */
    public static float onLivingHeal(EntityLivingBase entity, float amount) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingHealEvent(entity, amount);
        return mcc$bus().post(event) ? 0.0F : event.getAmount();
    }

    public static void onPlayerBrewedPotion(EntityPlayer player, ItemStack stack) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PlayerBrewedPotionEvent(player, stack));
    }

    public static boolean renderFireOverlay(EntityPlayer player, float renderPartialTicks) {
        return renderBlockOverlay(player, renderPartialTicks, legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderBlockOverlayEvent.OverlayType.FIRE,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.FIRE.getDefaultState(), new BlockPos(player));
    }

    public static boolean renderWaterOverlay(EntityPlayer player, float renderPartialTicks) {
        return renderBlockOverlay(player, renderPartialTicks, legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderBlockOverlayEvent.OverlayType.WATER,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER.getDefaultState(), new BlockPos(player));
    }

    /** True when a handler canceled the overlay. */
    public static boolean renderBlockOverlay(EntityPlayer player, float renderPartialTicks, legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderBlockOverlayEvent.OverlayType type,
            IBlockState block, BlockPos pos) {
        return mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderBlockOverlayEvent(player, renderPartialTicks, type, block, pos));
    }

    /** Whether the player may go on sleeping where it lies: the event's answer, else whether its bed is still a bed. */
    public static boolean fireSleepingLocationCheck(EntityPlayer player, BlockPos sleepingLocation) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingLocationCheckEvent(player, sleepingLocation);
        mcc$bus().post(event);
        var result = event.getResult();
        if (result != legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT) return result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
        World world = Entity.mcc$get$world(player);
        BlockPos bed = EntityPlayer.mcc$get$bedLocation(player);
        IBlockState state = world.getBlockState(bed);
        return state.getBlock().isBed(state, world, bed, player);
    }

    /** Whether the time allows sleeping: the event's answer, else whether it is no day. */
    public static boolean fireSleepingTimeCheck(EntityPlayer player, BlockPos sleepingLocation) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent(player, sleepingLocation);
        mcc$bus().post(event);
        var result = event.getResult();
        if (result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT) return !Entity.mcc$get$world(player).isDaytime();
        return result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
    }

    public static void onGameRuleChange(legacyconnector.v1_12_2.net.minecraft.world.GameRules rules, String ruleName, legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server) {
        mcc$bus().post(new legacyconnector.v1_12_2.net.minecraftforge.event.GameRuleChangeEvent(rules, ruleName, server));
    }
}
