package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.Map;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet10Flying;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet11PlayerPosition;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet12PlayerLook;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet13PlayerLookMove;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet101CloseWindow;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet108EnchantItem;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet14BlockDig;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet15Place;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet16BlockItemSwitch;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet18Animation;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet19EntityAction;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet202PlayerAbilities;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet205ClientCommand;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet27PlayerInput;
import legacyconnector.v1_6_4.net.minecraft.network.packet.Packet7UseEntity;
import legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A 1.6.4 mod's own subclass of the player's connection handler ({@code NetServerHandler}, installed through {@code NetworkListenThread} or
 * {@code player.playerNetServerHandler}) that overrides a packet method gets the packet, as in 1.6.4: when the host handles a movement packet
 * ({@code handleFlying}) or a use / place packet ({@code handlePlace}) of a player whose legacy handler overrides that method, the 1.6.4 packet is
 * built from the host's and passed to the override; the override's {@code super} call (the shim's {@code handleFlying} / {@code handlePlace})
 * runs the host's own handling of the same packet, so code before and after it wraps the real processing (Smart Moving 14.6 batches the
 * movement hunger around it and lifts the eye height of an item used while crawling). An override that never calls {@code super} swallows the
 * packet, as it did in 1.6.4. Players without such a handler never reach the lookup: only handlers whose class overrides a method are tracked.
 * <p>
 * The other packets a 1.6.4 client sent that the host handles on the server thread go the same way ({@link Method}: digging, held slot, arm
 * swing, entity action, entity use / attack, respawn, window close, enchanting, abilities, riding input). Not dispatched: what the host handles
 * on the network thread (chat, keep-alive, sign text: 1.6.4 ran every handler method on the server thread), custom payloads (ModLoader's and
 * Forge's channels have their own path), and modern packets with no 1.6.4 shape (off-hand actions, interact-at, window clicks, creative slots).
 */
public final class HandlerOverrides164 {
    private HandlerOverrides164() {}

    /** Server players whose legacy handler overrides a dispatched packet method. By identity: a respawned player equals the dead one (same id), whose object would stay the weak key. */
    private static final Map<ServerPlayer, NetHandlerPlayServer> TRACKED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    static {
        // a handler holds its player
        org.kylebeep.legacyconnector.core.ViewSweeper.register("1.6.4 player handler", TRACKED, org.kylebeep.legacyconnector.core.ViewLiveness::entityGone);
    }
    private static volatile boolean any;

    /** The 1.6.4 handler methods the host dispatches (1.6.4 MCP names; the riding input kept its SRG name). */
    enum Method {
        FLYING("handleFlying", Packet10Flying.class),
        PLACE("handlePlace", Packet15Place.class),
        DIG("handleBlockDig", Packet14BlockDig.class),
        HELD_SLOT("handleBlockItemSwitch", Packet16BlockItemSwitch.class),
        ANIMATION("handleAnimation", Packet18Animation.class),
        ENTITY_ACTION("handleEntityAction", Packet19EntityAction.class),
        USE_ENTITY("handleUseEntity", Packet7UseEntity.class),
        CLIENT_COMMAND("handleClientCommand", Packet205ClientCommand.class),
        CLOSE_WINDOW("handleCloseWindow", Packet101CloseWindow.class),
        ENCHANT("handleEnchantItem", Packet108EnchantItem.class),
        ABILITIES("handlePlayerAbilities", Packet202PlayerAbilities.class),
        RIDING_INPUT("func_110774_a", Packet27PlayerInput.class);

        final String name;
        final Class<?> packet;

        Method(String name, Class<?> packet) {
            this.name = name;
            this.packet = packet;
        }
    }

    /** The dispatched methods a handler class overrides. */
    private static final ClassValue<java.util.Set<Method>> OVERRIDDEN = new ClassValue<>() {
        @Override
        protected java.util.Set<Method> computeValue(Class<?> type) {
            var out = java.util.EnumSet.noneOf(Method.class);
            for (Method m : Method.values()) {
                try {
                    if (Declared.publicMethod(type, m.name, m.packet).getDeclaringClass() != NetHandlerPlayServer.class) out.add(m);
                } catch (NoSuchMethodException | LinkageError e) {
                    // not there: not overridden
                }
            }
            return java.util.Collections.unmodifiableSet(out);
        }
    };

    static boolean overrides(Class<?> type, Method method) {
        return OVERRIDDEN.get(type).contains(method);
    }

    /** The host's handling of the packet an override is running for, consumed by the override's {@code super} call. */
    private static final class Pending {
        final Object packet;
        final Runnable host;
        boolean ran;

        Pending(Object packet, Runnable host) {
            this.packet = packet;
            this.host = host;
        }
    }

    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> REENTRY = new ThreadLocal<>();

    /** A player's legacy handler was set: tracked when its class overrides a packet method the host dispatches. */
    public static void track(Object serverPlayer, NetHandlerPlayServer handler) {
        if (!(serverPlayer instanceof ServerPlayer sp)) return;
        if (handler != null && handler.getClass() != NetHandlerPlayServer.class
                && (!OVERRIDDEN.get(handler.getClass()).isEmpty() || org.kylebeep.legacyconnector.v1_7_10.bridge.HandlerOverrides1710.overridesAny(handler.getClass()))) {
            TRACKED.put(sp, handler);
            any = true;
        } else if (any) {
            TRACKED.remove(sp);
        }
    }

    /** Whether the host is running a packet's own handling from inside a legacy override (the activity hooks fired already). */
    public static boolean reentering() {
        return REENTRY.get() == Boolean.TRUE;
    }

    /** The host's movement handler: true when a legacy override took the packet (the host's handling ran inside its super call, or not at all). */
    public static boolean move(ServerPlayer player, ServerGamePacketListenerImpl listener, ServerboundMovePlayerPacket packet) {
        NetHandlerPlayServer handler = handlerFor(player);
        if (handler == null) return false;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.HandlerOverrides1710.take(player, handler, packet, () -> listener.handleMovePlayer(packet))) return true;
        if (!overrides(handler.getClass(), Method.FLYING)) return false;
        double x = packet.getX(player.getX()), y = packet.getY(player.getY()), z = packet.getZ(player.getZ());
        float yaw = packet.getYRot(player.getYRot()), pitch = packet.getXRot(player.getXRot());
        boolean ground = packet.isOnGround();
        Packet10Flying legacy;
        if (packet.hasPosition() && packet.hasRotation()) legacy = new Packet13PlayerLookMove(x, y, y + 1.62D, z, yaw, pitch, ground);
        else if (packet.hasPosition()) legacy = new Packet11PlayerPosition(x, y, y + 1.62D, z, ground);
        else if (packet.hasRotation()) legacy = new Packet12PlayerLook(yaw, pitch, ground);
        else legacy = new Packet10Flying(ground);
        dispatch(legacy, () -> listener.handleMovePlayer(packet), () -> handler.handleFlying(legacy));
        return true;
    }

    /** The host's use-item handler (1.6.4 place packet, direction 255). */
    public static boolean use(ServerPlayer player, ServerGamePacketListenerImpl listener, ServerboundUseItemPacket packet) {
        NetHandlerPlayServer handler = handlerFor(player);
        if (handler == null) return false;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.HandlerOverrides1710.take(player, handler, packet, () -> listener.handleUseItem(packet))) return true;
        if (!overrides(handler.getClass(), Method.PLACE)) return false;
        Packet15Place legacy = new Packet15Place(-1, -1, -1, 255, handler.playerEntity == null ? null : handler.playerEntity.getCurrentEquippedItem(), 0, 0, 0);
        dispatch(legacy, () -> listener.handleUseItem(packet), () -> handler.handlePlace(legacy));
        return true;
    }

    /** The host's use-item-on-block handler (1.6.4 place packet with the block's side and the hit offsets). */
    public static boolean useOn(ServerPlayer player, ServerGamePacketListenerImpl listener, ServerboundUseItemOnPacket packet) {
        NetHandlerPlayServer handler = handlerFor(player);
        if (handler == null) return false;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.HandlerOverrides1710.take(player, handler, packet, () -> listener.handleUseItemOn(packet))) return true;
        if (!overrides(handler.getClass(), Method.PLACE)) return false;
        var hit = packet.getHitResult();
        var pos = hit.getBlockPos();
        var at = hit.getLocation();
        Packet15Place legacy = new Packet15Place(pos.getX(), pos.getY(), pos.getZ(), hit.getDirection().get3DDataValue(),
                handler.playerEntity == null ? null : handler.playerEntity.getCurrentEquippedItem(),
                (float) (at.x - pos.getX()), (float) (at.y - pos.getY()), (float) (at.z - pos.getZ()));
        dispatch(legacy, () -> listener.handleUseItemOn(packet), () -> handler.handlePlace(legacy));
        return true;
    }

    /**
     * Any other dispatched packet ({@link Method}): true when a legacy override took it. {@code host} is the host's own handling of the modern
     * packet, run by the override's super call.
     */
    public static boolean packet(ServerPlayer player, Object modern, Runnable host) {
        NetHandlerPlayServer handler = handlerFor(player);
        if (handler == null) return false;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.HandlerOverrides1710.take(player, handler, modern, host)) return true;
        Method method = methodOf(modern);
        if (method == null || !overrides(handler.getClass(), method)) return false;
        Object legacy = legacyOf(player, modern);
        if (legacy == null) return false; // a modern variant 1.6.4 had no packet for: the host handles it
        dispatch(legacy, host, () -> invoke(handler, method, legacy));
        return true;
    }

    /** The 1.6.4 method that gets a modern packet, or null. */
    static Method methodOf(Object modern) {
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerActionPacket) return Method.DIG;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket) return Method.HELD_SLOT;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundSwingPacket) return Method.ANIMATION;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket) return Method.ENTITY_ACTION;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundInteractPacket) return Method.USE_ENTITY;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundClientCommandPacket) return Method.CLIENT_COMMAND;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundContainerClosePacket) return Method.CLOSE_WINDOW;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket) return Method.ENCHANT;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket) return Method.ABILITIES;
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerInputPacket) return Method.RIDING_INPUT;
        return null;
    }

    /** The 1.6.4 packet a 1.6.4 client would have sent in place of a modern one, or null when 1.6.4 had none for it. */
    static Object legacyOf(ServerPlayer player, Object modern) {
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerActionPacket p) {
            int status = digStatus(p.getAction());
            if (status < 0) return null;
            // dropping and releasing the use key carried no block in 1.6.4 (0, 0, 0; face 0, release 255)
            if (status >= 3) return new Packet14BlockDig(status, 0, 0, 0, status == 5 ? 255 : 0);
            var pos = p.getPos();
            return new Packet14BlockDig(status, pos.getX(), pos.getY(), pos.getZ(), p.getDirection().get3DDataValue());
        }
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket p) return new Packet16BlockItemSwitch(p.getSlot());
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundSwingPacket p) {
            if (p.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return null;
            Packet18Animation legacy = new Packet18Animation();
            legacy.entityId = player.getId();
            legacy.animate = 1;
            return legacy;
        }
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket p) {
            int state = actionState(p.getAction());
            if (state < 0) return null;
            Packet19EntityAction legacy = new Packet19EntityAction();
            legacy.entityId = player.getId();
            legacy.state = state;
            legacy.auxData = state == 6 ? p.getData() : 0;
            return legacy;
        }
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundInteractPacket p) {
            var target = p.getTarget(player.level());
            if (target == null) return null;
            int click = click(p);
            return click < 0 ? null : new Packet7UseEntity(player.getId(), target.getId(), click);
        }
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundClientCommandPacket p) {
            return p.getAction() == net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN ? new Packet205ClientCommand(1) : null;
        }
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundContainerClosePacket p) return new Packet101CloseWindow(p.getContainerId());
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket p) return new Packet108EnchantItem(p.containerId(), p.buttonId());
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket p) {
            // a 1.6.4 client sent all its abilities; only flying is the client's to change
            var abilities = player.getAbilities();
            Packet202PlayerAbilities legacy = new Packet202PlayerAbilities();
            legacy.setDisableDamage(abilities.invulnerable);
            legacy.setFlying(p.isFlying());
            legacy.setAllowFlying(abilities.mayfly);
            legacy.setCreativeMode(abilities.instabuild);
            legacy.setFlySpeed(abilities.getFlyingSpeed());
            legacy.setWalkSpeed(abilities.getWalkingSpeed());
            return legacy;
        }
        if (modern instanceof net.minecraft.network.protocol.game.ServerboundPlayerInputPacket p) {
            return new Packet27PlayerInput(p.getXxa(), p.getZza(), p.isJumping(), p.isShiftKeyDown());
        }
        return null;
    }

    /** What a click on an entity was: 0 a use with the main hand, 1 an attack, -1 what the old games had no packet for. */
    public static int click(net.minecraft.network.protocol.game.ServerboundInteractPacket p) {
        int[] click = {-1};
        p.dispatch(new net.minecraft.network.protocol.game.ServerboundInteractPacket.Handler() {
            @Override
            public void onInteraction(net.minecraft.world.InteractionHand hand) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) click[0] = 0;
            }

            @Override
            public void onInteraction(net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.Vec3 at) {
                // the client sends this one before the plain interaction; the old games had only the plain one
            }

            @Override
            public void onAttack() {
                click[0] = 1;
            }
        });
        return click[0];
    }

    /** 1.6.4's digging status of a modern player action, -1 for none (swapping with the off hand). */
    public static int digStatus(net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action action) {
        return switch (action) {
            case START_DESTROY_BLOCK -> 0;
            case ABORT_DESTROY_BLOCK -> 1;
            case STOP_DESTROY_BLOCK -> 2;
            case DROP_ALL_ITEMS -> 3;
            case DROP_ITEM -> 4;
            case RELEASE_USE_ITEM -> 5;
            default -> -1;
        };
    }

    /** 1.6.4's entity action state of a modern player command, -1 for none (stopping a riding jump, starting to glide). */
    public static int actionState(net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action action) {
        return switch (action) {
            case PRESS_SHIFT_KEY -> 1;
            case RELEASE_SHIFT_KEY -> 2;
            case STOP_SLEEPING -> 3;
            case START_SPRINTING -> 4;
            case STOP_SPRINTING -> 5;
            case START_RIDING_JUMP -> 6;
            case OPEN_INVENTORY -> 7;
            default -> -1;
        };
    }

    private static void invoke(NetHandlerPlayServer handler, Method method, Object legacy) {
        switch (method) {
            case FLYING -> handler.handleFlying((Packet10Flying) legacy);
            case PLACE -> handler.handlePlace((Packet15Place) legacy);
            case DIG -> handler.handleBlockDig((Packet14BlockDig) legacy);
            case HELD_SLOT -> handler.handleBlockItemSwitch((Packet16BlockItemSwitch) legacy);
            case ANIMATION -> handler.handleAnimation((Packet18Animation) legacy);
            case ENTITY_ACTION -> handler.handleEntityAction((Packet19EntityAction) legacy);
            case USE_ENTITY -> handler.handleUseEntity((Packet7UseEntity) legacy);
            case CLIENT_COMMAND -> handler.handleClientCommand((Packet205ClientCommand) legacy);
            case CLOSE_WINDOW -> handler.handleCloseWindow((Packet101CloseWindow) legacy);
            case ENCHANT -> handler.handleEnchantItem((Packet108EnchantItem) legacy);
            case ABILITIES -> handler.handlePlayerAbilities((Packet202PlayerAbilities) legacy);
            case RIDING_INPUT -> handler.func_110774_a((Packet27PlayerInput) legacy);
        }
    }

    /**
     * The shim's packet methods ({@code handleFlying}, {@code handlePlace}, ...: an override's super call): the host's handling of the packet being
     * dispatched. False when it is a packet of the mod's own, which the host never received.
     */
    public static boolean superCall(Object packet) {
        Pending p = PENDING.get();
        if (p == null || p.packet != packet) return false;
        if (p.ran) return true;
        p.ran = true;
        asHost(p.host);
        return true;
    }

    /** Runs the host's handling of a packet without asking the player's legacy handler again. */
    public static void asHost(Runnable host) {
        Boolean before = REENTRY.get();
        REENTRY.set(Boolean.TRUE);
        try {
            host.run();
        } finally {
            REENTRY.set(before);
        }
    }

    private static NetHandlerPlayServer handlerFor(ServerPlayer player) {
        if (!any || player == null || reentering() || !player.server.isSameThread()) return null; // the network-thread pass moves itself over
        return TRACKED.get(player);
    }

    /** Whether a handler class overrides the movement packet method (tests). */
    static boolean overridesFlying(Class<?> type) {
        return overrides(type, Method.FLYING);
    }

    /** The override runs with the host's handling pending for its super call. */
    public static void dispatch(Object legacy, Runnable host, Runnable override) {
        Pending before = PENDING.get();
        Pending now = new Pending(legacy, host);
        PENDING.set(now);
        try {
            override.run();
        } catch (RuntimeException | LinkageError e) {
            // a failing override must not cost the player the packet: the host handles it once, as if the override were not there
            org.slf4j.LoggerFactory.getLogger("Legacy Connector").warn("A legacy connection handler's packet override failed: {}", e.toString());
            if (!now.ran) superCall(legacy);
        } finally {
            PENDING.set(before);
        }
    }
}
