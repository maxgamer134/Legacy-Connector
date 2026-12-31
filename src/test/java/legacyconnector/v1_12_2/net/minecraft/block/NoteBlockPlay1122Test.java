package legacyconnector.v1_12_2.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.SoundEvents;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.NoteBlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** TileEntityNote.triggerNote and BlockNote.eventReceived of 1.12.2. */
class NoteBlockPlay1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Room extends World {
        final Map<BlockPos, IBlockState> blocks = new HashMap<>();
        final List<Object> events = new ArrayList<>();
        final List<Object> sounds = new ArrayList<>();
        final List<Double> notes = new ArrayList<>();
        float pitch;

        Room() {
            super((LevelAccessor) null);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.getDefaultState());
        }

        @Override
        public void addBlockEvent(BlockPos pos, Block block, int id, int param) {
            events.addAll(List.of(block, id, param));
        }

        @Override
        public void playSound(EntityPlayer player, BlockPos pos, SoundEvent sound, SoundCategory category, float volume, float pitch) {
            sounds.add(sound);
            this.pitch = pitch;
        }

        @Override
        public void spawnParticle(EnumParticleTypes type, double x, double y, double z, double vx, double vy, double vz, int... data) {
            if (type == EnumParticleTypes.NOTE) notes.add(vx);
        }
    }

    public static final class Listener {
        boolean refuse;
        int plays;

        @SubscribeEvent
        public void play(NoteBlockEvent.Play e) {
            plays++;
            if (refuse) {
                e.setCanceled(true);
                return;
            }
            e.setInstrument(NoteBlockEvent.Instrument.BELL);
            e.setNote(NoteBlockEvent.Note.G, NoteBlockEvent.Octave.MID);
        }
    }

    @Test
    void theEventCarriesTheInstrumentOfTheBlockBelow() {
        BlockPos pos = new BlockPos(0, 64, 0);
        TileEntityNote note = new TileEntityNote();
        TileEntityNote.mcc$set$note(note, (byte) 7);
        for (var below : List.of(Map.entry(Blocks.AIR, 0), Map.entry(Blocks.STONE, 1), Map.entry((Block) Blocks.SAND, 2), Map.entry(Blocks.GOLD_BLOCK, 6))) {
            Room room = new Room();
            room.blocks.put(pos.down(), below.getKey().getDefaultState());
            note.triggerNote(room, pos);
            assertEquals(List.of(Blocks.NOTEBLOCK, below.getValue(), 7), room.events);
            assertTrue(room.sounds.isEmpty()); // the event plays it
        }
        Room covered = new Room();
        covered.blocks.put(pos.up(), Blocks.STONE.getDefaultState());
        note.triggerNote(covered, pos);
        assertTrue(covered.events.isEmpty());
    }

    @Test
    void forgeIsAskedBeforeTheNotePlays() {
        BlockPos pos = new BlockPos(0, 64, 0);
        BlockNote block = (BlockNote) Blocks.NOTEBLOCK;
        Listener listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            Room room = new Room();
            assertTrue(block.eventReceived(block.getDefaultState(), room, pos, 0, 0));
            assertEquals(1, listener.plays);
            assertEquals(List.of(SoundEvents.BLOCK_NOTE_BELL), room.sounds);
            assertEquals((float) Math.pow(2.0D, 1 / 12.0D), room.pitch);
            assertEquals(List.of(13 / 24.0D), room.notes);
            listener.refuse = true;
            Room quiet = new Room();
            assertFalse(block.eventReceived(block.getDefaultState(), quiet, pos, 0, 0));
            assertTrue(quiet.sounds.isEmpty() && quiet.notes.isEmpty());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }
}
