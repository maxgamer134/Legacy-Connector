package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Level events ({@code levelEvent(player, type, pos, data)}) of mods up to 1.20.1. The numbers a client answers changed (read from
 * {@code LevelRenderer.levelEvent} of 1.14.4, 1.15.2, 1.16.5, 1.17.1 (1009 alone), 1.18.2, 1.19.2, 1.20.1 and 1.21.1; the other numbers do the same in all of them):
 * <ul>
 *   <li>1010 plays a record: its data was the disc's item id, in 1.21.1 it is the id of the song. Up to 1.19.2 an item that is no disc (0) stopped the
 *       record, in 1.20.1 it did nothing;</li>
 *   <li>1011 stops a record since 1.20; up to 1.19.2 it was the closing iron door;</li>
 *   <li>1005 to 1008, 1012 to 1014, 1036 and 1037 (doors, trapdoors, fence gates) are gone since 1.20, 1003 (thrown eye of ender) and 2005 (growth
 *       particles) since 1.21.1;</li>
 *   <li>2005 drew the plain number of particles inside the block up to 1.15.2;</li>
 *   <li>2006 (dragon fireball) always sounded up to 1.15.2, since 1.16.5 for data 1 only;</li>
 *   <li>1009 (fire put out) sounded whatever its data was up to 1.16.5; since 1.17.1 it is data 0 for that sound, 1 for an entity's fire, else nothing;</li>
 *   <li>1505 draws other growth particles in 1.21.1 (none at all over a block bone meal does not work on).</li>
 * </ul>
 * Mod code keeps its own numbers: the loader pass {@code LevelEvents1201Pass} puts {@link #gameType} and {@link #gameData} before every call and translates
 * back what the game hands to a mod's own {@code levelEvent} override; so it does with the event packets a mod makes and its calls of the client's renderer. A
 * mod's hook of {@code levelEvent} of the server's level, the client's or its renderer gets the mod's numbers too, as does one that replaces a call and makes the
 * event itself ({@code LevelEventHooks1201}). Lost and reported: hooks of those methods that change a value ({@code @ModifyVariable}, {@code @ModifyArg}) and
 * hooks of a {@code levelEvent} call that make no event themselves; a mod reading the number of a packet it received see the numbers as they are sent; a mod that makes
 * a new packet of those has them translated a second time (a stopped record, 1011, is then the iron door). 1003 and 2005 are sent unchanged and played by {@link #play} on the client;
 * those that mean something else now, or were silent for some of the versions, travel under a number of the layer ({@link #MOVED} + the old one).
 *
 * <p>{@code era} is the mod's version: 0 for 1.20.1, 1 for 1.17.1 to 1.19.2, 2 for 1.16.5, 3 for 1.15.2 and older.
 */
public final class LevelEvents1201 {
    /** Added to an old event number that 1.21.1 uses for something else; far from the game's numbers (at most four digits). */
    static final int MOVED = 0x4C430000;
    private static final int FIRE_OUT = 1009, PLAY_RECORD = 1010, STOP_RECORD = 1011, IRON_DOOR_CLOSE = 1011, BONE_MEAL = 1505, GROWTH = 2005, FIREBALL = 2006;
    /** 1.21.1's 1009 with data 1 for a mod of 1.16.5 or older, which never read the data: known again when the mod hands it on. */
    private static final int ENTITY_FIRE_OUT = -2;
    /** The door sounds of 1.19.2 and older. */
    private static final java.util.Set<Integer> DOORS = java.util.Set.of(1005, 1006, 1007, 1008, IRON_DOOR_CLOSE, 1012, 1013, 1014, 1036, 1037);

    private LevelEvents1201() {}

    /** The number 1.21.1 or {@link #play} knows a mod's event by. */
    public static int gameType(LevelAccessor level, int type, int data, int era) {
        return gameType(type, type != PLAY_RECORD || data < 0 || songOf(level, data) >= 0, era);
    }

    /** {@code disc}: a played record's item is one. */
    static int gameType(int type, boolean disc, int era) {
        if (type == PLAY_RECORD && era > 0 && !disc) return STOP_RECORD;
        if (era > 0 && DOORS.contains(type) || type == BONE_MEAL || type == GROWTH && era == 3) return MOVED + type;
        return type;
    }

    /** The data 1.21.1 reads for a mod's event. A song no item plays was handed to the mod as a negative number ({@link #modData}). */
    public static int gameData(LevelAccessor level, int type, int data, int era) {
        if (type == FIRE_OUT && era >= 2) return data == ENTITY_FIRE_OUT ? 1 : 0;
        if (type == FIREBALL && era == 3) return data < 0 ? data : 1; // below 0: 1.21.1's own mark of a silent one, handed on by a mod's level
        if (type != PLAY_RECORD) return data;
        return data < 0 ? -(data + 1) : songOf(level, data);
    }

    /** The number a mod's {@code levelEvent} override knows an event of the game by. */
    public static int modType(int type, int era) {
        // a number the mod's version has another meaning for (an older mod's door) stays as it is
        if (type >= MOVED && gameType(type - MOVED, true, era) == type) return type - MOVED;
        return type == STOP_RECORD && era > 0 ? PLAY_RECORD : type;
    }

    /** The data a mod's {@code levelEvent} override expects: for a record the item id of the disc, 0 to stop one up to 1.19.2. */
    public static int modData(LevelAccessor level, int type, int data, int era) {
        if (type == STOP_RECORD && era > 0 || type == FIREBALL && era == 3 && data > 0) return 0;
        if (type == FIRE_OUT && era >= 2 && data == 1) return ENTITY_FIRE_OUT;
        if (type != PLAY_RECORD || data < 0) return data;
        Holder<JukeboxSong> song = songs(level).get(data).orElse(null);
        if (song == null) return 0;
        for (Item item : BuiltInRegistries.ITEM) {
            var playable = item.components().get(DataComponents.JUKEBOX_PLAYABLE);
            if (playable != null && song.is(playable.song().key())) return Item.getId(item);
        }
        return -(data + 1);
    }

    /** The registry id of the song the item with this id plays, -1 for an item that is no disc. */
    private static int songOf(LevelAccessor level, int itemId) {
        return JukeboxSong.fromStack(registries(level), new ItemStack(Item.byId(itemId))).map(song -> songs(level).getId(song.value())).orElse(-1);
    }

    private static Registry<JukeboxSong> songs(LevelAccessor level) {
        return registries(level).lookupOrThrow(Registries.JUKEBOX_SONG);
    }

    /** {@code level}: null for a packet the mod makes, which knows no level. */
    private static net.minecraft.core.RegistryAccess registries(LevelAccessor level) {
        return level == null ? MigrateContext.registries() : level.registryAccess();
    }

    /** The client's side of the numbers 1.21.1 no longer answers, as the old {@code LevelRenderer.levelEvent} did it. */
    public static void play(Level level, int type, BlockPos pos, int data) {
        switch (type) {
            case 1003 -> level.playLocalSound(pos, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 1.0F, 1.2F, false);
            case MOVED + 1005 -> door(level, pos, SoundEvents.IRON_DOOR_OPEN);
            case MOVED + 1006 -> door(level, pos, SoundEvents.WOODEN_DOOR_OPEN);
            case MOVED + 1007 -> door(level, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN);
            case MOVED + 1008 -> door(level, pos, SoundEvents.FENCE_GATE_OPEN);
            case MOVED + IRON_DOOR_CLOSE -> door(level, pos, SoundEvents.IRON_DOOR_CLOSE);
            case MOVED + 1012 -> door(level, pos, SoundEvents.WOODEN_DOOR_CLOSE);
            case MOVED + 1013 -> door(level, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE);
            case MOVED + 1014 -> door(level, pos, SoundEvents.FENCE_GATE_CLOSE);
            case MOVED + 1036 -> door(level, pos, SoundEvents.IRON_TRAPDOOR_CLOSE);
            case MOVED + 1037 -> door(level, pos, SoundEvents.IRON_TRAPDOOR_OPEN);
            case GROWTH -> addGrowthParticles(level, pos, data);
            case MOVED + GROWTH -> addGrowthParticles1152(level, pos, data);
            case MOVED + BONE_MEAL -> {
                addGrowthParticles(level, pos, data);
                level.playLocalSound(pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 1.0F, 1.0F, false);
            }
            default -> { }
        }
    }

    private static void door(Level level, BlockPos pos, SoundEvent sound) {
        level.playLocalSound(pos, sound, SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F, false);
    }

    /** 1.20.1's {@code BoneMealItem.addGrowthParticles(level, pos, data)} (the same in 1.18.2), for any block that is not air. */
    public static void addGrowthParticles(LevelAccessor level, BlockPos pos, int data) {
        int count = data == 0 ? 15 : data;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        double spread = 0.5;
        double height;
        if (state.is(Blocks.WATER)) {
            count *= 3;
            height = 1.0;
            spread = 3.0;
        } else if (state.isSolidRender(level, pos)) {
            pos = pos.above();
            count *= 3;
            spread = 3.0;
            height = 1.0;
        } else {
            height = state.getShape(level, pos).max(Direction.Axis.Y);
        }
        level.addParticle(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.0, 0.0, 0.0);
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double dx = random.nextGaussian() * 0.02;
            double dy = random.nextGaussian() * 0.02;
            double dz = random.nextGaussian() * 0.02;
            double edge = 0.5 - spread;
            double x = pos.getX() + edge + random.nextDouble() * spread * 2.0;
            double y = pos.getY() + random.nextDouble() * height;
            double z = pos.getZ() + edge + random.nextDouble() * spread * 2.0;
            if (!level.getBlockState(BlockPos.containing(x, y, z).below()).isAir()) {
                level.addParticle(ParticleTypes.HAPPY_VILLAGER, x, y, z, dx, dy, dz);
            }
        }
    }

    /** 1.15.2's {@code BoneMealItem.addGrowthParticles} (the same in 1.14.4): {@code data} particles inside the block's shape, whatever the block. */
    public static void addGrowthParticles1152(LevelAccessor level, BlockPos pos, int data) {
        int count = data == 0 ? 15 : data;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double dx = random.nextGaussian() * 0.02;
            double dy = random.nextGaussian() * 0.02;
            double dz = random.nextGaussian() * 0.02;
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, pos.getX() + random.nextFloat(),
                    pos.getY() + random.nextFloat() * state.getShape(level, pos).max(Direction.Axis.Y), pos.getZ() + random.nextFloat(), dx, dy, dz);
        }
    }

    /**
     * 1.20.1's {@code jukebox.startPlaying()}. The song player does the same (start, event, neighbours, saved); without a disc 1.20.1 still told the
     * neighbours and saved.
     */
    public static void startPlaying(JukeboxBlockEntity jukebox) {
        if (JukeboxSong.fromStack(jukebox.getLevel().registryAccess(), jukebox.getTheItem()).isPresent()) jukebox.tryForcePlaySong();
        else jukebox.onSongChanged();
    }

    /** 1.20.1's {@code jukebox.stopPlaying()}: the events are sent whether or not a record plays; 1.21.1's song player sends them only for a playing one. */
    public static void stopPlaying(JukeboxBlockEntity jukebox) {
        Level level = jukebox.getLevel();
        if (jukebox.getSongPlayer().isPlaying()) {
            jukebox.getSongPlayer().stop(level, jukebox.getBlockState());
            return;
        }
        level.gameEvent(GameEvent.JUKEBOX_STOP_PLAY, jukebox.getBlockPos(), GameEvent.Context.of(jukebox.getBlockState()));
        level.levelEvent(STOP_RECORD, jukebox.getBlockPos(), 0);
        jukebox.onSongChanged();
    }
}
