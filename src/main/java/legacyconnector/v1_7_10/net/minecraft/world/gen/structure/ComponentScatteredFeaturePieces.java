package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.ScatteredFeaturePiece;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import net.minecraft.world.level.levelgen.structure.structures.JungleTemplePiece;
import net.minecraft.world.level.levelgen.structure.structures.SwampHutPiece;

/**
 * Temples and witch huts, for a mod's own generator (the world's are the modern ones). A piece has 1.7.10's size, box and direction from the same draws; the
 * modern piece of its kind, made from the state 1.7.10 saved (the names are the same), places the blocks and is read back.
 * <p>
 * Entries a mod appends to the chest lists here (reassigning the array, or replacing its content through reflection) are loot-table additions:
 * {@code ChestLootBridge1710} reads the live field through {@link StructureChestFields} when the table loads. The arrays start empty because the vanilla
 * entries are in the modern loot table already.
 */
public class ComponentScatteredFeaturePieces {
    public static void registerScatteredFeaturePieces() {
        MapGenStructureIO.registerStructureComponent(DesertPyramid.class, "TeDP");
        MapGenStructureIO.registerStructureComponent(JunglePyramid.class, "TeJP");
        MapGenStructureIO.registerStructureComponent(SwampHut.class, "TeSH");
    }

    public abstract static class Feature extends StructureComponent {
        protected int scatteredFeatureSizeX;
        protected int scatteredFeatureSizeY;
        protected int scatteredFeatureSizeZ;
        /** The height of the ground the piece settled on; below 0 before it did. */
        protected int field_74936_d = -1;

        public Feature() {
        }

        protected Feature(Random rand, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
            super(0);
            this.scatteredFeatureSizeX = sizeX;
            this.scatteredFeatureSizeY = sizeY;
            this.scatteredFeatureSizeZ = sizeZ;
            this.coordBaseMode = rand.nextInt(4);
            boolean alongZ = this.coordBaseMode == 0 || this.coordBaseMode == 2;
            this.boundingBox = new StructureBoundingBox(x, y, z, x + (alongZ ? sizeX : sizeZ) - 1, y + sizeY - 1, z + (alongZ ? sizeZ : sizeX) - 1);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            tag.setInteger("Width", this.scatteredFeatureSizeX);
            tag.setInteger("Height", this.scatteredFeatureSizeY);
            tag.setInteger("Depth", this.scatteredFeatureSizeZ);
            tag.setInteger("HPos", this.field_74936_d);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            this.scatteredFeatureSizeX = tag.getInteger("Width");
            this.scatteredFeatureSizeY = tag.getInteger("Height");
            this.scatteredFeatureSizeZ = tag.getInteger("Depth");
            this.field_74936_d = tag.getInteger("HPos");
        }

        /** Moves the piece onto the average height of the ground under it, once; false while none of it is in {@code box}. */
        protected boolean func_74935_a(World world, StructureBoundingBox box, int up) {
            if (this.field_74936_d >= 0) return true;
            int sum = 0, count = 0;
            for (int z = this.boundingBox.minZ; z <= this.boundingBox.maxZ; ++z) {
                for (int x = this.boundingBox.minX; x <= this.boundingBox.maxX; ++x) {
                    if (!box.isVecInside(x, 64, z)) continue;
                    sum += Math.max(world.getTopSolidOrLiquidBlock(x, z), World.mcc$get$provider(world).getAverageGroundLevel());
                    ++count;
                }
            }
            if (count == 0) return false;
            this.field_74936_d = sum / count;
            this.boundingBox.offset(0, this.field_74936_d - this.boundingBox.minY + up, 0);
            return true;
        }

        /** The modern piece with the saved state; null for a mod's own kind, which builds itself. */
        ScatteredFeaturePiece mcc$modern(CompoundTag tag) {
            return null;
        }

