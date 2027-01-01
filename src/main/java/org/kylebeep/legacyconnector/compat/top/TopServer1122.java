package org.kylebeep.legacyconnector.compat.top;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ProbeMode;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.ProbeHitData;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.ProbeHitEntityData;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server half of the The One Probe -> Jade bridge: for the block or entity a player looks at it wraps the modern objects as legacy ones, runs
 * {@link TopBridge1122}'s providers and returns the tags for Jade's server data ({@link #KEY} is the probe info), or null when no provider had anything to
 * say. Jade-independent, so a server test can call it with a fake player.
 */
public final class TopServer1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TheOneProbe");
    /** Key of the probe tree in Jade's server data. */
    public static final String KEY = "mcc_top_1122";
    /** Key beside it: an override wrote the standard part itself. */
    public static final String REPLACED = "mcc_top_1122_replaced";
    /** Key beside it: the settings mods turned off, comma separated ({@link TopBridge1122#turnedOff}). */
    public static final String OFF = "mcc_top_1122_off";

    /** Key beside it: for each part of the box the mods it is from, comma separated. */
    public static final String MODS = "mcc_top_1122_mods";

    private TopServer1122() {}

    /** TOP's extended mode is the one the player gets by sneaking. */
    public static ProbeMode modeOf(Player player) {
        return player != null && player.isShiftKeyDown() ? ProbeMode.EXTENDED : ProbeMode.NORMAL;
    }

    /** Whether a legacy block at {@code state} is one the providers apply to. */
    public static boolean appliesToBlock(BlockState state) {
        Block block = StatesBridge1122.legacyBlock(state);
        return block != null && TopBridge1122.appliesToBlock(block);
    }

    public static boolean appliesToEntity(net.minecraft.world.entity.Entity modern) {
        if (TopBridge1122.anyForEntities()) return true; // of the game's own entities too
        return modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 && EntityBridge1122.wrap(modern) instanceof Entity e
                && TopBridge1122.appliesToEntity(e);
    }

    public static CompoundTag blockData(Player player, Level level, BlockPos pos, BlockState state, Direction side, Vec3 hit,
            net.minecraft.world.item.ItemStack picked) {
        Block block = StatesBridge1122.legacyBlock(state);
        if (block == null || !TopBridge1122.appliesToBlock(block)) return null;
        try {
            EntityPlayer legacyPlayer = EntityBridge1122.wrap(player) instanceof EntityPlayer p ? p : null;
            var world = WorldBridge1122.wrap(level);
            var legacyState = StatesBridge1122.toLegacy(state);
            ItemStack pick = picked == null || picked.isEmpty() ? ItemStack.EMPTY : Stacks1122.fromModern(picked);
            var data = new ProbeHitData(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ()),
                    new Vec3d(hit.x, hit.y, hit.z), EnumFacing.byIndex(side == null ? 1 : side.get3DDataValue()), pick);
            return encode(TopBridge1122.lookAtBlock(modeOf(player), legacyPlayer, world, legacyState, data, block), level.registryAccess());
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("The One Probe data for {} failed: {}", pos, e.toString());
            return null;
        }
    }

    public static CompoundTag entityData(Player player, Level level, net.minecraft.world.entity.Entity modern, Vec3 hit) {
        if (!(EntityBridge1122.wrap(modern) instanceof Entity entity) || !TopBridge1122.appliesToEntity(entity)) return null;
        try {
            EntityPlayer legacyPlayer = EntityBridge1122.wrap(player) instanceof EntityPlayer p ? p : null;
            var world = WorldBridge1122.wrap(level);
            var data = new ProbeHitEntityData(hit == null ? Vec3d.ZERO : new Vec3d(hit.x, hit.y, hit.z));
            return encode(TopBridge1122.lookAtEntity(modeOf(player), legacyPlayer, world, entity, data), level.registryAccess());
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("The One Probe data for {} failed: {}", modern, e.toString());
            return null;
        }
    }

    /** The tags to put in Jade's server data; null when the look gave nothing. */
    public static CompoundTag encode(TopBridge1122.Look look, HolderLookup.Provider registries) {
        List<String> mods = new ArrayList<>();
        TopNode node = TopBridge1122.toNode(look, new Stacks(registries), mods);
        if (node == null && !look.replaced() && look.off().isEmpty()) return null;
        CompoundTag data = new CompoundTag();
        if (node != null) {
            data.put(KEY, TopNode.encode(node));
            ListTag from = new ListTag();
            for (String mod : mods) from.add(StringTag.valueOf(mod));
            data.put(MODS, from);
        }
        if (look.replaced()) data.putBoolean(REPLACED, true);
        if (!look.off().isEmpty()) data.putString(OFF, String.join(",", look.off()));
        return data;
    }

    /** Saves stacks with the level's registries (the client parses them with its own). */
    public static final class Stacks implements TopBridge1122.StackEncoder {
        private final HolderLookup.Provider registries;

        public Stacks(HolderLookup.Provider registries) {
            this.registries = registries;
        }

        @Override
        public CompoundTag encode(ItemStack stack) {
            if (stack == null || stack.isEmpty()) return null;
            net.minecraft.world.item.ItemStack modern = Stacks1122.toModern(stack);
            if (modern.isEmpty()) return null;
            Tag tag = modern.copyWithCount(1).save(registries); // a saved stack holds 99 at most
            return tag instanceof CompoundTag c ? c : null;
        }

        @Override
        public CompoundTag portrait(Entity entity) {
            if (entity == null || entity instanceof EntityPlayer || entity.mcc$entity == null) return null;
            CompoundTag tag = new CompoundTag();
            entity.mcc$entity.saveWithoutId(tag);
            if (tag.sizeInBytes() > TopNode.MAX_CUSTOM / 2) tag = new CompoundTag(); // then a plain one of its kind
            tag.putString("id", String.valueOf(net.minecraft.world.entity.EntityType.getKey(entity.mcc$entity.getType())));
            return tag;
        }
    }
}
