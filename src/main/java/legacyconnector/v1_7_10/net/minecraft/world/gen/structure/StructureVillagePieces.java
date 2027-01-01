package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;

/**
 * The base classes mods' village components extend (Forge's village creation handlers build them). The vanilla village
 * layout itself is the modern jigsaw one; see {@code LegacyVillages} for how legacy components are placed in it.
 */
public class StructureVillagePieces {
    /** The names the pieces are saved by. */
    public static void registerVillagePieces() {
        MapGenStructureIO.registerStructureComponent(House1.class, "ViBH");
        MapGenStructureIO.registerStructureComponent(Field1.class, "ViDF");
        MapGenStructureIO.registerStructureComponent(Field2.class, "ViF");
        MapGenStructureIO.registerStructureComponent(Torch.class, "ViL");
        MapGenStructureIO.registerStructureComponent(Hall.class, "ViPH");
        MapGenStructureIO.registerStructureComponent(House4Garden.class, "ViSH");
        MapGenStructureIO.registerStructureComponent(WoodHut.class, "ViSmH");
        MapGenStructureIO.registerStructureComponent(Church.class, "ViST");
        MapGenStructureIO.registerStructureComponent(House2.class, "ViS");
        MapGenStructureIO.registerStructureComponent(Start.class, "ViStart");
        MapGenStructureIO.registerStructureComponent(Path.class, "ViSR");
        MapGenStructureIO.registerStructureComponent(House3.class, "ViTRH");
        MapGenStructureIO.registerStructureComponent(Well.class, "ViW");
    }

    /** The obfuscated name of {@link #registerVillagePieces}. */
    public static void func_143016_a() {
        registerVillagePieces();
    }

    public static class PieceWeight {
        public Class villagePieceClass;
        public final int villagePieceWeight;
        public int villagePiecesSpawned;
        public int villagePiecesLimit;

        public PieceWeight(Class pieceClass, int weight, int limit) {
            this.villagePieceClass = pieceClass;
            this.villagePieceWeight = weight;
            this.villagePiecesLimit = limit;
        }

        public boolean canSpawnMoreVillagePiecesOfType(int size) {
            return this.villagePiecesLimit == 0 || this.villagePiecesSpawned < this.villagePiecesLimit;
        }

        public boolean canSpawnMoreVillagePieces() {
            return this.villagePiecesLimit == 0 || this.villagePiecesSpawned < this.villagePiecesLimit;
        }
    }

    public abstract static class Village extends StructureComponent {
        protected int field_143015_k = -1;
        /** Whether {@link #mcc$setGroundLevel} gave the ground (a street below y 0 has a negative height, which -1 as "unset" cannot tell). */
        private boolean mcc$groundSet;

        /** The ground the component builds on, the first free block over it (set when the village generator already placed it on the street). */
        public void mcc$setGroundLevel(int y) {
            mcc$setGroundLevel(y, y);
        }

        /** The same for a building that gets another answer when it asks for the average ground (one an older version of the layer began to build). */
        public void mcc$setGroundLevel(int y, int average) {
            this.field_143015_k = y;
            this.mcc$average = average;
            this.mcc$groundSet = true;
        }

        private int mcc$average;
        private int villagersSpawned;
        private boolean field_143014_b;

        public Village() {
        }

        protected Village(Start start, int type) {
            super(type);
            if (start != null) this.field_143014_b = start.inDesert;
            this.mcc$startPiece = start;
        }

        /** 1.4.7 to 1.6.4 {@code ComponentVillage.startPiece}: the village's start piece (read through the forward layer's field getter). */
        private Start mcc$startPiece;

        public Start mcc$startPiece() {
            return this.mcc$startPiece;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            tag.setInteger("HPos", this.field_143015_k);
            tag.setInteger("VCount", this.villagersSpawned);
            tag.setByte("Desert", (byte) (this.field_143014_b ? 1 : 0));
            if (this.mcc$legacyLayout()) tag.setBoolean("mcc:layout", true);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            this.field_143015_k = tag.getInteger("HPos");
            this.villagersSpawned = tag.getInteger("VCount");
            this.field_143014_b = tag.getByte("Desert") == 1;
            this.mcc$layout = tag.getBoolean("mcc:layout");
        }

        /** Saved with a piece of such a village: the layer keeps every piece by itself, so one read back has no start. */
        private boolean mcc$layout;

        /** Whether this piece belongs to a village legacy code lays out itself: its start has the world's chunk manager (the stand-ins for a modern village have none). */
        boolean mcc$legacyLayout() {
            return this.mcc$layout || this.mcc$startPiece != null && this.mcc$startPiece.worldChunkMngr != null;
        }