        /** Jungle temple and hut stand on the average height of the ground, not below the world's own ground level; false while none of the piece is in the box. */
        boolean mcc$settled(World world, StructureBoundingBox box) {
            return this.func_74935_a(world, box, 0);
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.boundingBox == null || !mcc$settled(world, box)) return false;
            NBTTagCompound own = new NBTTagCompound();
            this.writeStructureToNBT(own);
            CompoundTag tag = own.mcc$modern().copy();
            StructureBoundingBox b = this.boundingBox;
            tag.put("BB", new IntArrayTag(new int[] {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}));
            tag.putInt("O", this.coordBaseMode);
            tag.putInt("GD", this.componentType);
            ScatteredFeaturePiece piece = mcc$modern(tag);
            if (piece == null || !(world.mcc$level() instanceof WorldGenLevel level)) return false;
            ServerLevel server = level.getLevel();
            BoundingBox part = new BoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
            piece.postProcess(level, level instanceof WorldGenRegion region ? server.structureManager().forWorldGenRegion(region) : server.structureManager(),
                    server.getChunkSource().getGenerator(), RandomSource.create(rand.nextLong()), part, ChunkPos.containing(part.getCenter()), part.getCenter());
            mcc$built(piece);
            return true;
        }

        /** Takes over what building changed: the height it settled on, the chests filled. */
        final void mcc$built(ScatteredFeaturePiece piece) {
            this.readStructureFromNBT(new NBTTagCompound(piece.createTag(null))); // these pieces save without asking the context
            BoundingBox now = piece.getBoundingBox();
            this.boundingBox = new StructureBoundingBox(now.minX(), now.minY(), now.minZ(), now.maxX(), now.maxY(), now.maxZ());
        }
    }

    public static class DesertPyramid extends Feature {
        /** 1.7.10 {@code field_74941_i}. */
        public static WeightedRandomChestContent[] itemsToGenerateInTemple = new WeightedRandomChestContent[0];

        private final boolean[] chests = new boolean[4];

        public DesertPyramid() {
        }

        public DesertPyramid(Random rand, int x, int z) {
            super(rand, x, 64, z, 21, 15, 21);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            for (int i = 0; i < chests.length; i++) tag.setBoolean("hasPlacedChest" + i, chests[i]);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            for (int i = 0; i < chests.length; i++) chests[i] = tag.getBoolean("hasPlacedChest" + i);
        }

        /** 1.7.10's desert temple never looked for the ground: it stays at 64. */
        @Override
        boolean mcc$settled(World world, StructureBoundingBox box) {
            return true;
        }

        @Override
        ScatteredFeaturePiece mcc$modern(CompoundTag tag) {
            tag.putInt("HPos", 0); // settled: the modern temple sinks to the lowest ground under it otherwise
            return new DesertPyramidPiece(tag);
        }
    }

    public static class JunglePyramid extends Feature {
        /** 1.7.10 {@code field_74943_l}. */
        public static WeightedRandomChestContent[] junglePyramidsChestContents = new WeightedRandomChestContent[0];

        private static final String[] PLACED = {"placedMainChest", "placedHiddenChest", "placedTrap1", "placedTrap2"};
        private final boolean[] placed = new boolean[4];

        public JunglePyramid() {
        }

        public JunglePyramid(Random rand, int x, int z) {
            super(rand, x, 64, z, 12, 10, 15);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            for (int i = 0; i < placed.length; i++) tag.setBoolean(PLACED[i], placed[i]);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            for (int i = 0; i < placed.length; i++) placed[i] = tag.getBoolean(PLACED[i]);
        }

        @Override
        ScatteredFeaturePiece mcc$modern(CompoundTag tag) {
            return new JungleTemplePiece(tag);
        }
    }

    public static class SwampHut extends Feature {
        private boolean hasWitch;
        /** The modern hut's cat. */
        private boolean mcc$cat;

        public SwampHut() {
        }

        public SwampHut(Random rand, int x, int z) {
            super(rand, x, 64, z, 7, 5, 9);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("Witch", this.hasWitch);
            tag.setBoolean("Cat", this.mcc$cat);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.hasWitch = tag.getBoolean("Witch");
            this.mcc$cat = tag.getBoolean("Cat");
        }

        @Override
        ScatteredFeaturePiece mcc$modern(CompoundTag tag) {
            return new SwampHutPiece(tag);
        }
    }
}
