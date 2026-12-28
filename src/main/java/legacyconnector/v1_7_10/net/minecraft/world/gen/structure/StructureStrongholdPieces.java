package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;

/**
 * Vanilla's stronghold pieces, for a mod that lays out a stronghold of its own ({@code new Stairs2(...)}, then {@code buildComponent} on it and on
 * every entry of its pending list). The world's strongholds are the modern ones (see {@link MapGenStronghold}) and never come through here.
 * <p>
 * The layout is 1.7.10's: the same rooms, weights, limits and boxes in the same order of random draws, so a seed gives the same plan. The rooms
 * are built by their modern successors ({@link StrongholdPieces}), which read the same saved state under the same names: a piece is written the way
 * 1.7.10 saved it, the modern piece made from that places the blocks, and its state (chest filled, spawner placed) is read back. So the chests have the
 * modern loot tables, with what mods added to the old lists.
 */
public class StructureStrongholdPieces {
    /** The rooms the layout of this thread may still place: 1.7.10 generated on one thread, here worlds generate side by side. */
    private static final ThreadLocal<Layout> LAYOUT = ThreadLocal.withInitial(Layout::new);

    /** 1.7.10's static layout state, as the last preparation left it. The list is the live one of that layout. */
    public static List structurePieceList = new ArrayList();
    public static Class strongComponentType;
    public static int totalWeight;

    private static final class Layout {
        List<PieceWeight> pieces = new ArrayList<>();
        /** The room the start piece asks for right behind itself. */
        Class next;
    }

    /** The names pieces are saved under. */
    public static void registerStrongholdPieces() {
        MapGenStructureIO.registerStructureComponent(ChestCorridor.class, "SHCC");
        MapGenStructureIO.registerStructureComponent(Corridor.class, "SHFC");
        MapGenStructureIO.registerStructureComponent(Crossing.class, "SH5C");
        MapGenStructureIO.registerStructureComponent(LeftTurn.class, "SHLT");
        MapGenStructureIO.registerStructureComponent(Library.class, "SHLi");
        MapGenStructureIO.registerStructureComponent(PortalRoom.class, "SHPR");
        MapGenStructureIO.registerStructureComponent(Prison.class, "SHPH");
        MapGenStructureIO.registerStructureComponent(RightTurn.class, "SHRT");
        MapGenStructureIO.registerStructureComponent(RoomCrossing.class, "SHRC");
        MapGenStructureIO.registerStructureComponent(Stairs.class, "SHSD");
        MapGenStructureIO.registerStructureComponent(Stairs2.class, "SHStart");
        MapGenStructureIO.registerStructureComponent(Straight.class, "SHS");
        MapGenStructureIO.registerStructureComponent(StairsStraight.class, "SHSSD");
    }

    /** Resets the per-stronghold piece counters before a new stronghold is laid out. */
    @SuppressWarnings("unchecked")
    public static void prepareStructurePieces() {
        Layout layout = LAYOUT.get();
        layout.pieces = new ArrayList<>(List.of(
                new PieceWeight(Straight.class, 40, 0),
                new PieceWeight(Prison.class, 5, 5),
                new PieceWeight(LeftTurn.class, 20, 0),
                new PieceWeight(RightTurn.class, 20, 0),
                new PieceWeight(RoomCrossing.class, 10, 6),
                new PieceWeight(StairsStraight.class, 5, 5),
                new PieceWeight(Stairs.class, 5, 5),
                new PieceWeight(Crossing.class, 5, 4),
                new PieceWeight(ChestCorridor.class, 5, 4),
                new PieceWeight(Library.class, 10, 2, 4),
                new PieceWeight(PortalRoom.class, 20, 1, 5)));
        layout.next = null;
        structurePieceList = layout.pieces;
        strongComponentType = null;
    }

    /** Sums the weights; whether a room with a limit is still to come. */
    private static int weightLeft(List<PieceWeight> pieces) {
        boolean open = false;
        int total = 0;
        for (PieceWeight p : pieces) {
            if (p.instancesLimit > 0 && p.instancesSpawned < p.instancesLimit) open = true;
            total += p.pieceWeight;
        }
        totalWeight = total;
        return open ? total : 0;
    }

