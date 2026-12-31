package org.kylebeep.legacyconnector.v1_7_10.bridge;

import org.kylebeep.legacyconnector.core.OldLevelEvents;

/**
 * 1.7.10 world effect ids ({@code playAuxSFX}, {@code S28PacketEffect}) to modern level events. Most sounds were
 * renumbered and the block-break effect's data changed from {@code id + (meta << 12)} to the modern block state id. The effects the
 * modern game dropped or shows another way go out under the layer's own numbers ({@link OldLevelEvents}) and are shown by {@link #show}.
 */
public final class LevelEvents1710 {
    private LevelEvents1710() {}

    /** {type, data} of the modern event, or null when the legacy effect has no modern counterpart. */
    public static int[] toModern(int type, int data) {
        return toModern(null, type, data);
    }

    /** As {@link #toModern(int, int)}; {@code level} (may be null) resolves the song of a record, a registry id since 1.21. */
    public static int[] toModern(net.minecraft.world.level.LevelAccessor level, int type, int data) {
        return toModern(level, null, type, data);
    }

    /** With the place of the effect (may be null), which tells the block of 2001 when its number is one 1.7.10 did not have. */
    public static int[] toModern(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, int type, int data) {
        return switch (type) {
            case 1000 -> new int[] {1000, data};
            case 1001 -> new int[] {1001, data};
            case 1002 -> new int[] {1002, data};
            case 1003 -> own(type, data);
            case 1004 -> new int[] {1009, 0}; // the data chooses between two sounds now
            case 1005 -> record(level, data);
            case 1007 -> new int[] {1015, data};
            case 1008 -> new int[] {1016, data};
            case 1009 -> new int[] {1018, data};
            case 1010 -> new int[] {1019, data};
            case 1011 -> new int[] {1020, data};
            case 1012 -> new int[] {1021, data};
            case 1014 -> new int[] {1024, data};
            case 1015 -> new int[] {1025, data};
            case 1016 -> new int[] {1026, data};
            case 1017 -> new int[] {1027, data};
            case 1020 -> new int[] {1029, data};
            case 1021 -> new int[] {1030, data};
            case 1022 -> new int[] {1031, data};
            case 2000, 2005, 2006 -> own(type, data); // 1.21.1 has another 2006
            case 2001 -> blockBreak(level, pos, data);
            case 2002 -> potion(data);
            case 2003 -> new int[] {2003, data};
            case 2004 -> new int[] {2004, data};
            default -> null;
        };
    }

    /** The number of an effect every player hears wherever they are ({@code playBroadcastSound}), or -1: 1.7.10 knew these two. */
    public static int broadcast(int type) {
        return switch (type) {
            case 1013 -> 1023; // the wither's spawn
            case 1018 -> 1028; // the dragon's death
            default -> -1;
        };
    }

    /** {type, data} 1.7.10 had for a level event of today, or null for one it did not know or whose data says something else (the colour of a splash). */
    public static int[] toLegacy(net.minecraft.world.level.Level level, int type, int data) {
        if ((type & 0xFFFF0000) == OldLevelEvents.V1710) return new int[] {type & 0xFFFF, data};
        return switch (type) {
            case 1000, 1001, 1002, 2003, 2004 -> new int[] {type, data};
            case 1009 -> new int[] {1004, 0};
            case 1010 -> {
                int disc = Records1710.discOf(level, data);
                yield disc == 0 ? null : new int[] {1005, disc};
            }
            case 1011 -> new int[] {1005, 0};
            case 1015, 1016 -> new int[] {type - 8, data};
            case 1018, 1019, 1020, 1021 -> new int[] {type - 9, data};
            case 1024, 1025, 1026, 1027 -> new int[] {type - 10, data};
            case 1029, 1030, 1031 -> new int[] {type - 9, data};
            case 2001 -> {
                var state = net.minecraft.world.level.block.Block.stateById(data);
                yield new int[] {2001, legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(BlockBridge.legacyBlock(state)) + (BlockBridge.legacyMeta(state) << 12)};
            }
            default -> null;
        };
    }

    /** The 1.7.10 number of an effect every player hears, or -1. */
    public static int broadcastOf(int modern) {
        return modern == 1023 ? 1013 : modern == 1028 ? 1018 : -1;
    }

    private static int[] own(int type, int data) {
        return new int[] {OldLevelEvents.V1710 | type, data};
    }

