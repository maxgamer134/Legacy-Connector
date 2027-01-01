package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.BreakExperience;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockHostBase;

/**
 * When Forge (to 1.20.1) asked a block for its experience. A player's break: {@code getExpDrop} with the break event, while the block and its block entity were
 * still there, and {@code spawnAfterBreak} with {@code false} at the end. Every other break (an explosion, a piston, water, a machine) called only
 * {@code spawnAfterBreak}, from 1.19 on with {@code true}. In 1.20.1 the game's own method then asked the block's {@code getExpDrop}
 * ({@code ForgeHooks.dropXpForBlock}). In the versions before, Forge had taken the experience out of the ores, the redstone ore and the spawner there, so such
 * a break gave none unless the mod's own {@code spawnAfterBreak} did. NeoForge asks {@code getExpDrop} for the drops of both, when the block is gone, and
 * passes {@code false} to both. A hosted block of a 1.12.2 mod is asked in time the same way.
 */
public final class BlockExperience1201 {
    private BlockExperience1201() {}

    private static final ClassValue<Boolean> OWN_EXPERIENCE = own("getExpDrop", int.class, () -> new Class<?>[] {BlockState.class, LevelAccessor.class,
            BlockPos.class, BlockEntity.class, Entity.class, ItemStack.class});
    private static final ClassValue<Boolean> OWN_AFTER_BREAK = own("spawnAfterBreak", void.class, () -> new Class<?>[] {BlockState.class, ServerLevel.class,
            BlockPos.class, ItemStack.class, boolean.class});

    /** The parameters are named on first use: this class may be loaded before the game's may. */
    private static ClassValue<Boolean> own(String name, Class<?> returns, Supplier<Class<?>[]> params) {
        return new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                OwnMethods1201.Own own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, name, returns, params.get());
                return own != null && LegacyCallers.fromTranslatedJar(own.owner());
            }
        };
    }

    private record Asked(Level level, BlockPos pos, Block block, int experience) {}

    /** The block a player is breaking right now. */
    private static final ThreadLocal<Asked> ASKED = new ThreadLocal<>();

    /** A player's break of the block at {@code pos}: a block with an answer of its own is asked first. */
    public static boolean breaking(ServerLevel level, BlockPos pos, Player player, BooleanSupplier destroy) {
        BlockState state = level.getBlockState(pos);
        if (player.isCreative()) return destroy.getAsBoolean();
        if (state.getBlock() instanceof Legacy1122BlockHostBase host) {
            Integer experience = host.mcc$core().experienceBefore(state, level, pos, player);
            return experience == null ? destroy.getAsBoolean() : asked(level, pos, state.getBlock(), experience, destroy);
        }
        if (!OWN_EXPERIENCE.get(state.getBlock().getClass())) return destroy.getAsBoolean();
        return asked(level, pos, state.getBlock(), BreakExperience.of(player, level, pos, state), destroy);
    }

    static boolean asked(Level level, BlockPos pos, Block block, int experience, BooleanSupplier destroy) {
        Asked before = ASKED.get(); // a break event's listener may break further blocks
        ASKED.set(new Asked(level, pos.immutable(), block, experience));
        try {
            return destroy.getAsBoolean();
        } finally {
            if (before == null) ASKED.remove();
            else ASKED.set(before);
        }
    }

    /** What the block answered before its break began, or null when none is going on there. */
    public static Integer asked(LevelAccessor level, BlockPos pos, Block block) {
        Asked asked = ASKED.get();
        return asked != null && asked.level == level && asked.block == block && asked.pos.equals(pos) ? asked.experience : null;
    }

    /** As {@link #asked}, for 1.12.2's break event, which knows the legacy block and its own world. */
    public static Integer askedOf(Supplier<Level> level, BlockPos pos, Object legacy) {
        Asked asked = ASKED.get();
        return asked != null && asked.pos.equals(pos) && asked.block instanceof Legacy1122BlockHostBase host && host.mcc$core().isOf(legacy)
                && level.get() == asked.level ? asked.experience : null;
    }

    /** The experience among a block's drops, in place of NeoForge's question. */
    public static int ofDrops(BlockState state, LevelAccessor level, BlockPos pos, BlockEntity blockEntity, Entity breaker, ItemStack tool, IntSupplier original) {
        Block block = state.getBlock();
        if (!(breaker instanceof Player)) return withoutAPlayer(block.getClass(), BuiltInRegistries.BLOCK.getKey(block).getNamespace(), original);
        return mined(asked(level, pos, block), original);
    }

    /** A player's break: the answer from before it, if the block was asked. */
    static int mined(Integer asked, IntSupplier original) {
        return asked != null ? asked : original.getAsInt();
    }

    static int withoutAPlayer(Class<?> block, String namespace, IntSupplier original) {
        return hosted(block) ? 0 : unmined(forgeOf(block, namespace), original);
    }

    /** A block of a mod for 1.12.2 or before: only Forge's break event, which is a player's, asked it ({@code BlockEvent.BreakEvent}). */
    private static boolean hosted(Class<?> block) {
        return LegacyBlockHostBase.class.isAssignableFrom(block) || Legacy1122BlockHostBase.class.isAssignableFrom(block);
    }

    /** A break without a player, of a block whose mod was written with the Forge of {@code version} (empty: none of a translated mod). */
    static int unmined(String version, IntSupplier original) {
        return onlyForPlayers(version) ? 0 : original.getAsInt();
    }

    /** 1.13.2 to 1.19: Forge gave a block's experience to a player's break only. */
    static boolean onlyForPlayers(String version) {
        String[] parts = version.split("\\.");
        if (parts.length < 2 || !parts[0].equals("1")) return false;
        try {
            int minor = Integer.parseInt(parts[1]);
            return minor >= 13 && minor <= 19;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** The Forge the block's mod was written with; {@code new DropExperienceBlock(...)} is told by the name it is registered under. */
    static String forgeOf(Class<?> block, String namespace) {
        if (!block.getName().startsWith("net.minecraft.")) return LegacyCallers.forgeOf(block);
        return namespace.equals("minecraft") ? "" : LegacyCallers.forgeOf(namespace);
    }

    private static final class AfterBreak {
        boolean games;
    }

    private static final ThreadLocal<AfterBreak> AFTER_BREAK = new ThreadLocal<>();

    /** Whether {@code spawnAfterBreak} is a translated mod's that Forge told to give the experience. */
    public static boolean gives(BlockState state, Entity breaker) {
        return !(breaker instanceof Player) && OWN_AFTER_BREAK.get(state.getBlock().getClass());
    }

    /** Runs such a {@code spawnAfterBreak}: true when it handed on to the game's, which gave the experience that is among the drops. */
    public static boolean giving(Runnable spawnAfterBreak) {
        AfterBreak before = AFTER_BREAK.get();
        AfterBreak now = new AfterBreak();
        AFTER_BREAK.set(now);
        try {
            spawnAfterBreak.run();
        } finally {
            if (before == null) AFTER_BREAK.remove();
            else AFTER_BREAK.set(before);
        }
        return now.games;
    }

    /** The flag of {@code super.spawnAfterBreak(state, level, pos, tool, dropExperience)} in a translated block: the game's own gives none any more. */
    public static boolean above(boolean dropExperience) {
        AfterBreak now = AFTER_BREAK.get();
        if (now != null && dropExperience) now.games = true;
        return dropExperience;
    }
}
