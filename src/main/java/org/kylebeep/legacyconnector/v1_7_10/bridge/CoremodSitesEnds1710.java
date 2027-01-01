package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/** Ends of methods 1.7.10 mixins are asked at, and the one of a single neighbour update that may be left out. Each is asked where the modern game does the same. */
public final class CoremodSitesEnds1710 {
    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
    private static final Class<?> ENTITY = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> PLAYER = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> TAG = legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound.class;
    private static final Class<?> BOX = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class;
    private static final Class<?> SELECTOR = legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector.class;

    private CoremodSitesEnds1710() {}

    public static void touch() {
        // loads the places (the start reports)
    }

    /** EntityPlayer.writeEntityToNBT and readEntityFromNBT, last thing: what a mod keeps with the player. Values: player, tag. */
    public static final Site PLAYER_WRITTEN = CoremodSites.site("player data written", new Class<?>[] {PLAYER, TAG},
            "net/minecraft/entity/player/EntityPlayer.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V#tail");
    public static final Site PLAYER_LOADED = CoremodSites.site("player data read", new Class<?>[] {PLAYER, TAG},
            "net/minecraft/entity/player/EntityPlayer.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V#tail");

    public static void playerData(Player player, CompoundTag tag, boolean write) {
        Site site = write ? PLAYER_WRITTEN : PLAYER_LOADED;
        if (site.active()) site.fire(EntityBridge.wrap(player), new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag));
    }

    /** The same for a save the mod asks for itself. */
    public static void playerData(Object player, Object tag, boolean write) {
        Site site = write ? PLAYER_WRITTEN : PLAYER_LOADED;
        if (site.active()) site.fire(player, tag);
    }

    /** EntityLivingBase.isOnLadder, its answer. Values: the answer, the entity. */
    public static final Site ON_LADDER = CoremodSites.site("on a ladder (answer)", new Class<?>[] {boolean.class, LIVING},
            "net/minecraft/entity/EntityLivingBase.func_70617_f_()Z#tail").returns(boolean.class);

    public static boolean onLadder(LivingEntity entity, boolean own) {
        if (!ON_LADDER.active()) return own;
        Object view = EntityBridge.wrap(entity);
        return LIVING.isInstance(view) && ON_LADDER.modify(0, own, view) instanceof Boolean b ? b : own;
    }

    /** World.notifyBlockOfNeighborChange: true leaves out telling the block. Values: world, x, y, z of the block that is told, the block that changed. */
    public static final Site NEIGHBOR_MAY = CoremodSites.site("neighbour update of one block (may it)", new Class<?>[] {WORLD, int.class, int.class, int.class,
            legacyconnector.v1_7_10.net.minecraft.block.Block.class}, "net/minecraft/world/World.func_147460_e(IIILnet/minecraft/block/Block;)V#head-cancel").returns(boolean.class);

    /** Whether the block at {@code pos} is not told. 1.7.10 told blocks on the server only, as the game does. */
    public static boolean untold(Level level, BlockPos pos, net.minecraft.world.level.block.Block changed) {
        if (level.isClientSide() || !NEIGHBOR_MAY.active()) return false;
        return NEIGHBOR_MAY.cancels(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(),
                BlockBridge.legacyBlock(changed.defaultBlockState()));
    }

    /** BlockPortal.onEntityCollidedWithBlock: true keeps the entity out of the portal. Values: the block, world, x, y, z, the entity that touches it. */
    public static final Site PORTAL_MAY = CoremodSites.site("touch of a nether portal (may it)", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.Block.class,
            WORLD, int.class, int.class, int.class, ENTITY},
            "net/minecraft/block/BlockPortal.func_149670_a(Lnet/minecraft/world/World;IIILnet/minecraft/entity/Entity;)V#head-cancel").returns(boolean.class);

    /** Whether a hook keeps {@code entity} out of the portal at {@code pos}. Asked on both sides, as 1.7.10 did. */
    public static boolean keptOut(net.minecraft.world.level.block.state.BlockState portal, Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        return PORTAL_MAY.active() && PORTAL_MAY.cancels(BlockBridge.legacyBlock(portal), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level),
                pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
    }

    /** World.getEntitiesWithinAABBExcludingEntity, its list: hooks add to it or answer another. Values: list, world, the entity left out, box, selector. */
    public static final Site ENTITIES_BUT_ONE = CoremodSites.site("entities in a box but one", new Class<?>[] {List.class, WORLD, ENTITY, BOX, SELECTOR},
            "net/minecraft/world/World.func_94576_a(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;Lnet/minecraft/command/IEntitySelector;)Ljava/util/List;#tail")
            .returns(List.class);
    /** World.selectEntitiesWithinAABB, its list. Values: list, world, class, box, selector. */
    public static final Site ENTITIES_OF_CLASS = CoremodSites.site("entities of a class in a box", new Class<?>[] {List.class, WORLD, Class.class, BOX, SELECTOR},
            "net/minecraft/world/World.func_82733_a(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;Lnet/minecraft/command/IEntitySelector;)Ljava/util/List;#tail")
            .returns(List.class);

    private static final ThreadLocal<Boolean> ASKING = new ThreadLocal<>();

    /** Runs a mod's own search: the game's search below it does not ask the hooks a second time. */
    public static List<?> searched(Site site, java.util.function.Supplier<List<?>> search, Object... values) {
        boolean outer = ASKING.get() == null;
        List<?> found;
        if (outer) ASKING.set(Boolean.TRUE);
        try {
            found = search.get();
            return outer && site.active() ? asked(site, found, values) : found;
        } finally {
            if (outer) ASKING.remove();
        }
    }

    /** What the hooks make of the list; one the game found already is not in it twice (its reach is wider than 1.7.10's was). */
    private static List<?> asked(Site site, List<?> found, Object... values) {
        Object[] all = new Object[values.length + 1];
        all[0] = new ArrayList<Object>(found);
        System.arraycopy(values, 0, all, 1, values.length);
        if (!(site.modify(0, all) instanceof List<?> answer)) return found;
        var once = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        List<Object> out = new ArrayList<>();
        for (Object o : answer) if (o != null && once.add(o)) out.add(o);
        return out;
    }

    /** {@link #ENTITIES_BUT_ONE} for the game's own search (what stands in the way, what is looked at). */
    public static List<net.minecraft.world.entity.Entity> found(Level level, net.minecraft.world.entity.Entity except, AABB box,
            Predicate<? super net.minecraft.world.entity.Entity> wanted, List<net.minecraft.world.entity.Entity> found) {
        if (!ENTITIES_BUT_ONE.active() || ASKING.get() != null) return found;
        ASKING.set(Boolean.TRUE);
        try {
            List<Object> none = new ArrayList<>();
            legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector = new Wanted(wanted);
            Object answer = ENTITIES_BUT_ONE.modify(0, none, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), except == null ? null : EntityBridge.wrap(except),
                    legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(box), selector);
            if (!(answer instanceof List<?> more) || more.isEmpty()) return found;
            List<net.minecraft.world.entity.Entity> out = new ArrayList<>(found);
            for (Object o : more) {
                var entity = o instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e ? e.mcc$entity() : null;
                if (entity != null && entity != except && !out.contains(entity) && wanted.test(entity)) out.add(entity);
            }
            return out;
        } finally {
            ASKING.remove();
        }
    }

    private static final class Wanted implements legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector {
        private final Predicate<? super net.minecraft.world.entity.Entity> wanted;

        Wanted(Predicate<? super net.minecraft.world.entity.Entity> wanted) {
            this.wanted = wanted;
        }

        @Override
        public boolean isEntityApplicable(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
            return entity != null && entity.mcc$entity() != null && wanted.test(entity.mcc$entity());
        }
    }
}
