package org.kylebeep.legacyconnector.core;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A placed mob head changed the way it was up to 1.12.2: one block, whose tile entity held the kind, the turn on the floor and the owner. Now each kind is a
 * block of its own and the turn is a property of it, so the block is replaced.
 */
public final class PlacedHead {
    private static final Block[] FLOOR = {Blocks.SKELETON_SKULL, Blocks.WITHER_SKELETON_SKULL, Blocks.ZOMBIE_HEAD, Blocks.PLAYER_HEAD, Blocks.CREEPER_HEAD,
            Blocks.DRAGON_HEAD};
    private static final Block[] WALL = {Blocks.SKELETON_WALL_SKULL, Blocks.WITHER_SKELETON_WALL_SKULL, Blocks.ZOMBIE_WALL_HEAD, Blocks.PLAYER_WALL_HEAD,
            Blocks.CREEPER_WALL_HEAD, Blocks.DRAGON_WALL_HEAD};

    private PlacedHead() {}

    /** The state of a head of the old kind (0 skeleton, 1 wither skeleton, 2 zombie, 3 player, 4 creeper, 5 dragon), standing or hanging as {@code now} does. */
    public static BlockState ofKind(BlockState now, int kind) {
        if (!(now.getBlock() instanceof AbstractSkullBlock) || kind < 0 || kind >= FLOOR.length) return now;
        return (now.getBlock() instanceof WallSkullBlock ? WALL : FLOOR)[kind].withPropertiesOf(now);
    }

    /** The old number of a head's kind, -1 for one of a later version (a piglin's). */
    public static int kindOf(BlockState state) {
        for (int kind = 0; kind < FLOOR.length; kind++) if (state.is(FLOOR[kind]) || state.is(WALL[kind])) return kind;
        return -1;
    }

    /** The state turned on the floor (0 to 15); one on a wall has no turn. */
    public static BlockState turned(BlockState now, int rotation) {
        return now.hasProperty(SkullBlock.ROTATION) ? now.setValue(SkullBlock.ROTATION, rotation & 15) : now;
    }

    /**
     * Puts the state where the head is, for the clients too but without telling the neighbours, as the tile entity's change told none. Answers the block
     * entity that is there now: another one after a change of kind, which has all the first one had but the owner. One that is no longer in the world is
     * left alone.
     */
    public static SkullBlockEntity put(LevelAccessor level, SkullBlockEntity head, BlockState state) {
        if (level == null) level = head.getLevel();
        var pos = head.getBlockPos();
        if (level == null || state == head.getBlockState() || level.getBlockEntity(pos) != head) return head;
        var held = state.is(head.getBlockState().getBlock()) ? null : head.saveWithoutMetadata(level.registryAccess());
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (!(level.getBlockEntity(pos) instanceof SkullBlockEntity now)) return head;
        if (now == head) now.setBlockState(state); // a chunk being generated keeps its block entity
        else if (held != null) {
            held.remove("profile");
            now.loadWithComponents(held, level.registryAccess());
        }
        return now;
    }

    /**
     * The owner; one known by name only is looked up by it, as the old games did. They took any text for a name, and mods named the owner of a head with a
     * skin of its own after what it shows. The game cannot save a name no player can have, so such a one is left out and the id and the skin stay.
     */
    public static void owner(SkullBlockEntity head, GameProfile owner) {
        head.setOwner(owner == null ? null : resolvable(owner));
    }

    private static ResolvableProfile resolvable(GameProfile owner) {
        var name = Optional.ofNullable(owner.getName()).filter(n -> !n.isEmpty() && StringUtil.isValidPlayerName(n));
        var id = Optional.ofNullable(owner.getId()).filter(i -> !Util.NIL_UUID.equals(i));
        if (name.isPresent() && id.isPresent()) return new ResolvableProfile(owner);
        return name.isEmpty() && id.isEmpty() && owner.getProperties().isEmpty() ? null : new ResolvableProfile(name, id, owner.getProperties());
    }
}