    private static Stronghold place(Class type, List list, Random rand, int x, int y, int z, int mode, int depth) {
        if (type == Straight.class) return Straight.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == Prison.class) return Prison.findValidPlacement(list, rand, x, y, z, mode, depth);
        // 1.7.10 asked RightTurn for a placement and got LeftTurn's inherited one: both weights make left turns
        if (type == LeftTurn.class || type == RightTurn.class) return LeftTurn.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == RoomCrossing.class) return RoomCrossing.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == StairsStraight.class) return StairsStraight.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == Stairs.class) return Stairs.getStrongholdStairsComponent(list, rand, x, y, z, mode, depth);
        if (type == Crossing.class) return Crossing.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == ChestCorridor.class) return ChestCorridor.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == Library.class) return Library.findValidPlacement(list, rand, x, y, z, mode, depth);
        if (type == PortalRoom.class) return PortalRoom.findValidPlacement(list, rand, x, y, z, mode, depth);
        return null;
    }

    private static Stronghold nextRoom(Stairs2 start, List list, Random rand, int x, int y, int z, int mode, int depth) {
        Layout layout = LAYOUT.get();
        int total = weightLeft(layout.pieces);
        if (total == 0) return null;
        if (layout.next != null) {
            Stronghold asked = place(layout.next, list, rand, x, y, z, mode, depth);
            layout.next = null;
            if (asked != null) return asked;
        }
        for (int attempt = 0; attempt < 5; attempt++) {
            int roll = rand.nextInt(total);
            for (PieceWeight p : layout.pieces) {
                roll -= p.pieceWeight;
                if (roll >= 0) continue;
                // the same kind twice in a row ends the attempt; a kind that does not fit hands the roll to the next in the list
                if (!p.canSpawnMoreStructuresOfType(depth) || p == start.strongholdPieceWeight) break;
                Stronghold room = place(p.pieceClass, list, rand, x, y, z, mode, depth);
                if (room == null) continue;
                p.instancesSpawned++;
                start.strongholdPieceWeight = p;
                if (!p.canSpawnMoreStructures()) layout.pieces.remove(p);
                return room;
            }
        }
        StructureBoundingBox gap = Corridor.func_74992_a(list, rand, x, y, z, mode);
        return gap != null && gap.minY > 1 ? new Corridor(depth, rand, gap, mode) : null;
    }

    @SuppressWarnings("unchecked")
    private static StructureComponent nextComponent(Stairs2 start, List list, Random rand, int x, int y, int z, int mode, int depth) {
        if (depth > 50) return null;
        StructureBoundingBox from = start.getBoundingBox();
        if (Math.abs(x - from.minX) > 112 || Math.abs(z - from.minZ) > 112) return null;
        Stronghold room = nextRoom(start, list, rand, x, y, z, mode, depth + 1);
        if (room != null) {
            list.add(room);
            start.field_75026_c.add(room);
        }
        return room;
    }

    /** The box of a room behind a doorway, or null when it reaches too deep or into another room. */
    private static StructureBoundingBox free(List list, int x, int y, int z, int offX, int offY, int width, int height, int length, int mode) {
        StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, offX, offY, 0, width, height, length, mode);
        return Stronghold.canStrongholdGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? box : null;
    }

    static class PieceWeight {
        public Class pieceClass;
        public final int pieceWeight;
        public int instancesSpawned;
        public int instancesLimit;
        /** The room only comes deeper than this many rooms from the start. */
        private final int deeperThan;

        public PieceWeight(Class pieceClass, int weight, int limit) {
            this(pieceClass, weight, limit, -1);
        }

        PieceWeight(Class pieceClass, int weight, int limit, int deeperThan) {
            this.pieceClass = pieceClass;
            this.pieceWeight = weight;
            this.instancesLimit = limit;
            this.deeperThan = deeperThan;
        }

        public boolean canSpawnMoreStructuresOfType(int depth) {
            return canSpawnMoreStructures() && depth > deeperThan;
        }

        public boolean canSpawnMoreStructures() {
            return this.instancesLimit == 0 || this.instancesSpawned < this.instancesLimit;
        }
    }

    /** Base of the stronghold pieces. Entries a mod appends to the pieces' chest lists (reassigning the array, or replacing its content through reflection) are loot-table additions: {@code ChestLootBridge1710} reads the live field through {@link StructureChestFields} when the table loads. The arrays start empty because the vanilla entries are in the modern loot table already. */
    public abstract static class Stronghold extends StructureComponent {
        /** The doorway this piece is entered through (1.7.10 {@code field_143013_d}). */
        protected Door field_143013_d = Door.OPENING;

        public Stronghold() {
        }

        protected Stronghold(int componentType) {
            super(componentType);
        }

        /** The doorway kinds of a stronghold piece (Forge's {@code EnumHelper.addDoor} extends it). */
        public static enum Door {
            OPENING, WOOD_DOOR, GRATES, IRON_DOOR
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            tag.setString("EntryDoor", this.field_143013_d.name());
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            this.field_143013_d = Door.valueOf(tag.getString("EntryDoor"));
        }

        /** The modern piece with the saved state {@code tag}; null for a mod's own kind of piece, which builds itself. */
        StructurePiece mcc$modern(CompoundTag tag) {
            return null;
        }

        /** Whether the piece is left out when it would touch water or lava (1.7.10; the modern game builds there). Not the portal room. */
        boolean mcc$staysDry() {
            return true;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.boundingBox == null || mcc$staysDry() && this.isLiquidInStructureBoundingBox(world, box)) return false;
            StructurePiece piece = mcc$modern(mcc$tag());
            if (piece == null || !(world.mcc$level() instanceof WorldGenLevel level)) return false;
            ServerLevel server = level.getLevel();
            BoundingBox part = new BoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
            BlockPos center = part.getCenter();
            piece.postProcess(level, level instanceof WorldGenRegion region ? server.structureManager().forWorldGenRegion(region) : server.structureManager(),
                    server.getChunkSource().getGenerator(), RandomSource.create(rand.nextLong()), part, ChunkPos.containing(center), center);
            Door door = this.field_143013_d;
            this.readStructureFromNBT(new NBTTagCompound(piece.createTag(null))); // the stronghold's pieces save without asking the context
            this.field_143013_d = door; // building does not change it, and the modern piece does not know a kind a mod added
            return true;
        }

        /** The piece as the modern game saves it: box, orientation (the same numbers) and depth, then this kind's own state. */
        final CompoundTag mcc$tag() {
            NBTTagCompound own = new NBTTagCompound();
            this.writeStructureToNBT(own);
            CompoundTag tag = own.mcc$modern().copy();
            if (this.field_143013_d.ordinal() > Door.IRON_DOOR.ordinal()) tag.putString("EntryDoor", Door.OPENING.name()); // a kind a mod added had no door
            StructureBoundingBox b = this.boundingBox;
            tag.put("BB", new IntArrayTag(new int[] {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}));
            tag.putInt("O", this.coordBaseMode);
            tag.putInt("GD", this.componentType);
            return tag;
        }

        /** Builds a doorway of three by three with its lower left corner at the given place of the piece. */
        protected void placeDoor(World world, Random rand, StructureBoundingBox box, Door door, int x, int y, int z) {
            if (door == Door.WOOD_DOOR || door == Door.IRON_DOOR) {
                mcc$frame(world, box, Blocks.stonebrick, x, y, z);
                Block leaf = door == Door.WOOD_DOOR ? Blocks.wooden_door : Blocks.iron_door;
                this.placeBlockAtCurrentPosition(world, leaf, 0, x + 1, y, z, box);
                this.placeBlockAtCurrentPosition(world, leaf, 8, x + 1, y + 1, z, box);
                if (door == Door.IRON_DOOR) {
                    this.placeBlockAtCurrentPosition(world, Blocks.stone_button, this.getMetadataWithOffset(Blocks.stone_button, 4), x + 2, y + 1, z + 1, box);
                    this.placeBlockAtCurrentPosition(world, Blocks.stone_button, this.getMetadataWithOffset(Blocks.stone_button, 3), x + 2, y + 1, z - 1, box);
                }
            } else if (door == Door.GRATES) {
                this.placeBlockAtCurrentPosition(world, Blocks.air, 0, x + 1, y, z, box);
                this.placeBlockAtCurrentPosition(world, Blocks.air, 0, x + 1, y + 1, z, box);
                mcc$frame(world, box, Blocks.iron_bars, x, y, z);
            } else {
                this.fillWithBlocks(world, box, x, y, z, x + 2, y + 2, z, Blocks.air, Blocks.air, false);
            }
        }

        private void mcc$frame(World world, StructureBoundingBox box, Block block, int x, int y, int z) {
            for (int up = 0; up < 3; up++) {
                this.placeBlockAtCurrentPosition(world, block, 0, x, y + up, z, box);
                this.placeBlockAtCurrentPosition(world, block, 0, x + 2, y + up, z, box);
            }
            this.placeBlockAtCurrentPosition(world, block, 0, x + 1, y + 2, z, box);
        }

        protected Door getRandomDoor(Random rand) {
            return switch (rand.nextInt(5)) {
                case 2 -> Door.WOOD_DOOR;
                case 3 -> Door.GRATES;
                case 4 -> Door.IRON_DOOR;
                default -> Door.OPENING;
            };
        }

        /** The next room straight on. */
        protected StructureComponent getNextComponentNormal(Stairs2 start, List list, Random rand, int side, int up) {
            StructureBoundingBox b = this.boundingBox;
            return switch (this.coordBaseMode) {
                case 0 -> nextComponent(start, list, rand, b.minX + side, b.minY + up, b.maxZ + 1, 0, this.getComponentType());
                case 1 -> nextComponent(start, list, rand, b.minX - 1, b.minY + up, b.minZ + side, 1, this.getComponentType());
                case 2 -> nextComponent(start, list, rand, b.minX + side, b.minY + up, b.minZ - 1, 2, this.getComponentType());
                case 3 -> nextComponent(start, list, rand, b.maxX + 1, b.minY + up, b.minZ + side, 3, this.getComponentType());
                default -> null;
            };
        }

        /** The next room towards west (a piece along the z axis) or north. */
        protected StructureComponent getNextComponentX(Stairs2 start, List list, Random rand, int up, int along) {
            StructureBoundingBox b = this.boundingBox;
            return switch (this.coordBaseMode) {
                case 0, 2 -> nextComponent(start, list, rand, b.minX - 1, b.minY + up, b.minZ + along, 1, this.getComponentType());
                case 1, 3 -> nextComponent(start, list, rand, b.minX + along, b.minY + up, b.minZ - 1, 2, this.getComponentType());
                default -> null;
            };
        }

        /** The next room towards east (a piece along the z axis) or south. */
        protected StructureComponent getNextComponentZ(Stairs2 start, List list, Random rand, int up, int along) {
            StructureBoundingBox b = this.boundingBox;
            return switch (this.coordBaseMode) {
                case 0, 2 -> nextComponent(start, list, rand, b.maxX + 1, b.minY + up, b.minZ + along, 3, this.getComponentType());
                case 1, 3 -> nextComponent(start, list, rand, b.minX + along, b.minY + up, b.maxZ + 1, 0, this.getComponentType());
                default -> null;
            };
        }

        protected static boolean canStrongholdGoDeeper(StructureBoundingBox box) {
            return box != null && box.minY > 10;
        }
    }

    public static class ChestCorridor extends Stronghold {
        /** 1.7.10 {@code field_75003_a}. */
        public static WeightedRandomChestContent[] strongholdChestContents = new WeightedRandomChestContent[0];
        private boolean hasMadeChest;

        public ChestCorridor() {
        }

        public ChestCorridor(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("Chest", this.hasMadeChest);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.hasMadeChest = tag.getBoolean("Chest");
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            this.getNextComponentNormal((Stairs2) parent, list, rand, 1, 1);
        }

        public static ChestCorridor findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -1, -1, 5, 5, 7, mode);
            return box == null ? null : new ChestCorridor(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.ChestCorridor(tag);
        }
    }

    /** The filler that closes the gap between a doorway and the room in its way. */
    public static class Corridor extends Stronghold {
        private int field_74993_a;

        public Corridor() {
        }

        public Corridor(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.boundingBox = box;
            this.field_74993_a = mode != 2 && mode != 0 ? box.getXSize() : box.getZSize();
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setInteger("Steps", this.field_74993_a);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.field_74993_a = tag.getInteger("Steps");
        }

        /** The box up to the room in the way when that one starts on the same floor, null when there is nothing to close. */
        public static StructureBoundingBox func_74992_a(List list, Random rand, int x, int y, int z, int mode) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, -1, -1, 0, 5, 5, 4, mode);
            StructureComponent other = StructureComponent.findIntersecting(list, box);
            if (other == null || other.getBoundingBox().minY != box.minY) return null;
            for (int length = 3; length >= 1; length--) {
                box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, -1, -1, 0, 5, 5, length - 1, mode);
                if (!other.getBoundingBox().intersectsWith(box)) return StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, -1, -1, 0, 5, 5, length, mode);
            }
            return null;
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.FillerCorridor(tag);
        }
    }

    public static class Crossing extends Stronghold {
        private boolean field_74996_b;
        private boolean field_74997_c;
        private boolean field_74995_d;
        private boolean field_74999_h;

        public Crossing() {
        }

        public Crossing(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
            this.field_74996_b = rand.nextBoolean();
            this.field_74997_c = rand.nextBoolean();
            this.field_74995_d = rand.nextBoolean();
            this.field_74999_h = rand.nextInt(3) > 0;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("leftLow", this.field_74996_b);
            tag.setBoolean("leftHigh", this.field_74997_c);
            tag.setBoolean("rightLow", this.field_74995_d);
            tag.setBoolean("rightHigh", this.field_74999_h);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.field_74996_b = tag.getBoolean("leftLow");
            this.field_74997_c = tag.getBoolean("leftHigh");
            this.field_74995_d = tag.getBoolean("rightLow");
            this.field_74999_h = tag.getBoolean("rightHigh");
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            int low = 3;
            int high = 5;
            if (this.coordBaseMode == 1 || this.coordBaseMode == 2) {
                low = 8 - low;
                high = 8 - high;
            }
            this.getNextComponentNormal((Stairs2) parent, list, rand, 5, 1);
            if (this.field_74996_b) this.getNextComponentX((Stairs2) parent, list, rand, low, 1);
            if (this.field_74997_c) this.getNextComponentX((Stairs2) parent, list, rand, high, 7);
            if (this.field_74995_d) this.getNextComponentZ((Stairs2) parent, list, rand, low, 1);
            if (this.field_74999_h) this.getNextComponentZ((Stairs2) parent, list, rand, high, 7);
        }

        public static Crossing findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -4, -3, 10, 9, 11, mode);
            return box == null ? null : new Crossing(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.FiveCrossing(tag);
        }
    }

    public static class LeftTurn extends Stronghold {
        public LeftTurn() {
        }

        public LeftTurn(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            if (this.coordBaseMode != 2 && this.coordBaseMode != 3) this.getNextComponentZ((Stairs2) parent, list, rand, 1, 1);
            else this.getNextComponentX((Stairs2) parent, list, rand, 1, 1);
        }

        public static LeftTurn findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -1, -1, 5, 5, 5, mode);
            return box == null ? null : new LeftTurn(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.LeftTurn(tag);
        }
    }

    public static class Library extends Stronghold {
        /** 1.7.10 {@code field_75007_b}. */
        public static WeightedRandomChestContent[] strongholdLibraryChestContents = new WeightedRandomChestContent[0];
        private boolean isLargeRoom;

        public Library() {
        }

        public Library(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
            this.isLargeRoom = box.getYSize() > 6;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("Tall", this.isLargeRoom);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.isLargeRoom = tag.getBoolean("Tall");
        }

        /** The high library where it fits, else the low one. */
        public static Library findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -4, -1, 14, 11, 15, mode);
            if (box == null) box = free(list, x, y, z, -4, -1, 14, 6, 15, mode);
            return box == null ? null : new Library(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.Library(tag);
        }
    }

    public static class PortalRoom extends Stronghold {
        private boolean hasSpawner;

        public PortalRoom() {
        }

        public PortalRoom(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.boundingBox = box;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("Mob", this.hasSpawner);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.hasSpawner = tag.getBoolean("Mob");
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            if (parent != null) ((Stairs2) parent).strongholdPortalRoom = this;
        }

        public static PortalRoom findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -4, -1, 11, 8, 16, mode);
            return box == null ? null : new PortalRoom(componentType, rand, box, mode);
        }

        @Override
        boolean mcc$staysDry() {
            return false;
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.PortalRoom(tag);
        }
    }

    public static class Prison extends Stronghold {
        public Prison() {
        }

        public Prison(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            this.getNextComponentNormal((Stairs2) parent, list, rand, 1, 1);
        }

        public static Prison findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -1, -1, 9, 5, 11, mode);
            return box == null ? null : new Prison(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.PrisonHall(tag);
        }
    }

    public static class RightTurn extends LeftTurn {
        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            if (this.coordBaseMode != 2 && this.coordBaseMode != 3) this.getNextComponentX((Stairs2) parent, list, rand, 1, 1);
            else this.getNextComponentZ((Stairs2) parent, list, rand, 1, 1);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.RightTurn(tag);
        }
    }

    public static class RoomCrossing extends Stronghold {
        /** 1.7.10 {@code field_75014_c}. */
        public static WeightedRandomChestContent[] strongholdRoomCrossingChestContents = new WeightedRandomChestContent[0];
        protected int roomType;

        public RoomCrossing() {
        }

        public RoomCrossing(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
            this.roomType = rand.nextInt(5);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setInteger("Type", this.roomType);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.roomType = tag.getInteger("Type");
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            this.getNextComponentNormal((Stairs2) parent, list, rand, 4, 1);
            this.getNextComponentX((Stairs2) parent, list, rand, 1, 4);
            this.getNextComponentZ((Stairs2) parent, list, rand, 1, 4);
        }

        public static RoomCrossing findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -4, -1, 11, 7, 11, mode);
            return box == null ? null : new RoomCrossing(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.RoomCrossing(tag);
        }
    }

    public static class Stairs extends Stronghold {
        /** The start of a stronghold, not a staircase within it. */
        private boolean field_75024_a;

        public Stairs() {
        }

        /** The start, with its lower corner at the given column. */
        public Stairs(int componentType, Random rand, int x, int z) {
            super(componentType);
            this.field_75024_a = true;
            this.coordBaseMode = rand.nextInt(4);
            this.field_143013_d = Door.OPENING;
            this.boundingBox = new StructureBoundingBox(x, 64, z, x + 4, 74, z + 4);
        }

        public Stairs(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("Source", this.field_75024_a);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.field_75024_a = tag.getBoolean("Source");
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            if (this.field_75024_a) LAYOUT.get().next = Crossing.class;
            this.getNextComponentNormal((Stairs2) parent, list, rand, 1, 1);
        }

        public static Stairs getStrongholdStairsComponent(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -1, -7, 5, 11, 5, mode);
            return box == null ? null : new Stairs(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.StairsDown(tag);
        }
    }

    /** The start of a stronghold. */
    public static class Stairs2 extends Stairs {
        /** The kind of the room placed last: the next one is of another kind. */
        public PieceWeight strongholdPieceWeight;
        /** Set by the portal room's {@code buildComponent}: a generator lays out strongholds until one has it. */
        public PortalRoom strongholdPortalRoom;
        /** The rooms placed whose own neighbours are not laid out yet (an ArrayList: the type of the field up to 1.6.4). */
        public List field_75026_c = new ArrayList();

        public Stairs2() {
        }

        public Stairs2(int componentType, Random rand, int x, int z) {
            super(0, rand, x, z);
        }

        /** Where an eye of ender flies: the portal room once there is one. */
        @Override
        public ChunkPosition func_151553_a() {
            return this.strongholdPortalRoom != null ? this.strongholdPortalRoom.func_151553_a() : super.func_151553_a();
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.StartPiece(tag);
        }
    }

    public static class StairsStraight extends Stronghold {
        public StairsStraight() {
        }

        public StairsStraight(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            this.getNextComponentNormal((Stairs2) parent, list, rand, 1, 1);
        }

        public static StairsStraight findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -1, -7, 5, 11, 8, mode);
            return box == null ? null : new StairsStraight(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.StraightStairsDown(tag);
        }
    }

    public static class Straight extends Stronghold {
        private boolean expandsX;
        private boolean expandsZ;

        public Straight() {
        }

        public Straight(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.field_143013_d = this.getRandomDoor(rand);
            this.boundingBox = box;
            this.expandsX = rand.nextInt(2) == 0;
            this.expandsZ = rand.nextInt(2) == 0;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("Left", this.expandsX);
            tag.setBoolean("Right", this.expandsZ);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.expandsX = tag.getBoolean("Left");
            this.expandsZ = tag.getBoolean("Right");
        }

        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            this.getNextComponentNormal((Stairs2) parent, list, rand, 1, 1);
            if (this.expandsX) this.getNextComponentX((Stairs2) parent, list, rand, 1, 2);
            if (this.expandsZ) this.getNextComponentZ((Stairs2) parent, list, rand, 1, 2);
        }

        public static Straight findValidPlacement(List list, Random rand, int x, int y, int z, int mode, int componentType) {
            StructureBoundingBox box = free(list, x, y, z, -1, -1, 5, 5, 7, mode);
            return box == null ? null : new Straight(componentType, rand, box, mode);
        }

        @Override
        StructurePiece mcc$modern(CompoundTag tag) {
            return new StrongholdPieces.Straight(tag);
        }
    }
}
