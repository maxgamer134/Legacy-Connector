package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.BlockChest;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ListedRenderChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.CommandHelp;
import legacyconnector.v1_12_2.net.minecraft.command.CommandNotFoundException;
import legacyconnector.v1_12_2.net.minecraft.command.ICommand;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.command.NumberInvalidException;
import legacyconnector.v1_12_2.net.minecraft.command.WrongUsageException;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the 1.8.9 rows for renamed and reshaped members call. The client's part (sounds, clicks, particles, entity renderers) needs a game and is not covered. */
class RenamedMembers189RuntimeTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Task extends EntityAIBase {
        @Override
        public boolean shouldExecute() {
            return false;
        }
    }

    @Test
    void theTaskListIsALiveViewInOrder() {
        EntityAITasks tasks = new EntityAITasks();
        Task a = new Task(), b = new Task(), c = new Task();
        tasks.addTask(3, a);
        tasks.addTask(1, b);
        List<EntityAITasks.EntityAITaskEntry> list = TaskList189.of(tasks);
        assertEquals(2, list.size());
        assertSame(a, list.get(0).action);
        assertSame(b, list.get(1).action);
        assertThrows(IndexOutOfBoundsException.class, () -> list.get(2));

        tasks.addTask(2, c);
        assertEquals(3, list.size());
        for (var it = list.iterator(); it.hasNext(); ) if (it.next().action == b) it.remove();
        assertEquals(List.of(a, c), list.stream().map(e -> e.action).toList());
        assertSame(a, list.remove(0).action);
        assertEquals(1, EntityAITasks.mcc$get$taskEntries(tasks).size());

        TaskList189.set(tasks, new ArrayList<>());
        assertTrue(list.isEmpty());
    }

    @Test
    void aTaskCanBePutFirst() {
        EntityAITasks tasks = new EntityAITasks(), other = new EntityAITasks();
        Task a = new Task(), b = new Task();
        tasks.addTask(1, a);
        other.addTask(1, b);
        List<EntityAITasks.EntityAITaskEntry> list = TaskList189.of(tasks);
        list.add(0, TaskList189.of(other).get(0));
        assertEquals(List.of(b, a), list.stream().map(e -> e.action).toList());
        list.clear();
        assertTrue(EntityAITasks.mcc$get$taskEntries(tasks).isEmpty());
    }

    @Test
    void numbersOfChestsArmourAndPositions() {
        assertSame(Items.LEATHER_BOOTS, Redirects189.armorItemForSlot(1, 0));
        assertSame(Items.IRON_CHESTPLATE, Redirects189.armorItemForSlot(3, 3));
        assertSame(Items.DIAMOND_HELMET, Redirects189.armorItemForSlot(4, 4));
        assertNull(Redirects189.armorItemForSlot(0, 0));
        assertEquals(32, Redirects189.serverPos(1.0));
        assertEquals(-1, Redirects189.serverPos(-0.01));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> Redirects189.setEquipmentDropChance(null, 5, 0.0F));
    }

    @Test
    void quadsPerSideKeepTheListsOfTheMod() {
        List<List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad>> sides = new ArrayList<>();
        for (int i = 0; i < 6; i++) sides.add(new ArrayList<>());
        var map = Client189.quadsBySide(sides);
        for (EnumFacing side : EnumFacing.values()) assertSame(sides.get(side.ordinal()), map.get(side));
        assertTrue(Client189.quadsBySide(List.of()).get(EnumFacing.UP).isEmpty());
    }

    /** A sprite whose own UV are the numbers asked for. */
    private static final class PlainSprite extends legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite {
        PlainSprite() {
            super("test:plain");
        }

        @Override
        public float getInterpolatedU(double u) {
            return (float) u;
        }

        @Override
        public float getInterpolatedV(double v) {
            return (float) v;
        }
    }

    /** One vertex at (0.25, 0.5, 0.125) of a quad on {@code side}, its UV after the break texture was laid on. */
    private static List<Float> breakingUv(EnumFacing side) {
        int[] data = new int[28];
        // three corners whose winding makes the bakery find the side again, then the vertex asked about
        float[][] corners = switch (side) {
            case DOWN -> new float[][] {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}};
            case UP -> new float[][] {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}};
            case NORTH -> new float[][] {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}};
            case SOUTH -> new float[][] {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}};
            case WEST -> new float[][] {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}};
            case EAST -> new float[][] {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}};
        };
        for (int i = 0; i < 4; i++) {
            float[] p = i < 3 ? corners[i] : new float[] {0.25F, 0.5F, 0.125F};
            for (int k = 0; k < 3; k++) data[i * 7 + k] = Float.floatToRawIntBits(p[k]);
        }
        var quad = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BreakingFour(
                new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad(data, 2, side.getOpposite(), null), new PlainSprite());
        assertEquals(side, quad.getFace());
        assertEquals(2, quad.getTintIndex());
        assertEquals(0, data[21 + 4]); // the quad it was made from stays as it was
        return List.of(Float.intBitsToFloat(quad.getVertexData()[21 + 4]), Float.intBitsToFloat(quad.getVertexData()[21 + 5]));
    }

    @Test
    void theBreakTextureLiesOnTheBlock() {
        assertEquals(List.of(4.0F, 14.0F), breakingUv(EnumFacing.DOWN));
        assertEquals(List.of(4.0F, 2.0F), breakingUv(EnumFacing.UP));
        assertEquals(List.of(12.0F, 8.0F), breakingUv(EnumFacing.NORTH));
        assertEquals(List.of(4.0F, 8.0F), breakingUv(EnumFacing.SOUTH));
        assertEquals(List.of(2.0F, 8.0F), breakingUv(EnumFacing.WEST));
        assertEquals(List.of(14.0F, 8.0F), breakingUv(EnumFacing.EAST));
    }

    @Test
    void anEventWithoutSoundsAnswersTheMissingSound() {
        var event = new net.minecraft.client.sounds.WeighedSoundEvents(net.minecraft.resources.Identifier.parse("test:none"), null);
        var accessor = legacyconnector.v1_12_2.net.minecraft.client.audio.SoundEventAccessor.mcc$of(null, event);
        assertSame(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler.MISSING_SOUND, accessor.cloneEntry());
    }

    @Test
    void aRenderChunkIsMadeAtItsPosition() {
        assertEquals(new BlockPos(16, 32, -48), new RenderChunk(null, null, new BlockPos(16, 32, -48), 7).getPosition());
        assertEquals(new BlockPos(0, 16, 0), new ListedRenderChunk(null, null, new BlockPos(0, 16, 0), 1).getPosition());
        RenderChunk made = Client189.makeRenderChunk((world, renderer, index) -> new RenderChunk(world, renderer, null, index), null, null, new BlockPos(32, 0, 32), 3);
        assertEquals(new BlockPos(32, 0, 32), made.getPosition());
    }

    /** A mod's help: the pages come from its own list. */
    private static class ModHelp extends CommandHelp {
        final List<ICommand> commands = new ArrayList<>();

        @Override
        public List<ICommand> getSortedPossibleCommands(ICommandSender sender, MinecraftServer server) {
            return commands;
        }

        @Override
        public Map<String, ICommand> getCommandMap(MinecraftServer server) {
            return Map.of("one", new CommandHelp());
        }
    }

    private static final class Console implements ICommandSender {
        final List<ITextComponent> lines = new ArrayList<>();

        @Override
        public String getName() {
            return "test";
        }

        @Override
        public void sendMessage(ITextComponent component) {
            lines.add(component);
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return true;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.World getEntityWorld() {
            return null;
        }

        @Override
        public MinecraftServer getServer() {
            return null;
        }
    }

    @Test
    void aModsHelpListsItsOwnCommands() throws CommandException {
        ModHelp help = new ModHelp();
        for (int i = 0; i < 9; i++) help.commands.add(new CommandHelp());
        Console out = new Console();
        help.execute(null, out, new String[0]);
        assertEquals(1 + 7 + 1, out.lines.size()); // header, a page, footer
        out.lines.clear();
        help.execute(null, out, new String[] {"2"});
        assertEquals(1 + 2, out.lines.size());
        assertThrows(NumberInvalidException.class, () -> help.execute(null, out, new String[] {"3"}));
        assertThrows(WrongUsageException.class, () -> help.execute(null, out, new String[] {"one"}));
        assertThrows(CommandNotFoundException.class, () -> help.execute(null, out, new String[] {"none"}));
        Set<String> names = new LinkedHashSet<>(help.getTabCompletions(null, out, new String[] {"o"}, null));
        assertEquals(Set.of("one"), names);
    }
}
