package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.kylebeep.legacyconnector.core.BodiedClip;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Methods of 1.12.2 that mixins take as a whole: a handler at the start that looks, leaves the method out or answers in its place, and one at the end that
 * looks or answers anew. Each is asked where the modern game does the same.
 */
public final class CoremodSitesWhole1122 {
    private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> BLOCK = legacyconnector.v1_12_2.net.minecraft.block.Block.class;
    private static final Class<?> VEC = legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class;
    private static final Class<?> HIT = legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.class;
    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;

    private CoremodSitesWhole1122() {}

    public static void touch() {
        // loads the places (the start reports)
    }

    /** All places of one method. The loader reads the methods from this class' code: each is named in full by a constant. */
    public static final class Whole {
        public final Site looks, leavesOut, answers, changes, ends;

        /** {@code value}: what the method answers, null for nothing; {@code offered}: the object the method is called on and its arguments. */
        Whole(String label, String method, Class<?> value, Class<?>... offered) {
            looks = CoremodSites.site(label + " (start)", offered, CoremodSites.withSwapped(method + "#head", method + "#after:aload 0")).returns(void.class);
            leavesOut = CoremodSites.site(label + " (may it)", offered, CoremodSites.withSwapped(method + "#head-cancel")).returns(boolean.class);
            ends = CoremodSites.site(label + " (end)", offered, CoremodSites.withSwapped(method + "#tail")).returns(void.class);
            if (value == null) {
                answers = changes = null;
                return;
            }
            Class<?>[] all = new Class<?>[offered.length + 1];
            all[0] = value;
            System.arraycopy(offered, 0, all, 1, offered.length);
            answers = CoremodSites.site(label + " (answered)", offered, CoremodSites.withSwapped(method + "#head-result")).returns(Object[].class);
            changes = CoremodSites.site(label + " (answer)", all, CoremodSites.withSwapped(method + "#tail")).returns(value);
        }

        /** Whether any hook is listed (known from the start). */
        public boolean listed() {
            return looks.listed() || leavesOut.listed() || ends.listed() || answers != null && (answers.listed() || changes.listed());
        }

        public boolean active() {
            return looks.active() || leavesOut.active() || ends.active() || answers != null && (answers.active() || changes.active());
        }

        /** The start of a method without an answer: whether a hook leaves it out. */
        public boolean starts(Object... values) {
            if (looks.active()) looks.fire(values);
            return leavesOut.active() && leavesOut.cancels(values);
        }

        public void ends(Object... values) {
            if (ends.active()) ends.fire(values);
        }

        /** The whole call of a method that only answers: {@code own} is the game's answer, and what the hooks make of it is returned. */
        public Object answer(Object own, Object... values) {
            starts(values);
            Object[] instead = answers.active() ? answers.result(values) : null;
            if (instead != null) return instead[0];
            Object answer = own;
            if (changes.active()) {
                Object[] all = new Object[values.length + 1];
                all[0] = own;
                System.arraycopy(values, 0, all, 1, values.length);
                answer = changes.modify(0, all);
            }
            ends(values);
            return answer;
        }

        public int failures() {
            int n = looks.failureCount() + leavesOut.failureCount() + ends.failureCount();
            return answers == null ? n : n + answers.failureCount() + changes.failureCount();
        }
    }

    // ---- World.rayTraceBlocks

    /** Values: the world, from, to, whether it stops at liquids, whether it passes blocks without a box, whether it tells the last block passed. */
    public static final Whole RAY = new Whole("block ray trace", "net/minecraft/world/World.func_147447_a(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;ZZZ)"
            + "Lnet/minecraft/util/math/RayTraceResult;", HIT, WORLD, VEC, VEC, boolean.class, boolean.class, boolean.class);

    /** {@link #RAY} for the modern game's trace through a level; {@code block} and {@code fluid}: what the trace asks of them. */
    public static BlockHitResult clip(Level level, ClipContext context, ClipContext.Block block, ClipContext.Fluid fluid, BlockHitResult hit) {
        if (hit == null || !RAY.active() || !gameThread(level)) return hit;
        var own = hit.getType() == HitResult.Type.MISS ? null : legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.mcc$of(hit);
        Object answer = RAY.answer(own, WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(context.getFrom()),
                legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(context.getTo()), fluid != ClipContext.Fluid.NONE,
                block == ClipContext.Block.COLLIDER || context instanceof BodiedClip, false);
        if (answer == own) return hit;
        if (answer instanceof legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult r && r.mcc$modern() instanceof BlockHitResult b) return b;
        return BlockHitResult.miss(context.getTo(), hit.getDirection(), BlockPos.containing(context.getTo()));
    }

    // ---- World.neighborChanged, WorldServer.tick

    /** Values: the world, the block told, the block that changed, where that is. */
    public static final Whole NEIGHBOUR = new Whole("neighbour changed",
            "net/minecraft/world/World.func_190524_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/Block;Lnet/minecraft/util/math/BlockPos;)V", null,
            WORLD, BLOCK_POS, BLOCK, BLOCK_POS);
    /** Value: the world. */
    public static final Whole WORLD_TICK = new Whole("server world tick", "net/minecraft/world/WorldServer.func_72835_b()V", null,
            legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class);

