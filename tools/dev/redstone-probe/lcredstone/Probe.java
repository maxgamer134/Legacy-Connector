package lcredstone;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.block.BlockRedstoneRepeater;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.block.BlockTripWire;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;

/**
 * A 1.7.10 mod whose blocks extend the game's redstone parts and add nothing. It builds a few of them over the spawn point and prints what they did, so the
 * same jar gives the same lines in the original game and in the layer. Built by build.sh beside it.
 */
@Mod(modid = "lcredstone", name = "Redstone parts of a mod", version = "1", acceptableRemoteVersions = "*")
public class Probe {
    static final int Y = 200;
    static final int[] OFF_X = {0, -1, 0, 1}, OFF_Z = {1, 0, -1, 0}; // where the back of a diode of this direction is
    static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    static final String[] NAMES = {"down", "up", "north", "south", "west", "east"};

    /** Becomes an emerald block when a neighbour tells it of a change. */
    public static class Ear extends Block {
        public Ear() { super(Material.field_151576_e); }
        @Override public void func_149695_a(World world, int x, int y, int z, Block from) { world.func_147465_d(x, y, z, Blocks.field_150475_bE, 0, 2); }
    }
    public static class Repeater extends BlockRedstoneRepeater { public Repeater() { super(false); } }
    public static class Comparator extends BlockRedstoneComparator { public Comparator() { super(false); } }
    public static class Dust extends BlockRedstoneWire { }
    public static class Wire extends BlockTripWire { }

    /** What the blocks with a tile entity were told, since the last line. */
    static final StringBuilder TOLD = new StringBuilder();
    static void broken(World world, int x, int y, int z, int meta) { TOLD.append(" broken ").append(meta).append(" now ").append(world.func_72805_g(x, y, z)); }
    static void added(World world, int x, int y, int z) { TOLD.append(" added ").append(world.func_72805_g(x, y, z)); }

    /** Holds a number, which a new one does not have. */
    public static class Held extends TileEntity { int number; }
    /** Wants to stay when its block is set again. */
    public static class Staying extends Held {
        @Override public boolean shouldRefresh(Block was, Block is, int wasMeta, int isMeta, World world, int x, int y, int z) { return was != is; }
    }
    public static class Box extends BlockContainer {
        public Box() { super(Material.field_151576_e); }
        @Override public TileEntity func_149915_a(World world, int meta) { return new Held(); }
        @Override public void func_149749_a(World world, int x, int y, int z, Block block, int meta) { broken(world, x, y, z, meta); super.func_149749_a(world, x, y, z, block, meta); }
        @Override public void func_149726_b(World world, int x, int y, int z) { added(world, x, y, z); super.func_149726_b(world, x, y, z); }
    }
    /** Has its tile entity from Forge's methods, so nothing but the game removes it. */
    public static class Shell extends Block {
        final boolean stays;
        public Shell(boolean stays) { super(Material.field_151576_e); this.stays = stays; }
        @Override public boolean hasTileEntity(int meta) { return true; }
        @Override public TileEntity createTileEntity(World world, int meta) { return stays ? new Staying() : new Held(); }
        @Override public void func_149749_a(World world, int x, int y, int z, Block block, int meta) { broken(world, x, y, z, meta); }
        @Override public void func_149726_b(World world, int x, int y, int z) { added(world, x, y, z); }
    }

    static Block ear, repeater, comparator, dust, wire, box, shell, staying;
    int tick, x0, z0;

    @Mod.EventHandler
    public void pre(FMLPreInitializationEvent event) {
        ear = add(new Ear(), "ear", "coal_block");
        repeater = add(new Repeater(), "repeater", "repeater_off");
        comparator = add(new Comparator(), "comparator", "comparator_off");
        dust = add(new Dust(), "dust", "redstone_dust");
        wire = add(new Wire(), "wire", "trip_wire");
        box = add(new Box(), "box", "stone");
        shell = add(new Shell(false), "shell", "stone");
        staying = add(new Shell(true), "staying", "stone");
        GameRegistry.registerTileEntity(Held.class, "lcredstone.held");
        GameRegistry.registerTileEntity(Staying.class, "lcredstone.staying");
        FMLCommonHandler.instance().bus().register(this);
    }

