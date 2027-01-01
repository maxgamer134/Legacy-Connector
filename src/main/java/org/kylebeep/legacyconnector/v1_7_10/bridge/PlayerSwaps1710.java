package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.concurrent.Callable;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.swap.AbstractPlayerSwaps;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime;
import org.kylebeep.legacyconnector.core.swap.SwapSlot;

/**
 * 1.7.10's side of the class swap ({@link ClassSwaps}): {@code ServerConfigurationManager} constructs a mod subclass of {@code EntityPlayerMP}
 * (Galacticraft's {@code GCEntityPlayerMP}), {@code PlayerControllerMP} one of {@code EntityClientPlayerMP}, {@code NetHandlerPlayClient} one of
 * {@code EntityOtherPlayerMP}. Shared with 1.12.2 in {@link AbstractPlayerSwaps}; 1.7.10 has {@code mountEntity(vehicle)} for boarding and leaving a vehicle
 * and no {@code isSpectator}.
 */
public final class PlayerSwaps1710 extends AbstractPlayerSwaps {
    private static final PlayerSwaps1710 INSTANCE = new PlayerSwaps1710();

    private PlayerSwaps1710() {}

    /** Called when the 1.7.10 bridges start (see {@link PlayerSwaps1122#register}). */
    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        if (!ClassSwaps.ACTIVE) return;
        PlayerSwapRuntime.register(INSTANCE);
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent e) -> INSTANCE.report());
        gameBus.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) -> {
            if (!e.getEntity().level().isClientSide() || !handles(e.getEntity(), SwapSlot.MOVE)) return;
            Entity view = EntityBridge.wrap(e.getEntity());
            if (view != null) view.mcc$eyeFromPosY();
        });
        if (ClassSwaps.NON_PLAYER) {
            // a swapped entity class needs its view before the first dispatch: make it when the entity joins (the view is the mod subclass)
            gameBus.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) -> {
                if (!(e.getEntity() instanceof Player) && INSTANCE.hasSwap(e.getEntity())) EntityBridge.wrap(e.getEntity());
            });
        }
    }

    /** Whether a coremod's class or in-place change has the slot on this entity (the player hook API passes the call on to it). */
    public static boolean handles(net.minecraft.world.entity.Entity entity, SwapSlot slot) {
        Class<?> swapped = INSTANCE.swappedClass(entity);
        return swapped != null && INSTANCE.overrides(swapped, slot);
    }

    /** Runs the slot's method on the legacy view: a coremod's code when it has any, else the shim's, which calls the game's. */
    public static Object callView(net.minecraft.world.entity.Entity entity, SwapSlot slot, Object a, Object b, Object c) {
        return INSTANCE.invoke(entity, slot, a, b, c);
    }

    /** The view for {@code EntityBridge.create}: the swapped mod class, or null. */
    public static Entity view(net.minecraft.world.entity.Entity modern) {
        return (Entity) INSTANCE.swappedView(modern);
    }

    /** The Minecraft class name of the typed legacy view a non-player entity gets (the mob views' instanceof chain); null for anything else. */
    private String nonPlayerClass(net.minecraft.world.entity.Entity entity) {
        if (!ClassSwaps.NON_PLAYER || !(entity instanceof net.minecraft.world.entity.LivingEntity living)) return null;
        Class<?> cls = VanillaMobViews.legacyClass(living);
        return cls == null ? null : cls.getName().substring(shim().length()).replace('.', '/');
    }

    @Override
    protected String mc() {
        return "1.7.10";
    }

    @Override
    protected String shim() {
        return "legacyconnector.v1_7_10.";
    }

    @Override
    protected String vanillaClass(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof Player player)) return nonPlayerClass(entity);
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) return null;
        if (player instanceof ServerPlayer) return "net/minecraft/entity/player/EntityPlayerMP";
        if (!player.level().isClientSide()) return null;
        for (Class<?> c = player.getClass(); c != null; c = c.getSuperclass()) {
            String n = c.getName();
            if (n.equals("net.minecraft.client.player.LocalPlayer")) return "net/minecraft/client/entity/EntityClientPlayerMP";
            if (n.equals("net.minecraft.client.player.RemotePlayer")) return "net/minecraft/client/entity/EntityOtherPlayerMP";
        }
        return null;
    }

    @Override
    protected Object currentView(net.minecraft.world.entity.Entity entity) {
        // an entity the layer hosts already runs its legacy object's overrides from its own methods; a swap dispatch would run them twice
        // and turn the legacy super call (the host's modern method) into a loop back to the override
        if (entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return null;
        if (!(entity instanceof Player player)) return EntityBridge.existing(entity);
        return EntityBridge.wrap(player);
    }

    @Override
    protected Object construct(net.minecraft.world.entity.Entity player, Callable<?> constructor) throws ReflectiveOperationException {
        Entity view = (Entity) EntityBridge.construct(player, constructor);
        if (view.mcc$entity != player) view.mcc$entity = player;
        return view;
    }

    @Override
    protected Object argument(Class<?> type, net.minecraft.world.entity.Entity player) {
        if (legacyconnector.v1_7_10.net.minecraft.world.World.class.isAssignableFrom(type)) {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(player.level());
            return type.isInstance(world) ? world : null;
        }
        if (type == legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.class && player instanceof ServerPlayer sp) {
            return legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(sp.server);
        }
        if (type == com.mojang.authlib.GameProfile.class && player instanceof Player p) return p.getGameProfile();
        if (type == legacyconnector.v1_7_10.net.minecraft.client.Minecraft.class) return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        return null;
    }

    @Override
    protected String methodName(SwapSlot slot) {
        return switch (slot) {
            case TICK -> "onUpdate";
            case LIVING_UPDATE -> "onLivingUpdate";
            case RIDE -> "updateRidden";
            case DISMOUNT, MOUNT -> "mountEntity";
            case MOVE -> "moveEntity";
            case WAKE -> "wakeUpPlayer";
            case HURT -> "attackEntityFrom";
            case KNOCKBACK -> "knockBack";
            case SPECTATOR -> null;
            case SNEAKING -> "isSneaking";
            case IN_WALL -> "isEntityInsideOpaqueBlock";
            case SERVER_WORLD -> "isClientWorld"; // 1.7.10 name of the "runs on the logical server" test
            case EYE_HEIGHT -> "getEyeHeight";
            case BED_ORIENTATION -> "getBedOrientationInDegrees";
            case CAPE -> "getLocationCape";
            case BRIGHTNESS -> "getBrightnessForRender";
            case CLONE -> "clonePlayer";
            case PORTAL -> "setInPortal";
            case TRAVEL -> "moveEntityWithHeading";
            case JUMP -> "jump";
            case LADDER -> "isOnLadder";
            case ACTION_STATE -> "updateEntityActionState";
            case EXHAUSTION -> "addExhaustion";
            case MOVEMENT_STAT -> "addMovementStat";
            case SPRINTING -> "isSprinting";
            case WALKING -> "canTriggerWalking";
            case PUSH_OUT -> "pushOutOfBlocks";
            case EFFECTS -> "updatePotionEffects";
            case SLEEP_TIMER -> "getSleepTimer";
        };
    }

    @Override
    protected int arity(SwapSlot slot) {
        return switch (slot) {
            case MOVE -> 3;
            case EXHAUSTION -> 1;
            case MOVEMENT_STAT, PUSH_OUT -> 3;
            case WAKE -> 3;
            case TRAVEL -> 2;
            case KNOCKBACK -> 4;
            case HURT -> 2;
            case DISMOUNT, MOUNT -> 1;
            case CLONE -> 2;
            case BRIGHTNESS -> 1;
            default -> 0;
        };
    }

    @Override
    public Object invoke(net.minecraft.world.entity.Entity player, SwapSlot slot, Object a, Object b, Object c) {
        Entity view = EntityBridge.wrap(player);
        switch (slot) {
            case TICK -> view.onUpdate();
            case LIVING_UPDATE -> ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view).onLivingUpdate();
            case RIDE -> view.updateRidden();
            case DISMOUNT -> view.mountEntity(null);
            case MOUNT -> {
                view.mountEntity(EntityBridge.wrap((net.minecraft.world.entity.Entity) a));
                return view.isRiding();
            }
            case MOVE -> {
                var pos = (net.minecraft.world.phys.Vec3) b;
                view.moveEntity(pos.x, pos.y, pos.z);
            }
            case WAKE -> ((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) view).wakeUpPlayer((Boolean) a, (Boolean) b, !(Boolean) a);
            case HURT -> {
                return view.attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap((net.minecraft.world.damagesource.DamageSource) a), (Float) b);
            }
            case KNOCKBACK -> ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view).knockBack(null, (float) (double) (Double) a, (Double) b, (Double) c);
            case SNEAKING -> {
                return view.isSneaking();
            }
            case IN_WALL -> {
                return view.isEntityInsideOpaqueBlock();
            }
            case EYE_HEIGHT -> {
                return view.getEyeHeight();
            }
            case BED_ORIENTATION -> {
                return PlayerSwapRuntime.bedDirection(((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) view).getBedOrientationInDegrees());
            }
            case CAPE -> {
                var cape = ((legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer) view).getLocationCape();
                return cape == null ? PlayerSwapRuntime.VOID : cape.mcc$modern();
            }
            case BRIGHTNESS -> {
                return view.getBrightnessForRender(a instanceof Float f ? f : 0.0F);
            }
            case CLONE -> ((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) view).clonePlayer(
                    (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) EntityBridge.wrap((net.minecraft.world.entity.Entity) a), (Boolean) b);
            case PORTAL -> view.setInPortal();
            case TRAVEL -> {
                var input = (net.minecraft.world.phys.Vec3) a;
                ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view).moveEntityWithHeading((float) input.x, (float) input.z);
            }
            case JUMP -> legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.mcc$swapJump((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view);
            case LADDER -> {
                return ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view).isOnLadder();
            }
            case ACTION_STATE -> legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.mcc$swapActionState((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view);
            case SERVER_WORLD -> {
                return ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view).isClientWorld();
            }
            case EXHAUSTION -> ((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) view).addExhaustion((Float) a);
            case MOVEMENT_STAT -> ((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) view).addMovementStat((Double) a, (Double) b, (Double) c);
            case SPRINTING -> {
                return view.isSprinting();
            }
            case WALKING -> {
                return view.mcc$canTriggerWalking();
            }
            case PUSH_OUT -> view.pushOutOfBlocks((Double) a, player.getBoundingBox().minY + 0.5, (Double) b);
            case EFFECTS -> ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) view).mcc$updatePotionEffects();
            case SLEEP_TIMER -> {
                var of = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) view;
                Object hud = org.kylebeep.legacyconnector.core.swap.HudAsks.graphics();
                return hud == null ? of.getSleepTimer() : org.kylebeep.legacyconnector.v1_7_10.client.HudEvents1710.sleepTimer(hud, of);
            }
            default -> {
                return PlayerSwapRuntime.NOT_HANDLED;
            }
        }
        return PlayerSwapRuntime.VOID;
    }
}
