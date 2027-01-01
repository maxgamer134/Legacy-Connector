package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/** Coremod hook places of 1.12.2's server for a player who looks through another entity: where the player stays, and who sees what (mixins {@code ViewerHook1122Mixin}, {@code TrackedViewerHook1122Mixin}). */
public final class CoremodSitesViewer1122 {
    private CoremodSitesViewer1122() {}

    private static final String MP = "net/minecraft/entity/player/EntityPlayerMP.";
    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class;
    private static final Class<?> ENTRY = legacyconnector.v1_12_2.net.minecraft.entity.EntityTrackerEntry.class;

    /** EntityPlayerMP.onUpdate moves the player to the entity it looks through: the hook moves it, or not. Values: the player, the place, the angles. */
    public static final Site FOLLOWS = CoremodSites.site("player follows its camera (1.12.2)",
            new Class<?>[] {PLAYER, double.class, double.class, double.class, float.class, float.class}, MP + "func_70071_h_()V#replace:func_70080_a(DDDFF)V").returns(void.class);
    /** EntityPlayerMP.isSpectatedByPlayer, answered by the hook. Values: the player, the player who would see it. */
    public static final Site SHOWN = CoremodSites.site("player shown to another (1.12.2)", new Class<?>[] {PLAYER, PLAYER},
            MP + "func_174827_a(Lnet/minecraft/entity/player/EntityPlayerMP;)Z#head-result").returns(Object[].class);
    /** EntityTrackerEntry.updatePlayerEntity asks whether the entity is in the player's sight: the hook answers. Values: the entry, the player, the entry. */
    public static final Site IN_SIGHT = CoremodSites.site("entity in a player's sight (1.12.2)", new Class<?>[] {ENTRY, PLAYER, ENTRY},
            "net/minecraft/entity/EntityTrackerEntry.func_73117_b(Lnet/minecraft/entity/player/EntityPlayerMP;)V#replace:func_180233_c(Lnet/minecraft/entity/player/EntityPlayerMP;)Z")
            .returns(boolean.class);

    public static void touch() {
        // loads the places (the start reports)
    }

    /** Whether the hook took the move. */
    public static boolean follows(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        if (!FOLLOWS.active() || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP view)) return false;
        return FOLLOWS.stands(view, x, y, z, yaw, pitch);
    }

    /** The hook's answer, or null. */
    public static Boolean shown(ServerPlayer player, ServerPlayer to) {
        if (!SHOWN.active()) return null;
        Object[] answer = SHOWN.result(EntityBridge1122.wrap(player), EntityBridge1122.wrap(to));
        return answer != null && answer[0] instanceof Boolean b ? b : null;
    }

    /** Whether the player sees the entity, {@code own} being the tracker's answer. */
    public static boolean inSight(Entity entity, ServerPlayer player, boolean own) {
        if (!IN_SIGHT.active() || !(EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity view)) return own;
        var entry = new legacyconnector.v1_12_2.net.minecraft.entity.EntityTrackerEntry(view, entity.getType().clientTrackingRange() * 16, entity.getType().updateInterval(), true);
        entry.mcc$visible = own;
        return IN_SIGHT.replace(own, entry, EntityBridge1122.wrap(player), entry) instanceof Boolean b ? b : own;
    }
}
