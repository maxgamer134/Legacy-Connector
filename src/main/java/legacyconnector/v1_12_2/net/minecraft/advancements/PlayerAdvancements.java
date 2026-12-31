package legacyconnector.v1_12_2.net.minecraft.advancements;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;

/** One player's advancements: a view over the modern player's (granting and revoking criteria, reading progress). */
public class PlayerAdvancements {
    private EntityPlayerMP player;

    /** 1.12.2's constructor (the save file is the modern player's own). */
    public PlayerAdvancements(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server, java.io.File file, EntityPlayerMP player) {
        this.player = player;
    }

    public PlayerAdvancements(EntityPlayerMP player) {
        this.player = player;
    }

    /** The modern advancements this view is of, when given (a modern one still being built is not in the player list yet). */
    private net.minecraft.server.PlayerAdvancements explicit;

    public PlayerAdvancements(EntityPlayerMP player, net.minecraft.server.PlayerAdvancements modern) {
        this.player = player;
        this.explicit = modern;
    }

    public net.minecraft.server.PlayerAdvancements mcc$modern() {
        if (explicit != null) return explicit;
        var sp = player == null ? null : player.mcc$serverPlayer();
        // a player a mod made is no fake player of Forge's to the original, which alone was refused
        if (sp instanceof net.neoforged.neoforge.common.util.FakePlayer && !(player instanceof legacyconnector.v1_12_2.net.minecraftforge.common.util.FakePlayer))
            return org.kylebeep.legacyconnector.v1_12_2.advancement.MadePlayers1122.advancements(sp);
        return sp == null ? null : sp.getAdvancements();
    }

    public EntityPlayerMP mcc$player() {
        return player;
    }

    public void setPlayer(EntityPlayerMP player) {
        this.player = player;
    }

    private org.kylebeep.legacyconnector.mixin.PlayerAdvancementsPlayerAccess mcc$access() {
        var modern = mcc$modern();
        return modern == null ? null : (org.kylebeep.legacyconnector.mixin.PlayerAdvancementsPlayerAccess) (Object) modern;
    }

    /** 1.12's field {@code progress}: the progress of every advancement the player has started (a snapshot of the modern progress, as views). */
    public static java.util.Map<Advancement, AdvancementProgress> mcc$get$progress(PlayerAdvancements p) {
        java.util.Map<Advancement, AdvancementProgress> out = new java.util.LinkedHashMap<>();
        var access = p.mcc$access();
        if (access != null) access.legacyconnector$progress().forEach((holder, progress) -> out.put(Advancement.mcc$of(holder), new AdvancementProgress(progress)));
        return out;
    }

    /**
     * 1.12's field {@code visible}: the advancements the player is shown. Reads the modern set; adding or removing changes nothing by itself, as in 1.12
     * where only the packet built from {@code visibilityChanged} told the client: 1.21 decides visibility when it updates a tree.
     */
    public static java.util.Set<Advancement> mcc$get$visible(PlayerAdvancements p) {
        var access = p.mcc$access();
        java.util.Set<net.minecraft.advancements.AdvancementHolder> modern = access == null ? java.util.Set.of() : access.legacyconnector$visible();
        return new java.util.AbstractSet<>() {
            @Override
            public java.util.Iterator<Advancement> iterator() {
                var it = java.util.List.copyOf(modern).iterator();
                return new java.util.Iterator<>() {
                    public boolean hasNext() {
                        return it.hasNext();
                    }

                    public Advancement next() {
                        return Advancement.mcc$of(it.next());
                    }
                };
            }

            @Override
            public int size() {
                return modern.size();
            }

            @Override
            public boolean contains(Object o) {
                return o instanceof Advancement a && a.mcc$modern() != null && modern.contains(a.mcc$modern());
            }

            @Override
            public boolean add(Advancement a) {
                return a != null && !contains(a);
            }

            @Override
            public boolean remove(Object o) {
                return contains(o);
            }
        };
    }

    /**
     * 1.12's field {@code visibilityChanged}: an advancement added here has its visibility sent to the player with the next update. 1.21 updates
     * whole trees: adding marks the advancement's tree, and the update asks {@link #shouldBeVisible} (with the coremod hooks) of each advancement in it.
     */
    public static java.util.Set<Advancement> mcc$get$visibilityChanged(PlayerAdvancements p) {
        var access = p.mcc$access();
        return new java.util.AbstractSet<>() {
            @Override
            public java.util.Iterator<Advancement> iterator() {
                return java.util.Collections.emptyIterator();
            }

            @Override
            public int size() {
                return 0;
            }

            @Override
            public boolean add(Advancement a) {
                if (access == null || a == null || a.mcc$modern() == null) return false;
                access.legacyconnector$markForVisibilityUpdate(a.mcc$modern());
                return true;
            }
        };
    }

    /**
     * Whether the advancement is shown to the player: the coremod hooks' answer, else 1.12's rule (it, or one of its children, is done, or it and up to
     * two ancestors are neither hidden nor without display until a done one).
     */
    public boolean shouldBeVisible(Advancement advancement) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.VISIBILITY.active()) {
            Object[] a = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.VISIBILITY.answer(advancement, this);
            if (a != null && a[0] instanceof Boolean b) return b;
        }
        Advancement current = advancement;
        for (int i = 0; current != null && i <= 2; i++) {
            if (i == 0 && mcc$doneSelfOrChild(current)) return true;
            DisplayInfo display = current.getDisplay();
            if (display == null) return false;
            if (getProgress(current).isDone()) return true;
            if (display.isHidden()) return false;
            current = current.getParent();
        }
        return false;
    }

    private boolean mcc$doneSelfOrChild(Advancement advancement) {
        if (getProgress(advancement).isDone()) return true;
        for (Advancement child : advancement.getChildren()) if (mcc$doneSelfOrChild(child)) return true;
        return false;
    }

    public boolean grantCriterion(Advancement advancement, String criterionName) {
        var modern = mcc$modern();
        return modern != null && advancement != null && modern.award(advancement.mcc$modern(), criterionName);
    }

    public boolean revokeCriterion(Advancement advancement, String criterionName) {
        var modern = mcc$modern();
        return modern != null && advancement != null && modern.revoke(advancement.mcc$modern(), criterionName);
    }

    public AdvancementProgress getProgress(Advancement advancement) {
        var modern = mcc$modern();
        if (modern == null || advancement == null) return new AdvancementProgress();
        return new AdvancementProgress(modern.getOrStartProgress(advancement.mcc$modern()));
    }

    /** Sends what changed to the player. */
    public void flushDirty(EntityPlayerMP player) {
        var modern = mcc$modern();
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (modern != null && sp != null) modern.flushDirty(sp);
    }

    /** The player leaves: the game stops listening to the advancement triggers for it. */
    public void dispose() {
        var modern = mcc$modern();
        if (modern != null) modern.stopListening();
    }

    /** Opens a tab of the advancements screen on the client (null clears the selection). */
    public void setSelectedTab(Advancement advancement) {
        var modern = mcc$modern();
        if (modern != null) modern.setSelectedTab(advancement == null ? null : advancement.mcc$modern());
    }

    public void save() {
        var modern = mcc$modern();
        if (modern != null) modern.save();
    }

    public void reload() {
        var modern = mcc$modern();
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (modern != null && server != null) modern.reload(server.getAdvancements());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PlayerAdvancements p && java.util.Objects.equals(p.mcc$modern(), mcc$modern());
    }

    @Override
    public int hashCode() {
        var modern = mcc$modern();
        return modern == null ? 0 : System.identityHashCode(modern);
    }
}