    /** {@link #NEIGHBOUR}: {@code tells} is run unless a hook leaves it out. */
    public static void neighbour(Level level, BlockPos pos, net.minecraft.world.level.block.Block changed, BlockPos from, Runnable tells) {
        if (!NEIGHBOUR.active() || !gameThread(level)) {
            tells.run();
            return;
        }
        BlockState state = changed.defaultBlockState();
        var legacy = StatesBridge1122.toLegacy(state);
        Object[] a = {WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable()), legacy == null ? null : legacy.getBlock(),
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(from.immutable())};
        if (NEIGHBOUR.starts(a)) return;
        tells.run();
        NEIGHBOUR.ends(a);
    }

    /** {@link #WORLD_TICK}, last thing. */
    public static void ticked(ServerLevel level) {
        if (WORLD_TICK.active()) WORLD_TICK.ends(WorldBridge1122.wrap(level));
    }

    // ---- Entity.isImmuneToFire

    /** Value: the entity. */
    public static final Whole FIRE = new Whole("fire immunity", "net/minecraft/entity/Entity.func_70045_F()Z", boolean.class, ENTITY);

    /** {@link #FIRE} for an entity of a running world. */
    public static boolean fireImmune(net.minecraft.world.entity.Entity entity, boolean own) {
        if (!FIRE.active() || entity.level() == null || !gameThread(entity.level())) return own;
        Object view = EntityBridge1122.wrap(entity);
        return view != null && FIRE.answer(own, view) instanceof Boolean b ? b : own;
    }

    // ---- writeEntityToNBT and readEntityFromNBT of an entity's classes

    /** What one class of entities writes and reads: what a mod keeps with them. Values: the entity, the tag. */
    public static final class Saved {
        private static final Class<?> TAG = legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound.class;
        public static final Whole LIVING_WRITES = new Whole("saving an EntityLivingBase", "net/minecraft/entity/EntityLivingBase.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class, TAG);
        public static final Whole LIVING_READS = new Whole("loading an EntityLivingBase", "net/minecraft/entity/EntityLivingBase.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class, TAG);
        public static final Whole MOB_WRITES = new Whole("saving an EntityLiving", "net/minecraft/entity/EntityLiving.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, TAG);
        public static final Whole MOB_READS = new Whole("loading an EntityLiving", "net/minecraft/entity/EntityLiving.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, TAG);
        public static final Whole PLAYER_WRITES = new Whole("saving an EntityPlayer", "net/minecraft/entity/player/EntityPlayer.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, TAG);
        public static final Whole PLAYER_READS = new Whole("loading an EntityPlayer", "net/minecraft/entity/player/EntityPlayer.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, TAG);
        public static final Whole SERVER_PLAYER_WRITES = new Whole("saving an EntityPlayerMP", "net/minecraft/entity/player/EntityPlayerMP.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class, TAG);
        public static final Whole SERVER_PLAYER_READS = new Whole("loading an EntityPlayerMP", "net/minecraft/entity/player/EntityPlayerMP.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class, TAG);
        public static final Whole VILLAGER_WRITES = new Whole("saving an EntityVillager", "net/minecraft/entity/passive/EntityVillager.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, TAG);
        public static final Whole VILLAGER_READS = new Whole("loading an EntityVillager", "net/minecraft/entity/passive/EntityVillager.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V", null,
                legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, TAG);

        private Saved() {}

        static void touch() {
            // loads the places
        }

        /** The start: whether a hook leaves the method out. */
        public static boolean starts(Whole place, net.minecraft.world.entity.Entity entity, net.minecraft.nbt.CompoundTag tag) {
            return place.active() && place.starts(EntityBridge1122.wrap(entity), new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
        }

        public static void ends(Whole place, net.minecraft.world.entity.Entity entity, net.minecraft.nbt.CompoundTag tag) {
            if (place.active()) place.ends(EntityBridge1122.wrap(entity), new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
        }
    }

    private static boolean gameThread(Level level) {
        var server = level.getServer();
        return server != null ? server.isSameThread() : level.isClientSide() && net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && Client.thread();
    }

    /** What only a client has. */
    public static final class Client {
        private Client() {}

        static void touch() {
            // loads the places
        }

        static boolean thread() {
            return net.minecraft.client.Minecraft.getInstance().isSameThread();
        }

        /** Render.getTeamColor: the colour of an entity's outline. Values: the entity, its renderer. */
        public static final Whole OUTLINE = new Whole("outline colour", "net/minecraft/client/renderer/entity/Render.func_188298_c(Lnet/minecraft/entity/Entity;)I",
                int.class, ENTITY, legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render.class);

        /** {@link #OUTLINE} for an entity the modern game draws with one. */
        public static int outline(net.minecraft.world.entity.Entity entity, int own) {
            if (!OUTLINE.active() || !(EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity view)) return own;
            return OUTLINE.answer(own, view, legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$instance().mcc$rendererOf(view)) instanceof Integer c
                    ? c : own;
        }
    }
}