        /** The biome look of a start piece, which is made before its village has one. */
        void mcc$own(Start start) {
            this.mcc$startPiece = start;
            this.field_143014_b = start.inDesert;
        }

        /** Gives a piece read from the save its village's start again; how it looks was saved with it. */
        final void mcc$rejoin(Start start) {
            this.mcc$startPiece = start;
        }

        protected StructureComponent getNextComponentNN(Start start, List list, Random rand, int y, int offset) {
            switch (this.coordBaseMode) {
                case 0:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.minX - 1, this.boundingBox.minY + y, this.boundingBox.minZ + offset, 1, this.getComponentType());
                case 1:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.minX + offset, this.boundingBox.minY + y, this.boundingBox.minZ - 1, 2, this.getComponentType());
                case 2:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.minX - 1, this.boundingBox.minY + y, this.boundingBox.minZ + offset, 1, this.getComponentType());
                case 3:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.minX + offset, this.boundingBox.minY + y, this.boundingBox.minZ - 1, 2, this.getComponentType());
                default:
                    return null;
            }
        }

        protected StructureComponent getNextComponentPP(Start start, List list, Random rand, int y, int offset) {
            switch (this.coordBaseMode) {
                case 0:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.maxX + 1, this.boundingBox.minY + y, this.boundingBox.minZ + offset, 3, this.getComponentType());
                case 1:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.minX + offset, this.boundingBox.minY + y, this.boundingBox.maxZ + 1, 0, this.getComponentType());
                case 2:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.maxX + 1, this.boundingBox.minY + y, this.boundingBox.minZ + offset, 3, this.getComponentType());
                case 3:
                    return getNextVillageStructureComponent(start, list, rand, this.boundingBox.minX + offset, this.boundingBox.minY + y, this.boundingBox.maxZ + 1, 0, this.getComponentType());
                default:
                    return null;
            }
        }

        protected int getAverageGroundLevel(World world, StructureBoundingBox box) {
            // placed on a street by the modern village generator (mcc$setGroundLevel): the ground is known, as the first free block over
            // it, which is what this method returns (the average of getTopSolidOrLiquidBlock). Components
            // that keep their own average-ground field (Forestry's apiarist house in 1.4.7 to 1.5.2) shift their box by (average minus
            // its top plus a constant) when they first build; an average measured from the terrain here moved the building away from
            // its plot (buried it).
            if (this.mcc$groundSet) return mcc$legacyLevel(this.mcc$average);
            int total = 0;
            int count = 0;
            for (int z = this.boundingBox.minZ; z <= this.boundingBox.maxZ; ++z) {
                for (int x = this.boundingBox.minX; x <= this.boundingBox.maxX; ++x) {
                    if (box.isVecInside(x, 64, z)) {
                        total += Math.max(world.getTopSolidOrLiquidBlock(x, z), World.mcc$get$provider(world).getAverageGroundLevel());
                        ++count;
                    }
                }
            }
            return count == 0 ? -1 : mcc$legacyLevel(total / count);
        }

        /**
         * 1.7.10 buildings read a negative average ground level as "no ground here" and build nothing. Ground below y 0 (a flat world, the lowered
         * 1.18+ terrain) is a real level there, so it is answered as 0 and the piece's heights are shifted by the difference
         * ({@code mcc$yBias}, taken off again by {@code getYWithOffset}): the building stands on the real ground.
         */
        private int mcc$legacyLevel(int level) {
            if (level >= 0) {
                this.mcc$yBias = 0;
                return level;
            }
            this.mcc$yBias = -level;
            return 0;
        }

        /** The plot of a vanilla building at a path (see VanillaVillageBuildings), or null where it does not fit. */
        protected static StructureBoundingBox mcc$plot(String kind, Start start, List list, int x, int y, int z, int facing) {
            int[] size = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaVillageBuildings.size(kind, start != null && start.inDesert, facing);
            if (size == null) return null;
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, size[0], size[1], size[2], facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? box : null;
        }

        /** Builds the vanilla building of this plot inside {@code clip}. */
        protected boolean mcc$build(String kind, World world, Random rand, StructureBoundingBox clip) {
            if (!this.mcc$legacyLayout()) {
                org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaVillageBuildings.place(kind, this.field_143014_b, this.coordBaseMode, this.boundingBox, world, rand, clip);
                return true;
            }
            int ground = this.mcc$surface(world);
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaVillageBuildings.place(kind, this.field_143014_b, this.coordBaseMode, this.boundingBox, world, rand, clip, ground);
            int profession = switch (kind) {
                case "library" -> 1;
                case "church" -> 2;
                case "smithy" -> 3;
                case "hall" -> 4;
                case "field", "large_field" -> -1;
                default -> 0;
            };
            if (profession >= 0) this.mcc$settle(world, clip, ground, profession);
            return true;
        }

        private int mcc$surface = Integer.MIN_VALUE;

        /** The air above the ground at the plot: one height for every chunk the piece crosses, asked of the generator once. */
        protected int mcc$surface(World world) {
            if (this.mcc$surface == Integer.MIN_VALUE) {
                this.mcc$surface = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaVillageBuildings.surface(world, this.boundingBox);
            }
            return this.mcc$surface;
        }

        /** Puts the building's villager on a free floor near its middle, once (by the chunk that holds the middle). */
        private void mcc$settle(World world, StructureBoundingBox clip, int ground, int profession) {
            int cx = (this.boundingBox.minX + this.boundingBox.maxX) / 2, cz = (this.boundingBox.minZ + this.boundingBox.maxZ) / 2;
            if (this.villagersSpawned > 0 || cx < clip.minX || cx > clip.maxX || cz < clip.minZ || cz > clip.maxZ) return;
            for (int r = 0; r <= 3; r++) {
                for (int x = Math.max(cx - r, clip.minX); x <= Math.min(cx + r, clip.maxX); x++) {
                    for (int z = Math.max(cz - r, clip.minZ); z <= Math.min(cz + r, clip.maxZ); z++) {
                        if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) != r) continue;
                        for (int y = ground - 1; y <= ground + 2; y++) {
                            if (!world.isAirBlock(x, y, z) || !world.isAirBlock(x, y + 1, z) || !world.getBlock(x, y - 1, z).getMaterial().blocksMovement()) continue;
                            this.villagersSpawned = 1;
                            org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge.spawn(world, profession, x + 0.5D, y, z + 0.5D);
                            return;
                        }
                    }
                }
            }
        }

        protected static boolean canVillageGoDeeper(StructureBoundingBox box) {
            return box != null && box.minY > 10;
        }

        protected void spawnVillagers(World world, StructureBoundingBox box, int x, int y, int z, int count) {
            if (this.villagersSpawned < count) {
                for (int i = this.villagersSpawned; i < count; ++i) {
                    int vx = this.getXWithOffset(x + i, z);
                    int vy = this.getYWithOffset(y);
                    int vz = this.getZWithOffset(x + i, z);
                    if (!box.isVecInside(vx, vy, vz)) break;
                    ++this.villagersSpawned;
                    org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge.spawn(world, this.getVillagerType(i), vx + 0.5D, vy, vz + 0.5D);
                }
            }
        }

        protected int getVillagerType(int index) {
            return 0;
        }

        /** 1.6.4: the block id this piece uses for a block id in its biome. */
        protected int getBiomeSpecificBlock(int id, int meta) {
            return legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(func_151558_b(legacyconnector.v1_6_4.net.minecraft.util.Ids.blockOrAir(id), meta));
        }

        /** 1.6.4: the metadata this piece uses for a block id in its biome. */
        protected int getBiomeSpecificBlockMetadata(int id, int meta) {
            return func_151557_c(legacyconnector.v1_6_4.net.minecraft.util.Ids.blockOrAir(id), meta);
        }

        private legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase mcc$biome() {
            return this.mcc$startPiece == null ? null : this.mcc$startPiece.biome;
        }

        /** The block a village uses here instead of a plains one (Forge's GetVillageBlockID event first). */
        protected Block func_151558_b(Block block, int meta) {
            var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetVillageBlockID(mcc$biome(), block, meta);
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
            if (event.getResult() == legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY) return event.replacement;
            if (this.field_143014_b) {
                if (block == Blocks.log || block == Blocks.log2) return Blocks.sandstone;
                if (block == Blocks.cobblestone) return Blocks.sandstone;
                if (block == Blocks.planks) return Blocks.sandstone;
                if (block == Blocks.oak_stairs) return Blocks.sandstone_stairs;
                if (block == Blocks.stone_stairs) return Blocks.sandstone_stairs;
                if (block == Blocks.gravel) return Blocks.sandstone;
            }
            return block;
        }

        /** The metadata of that block (Forge's GetVillageBlockMeta event first). */
        protected int func_151557_c(Block block, int meta) {
            var event = new legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetVillageBlockMeta(mcc$biome(), block, meta);
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
            if (event.getResult() == legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY) return event.replacement;
            if (this.field_143014_b) {
                if (block == Blocks.log || block == Blocks.log2) return 0;
                if (block == Blocks.cobblestone) return 0;
                if (block == Blocks.planks) return 2;
            }
            return meta;
        }

        @Override
        protected void placeBlockAtCurrentPosition(World world, Block block, int meta, int x, int y, int z, StructureBoundingBox box) {
            Block b = this.func_151558_b(block, meta);
            int m = this.func_151557_c(block, meta);
            super.placeBlockAtCurrentPosition(world, b, m, x, y, z, box);
        }

        @Override
        protected void fillWithBlocks(World world, StructureBoundingBox box, int x1, int y1, int z1, int x2, int y2, int z2, Block outer, Block inner, boolean onlyReplaceSolid) {
            Block o = this.func_151558_b(outer, 0);
            Block i = this.func_151558_b(inner, 0);
            super.fillWithMetadataBlocks(world, box, x1, y1, z1, x2, y2, z2, o, this.func_151557_c(outer, 0), i, this.func_151557_c(inner, 0), onlyReplaceSolid);
        }

        @Override
        protected void func_151554_b(World world, Block block, int meta, int x, int y, int z, StructureBoundingBox box) {
            Block b = this.func_151558_b(block, meta);
            int m = this.func_151557_c(block, meta);
            super.func_151554_b(world, b, m, x, y, z, box);
        }
    }

    public abstract static class Road extends Village {
        public Road() {
        }

        protected Road(Start start, int type) {
            super(start, type);
        }
    }

    public static class Well extends Village {
        public Well() {
        }

        public Well(Start start, int type, Random rand, int x, int z) {
            super(start, type);
            this.coordBaseMode = rand.nextInt(4);
            this.boundingBox = new StructureBoundingBox(x, 64, z, x + 6 - 1, 78, z + 6 - 1);
        }

        /** The four paths leaving the well. */
        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            Start start = (Start) parent;
            getNextComponentVillagePath(start, list, rand, this.boundingBox.minX - 1, this.boundingBox.maxY - 4, this.boundingBox.minZ + 1, 1, this.getComponentType());
            getNextComponentVillagePath(start, list, rand, this.boundingBox.maxX - 3, this.boundingBox.maxY - 4, this.boundingBox.minZ - 1, 2, this.getComponentType());
            getNextComponentVillagePath(start, list, rand, this.boundingBox.maxX + 1, this.boundingBox.maxY - 4, this.boundingBox.maxZ - 3, 3, this.getComponentType());
            getNextComponentVillagePath(start, list, rand, this.boundingBox.minX + 1, this.boundingBox.maxY - 4, this.boundingBox.maxZ + 1, 0, this.getComponentType());
        }

        /** 1.7.10's well: a cobblestone shaft of water with a fenced roof. */
        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (!(this instanceof Start) && this.getClass() != Well.class) return true;
            if (this.field_143015_k < 0) {
                this.field_143015_k = this.getAverageGroundLevel(world, box);
                if (this.field_143015_k < 0) return true;
                this.boundingBox.offset(0, this.field_143015_k - this.boundingBox.maxY + 3, 0);
            }
            this.fillWithBlocks(world, box, 1, 0, 1, 4, 12, 4, Blocks.cobblestone, Blocks.flowing_water, false);
            this.placeBlockAtCurrentPosition(world, Blocks.air, 0, 2, 12, 2, box);
            this.placeBlockAtCurrentPosition(world, Blocks.air, 0, 3, 12, 2, box);
            this.placeBlockAtCurrentPosition(world, Blocks.air, 0, 2, 12, 3, box);
            this.placeBlockAtCurrentPosition(world, Blocks.air, 0, 3, 12, 3, box);
            for (int i = 13; i <= 14; i++) {
                this.placeBlockAtCurrentPosition(world, Blocks.fence, 0, 1, i, 1, box);
                this.placeBlockAtCurrentPosition(world, Blocks.fence, 0, 4, i, 1, box);
                this.placeBlockAtCurrentPosition(world, Blocks.fence, 0, 1, i, 4, box);
                this.placeBlockAtCurrentPosition(world, Blocks.fence, 0, 4, i, 4, box);
            }
            this.fillWithBlocks(world, box, 1, 15, 1, 4, 15, 4, Blocks.cobblestone, Blocks.cobblestone, false);
            for (int k = 0; k <= 5; k++) {
                for (int l = 0; l <= 5; l++) {
                    if (l == 0 || l == 5 || k == 0 || k == 5) {
                        this.placeBlockAtCurrentPosition(world, Blocks.gravel, 0, l, 11, k, box);
                        this.clearCurrentPositionBlocksUpwards(world, l, 12, k, box);
                    }
                }
            }
            return true;
        }
    }

    public static class Path extends Road {
        public Path() {
        }

        private int length;

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setInteger("Length", this.length);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            super.readStructureFromNBT(tag);
            this.length = tag.getInteger("Length");
        }

        public Path(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
            this.length = Math.max(box.getXSize(), box.getZSize());
        }

        /** The plot of a street of 3 to 5 sections in front of (x, y, z), shortened until it meets nothing; null when even one section collides. */
        public static StructureBoundingBox func_74933_a(Start start, List list, Random rand, int x, int y, int z, int facing) {
            for (int i = 7 * legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 3, 5); i >= 7; i -= 7) {
                StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 3, 3, i, facing);
                if (StructureComponent.findIntersecting(list, box) == null) return box;
            }
            return null;
        }

        /** Buildings along both sides, and sometimes a street leaving at the end. */
        @Override
        public void buildComponent(StructureComponent parent, List list, Random rand) {
            Start start = (Start) parent;
            boolean flag = false;
            for (int i = rand.nextInt(5); i < this.length - 8; i += 2 + rand.nextInt(5)) {
                StructureComponent c = this.getNextComponentNN(start, list, rand, 0, i);
                if (c != null) {
                    i += Math.max(c.getBoundingBox().getXSize(), c.getBoundingBox().getZSize());
                    flag = true;
                }
            }
            for (int i = rand.nextInt(5); i < this.length - 8; i += 2 + rand.nextInt(5)) {
                StructureComponent c = this.getNextComponentPP(start, list, rand, 0, i);
                if (c != null) {
                    i += Math.max(c.getBoundingBox().getXSize(), c.getBoundingBox().getZSize());
                    flag = true;
                }
            }
            StructureBoundingBox b = this.boundingBox;
            int type = this.getComponentType();
            if (flag && rand.nextInt(3) > 0) {
                switch (this.coordBaseMode) {
                    case 0 -> getNextComponentVillagePath(start, list, rand, b.minX - 1, b.minY, b.maxZ - 2, 1, type);
                    case 1 -> getNextComponentVillagePath(start, list, rand, b.minX, b.minY, b.minZ - 1, 2, type);
                    case 2 -> getNextComponentVillagePath(start, list, rand, b.minX - 1, b.minY, b.minZ, 1, type);
                    default -> getNextComponentVillagePath(start, list, rand, b.maxX - 2, b.minY, b.minZ - 1, 2, type);
                }
            }
            if (flag && rand.nextInt(3) > 0) {
                switch (this.coordBaseMode) {
                    case 0 -> getNextComponentVillagePath(start, list, rand, b.maxX + 1, b.minY, b.maxZ - 2, 3, type);
                    case 1 -> getNextComponentVillagePath(start, list, rand, b.minX, b.minY, b.maxZ + 1, 0, type);
                    case 2 -> getNextComponentVillagePath(start, list, rand, b.maxX + 1, b.minY, b.minZ, 3, type);
                    default -> getNextComponentVillagePath(start, list, rand, b.maxX - 2, b.minY, b.maxZ + 1, 0, type);
                }
            }
        }

        /** The street: gravel on the ground (planks over water), cobblestone below. */
        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            for (int x = this.boundingBox.minX; x <= this.boundingBox.maxX; x++) {
                for (int z = this.boundingBox.minZ; z <= this.boundingBox.maxZ; z++) {
                    if (!box.isVecInside(x, 64, z)) continue;
                    int y = world.getTopSolidOrLiquidBlock(x, z) - 1;
                    if (y < 1) continue;
                    Block top = world.getBlock(x, y, z);
                    if (top.getMaterial().isLiquid()) world.setBlock(x, y, z, Blocks.planks, 0, 2);
                    else {
                        world.setBlock(x, y, z, Blocks.gravel, 0, 2);
                        world.setBlock(x, y - 1, z, Blocks.cobblestone, 0, 2);
                    }
                }
            }
            return true;
        }
    }

    public static class Start extends Well {
        public WorldChunkManager worldChunkMngr;
        public boolean inDesert;
        /** Forge: the biome the village is in. */
        public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase biome;
        public int terrainType;
        public PieceWeight structVillagePieceWeight;
        public List structureVillageWeightedPieceList;
        public List field_74932_i = new java.util.ArrayList();
        public List field_74930_j = new java.util.ArrayList();

        public Start() {
        }

        public Start(WorldChunkManager manager, int type, Random rand, int x, int z, List pieces, int terrainType) {
            super(null, 0, rand, x, z);
            this.worldChunkMngr = manager;
            this.structureVillageWeightedPieceList = pieces;
            this.terrainType = terrainType;
            if (manager == null) return;
            this.biome = manager.getBiomeGenAt(x, z);
            this.inDesert = this.biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desert
                    || this.biome == legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desertHills;
            this.mcc$own(this);
        }

        public WorldChunkManager getWorldChunkManager() {
            return this.worldChunkMngr;
        }

        /** What a start read from the save lacks: its world's chunk manager, by which its pieces know that old code laid them out, and the biome. */
        void mcc$resume(WorldChunkManager manager) {
            if (manager == null) return;
            this.worldChunkMngr = manager;
            this.biome = manager.getBiomeGenAt(this.boundingBox.minX, this.boundingBox.minZ);
            this.inDesert = ((Village) this).field_143014_b;
        }
    }

    // Vanilla's village buildings. Their factories (func_749xx_a) are what mods' own village layouts call to add a vanilla
    // house: each is the modern village building of the same use (see VanillaVillageBuildings), on a plot sized from it that
    // lies against the path; null, as in 1.7.10, when the plot is taken or too deep (the caller tries another piece).

    public static class House1 extends Village {
        public House1() {
        }

        public House1(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("library", world, rand, box);
        }

        /** The library's villager is a librarian. */
        @Override
        protected int getVillagerType(int index) {
            return 1;
        }

        public static House1 func_74898_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("library", start, list, x, y, z, facing);
            return plot == null ? null : new House1(start, type, rand, plot, facing);
        }
    }

    public static class House2 extends Village {
        /** 1.7.10 {@code field_74918_a}: the smithy chest; additions end up in the loot table (see StructureChestFields). */
        public static legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent[] villageBlacksmithChestContents =
                new legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent[0];

        public House2() {
        }

        public House2(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("smithy", world, rand, box);
        }

        /** The smithy's villager is a smith. */
        @Override
        protected int getVillagerType(int index) {
            return 3;
        }

        public static House2 func_74915_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("smithy", start, list, x, y, z, facing);
            return plot == null ? null : new House2(start, type, rand, plot, facing);
        }
    }

    public static class House3 extends Village {
        public House3() {
        }

        public House3(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("big_house", world, rand, box);
        }

        public static House3 func_74921_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("big_house", start, list, x, y, z, facing);
            return plot == null ? null : new House3(start, type, rand, plot, facing);
        }
    }

    public static class House4Garden extends Village {
        public House4Garden() {
        }

        public House4Garden(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("garden_house", world, rand, box);
        }

        public static House4Garden func_74912_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("garden_house", start, list, x, y, z, facing);
            return plot == null ? null : new House4Garden(start, type, rand, plot, facing);
        }
    }

    public static class WoodHut extends Village {
        public WoodHut() {
        }

        public WoodHut(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("hut", world, rand, box);
        }

        public static WoodHut func_74908_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("hut", start, list, x, y, z, facing);
            return plot == null ? null : new WoodHut(start, type, rand, plot, facing);
        }
    }

    public static class Hall extends Village {
        public Hall() {
        }

        public Hall(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("hall", world, rand, box);
        }

        /** The first villager of the hall is a butcher, the others are farmers. */
        @Override
        protected int getVillagerType(int index) {
            return index == 0 ? 4 : 0;
        }

        public static Hall func_74906_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("hall", start, list, x, y, z, facing);
            return plot == null ? null : new Hall(start, type, rand, plot, facing);
        }
    }

    public static class Field1 extends Village {
        public Field1() {
        }

        public Field1(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("large_field", world, rand, box);
        }

        public static Field1 func_74900_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("large_field", start, list, x, y, z, facing);
            return plot == null ? null : new Field1(start, type, rand, plot, facing);
        }
    }

    public static class Field2 extends Village {
        public Field2() {
        }

        public Field2(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("field", world, rand, box);
        }

        public static Field2 func_74902_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("field", start, list, x, y, z, facing);
            return plot == null ? null : new Field2(start, type, rand, plot, facing);
        }
    }

    public static class Church extends Village {
        public Church() {
        }

        public Church(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return mcc$build("church", world, rand, box);
        }

        /** The church's villager is a priest. */
        protected int getVillagerType(int existing) {
            return 2;
        }

        public static Church func_74919_a(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
            StructureBoundingBox plot = mcc$plot("church", start, list, x, y, z, facing);
            return plot == null ? null : new Church(start, type, rand, plot, facing);
        }
    }

    /**
     * The vanilla buildings' weights for a layout a mod continues from its own path (1.7.10's base list; the modern village
     * already has its own houses, so each kind comes once or twice).
     */
    public static List<PieceWeight> mcc$vanillaWeights() {
        List<PieceWeight> out = new java.util.ArrayList<>();
        out.add(new PieceWeight(House4Garden.class, 4, 2));
        out.add(new PieceWeight(Church.class, 20, 1));
        out.add(new PieceWeight(House1.class, 20, 1));
        out.add(new PieceWeight(WoodHut.class, 3, 2));
        out.add(new PieceWeight(Hall.class, 15, 1));
        out.add(new PieceWeight(Field1.class, 3, 1));
        out.add(new PieceWeight(Field2.class, 3, 2));
        out.add(new PieceWeight(House2.class, 15, 1));
        out.add(new PieceWeight(House3.class, 8, 1));
        return out;
    }

    /** 1.7.10's village piece list: vanilla's buildings with their per-village limits, then the mods' (creation handlers). */
    public static List getStructureVillageWeightedPieceList(Random rand, int size) {
        List<PieceWeight> out = new java.util.ArrayList<>();
        out.add(new PieceWeight(House4Garden.class, 4, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 2 + size, 4 + size * 2)));
        out.add(new PieceWeight(Church.class, 20, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 0 + size, 1 + size)));
        out.add(new PieceWeight(House1.class, 20, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 0 + size, 2 + size)));
        out.add(new PieceWeight(WoodHut.class, 3, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 2 + size, 5 + size * 3)));
        out.add(new PieceWeight(Hall.class, 15, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 0 + size, 2 + size)));
        out.add(new PieceWeight(Field1.class, 3, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 1 + size, 4 + size)));
        out.add(new PieceWeight(Field2.class, 3, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 2 + size, 4 + size * 2)));
        out.add(new PieceWeight(House2.class, 15, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 0, 1 + size)));
        out.add(new PieceWeight(House3.class, 8, legacyconnector.v1_7_10.net.minecraft.util.MathHelper.getRandomIntegerInRange(rand, 0 + size, 3 + size * 2)));
        for (var handler : org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge.creationHandlers()) {
            try {
                PieceWeight w = handler.getVillagePieceWeight(rand, size);
                if (w != null) out.add(w);
            } catch (RuntimeException | LinkageError e) {
                // a handler that cannot answer adds nothing
            }
        }
        out.removeIf(w -> w.villagePiecesLimit == 0);
        return out;
    }

    /** A street continuing the layout from (x, y, z), or null (too deep, too far from the start or blocked; the biome rule is the generator's, at the village's start). */
    public static StructureComponent getNextComponentVillagePath(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
        if (start == null || type > 3 + start.terrainType || start.getBoundingBox() == null) return null;
        if (Math.abs(x - start.getBoundingBox().minX) > 112 || Math.abs(z - start.getBoundingBox().minZ) > 112) return null;
        StructureBoundingBox box = Path.func_74933_a(start, list, rand, x, y, z, facing);
        if (box == null || box.minY <= 10) return null;
        Path path = new Path(start, type, rand, box, facing);
        list.add(path);
        start.field_74930_j.add(path);
        return path;
    }

    /** One building of a weight: a vanilla one through its factory, a mod's through its village creation handler. */
    private static StructureComponent mcc$create(PieceWeight w, Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
        Class<?> c = w.villagePieceClass;
        if (c == House4Garden.class) return House4Garden.func_74912_a(start, list, rand, x, y, z, facing, type);
        if (c == Church.class) return Church.func_74919_a(start, list, rand, x, y, z, facing, type);
        if (c == House1.class) return House1.func_74898_a(start, list, rand, x, y, z, facing, type);
        if (c == WoodHut.class) return WoodHut.func_74908_a(start, list, rand, x, y, z, facing, type);
        if (c == Hall.class) return Hall.func_74906_a(start, list, rand, x, y, z, facing, type);
        if (c == Field1.class) return Field1.func_74900_a(start, list, rand, x, y, z, facing, type);
        if (c == Field2.class) return Field2.func_74902_a(start, list, rand, x, y, z, facing, type);
        if (c == House2.class) return House2.func_74915_a(start, list, rand, x, y, z, facing, type);
        if (c == House3.class) return House3.func_74921_a(start, list, rand, x, y, z, facing, type);
        for (var handler : org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge.creationHandlers()) {
            if (handler.getComponentClass() != c) continue;
            Object built = handler.buildComponent(w, start, list, rand, x, y, z, facing, type);
            return built instanceof StructureComponent component ? component : null;
        }
        return null;
    }

    /** The next building at a path of a legacy layout. It joins the pieces and the start's pending list, whose entries the planner lets extend the layout in turn. */
    static StructureComponent getNextVillageStructureComponent(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
        if (start == null || type > 50 || start.getBoundingBox() == null) return null;
        if (Math.abs(x - start.getBoundingBox().minX) > 112 || Math.abs(z - start.getBoundingBox().minZ) > 112) return null;
        Village piece = getNextVillageComponent(start, list, rand, x, y, z, facing, type + 1);
        if (piece != null) {
            list.add(piece);
            start.field_74932_i.add(piece);
        }
        return piece;
    }

    /**
     * The choice of a building as 1.7.10 made it: weighted among the start's pieces, five tries, none twice in a row while there are others, a lamp post
     * where nothing fits. A piece with none left leaves the start's list. Private in 1.7.10, mods that lay out villages of their own call it.
     */
    static Village getNextVillageComponent(Start start, List list, Random rand, int x, int y, int z, int facing, int type) {
        List<?> weights = start.structureVillageWeightedPieceList;
        int total = weights == null ? 0 : mcc$total(weights);
        if (total <= 0) return null;
        for (int attempt = 0; attempt < 5; attempt++) {
            int r = rand.nextInt(total);
            for (Object o : weights) {
                PieceWeight w = (PieceWeight) o;
                r -= w.villagePieceWeight;
                if (r >= 0) continue;
                if (!w.canSpawnMoreVillagePiecesOfType(type) || w == start.structVillagePieceWeight && weights.size() > 1) break;
                if (mcc$create(w, start, list, rand, x, y, z, facing, type) instanceof Village piece) {
                    w.villagePiecesSpawned++;
                    start.structVillagePieceWeight = w;
                    if (!w.canSpawnMoreVillagePieces()) weights.remove(w);
                    return piece;
                }
            }
        }
        StructureBoundingBox plot = Torch.func_74904_a(start, list, rand, x, y, z, facing);
        return plot == null ? null : new Torch(start, type, rand, plot, facing);
    }

    /** The sum of all weights, -1 when no piece with a limit is left. */
    private static int mcc$total(List<?> weights) {
        boolean left = false;
        int total = 0;
        for (Object o : weights) {
            PieceWeight w = (PieceWeight) o;
            left |= w.villagePiecesLimit > 0 && w.villagePiecesSpawned < w.villagePiecesLimit;
            total += w.villagePieceWeight;
        }
        return left ? total : -1;
    }

    /** The lamp post: three fences, black wool and four torches. */
    public static class Torch extends Village {
        public Torch() {
        }

        public Torch(Start start, int type, Random rand, StructureBoundingBox box, int facing) {
            super(start, type);
            this.coordBaseMode = facing;
            this.boundingBox = box;
        }

        public static StructureBoundingBox func_74904_a(Start start, List list, Random rand, int x, int y, int z, int facing) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 3, 4, 2, facing);
            return StructureComponent.findIntersecting(list, box) != null ? null : box;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.field_143015_k < 0) {
                this.field_143015_k = this.getAverageGroundLevel(world, box);
                if (this.field_143015_k < 0) return true;
                this.boundingBox.offset(0, this.field_143015_k - this.boundingBox.maxY + 4 - 1, 0);
            }
            this.fillWithBlocks(world, box, 0, 0, 0, 2, 3, 1, Blocks.air, Blocks.air, false);
            for (int y = 0; y < 3; y++) this.placeBlockAtCurrentPosition(world, Blocks.fence, 0, 1, y, 0, box);
            this.placeBlockAtCurrentPosition(world, Blocks.wool, 15, 1, 3, 0, box);
            this.placeBlockAtCurrentPosition(world, Blocks.torch, 0, 0, 3, 0, box);
            this.placeBlockAtCurrentPosition(world, Blocks.torch, 0, 1, 3, 1, box);
            this.placeBlockAtCurrentPosition(world, Blocks.torch, 0, 2, 3, 0, box);
            this.placeBlockAtCurrentPosition(world, Blocks.torch, 0, 1, 3, -1, box);
            return true;
        }
    }
}
