package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.ItemDye;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.core.OldLevelEvents;

/**
 * 1.12.2's world effects ({@code World.playEvent}, {@code SPacketEffect}) as modern level events. The numbers are mostly the same; the switch of
 * {@code RenderGlobal.playEvent} was compared case by case with 1.21.1's {@code LevelRenderer.levelEvent}. A number 1.12.2 did not know showed nothing
 * and is not passed on: 1.21.1 gave several of them a meaning (1048 is a skeleton that turns into a stray).
 */
public final class LevelEvents1122 {
    private LevelEvents1122() {}

    /** {type, data} of the modern event (or of the layer's own, {@link OldLevelEvents}), or null when 1.12.2 showed nothing. */
    public static int[] toModern(LevelAccessor level, int type, int data) {
        return switch (type) {
            case 1000, 1001, 1002, 1004, 1015, 1016, 1017, 1018, 1019, 1020, 1021, 1022, 1024, 1025, 1026, 1027, 1029, 1030, 1031, 1032, 1033, 1034, 1035,
                    2002, 2003, 2004, 2007, 3000, 3001 -> new int[] {type, data};
            // gone: the ender eye, doors, gates and trapdoors, the growth particles; 2000's data was no direction but an offset
            case 1003, 1005, 1006, 1007, 1008, 1011, 1012, 1013, 1014, 1036, 1037, 2000, 2005 -> new int[] {OldLevelEvents.V1122 | type, data};
            case 1009 -> new int[] {1009, 0}; // the data chooses between two sounds now
            case 1010 -> record(level, data);
            case 2001 -> new int[] {2001, state(data)};
            case 2006 -> new int[] {2006, 1}; // the dragon fireball's sound is asked for by the data now
            default -> null;
        };
    }

    /** The disc's item id (anything else stops the record) becomes the jukebox song's registry id, and stopping has a number of its own. */
    private static int[] record(LevelAccessor level, int item) {
        int song = item == 0 ? -1 : Records1122.songId(level, item);
        return song < 0 ? new int[] {1011, 0} : new int[] {1010, song};
    }

    /** {type, data} 1.12.2 had for a level event of today, or null for one it did not know. */
    public static int[] toLegacy(Level level, int type, int data) {
        if ((type & 0xFFFF0000) == OldLevelEvents.V1122) return new int[] {type & 0xFFFF, data};
        return switch (type) {
            case 1010 -> {
                int disc = Records1122.discOf(level, data);
                yield disc == 0 ? null : new int[] {1010, disc};
            }
            case 1011 -> new int[] {1010, 0};
            case 2001 -> {
                var broken = StatesBridge1122.toLegacy(net.minecraft.world.level.block.Block.stateById(data));
                yield broken == null ? null : new int[] {2001, Block.getStateId(broken)};
            }
            case 1009, 2006 -> new int[] {type, 0};
            default -> toModern(level, type, data) == null ? null : new int[] {type, data};
        };
    }

    private static int state(int legacy) {
        try {
            return net.minecraft.world.level.block.Block.getId(StatesBridge1122.toModern(Block.getStateById(legacy)));
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** What 1.12.2 showed for the effects 1.21.1 dropped; on the client, through {@link OldLevelEvents#show}. */
    public static void show(Level level, int type, net.minecraft.core.BlockPos pos, int data) {
        SoundEvent door = door(type);
        if (door != null) OldLevelEvents.door(level, pos, door);
        else if (type == 1003) level.playLocalSound(pos, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 1.0F, 1.2F, false);
        else if (type == 2000) OldLevelEvents.smoke(level, pos, data);
        else if (type == 2005) ItemDye.spawnBonemealParticles(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), data);
    }

    static SoundEvent door(int type) {
        return switch (type) {
            case 1005 -> SoundEvents.IRON_DOOR_OPEN;
            case 1011 -> SoundEvents.IRON_DOOR_CLOSE;
            case 1006 -> SoundEvents.WOODEN_DOOR_OPEN;
            case 1012 -> SoundEvents.WOODEN_DOOR_CLOSE;
            case 1007 -> SoundEvents.WOODEN_TRAPDOOR_OPEN;
            case 1013 -> SoundEvents.WOODEN_TRAPDOOR_CLOSE;
            case 1008 -> SoundEvents.FENCE_GATE_OPEN;
            case 1014 -> SoundEvents.FENCE_GATE_CLOSE;
            case 1036 -> SoundEvents.IRON_TRAPDOOR_CLOSE;
            case 1037 -> SoundEvents.IRON_TRAPDOOR_OPEN;
            default -> null;
        };
    }
}