    static Block add(Block block, String name, String texture) {
        block.func_149663_c("lcredstone." + name).func_149658_d(texture);
        GameRegistry.registerBlock(block, name);
        return block;
    }

    static void say(String line) { System.out.println("REDSTONE " + line); }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        tick++; // from tick 600 on: a new world first works off the scheduled ticks of its terrain, 1000 a tick, and the hook's own would wait behind them
        try {
            World world = MinecraftServer.func_71276_C().func_71218_a(0);
            if (tick == 600) {
                world.func_82736_K().func_82764_b("doTileDrops", "false"); // the string of a broken wire falls through the one beside it, or not: see strings
                ChunkCoordinates spawn = world.func_72861_E();
                x0 = spawn.field_71574_a;
                z0 = spawn.field_71573_c;
                for (int d = 0; d < 4; d++) diode(world, "repeater", repeater, d, x0 + d * 6, z0);
                for (int d = 0; d < 4; d++) diode(world, "comparator", comparator, d, x0 + d * 6, z0 + 6);
                world.func_147465_d(x0, Y - 1, z0 + 12, Blocks.field_150348_b, 0, 2);
                world.func_147465_d(x0 - 1, Y, z0 + 12, Blocks.field_150451_bX, 0, 2);
                world.func_147465_d(x0, Y, z0 + 12, dust, 0, 3);
                say("dust beside a redstone block has " + world.func_72805_g(x0, Y, z0 + 12));
                line(world);
            }
            if (tick == 605) line(world, "after 5 ticks");
            if (tick == 615) line(world, "after 15 ticks");
            if (tick == 620) {
                world.func_147465_d(x0 + 6, Y, z0 + 14, wire, 0, 3);
                line(world, "wire set again");
                world.func_147465_d(x0 + 6, Y, z0 + 14, Blocks.field_150350_a, 0, 3);
                line(world, "wire broken");
            }
            if (tick == 635) {
                line(world, "15 ticks after breaking");
                world.func_147465_d(x0 + 6, Y, z0 + 14, wire, 0, 3); // stands there for the picture
                again(world, "box", box, x0 - 6);
                again(world, "shell", shell, x0 - 8);
                again(world, "staying", staying, x0 - 10);
                say("END");
                strings(world, true);
            }
            if (tick == 645) strings(world, false);
            if (tick == 660) {
                int set = 0;
                for (int i = 0; i < 64; i++) for (int s = 0; s < 3; s += 2) {
                    int x = x0 + i % 8 * 3, z = z0 + 20 + i / 8 * 5 + s;
                    if (world.func_147439_a(x, Y, z) == Blocks.field_150473_bD && (world.func_72805_g(x, Y, z) & 1) != 0) set++;
                }
                say("strings of 64 broken wires hold down " + set + " of 128 wires beside them after 15 ticks");
                if (Boolean.getBoolean("lcredstone.stop")) MinecraftServer.func_71276_C().func_71263_m();
            }
        } catch (Throwable t) {
            t.printStackTrace();
            say("FAILED " + t);
        }
    }

    /** 64 times the mod's wire between two of the game's, then broken with its drop. Chance, so it is no line to compare one by one. */
    void strings(World world, boolean place) {
        world.func_82736_K().func_82764_b("doTileDrops", place ? "false" : "true");
        for (int i = 0; i < 64; i++) {
            int x = x0 + i % 8 * 3, z = z0 + 20 + i / 8 * 5;
            if (place) for (int s = 0; s < 3; s++) world.func_147465_d(x, Y, z + s, s == 1 ? wire : Blocks.field_150473_bD, 0, 2);
            else world.func_147480_a(x, Y, z + 1, true);
        }
    }

    /** A block with a tile entity is set, set again with another metadata, given another metadata, and set as it is. */
    void again(World world, String what, Block block, int x) {
        TOLD.setLength(0);
        world.func_147465_d(x, Y, z0, block, 1, 3);
        TileEntity tile = world.func_147438_o(x, Y, z0);
        ((Held) tile).number = 7;
        told(world, what + " set", x, tile);
        world.func_147465_d(x, Y, z0, block, 3, 3);
        told(world, what + " set again", x, tile);
        tile = world.func_147438_o(x, Y, z0);
        ((Held) tile).number = 7;
        world.func_72921_c(x, Y, z0, 5, 3);
        told(world, what + " metadata", x, tile);
        boolean did = world.func_147465_d(x, Y, z0, block, 5, 3);
        told(world, what + " as it is " + did, x, tile);
    }

    void told(World world, String when, int x, TileEntity was) {
        TileEntity tile = world.func_147438_o(x, Y, z0);
        say(when + ":" + TOLD + ", metadata " + world.func_72805_g(x, Y, z0) + " number " + ((Held) tile).number + " same tile " + (tile == was));
        TOLD.setLength(0);
    }

    /** The diode points at a stone; the ears around that stone say who was told when it was placed. */
    static void diode(World world, String what, Block block, int d, int x, int z) {
        int bx = x + OFF_X[d], bz = z + OFF_Z[d];
        world.func_147465_d(x, Y, z, Blocks.field_150348_b, 0, 2);
        world.func_147465_d(bx, Y - 1, bz, Blocks.field_150348_b, 0, 2);
        for (int[] s : SIDES) if (x + s[0] != bx || z + s[2] != bz) world.func_147465_d(x + s[0], Y + s[1], z + s[2], ear, 0, 2);
        world.func_147465_d(bx, Y, bz, block, d, 3);
        StringBuilder told = new StringBuilder(), silent = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            Block now = world.func_147439_a(x + SIDES[i][0], Y + SIDES[i][1], z + SIDES[i][2]);
            if (now == Blocks.field_150475_bE) told.append(' ').append(NAMES[i]);
            else if (now == ear) silent.append(' ').append(NAMES[i]);
        }
        say(what + " " + d + " told" + told + " not told" + silent + " tile " + (world.func_147438_o(bx, Y, bz) != null));
    }

    /** Hook, the game's wire, the mod's wire, the game's wire, hook. */
    void line(World world) {
        int x = x0 + 6, z = z0 + 12;
        world.func_147465_d(x, Y, z - 1, Blocks.field_150348_b, 0, 2);
        world.func_147465_d(x, Y, z + 5, Blocks.field_150348_b, 0, 2);
        world.func_147465_d(x, Y, z, Blocks.field_150479_bC, 0, 2);
        world.func_147465_d(x, Y, z + 4, Blocks.field_150479_bC, 2, 2);
        world.func_147465_d(x, Y, z + 1, Blocks.field_150473_bD, 0, 3);
        world.func_147465_d(x, Y, z + 3, Blocks.field_150473_bD, 0, 3);
        line(world, "before the wire");
        world.func_147465_d(x, Y, z + 2, wire, 0, 3);
        line(world, "wire set");
    }

    /** Bit 2 of the game's own wire (nothing under it) is no longer kept by newer versions, so it is left out of the line. */
    void line(World world, String when) {
        StringBuilder out = new StringBuilder("line " + when + ":");
        for (int i = 0; i < 5; i++) {
            Block block = world.func_147439_a(x0 + 6, Y, z0 + 12 + i);
            int meta = world.func_72805_g(x0 + 6, Y, z0 + 12 + i);
            out.append(block == Blocks.field_150479_bC ? " hook " + meta : block == Blocks.field_150473_bD ? " game " + (meta & 13) : block == wire ? " mod " + meta : " none");
        }
        say(out.toString());
    }
}