    /** What 1.7.10 showed for the effects 1.21.1 dropped; on the client, through {@link OldLevelEvents#show}. */
    public static void show(net.minecraft.world.level.Level level, int type, net.minecraft.core.BlockPos pos, int data) {
        switch (type) {
            // a door that opened or closed: 1.7.10 did not say which and played either sound by chance (World.playToggleSound knows for a block it can see)
            case 1003 -> OldLevelEvents.door(level, pos, Math.random() < 0.5D ? net.minecraft.sounds.SoundEvents.WOODEN_DOOR_OPEN
                    : net.minecraft.sounds.SoundEvents.WOODEN_DOOR_CLOSE);
            case 2000 -> OldLevelEvents.smoke(level, pos, data);
            case 2005 -> legacyconnector.v1_7_10.net.minecraft.item.ItemDye.func_150918_a(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level),
                    pos.getX(), pos.getY(), pos.getZ(), data);
            case 2006 -> landing(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), data);
            default -> { }
        }
    }

    /** The dust of the block something fell on, {@code data} blocks deep beyond the three that do no harm. */
    static void landing(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int data) {
        var block = world.getBlock(x, y, z);
        if (block == null || block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.air) return;
        double force = Math.min(landingForce(data), 2.5D);
        int count = (int) (150.0D * force);
        java.util.Random random = world.rand;
        String name = "blockdust_" + legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(block) + "_" + world.getBlockMetadata(x, y, z);
        for (int i = 0; i < count; i++) {
            float angle = random.nextFloat() * 6.2831855F;
            double spread = random.nextFloat() * 0.25F + 0.75F;
            double up = 0.20000000298023224D + force / 100.0D;
            double vx = net.minecraft.util.Mth.cos(angle) * 0.2F * spread * spread * (force + 0.2D);
            double vz = net.minecraft.util.Mth.sin(angle) * 0.2F * spread * spread * (force + 0.2D);
            world.spawnParticle(name, x + 0.5F, y + 1.0F, z + 0.5F, vx, up, vz);
        }
    }

    static double landingForce(int data) {
        return Math.min(0.2F + data / 15.0F, 10.0F);
    }

    /** 1005: a legacy record's item id (anything else stops the record) becomes the modern "play jukebox song" event, whose data is the song's registry id. */
    private static int[] record(net.minecraft.world.level.LevelAccessor level, int legacyItemId) {
        int song = legacyItemId == 0 ? -1 : Records1710.songId(level, legacyItemId);
        return song < 0 ? new int[] {1011, 0} : new int[] {1010, song};
    }

    /** The blocks whose numbers a thread asked for last, each once, the newest first. */
    private static final class Asked {
        final legacyconnector.v1_7_10.net.minecraft.block.Block[] blocks = new legacyconnector.v1_7_10.net.minecraft.block.Block[8];
        final int[] ids = new int[8];
    }

    private static final ThreadLocal<Asked> ASKED = ThreadLocal.withInitial(Asked::new);
    private static volatile boolean anyAsked;

    /**
     * Notes the block whose number a mod asks for ({@code Block.getIdFromBlock}), from the first one on that is above those of 1.7.10. Between the question
     * and the effect the mod takes the block away, and what stands beside it may ask for others, again and again: the last eight different ones are kept.
     */
    public static int asked(legacyconnector.v1_7_10.net.minecraft.block.Block block, int id) {
        if (id >= 4096) anyAsked = true;
        else if (!anyAsked) return id;
        Asked asked = ASKED.get();
        int at = 0;
        while (at < 7 && (asked.blocks[at] != block || asked.ids[at] != id)) at++;
        for (; at > 0; at--) {
            asked.blocks[at] = asked.blocks[at - 1];
            asked.ids[at] = asked.ids[at - 1];
        }
        asked.blocks[0] = block;
        asked.ids[0] = id;
        return id;
    }

    /** Whether the data is this number with some metadata. */
    private static boolean means(int data, int id) {
        return (data - id & ~0xF000) == 0;
    }

    /**
     * The block of effect 2001, whose data is {@code id + (meta << 12)}. A number of 4096 and more runs into the metadata, so the sum cannot be taken
     * apart: it is the block that stands there, or (mods take it away first) the one whose number the mod asked for to make the sum.
     */
    private static net.minecraft.world.level.block.state.BlockState broken(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, int data) {
        if (data >= 4096) {
            if (level != null && pos != null && loaded(level, pos)) {
                var there = level.getBlockState(pos);
                int id = BlockBridge.idOf(BlockBridge.legacyBlock(there));
                if (id >= 4096 && means(data, id)) return there;
            }
            if (anyAsked) {
                Asked asked = ASKED.get();
                for (int at = 0; at < 8; at++) {
                    if (asked.blocks[at] != null && means(data, asked.ids[at])) return BlockBridge.toModern(asked.blocks[at], data - asked.ids[at] >> 12);
                }
            }
        }
        var block = BlockBridge.byId(data & 4095);
        return block == null ? null : BlockBridge.toModern(block, (data >> 12) & 15);
    }

    /** A chunk still being made counts as absent: reading a block of it would make the server wait for it. */
    private static boolean loaded(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        return level instanceof net.minecraft.server.level.ServerLevel server
                ? legacyconnector.v1_7_10.net.minecraft.world.World.mcc$chunkReady(server, pos.getX() >> 4, pos.getZ() >> 4) : level.hasChunksAt(pos, pos);
    }

    private static int[] blockBreak(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, int data) {
        try {
            var state = broken(level, pos, data);
            return state == null ? null : new int[] {2001, net.minecraft.world.level.block.Block.getId(state)};
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A splash by its potion value: the potion's liquid colour, and other particles for one that works at once. */
    private static int[] potion(int damage) {
        try {
            return new int[] {instant(damage) ? 2007 : 2002, legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.func_77915_a(damage, false)};
        } catch (RuntimeException | LinkageError ignored) {
            return new int[] {2002, 0x385DC6}; // an unknown potion splashes in the default colour
        }
    }

    private static boolean instant(int damage) {
        java.util.List<?> effects = legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.getPotionEffects(damage, false);
        if (effects == null) return false;
        var types = legacyconnector.v1_7_10.net.minecraft.potion.Potion.potionTypes;
        for (Object o : effects) {
            int id = ((legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect) o).getPotionID();
            if (id >= 0 && id < types.length && types[id] != null && types[id].isInstant()) return true;
        }
        return false;
    }
}
