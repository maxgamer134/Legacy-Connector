package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Development aid: the player of a scripted test stays alive and where the script put it. A scenario places the player in the air to look at
 * something, and in survival it then fell out of the picture and died. By default the test player takes no harm at all, and hovers as soon as
 * there is no ground within {@link #DROP} blocks below it. A scenario that is about harm or about falling switches the one or the other off.
 */
public final class ServerPlayerScript {
    /** A jump, a step down or a short drop stays what it is. */
    private static final int DROP = 4;

    private static volatile boolean unharmed = true, hovers = true;
    private static boolean registered;

    private ServerPlayerScript() {}

    /**
     * @param mode {@code safe}: takes no harm and hovers; {@code mortal}: takes harm, hovers; {@code falls}: takes no harm, falls; {@code real}: as in the
     *             game
     */
    public static String mode(String mode) {
        switch (mode) {
            case "safe", "mortal", "falls", "real" -> {
                unharmed = mode.equals("safe") || mode.equals("falls");
                hovers = mode.equals("safe") || mode.equals("mortal");
            }
            default -> throw new IllegalArgumentException("player safe|mortal|falls|real, not " + mode);
        }
        return mode;
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        // every kind of harm asks here first: attacks, falls, the void, hunger, /kill
        NeoForge.EVENT_BUS.addListener((EntityInvulnerabilityCheckEvent e) -> {
            if (unharmed && isTestPlayer(e.getEntity())) e.setInvulnerable(true);
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (!unharmed || !isTestPlayer(e.getEntity())) return;
            e.setCanceled(true);
            e.getEntity().setHealth(e.getEntity().getMaxHealth());
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre e) -> {
            // a mod that sets the health itself
            if (unharmed && isTestPlayer(e.getEntity()) && !e.getEntity().isRemoved() && e.getEntity().getHealth() <= 0) e.getEntity().setHealth(e.getEntity().getMaxHealth());
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (isTestPlayer(e.getEntity())) hover((ServerPlayer) e.getEntity());
        });
    }

    private static boolean isTestPlayer(net.minecraft.world.entity.Entity entity) {
        return entity instanceof ServerPlayer && !(entity instanceof FakePlayer);
    }

    private static void hover(ServerPlayer player) {
        var abilities = player.getAbilities();
        boolean ownFlight = player.gameMode.isSurvival(); // creative and spectator bring the right to fly themselves
        if (hovers && !abilities.flying && !player.isSpectator() && dropsBelow(player)) {
            abilities.mayfly = true;
            abilities.flying = true;
            player.resetFallDistance();
            player.onUpdateAbilities();
        } else if (ownFlight && abilities.mayfly && !abilities.flying && player.onGround() && lent == player) {
            abilities.mayfly = false;
            player.onUpdateAbilities();
            lent = null;
            return;
        }
        if (ownFlight && abilities.flying && hovers) lent = player;
    }

    /** The survival player that hovers: once it stands somewhere, it can fly no more. */
    private static ServerPlayer lent;
    static {
        WorldStateReset.onServerStopped(() -> lent = null);
    }

    private static boolean dropsBelow(ServerPlayer player) {
        return !player.onGround() && !player.isPassenger() && !player.isSleeping() && !player.isFallFlying() && !player.isInFluidType() && !player.onClimbable()
                && player.level().noCollision(player, player.getBoundingBox().expandTowards(0, -DROP, 0));
    }
}
