package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 village pieces: the base class mod village houses extend ({@link Village}: ground level, biome-specific blocks, villagers),
 * the piece weights of the village creation handlers and the village start. In the overworld villages are the modern game's; where a mod's chunk
 * generator lays out old ones ({@link MapGenVillage}) they are put together and built here, as 1.12.2 did.
 */
public class StructureVillagePieces {
    public static void registerVillagePieces() {
        MapGenStructureIO.registerStructureComponent(House1.class, "ViBH");
        MapGenStructureIO.registerStructureComponent(Field1.class, "ViDF");
        MapGenStructureIO.registerStructureComponent(Field2.class, "ViF");
        MapGenStructureIO.registerStructureComponent(Hall.class, "ViPH");
        MapGenStructureIO.registerStructureComponent(House4Garden.class, "ViSH");
        MapGenStructureIO.registerStructureComponent(WoodHut.class, "ViSmH");
        MapGenStructureIO.registerStructureComponent(Church.class, "ViST");
        MapGenStructureIO.registerStructureComponent(House2.class, "ViS");
        MapGenStructureIO.registerStructureComponent(Torch.class, "ViL");
        MapGenStructureIO.registerStructureComponent(House3.class, "ViTRH");
        MapGenStructureIO.registerStructureComponent(Path.class, "ViSR");
        MapGenStructureIO.registerStructureComponent(Well.class, "ViW");
        MapGenStructureIO.registerStructureComponent(Start.class, "ViStart");
    }

    /** A modern block state as a legacy one. */
    static IBlockState mcc$state(net.minecraft.world.level.block.state.BlockState state) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
    }

    static IBlockState mcc$of(net.minecraft.world.level.block.Block block) {
        return mcc$state(block.defaultBlockState());
    }

    static net.minecraft.world.level.block.state.BlockState mcc$modern(IBlockState state) {
        return state == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
    }

    static IBlockState mcc$stairs(net.minecraft.world.level.block.Block stairs, net.minecraft.core.Direction facing) {
        return mcc$state(stairs.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, facing));
    }

    /**
     * Adds a road piece leading away from {@code x, y, z} (3 wide, 7 to 35 long, as long as it fits) to the village; null when the
     * village is too far out or nothing fits. The road adds its houses and side roads when its turn comes ({@link Path#buildComponent}).
     */
    public static StructureComponent generateAndAddRoadPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing,
            int type) {
        if (start == null || type > 3 + start.terrainType) return null;
        if (Math.abs(x - start.getBoundingBox().minX) > 112 || Math.abs(z - start.getBoundingBox().minZ) > 112) return null;
        StructureBoundingBox box = Path.findPieceBox(start, list, rand, x, y, z, facing);
        if (box == null || box.minY <= 10) return null;
        Path path = new Path(start, type, rand, box, facing);
        list.add(path);
        start.pendingRoads.add(path);
        return path;
    }

    /** The house that weight stands for, when it fits there: one of the game's, or the one its creation handler builds. */
    private static Village findAndCreateComponentFactory(Start start, PieceWeight weight, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing,
            int type) {
        Class<? extends Village> c = weight.villagePieceClass;
        if (c == House4Garden.class) return House4Garden.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == Church.class) return Church.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == House1.class) return House1.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == WoodHut.class) return WoodHut.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == Hall.class) return Hall.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == Field1.class) return Field1.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == Field2.class) return Field2.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == House2.class) return House2.createPiece(start, list, rand, x, y, z, facing, type);
        if (c == House3.class) return House3.createPiece(start, list, rand, x, y, z, facing, type);
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getVillageComponent(weight, start, list, rand, x, y, z, facing, type);
    }

    /** The sum of the weights, or -1 when no kind may come again. */
    private static int updatePieceWeight(List<PieceWeight> weights) {
        boolean more = false;
        int sum = 0;
        for (PieceWeight weight : weights) {
            if (weight.villagePiecesLimit > 0 && weight.villagePiecesSpawned < weight.villagePiecesLimit) more = true;
            sum += weight.villagePieceWeight;
        }
        return more ? sum : -1;
    }

    /** A house drawn by weight, not the kind placed last while there is another; the lamp post when five draws gave none that fits. */
    private static Village generateComponent(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
        List<PieceWeight> weights = start.structureVillageWeightedPieceList;
        int sum = updatePieceWeight(weights);
        if (sum <= 0) return null;
        for (int tries = 0; tries < 5; ++tries) {
            int drawn = rand.nextInt(sum);
            for (PieceWeight weight : weights) {
                drawn -= weight.villagePieceWeight;
                if (drawn >= 0) continue;
                if (!weight.canSpawnMoreVillagePiecesOfType(type) || weight == start.lastPlaced && weights.size() > 1) break;
                Village house = findAndCreateComponentFactory(start, weight, list, rand, x, y, z, facing, type);
                if (house == null) continue; // the next kinds are tried, as the number stays below 0
                ++weight.villagePiecesSpawned;
                start.lastPlaced = weight;
                if (!weight.canSpawnMoreVillagePieces()) weights.remove(weight);
                return house;
            }
        }
        StructureBoundingBox lamp = Torch.findPieceBox(start, list, rand, x, y, z, facing);
        return lamp == null ? null : new Torch(start, type, rand, lamp, facing);
    }

    /** Adds a house beside a road; null when the village is too large or too far out there, or nothing fits. */
    private static StructureComponent generateAndAddComponent(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
        if (start == null || type > 50) return null;
        if (Math.abs(x - start.getBoundingBox().minX) > 112 || Math.abs(z - start.getBoundingBox().minZ) > 112) return null;
        Village house = generateComponent(start, list, rand, x, y, z, facing, type + 1);
        if (house == null) return null;
        list.add(house);
        start.pendingHouses.add(house);
        return house;
    }

    /**
     * The houses a village of a size may have, how often each comes and how many there may be, with those of mods; the numbers are drawn from
     * {@code random} in 1.12.2's order.
     */
    public static List<PieceWeight> getStructureVillageWeightedPieceList(Random random, int size) {
        List<PieceWeight> list = new ArrayList<>();
        list.add(new PieceWeight(House4Garden.class, 4, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, 2 + size, 4 + size * 2)));
        list.add(new PieceWeight(Church.class, 20, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, size, 1 + size)));
        list.add(new PieceWeight(House1.class, 20, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, size, 2 + size)));
        list.add(new PieceWeight(WoodHut.class, 3, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, 2 + size, 5 + size * 3)));
        list.add(new PieceWeight(Hall.class, 15, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, size, 2 + size)));
        list.add(new PieceWeight(Field1.class, 3, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, 1 + size, 4 + size)));
        list.add(new PieceWeight(Field2.class, 3, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, 2 + size, 4 + size * 2)));
        list.add(new PieceWeight(House2.class, 15, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, 0, 1 + size)));
        list.add(new PieceWeight(House3.class, 8, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getInt(random, size, 3 + size * 2)));
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.addExtraVillageComponents(list, random, size);
        list.removeIf(weight -> weight.villagePiecesLimit == 0);
        return list;
    }

    /** How often and how many times a kind of village house may be placed. */
    public static class PieceWeight {
        public Class<? extends Village> villagePieceClass;
        public final int villagePieceWeight;
        public int villagePiecesSpawned;
        public int villagePiecesLimit;

        public PieceWeight(Class<? extends Village> pieceClass, int weight, int limit) {
            this.villagePieceClass = pieceClass;
            this.villagePieceWeight = weight;
            this.villagePiecesLimit = limit;
        }

        public boolean canSpawnMoreVillagePiecesOfType(int componentType) {
            return this.villagePiecesLimit == 0 || this.villagePiecesSpawned < this.villagePiecesLimit;
        }

        public boolean canSpawnMoreVillagePieces() {
            return this.villagePiecesLimit == 0 || this.villagePiecesSpawned < this.villagePiecesLimit;
        }
    }

    /** A village piece: knows its village's style (plains, desert, savanna, taiga) and ground level. */
    public abstract static class Village extends StructureComponent {
        protected int averageGroundLvl = -1;
        /** The ground the village assembly planned this piece on (-1: none); see {@link #mcc$setGroundLevel}. Not saved: placement only. */
        private int mcc$plannedGround = -1;
        private boolean mcc$plannedSet;
        private int villagersSpawned;
        protected int structureType;
        protected boolean isZombieInfested;
        protected Start startPiece;

        public Village() {
        }

        protected Village(Start start, int type) {
            super(type);
            if (start != null) {
                this.structureType = start.structureType;
                this.isZombieInfested = start.isZombieInfested;
                this.startPiece = start;
            }
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            tagCompound.setInteger("HPos", this.averageGroundLvl);
            tagCompound.setInteger("VCount", this.villagersSpawned);
            tagCompound.setByte("Type", (byte) this.structureType);
            tagCompound.setBoolean("Zombie", this.isZombieInfested);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            this.averageGroundLvl = tagCompound.getInteger("HPos");
            this.villagersSpawned = tagCompound.getInteger("VCount");
            this.structureType = tagCompound.getByte("Type");
            if (tagCompound.getBoolean("Desert")) this.structureType = 1;
            this.isZombieInfested = tagCompound.getBoolean("Zombie");
        }

        /** A house on the west or north side of a road running along {@code facing}, {@code along} blocks from its low end. */
        protected StructureComponent getNextComponentNN(Start start, List<StructureComponent> structureComponents, Random rand, int up, int along) {
            EnumFacing facing = this.getCoordBaseMode();
            if (facing == null) return null;
            StructureBoundingBox b = this.boundingBox;
            return switch (facing) {
                case WEST, EAST -> generateAndAddComponent(start, structureComponents, rand, b.minX + along, b.minY + up, b.minZ - 1, EnumFacing.NORTH, this.getComponentType());
                default -> generateAndAddComponent(start, structureComponents, rand, b.minX - 1, b.minY + up, b.minZ + along, EnumFacing.WEST, this.getComponentType());
            };
        }

        /** The same on the east or south side. */
        protected StructureComponent getNextComponentPP(Start start, List<StructureComponent> structureComponents, Random rand, int up, int along) {
            EnumFacing facing = this.getCoordBaseMode();
            if (facing == null) return null;
            StructureBoundingBox b = this.boundingBox;
            return switch (facing) {
                case WEST, EAST -> generateAndAddComponent(start, structureComponents, rand, b.minX + along, b.minY + up, b.maxZ + 1, EnumFacing.SOUTH, this.getComponentType());
                default -> generateAndAddComponent(start, structureComponents, rand, b.maxX + 1, b.minY + up, b.minZ + along, EnumFacing.EAST, this.getComponentType());
            };
        }

        /** The average height of the top solid blocks under the piece (at least sea level), or -1 when none of it is in the box. */
        protected int getAverageGroundLevel(World worldIn, StructureBoundingBox structurebb) {
            // A piece placed on a planned street builds at that street's ground. The layer places a legacy piece chunk by chunk, each time a
            // fresh component asking with that chunk's box only; a component that keeps the average in a field of its own (out of reach of
            // averageGroundLvl) would get one height per chunk and be built in steps (a mod house by water stood 1-2 blocks lower in the
            // chunks over the water). 1.12 asked once, for the first chunk, and kept the answer for every other one.
            if (mcc$plannedSet) return mcc$legacyLevel(mcc$plannedGround);
            int sum = 0;
            int count = 0;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            // 1.12 floors each column at the provider's average ground level - 1 (sea level in the overworld, 3 in a flat world)
            var provider = World.mcc$get$provider(worldIn);
            int floor = (provider == null ? worldIn.getSeaLevel() + 1 : provider.getAverageGroundLevel()) - 1;
            for (int k = this.boundingBox.minZ; k <= this.boundingBox.maxZ; ++k) {
                for (int l = this.boundingBox.minX; l <= this.boundingBox.maxX; ++l) {
                    pos.setPos(l, 64, k);
                    if (structurebb.isVecInside(pos)) {
                        sum += Math.max(worldIn.getTopSolidOrLiquidBlock(pos).getY(), floor);
                        ++count;
                    }
                }
            }
            return count == 0 ? -1 : mcc$legacyLevel(sum / count);
        }

        /**
         * A negative average ground level means "no ground" to a 1.12 building. Ground below y 0 (a flat world, the lowered 1.18+ terrain) is
         * answered as 0 and the piece's heights shifted by the difference ({@code mcc$yBias}, taken off by {@code getYWithOffset}).
         */
        private int mcc$legacyLevel(int level) {
            if (level >= 0) {
                this.mcc$yBias = 0;
                return level;
            }
            this.mcc$yBias = -level;
            return 0;
        }

        protected static boolean canVillageGoDeeper(StructureBoundingBox structurebb) {
            return structurebb != null && structurebb.minY > 10;
        }

        /** Spawns up to {@code count} villagers inside the piece (zombie villagers in an infested village), once. */
        protected void spawnVillagers(World worldIn, StructureBoundingBox structurebb, int x, int y, int z, int count) {
            if (this.villagersSpawned >= count) return;
            for (int i = this.villagersSpawned; i < count; ++i) {
                int j = this.getXWithOffset(x + i, z);
                int k = this.getYWithOffset(y);
                int l = this.getZWithOffset(x + i, z);
                if (!structurebb.isVecInside(new BlockPos(j, k, l))) break;
                ++this.villagersSpawned;
                var access = worldIn.mcc$access();
                var level = worldIn.mcc$levelObject();
                if (access == null || level == null) continue;
                var type = this.isZombieInfested ? net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER : net.minecraft.world.entity.EntityType.VILLAGER;
                var entity = type.create(level);
                if (entity == null) continue;
                entity.moveTo(j + 0.5D, k, l + 0.5D, 0.0F, 0.0F);
                if (entity instanceof net.minecraft.world.entity.Mob mob) mob.setPersistenceRequired();
                var forge = mcc$professionOf(i, worldIn.rand);
                if (forge != null && forge.mcc$modern() != null && entity instanceof net.minecraft.world.entity.npc.Villager villager) {
                    villager.setVillagerData(villager.getVillagerData().setProfession(forge.mcc$modern()));
                    org.kylebeep.legacyconnector.core.entity.LegacyProfessions.keep(villager);
                } else if (forge != null && forge.mcc$modern() != null && entity instanceof net.minecraft.world.entity.monster.ZombieVillager zombie) {
                    zombie.setVillagerData(zombie.getVillagerData().setProfession(forge.mcc$modern()));
                }
                if (access instanceof net.minecraft.world.level.ServerLevelAccessor server && entity instanceof net.minecraft.world.entity.Mob mob) {
                    mob.finalizeSpawn(server, org.kylebeep.legacyconnector.core.LocalDifficulty.at(server, entity.blockPosition()), net.minecraft.world.entity.MobSpawnType.STRUCTURE, null);
                }
                access.addFreshEntity(entity);
            }
        }

        protected int chooseProfession(int villagersSpawnedIn, int currentVillagerProfession) {
            return currentVillagerProfession;
        }

        /**
         * As in 1.12.2 the piece is told whom it has before it, a farmer in a zombie village, else a villager of a random profession, and its answer
         * counts whatever it is: a piece that chooses none leaves the villager what he was.
         */
        final legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession mcc$professionOf(int villager, java.util.Random random) {
            return this.chooseForgeProfession(villager, this.isZombieInfested ? mcc$farmer() : mcc$anyProfession(random));
        }

        private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession mcc$farmer() {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(0);
        }

        private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession mcc$anyProfession(Random rand) {
            var all = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.mcc$professions();
            return all.isEmpty() ? mcc$farmer() : all.get(rand.nextInt(all.size()));
        }

        /** Forge: the profession of the villager spawned in this piece; {@code prof} is the one it has so far. Without an override the numbered form decides. */
        protected legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession chooseForgeProfession(int count,
                legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession prof) {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(this.chooseProfession(count,
                    legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getId(prof)));
        }

        /** The block a village of this style uses instead of a plains block (Forge's GetVillageBlockID event first). */
        protected IBlockState getBiomeSpecificBlockState(IBlockState blockstateIn) {
            var biome = this.startPiece == null ? null : this.startPiece.biome;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetVillageBlockID(biome, blockstateIn);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
            if (event.getResult() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DENY) return event.getReplacement();
            if (this.structureType < 1 || this.structureType > 3 || blockstateIn == null) return blockstateIn;
            var modern = mcc$modern(blockstateIn);
            Object block = blockstateIn.getBlock();
            boolean log = block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.LOG || block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.LOG2;
            boolean planks = block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.PLANKS;
            boolean stairs = modern.is(net.minecraft.world.level.block.Blocks.OAK_STAIRS);
            boolean cobble = modern.is(net.minecraft.world.level.block.Blocks.COBBLESTONE);
            boolean fence = modern.is(net.minecraft.world.level.block.Blocks.OAK_FENCE);
            if (this.structureType == 1) {
                if (log || cobble || modern.is(net.minecraft.world.level.block.Blocks.GRAVEL)) return mcc$of(net.minecraft.world.level.block.Blocks.SANDSTONE);
                if (planks) return mcc$of(net.minecraft.world.level.block.Blocks.CUT_SANDSTONE); // 1.12.2's smooth sandstone
                return stairs || modern.is(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS)
                        ? mcc$stairs(net.minecraft.world.level.block.Blocks.SANDSTONE_STAIRS, modern.getValue(net.minecraft.world.level.block.StairBlock.FACING)) : blockstateIn;
            }
            boolean savanna = this.structureType == 2;
            if (log || savanna && cobble) {
                var wood = (savanna ? net.minecraft.world.level.block.Blocks.ACACIA_LOG : net.minecraft.world.level.block.Blocks.SPRUCE_LOG).defaultBlockState();
                var axis = net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
                return mcc$state(log && modern.hasProperty(axis) ? wood.setValue(axis, modern.getValue(axis)) : wood);
            }
            if (planks) return mcc$of(savanna ? net.minecraft.world.level.block.Blocks.ACACIA_PLANKS : net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS);
            if (stairs) {
                return mcc$stairs(savanna ? net.minecraft.world.level.block.Blocks.ACACIA_STAIRS : net.minecraft.world.level.block.Blocks.SPRUCE_STAIRS,
                        modern.getValue(net.minecraft.world.level.block.StairBlock.FACING));
            }
            return fence ? mcc$of(savanna ? net.minecraft.world.level.block.Blocks.ACACIA_FENCE : net.minecraft.world.level.block.Blocks.SPRUCE_FENCE) : blockstateIn;
        }

        @Override
        protected void replaceAirAndLiquidDownwards(World worldIn, IBlockState blockstateIn, int x, int y, int z, StructureBoundingBox boundingboxIn) {
            super.replaceAirAndLiquidDownwards(worldIn, this.getBiomeSpecificBlockState(blockstateIn), x, y, z, boundingboxIn);
        }

        /** A torch on the wall behind {@code facing}; an infested village has none. */
        protected void placeTorch(World worldIn, EnumFacing facing, int x, int y, int z, StructureBoundingBox structurebb) {
            if (this.isZombieInfested) return;
            var torch = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(facing == null || facing.getAxis() == EnumFacing.Axis.Y
                    ? net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState()
                    : net.minecraft.world.level.block.Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.WallTorchBlock.FACING,
                            net.minecraft.core.Direction.from3DDataValue(facing.getIndex())));
            if (torch != null) this.setBlockState(worldIn, torch, x, y, z, structurebb);
        }

        /** Places the village's door (in the village's wood) facing north in piece coordinates, unless the village is infested. */
        protected void createVillageDoor(World worldIn, StructureBoundingBox sbb, Random rand, int x, int y, int z, EnumFacing facing) {
            if (!this.isZombieInfested) this.generateDoor(worldIn, sbb, rand, x, y, z, EnumFacing.NORTH, this.biomeDoor());
        }

        /** The door of the village's style: acacia in savanna villages, spruce in taiga villages, oak elsewhere. */
        protected legacyconnector.v1_12_2.net.minecraft.block.BlockDoor biomeDoor() {
            legacyconnector.v1_12_2.net.minecraft.block.BlockDoor door = switch (this.structureType) {
                case 2 -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.ACACIA_DOOR;
                case 3 -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.SPRUCE_DOOR;
                default -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_DOOR;
            };
            // coremod hook site (no-op unless listed)
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.villageDoor(this.startPiece, door);
        }

        /** Whether the block at a piece position is air. */
        protected boolean mcc$isAir(World worldIn, int x, int y, int z, StructureBoundingBox sbb) {
            return mcc$modern(this.getBlockStateFromPos(worldIn, x, y, z, sbb)).isAir();
        }

        /** Puts a state at several places, three numbers each. */
        protected void mcc$put(World worldIn, StructureBoundingBox sbb, IBlockState state, int... places) {
            for (int i = 0; i < places.length; i += 3) this.setBlockState(worldIn, state, places[i], places[i + 1], places[i + 2], sbb);
        }

        /** Frees the columns above a building and fills the ground up below it; {@code toX} and {@code toZ} are left out. */
        protected void mcc$foundation(World worldIn, StructureBoundingBox sbb, IBlockState state, int fromX, int toX, int fromZ, int toZ, int top) {
            for (int z = fromZ; z < toZ; ++z) {
                for (int x = fromX; x < toX; ++x) {
                    this.clearCurrentPositionBlocksUpwards(worldIn, x, top, z, sbb);
                    this.replaceAirAndLiquidDownwards(worldIn, state, x, -1, z, sbb);
                }
            }
        }

        /** 1.12's front step: stairs in front of the door where the ground drops, turning a path below back into grass. */
        protected void mcc$frontStep(World worldIn, IBlockState stairs, int x, StructureBoundingBox sbb) {
            if (mcc$isAir(worldIn, x, 0, -1, sbb) && !mcc$isAir(worldIn, x, -1, -1, sbb)) {
                this.setBlockState(worldIn, stairs, x, 0, -1, sbb);
                if (mcc$modern(this.getBlockStateFromPos(worldIn, x, -1, -1, sbb)).is(net.minecraft.world.level.block.Blocks.DIRT_PATH)) {
                    this.setBlockState(worldIn, mcc$of(net.minecraft.world.level.block.Blocks.GRASS_BLOCK), x, -1, -1, sbb);
                }
            }
        }

        protected void setStructureType(int type) {
            this.structureType = type;
        }

        /** The ground height the component builds from (set when the village assembly already placed it on its street). */
        public void mcc$setGroundLevel(int y) {
            if (y >= 0) this.averageGroundLvl = y; // below 0 the building asks (getAverageGroundLevel) and gets the shifted level
            this.mcc$plannedGround = y;
            this.mcc$plannedSet = true;
        }
    }

    /** A village road (a path piece): turns grass into path, water into planks and sand into gravel on cobblestone along its length. */
    public abstract static class Road extends Village {
        public Road() {
        }

        protected Road(Start start, int type) {
            super(start, type);
        }
    }

    public static class Path extends Road {
        private int length;

        public Path() {
        }

        public Path(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
            this.length = Math.max(box.getXSize(), box.getZSize());
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            super.writeStructureToNBT(tagCompound);
            tagCompound.setInteger("Length", this.length);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            super.readStructureFromNBT(tagCompound, manager);
            this.length = tagCompound.getInteger("Length");
        }

        /** Houses along both sides, and sometimes a road leaving at the far end to each side. */
        @Override
        public void buildComponent(StructureComponent componentIn, List<StructureComponent> listIn, Random rand) {
            Start start = (Start) componentIn;
            boolean built = false;
            for (int i = rand.nextInt(5); i < this.length - 8; i += 2 + rand.nextInt(5)) {
                StructureComponent house = this.getNextComponentNN(start, listIn, rand, 0, i);
                if (house == null) continue;
                i += Math.max(house.getBoundingBox().getXSize(), house.getBoundingBox().getZSize());
                built = true;
            }
            for (int i = rand.nextInt(5); i < this.length - 8; i += 2 + rand.nextInt(5)) {
                StructureComponent house = this.getNextComponentPP(start, listIn, rand, 0, i);
                if (house == null) continue;
                i += Math.max(house.getBoundingBox().getXSize(), house.getBoundingBox().getZSize());
                built = true;
            }
            EnumFacing facing = this.getCoordBaseMode();
            StructureBoundingBox b = this.boundingBox;
            int type = this.getComponentType();
            if (built && rand.nextInt(3) > 0 && facing != null) {
                switch (facing) {
                    case SOUTH -> generateAndAddRoadPiece(start, listIn, rand, b.minX - 1, b.minY, b.maxZ - 2, EnumFacing.WEST, type);
                    case WEST -> generateAndAddRoadPiece(start, listIn, rand, b.minX, b.minY, b.minZ - 1, EnumFacing.NORTH, type);
                    case EAST -> generateAndAddRoadPiece(start, listIn, rand, b.maxX - 2, b.minY, b.minZ - 1, EnumFacing.NORTH, type);
                    default -> generateAndAddRoadPiece(start, listIn, rand, b.minX - 1, b.minY, b.minZ, EnumFacing.WEST, type);
                }
            }
            if (built && rand.nextInt(3) > 0 && facing != null) {
                switch (facing) {
                    case SOUTH -> generateAndAddRoadPiece(start, listIn, rand, b.maxX + 1, b.minY, b.maxZ - 2, EnumFacing.EAST, type);
                    case WEST -> generateAndAddRoadPiece(start, listIn, rand, b.minX, b.minY, b.maxZ + 1, EnumFacing.SOUTH, type);
                    case EAST -> generateAndAddRoadPiece(start, listIn, rand, b.maxX - 2, b.minY, b.maxZ + 1, EnumFacing.SOUTH, type);
                    default -> generateAndAddRoadPiece(start, listIn, rand, b.maxX + 1, b.minY, b.minZ, EnumFacing.EAST, type);
                }
            }
        }

        /** The longest road (a multiple of 7, from 21-35 down to 7) that fits from the position without crossing a piece. */
        public static StructureBoundingBox findPieceBox(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing) {
            for (int i = 7 * (3 + rand.nextInt(3)); i >= 7; i -= 7) {
                StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 3, 3, i, facing);
                if (StructureComponent.findIntersecting(list, box) == null) return box;
            }
            return null;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            var access = worldIn.mcc$access();
            if (access == null) return true;
            var path = mcc$modern(this.getBiomeSpecificBlockState(mcc$state(net.minecraft.world.level.block.Blocks.DIRT_PATH.defaultBlockState())));
            var planks = mcc$modern(this.getBiomeSpecificBlockState(mcc$state(net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState())));
            var gravel = mcc$modern(this.getBiomeSpecificBlockState(mcc$state(net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState())));
            var cobble = mcc$modern(this.getBiomeSpecificBlockState(mcc$state(net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState())));
            int sea = worldIn.getSeaLevel();
            for (int i = this.boundingBox.minX; i <= this.boundingBox.maxX; ++i) {
                for (int j = this.boundingBox.minZ; j <= this.boundingBox.maxZ; ++j) {
                    BlockPos column = new BlockPos(i, 64, j);
                    if (!sbb.isVecInside(column)) continue;
                    var pos = worldIn.getTopSolidOrLiquidBlock(column).down().mcc$modern();
                    if (pos.getY() < sea) pos = new net.minecraft.core.BlockPos(pos.getX(), sea - 1, pos.getZ());
                    while (pos.getY() >= sea - 1) {
                        var state = access.getBlockState(pos);
                        if (state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && access.isEmptyBlock(pos.above())) {
                            access.setBlock(pos, path, 2);
                            break;
                        }
                        if (!state.getFluidState().isEmpty()) {
                            access.setBlock(pos, planks, 2);
                            break;
                        }
                        if (state.is(net.minecraft.world.level.block.Blocks.SAND) || state.is(net.minecraft.world.level.block.Blocks.SANDSTONE)
                                || state.is(net.minecraft.world.level.block.Blocks.RED_SANDSTONE)) {
                            access.setBlock(pos, gravel, 2);
                            access.setBlock(pos.below(), cobble, 2);
                            break;
                        }
                        pos = pos.below();
                    }
                }
            }
            return true;
        }
    }

    /** The village church: a cobblestone tower with a ladder to its top, glass windows and torches; one cleric lives there. */
    public static class Church extends Village {
        public Church() {
        }

        public Church(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static Church createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 5, 12, 9, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new Church(start, type, rand, box, facing) : null;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 12 - 1, 0);
            }
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState cobble = mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE);
            IBlockState stairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState stairsW = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.WEST));
            IBlockState stairsE = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.EAST));
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 1, 3, 3, 7, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 1, 5, 1, 3, 9, 3, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 0, 3, 0, 8, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 0, 3, 10, 0, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 1, 0, 10, 3, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 4, 1, 1, 4, 10, 3, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 4, 0, 4, 7, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 4, 0, 4, 4, 4, 7, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 8, 3, 4, 8, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 5, 4, 3, 10, 4, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 5, 5, 3, 5, 7, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 9, 0, 4, 9, 4, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 0, 4, 4, 4, cobble, cobble, false);
            this.setBlockState(worldIn, cobble, 0, 11, 2, sbb);
            this.setBlockState(worldIn, cobble, 4, 11, 2, sbb);
            this.setBlockState(worldIn, cobble, 2, 11, 0, sbb);
            this.setBlockState(worldIn, cobble, 2, 11, 4, sbb);
            this.setBlockState(worldIn, cobble, 1, 1, 6, sbb);
            this.setBlockState(worldIn, cobble, 1, 1, 7, sbb);
            this.setBlockState(worldIn, cobble, 2, 1, 7, sbb);
            this.setBlockState(worldIn, cobble, 3, 1, 6, sbb);
            this.setBlockState(worldIn, cobble, 3, 1, 7, sbb);
            this.setBlockState(worldIn, stairsN, 1, 1, 5, sbb);
            this.setBlockState(worldIn, stairsN, 2, 1, 6, sbb);
            this.setBlockState(worldIn, stairsN, 3, 1, 5, sbb);
            this.setBlockState(worldIn, stairsW, 1, 2, 7, sbb);
            this.setBlockState(worldIn, stairsE, 3, 2, 7, sbb);
            int[][] panes = {{0, 2, 2}, {0, 3, 2}, {4, 2, 2}, {4, 3, 2}, {0, 6, 2}, {0, 7, 2}, {4, 6, 2}, {4, 7, 2}, {2, 6, 0}, {2, 7, 0}, {2, 6, 4},
                    {2, 7, 4}, {0, 3, 6}, {4, 3, 6}, {2, 3, 8}};
            for (int[] p : panes) this.setBlockState(worldIn, glass, p[0], p[1], p[2], sbb);
            this.placeTorch(worldIn, EnumFacing.SOUTH, 2, 4, 7, sbb);
            this.placeTorch(worldIn, EnumFacing.EAST, 1, 4, 6, sbb);
            this.placeTorch(worldIn, EnumFacing.WEST, 3, 4, 6, sbb);
            this.placeTorch(worldIn, EnumFacing.NORTH, 2, 4, 5, sbb);
            IBlockState ladder = mcc$state(net.minecraft.world.level.block.Blocks.LADDER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.WEST));
            for (int i = 1; i <= 9; ++i) this.setBlockState(worldIn, ladder, 3, i, 3, sbb);
            this.setBlockState(worldIn, air, 2, 1, 0, sbb);
            this.setBlockState(worldIn, air, 2, 2, 0, sbb);
            this.createVillageDoor(worldIn, sbb, randomIn, 2, 1, 0, EnumFacing.NORTH);
            this.mcc$frontStep(worldIn, stairsN, 2, sbb);
            for (int k = 0; k < 9; ++k) {
                for (int j = 0; j < 5; ++j) {
                    this.clearCurrentPositionBlocksUpwards(worldIn, j, 12, k, sbb);
                    this.replaceAirAndLiquidDownwards(worldIn, cobble, j, -1, k, sbb);
                }
            }
            this.spawnVillagers(worldIn, sbb, 2, 1, 2, 1);
            // coremod hook site (no-op unless listed): the church is built (both listed places are one hook; it decorates the built church, so it runs once here)
            org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.churchBuilt(worldIn, randomIn, sbb, this);
            return true;
        }

        @Override
        protected int chooseProfession(int villagersSpawnedIn, int currentVillagerProfession) {
            return 2;
        }
    }

    /** The village library: bookshelves, a crafting table and two chairs with pressure plate tables; a librarian lives there. */
    public static class House1 extends Village {
        public House1() {
        }

        public House1(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static House1 createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 9, 9, 6, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new House1(start, type, rand, box, facing) : null;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 9 - 1, 0);
            }
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState cobble = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE));
            IBlockState stairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState stairsS = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.SOUTH));
            IBlockState stairsE = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.EAST));
            IBlockState planks = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_PLANKS));
            IBlockState stoneStairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            IBlockState shelf = mcc$of(net.minecraft.world.level.block.Blocks.BOOKSHELF);
            IBlockState plate = mcc$of(net.minecraft.world.level.block.Blocks.OAK_PRESSURE_PLATE);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 1, 7, 5, 4, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 8, 0, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 5, 0, 8, 5, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 6, 1, 8, 6, 4, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 7, 2, 8, 7, 3, cobble, cobble, false);
            for (int i = -1; i <= 2; ++i) {
                for (int j = 0; j <= 8; ++j) {
                    this.setBlockState(worldIn, stairsN, j, 6 + i, i, sbb);
                    this.setBlockState(worldIn, stairsS, j, 6 + i, 5 - i, sbb);
                }
            }
            this.fillWithBlocks(worldIn, sbb, 0, 1, 0, 0, 1, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 5, 8, 1, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 8, 1, 0, 8, 1, 4, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 2, 1, 0, 7, 1, 0, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 2, 0, 0, 4, 0, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 2, 5, 0, 4, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 8, 2, 5, 8, 4, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 8, 2, 0, 8, 4, 0, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 2, 1, 0, 4, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 2, 5, 7, 4, 5, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 8, 2, 1, 8, 4, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 2, 0, 7, 4, 0, planks, planks, false);
            int[][] panes = {{4, 2, 0}, {5, 2, 0}, {6, 2, 0}, {4, 3, 0}, {5, 3, 0}, {6, 3, 0}, {0, 2, 2}, {0, 2, 3}, {0, 3, 2}, {0, 3, 3}, {8, 2, 2},
                    {8, 2, 3}, {8, 3, 2}, {8, 3, 3}, {2, 2, 5}, {3, 2, 5}, {5, 2, 5}, {6, 2, 5}};
            for (int[] p : panes) this.setBlockState(worldIn, glass, p[0], p[1], p[2], sbb);
            this.fillWithBlocks(worldIn, sbb, 1, 4, 1, 7, 4, 1, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 4, 4, 7, 4, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 3, 4, 7, 3, 4, shelf, shelf, false);
            this.setBlockState(worldIn, planks, 7, 1, 4, sbb);
            this.setBlockState(worldIn, stairsE, 7, 1, 3, sbb);
            this.setBlockState(worldIn, stairsN, 6, 1, 4, sbb);
            this.setBlockState(worldIn, stairsN, 5, 1, 4, sbb);
            this.setBlockState(worldIn, stairsN, 4, 1, 4, sbb);
            this.setBlockState(worldIn, stairsN, 3, 1, 4, sbb);
            this.setBlockState(worldIn, fence, 6, 1, 3, sbb);
            this.setBlockState(worldIn, plate, 6, 2, 3, sbb);
            this.setBlockState(worldIn, fence, 4, 1, 3, sbb);
            this.setBlockState(worldIn, plate, 4, 2, 3, sbb);
            this.setBlockState(worldIn, mcc$of(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE), 7, 1, 1, sbb);
            this.setBlockState(worldIn, air, 1, 1, 0, sbb);
            this.setBlockState(worldIn, air, 1, 2, 0, sbb);
            this.createVillageDoor(worldIn, sbb, randomIn, 1, 1, 0, EnumFacing.NORTH);
            this.mcc$frontStep(worldIn, stoneStairsN, 1, sbb);
            for (int l = 0; l < 6; ++l) {
                for (int k = 0; k < 9; ++k) {
                    this.clearCurrentPositionBlocksUpwards(worldIn, k, 9, l, sbb);
                    this.replaceAirAndLiquidDownwards(worldIn, cobble, k, -1, l, sbb);
                }
            }
            this.spawnVillagers(worldIn, sbb, 2, 1, 2, 1);
            return true;
        }

        @Override
        protected int chooseProfession(int villagersSpawnedIn, int currentVillagerProfession) {
            return 1;
        }
    }

    /** The large village farm: four double rows of crops (wheat mostly, carrots, potatoes, beetroot) with two water channels, framed by logs. */
    public static class Field1 extends Village {
        private net.minecraft.world.level.block.Block cropTypeA = net.minecraft.world.level.block.Blocks.WHEAT;
        private net.minecraft.world.level.block.Block cropTypeB = net.minecraft.world.level.block.Blocks.WHEAT;
        private net.minecraft.world.level.block.Block cropTypeC = net.minecraft.world.level.block.Blocks.WHEAT;
        private net.minecraft.world.level.block.Block cropTypeD = net.minecraft.world.level.block.Blocks.WHEAT;

        public Field1() {
        }

        public Field1(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
            this.cropTypeA = mcc$randomCrop(rand);
            this.cropTypeB = mcc$randomCrop(rand);
            this.cropTypeC = mcc$randomCrop(rand);
            this.cropTypeD = mcc$randomCrop(rand);
        }

        private static net.minecraft.world.level.block.Block mcc$randomCrop(Random rand) {
            return switch (rand.nextInt(10)) {
                case 0, 1 -> net.minecraft.world.level.block.Blocks.CARROTS;
                case 2, 3 -> net.minecraft.world.level.block.Blocks.POTATOES;
                case 4 -> net.minecraft.world.level.block.Blocks.BEETROOTS;
                default -> net.minecraft.world.level.block.Blocks.WHEAT;
            };
        }

        private static net.minecraft.world.level.block.Block mcc$crop(String id) {
            var rl = net.minecraft.resources.ResourceLocation.tryParse(id);
            var b = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(rl);
            return b instanceof net.minecraft.world.level.block.CropBlock ? b : net.minecraft.world.level.block.Blocks.WHEAT;
        }

        private static String mcc$name(net.minecraft.world.level.block.Block b) {
            return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString();
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            super.writeStructureToNBT(tagCompound);
            tagCompound.setString("CA", mcc$name(cropTypeA));
            tagCompound.setString("CB", mcc$name(cropTypeB));
            tagCompound.setString("CC", mcc$name(cropTypeC));
            tagCompound.setString("CD", mcc$name(cropTypeD));
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            super.readStructureFromNBT(tagCompound, manager);
            this.cropTypeA = mcc$crop(tagCompound.getString("CA"));
            this.cropTypeB = mcc$crop(tagCompound.getString("CB"));
            this.cropTypeC = mcc$crop(tagCompound.getString("CC"));
            this.cropTypeD = mcc$crop(tagCompound.getString("CD"));
        }

        public static Field1 createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 13, 4, 9, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new Field1(start, type, rand, box, facing) : null;
        }

        private static IBlockState mcc$cropState(net.minecraft.world.level.block.Block crop, Random rand) {
            if (!(crop instanceof net.minecraft.world.level.block.CropBlock c)) return mcc$of(crop);
            int max = c.getMaxAge();
            int min = max / 3;
            return mcc$state(c.getStateForAge(min + rand.nextInt(max - min + 1)));
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 4 - 1, 0);
            }
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState farmland = mcc$of(net.minecraft.world.level.block.Blocks.FARMLAND);
            IBlockState water = mcc$of(net.minecraft.world.level.block.Blocks.WATER);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 0, 12, 4, 8, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 1, 2, 0, 7, farmland, farmland, false);
            this.fillWithBlocks(worldIn, sbb, 4, 0, 1, 5, 0, 7, farmland, farmland, false);
            this.fillWithBlocks(worldIn, sbb, 7, 0, 1, 8, 0, 7, farmland, farmland, false);
            this.fillWithBlocks(worldIn, sbb, 10, 0, 1, 11, 0, 7, farmland, farmland, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 0, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 6, 0, 0, 6, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 12, 0, 0, 12, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 0, 11, 0, 0, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 8, 11, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 3, 0, 1, 3, 0, 7, water, water, false);
            this.fillWithBlocks(worldIn, sbb, 9, 0, 1, 9, 0, 7, water, water, false);
            for (int i = 1; i <= 7; ++i) {
                this.setBlockState(worldIn, mcc$cropState(cropTypeA, randomIn), 1, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeA, randomIn), 2, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeB, randomIn), 4, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeB, randomIn), 5, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeC, randomIn), 7, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeC, randomIn), 8, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeD, randomIn), 10, 1, i, sbb);
                this.setBlockState(worldIn, mcc$cropState(cropTypeD, randomIn), 11, 1, i, sbb);
            }
            IBlockState dirt = mcc$of(net.minecraft.world.level.block.Blocks.DIRT);
            for (int z = 0; z < 9; ++z) {
                for (int x = 0; x < 13; ++x) {
                    this.clearCurrentPositionBlocksUpwards(worldIn, x, 4, z, sbb);
                    this.replaceAirAndLiquidDownwards(worldIn, dirt, x, -1, z, sbb);
                }
            }
            return true;
        }
    }

    /** A small house, with a ladder to its roof or not. */
    public static class House4Garden extends Village {
        private boolean isRoofAccessible;

        public House4Garden() {
        }

        public House4Garden(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
            this.isRoofAccessible = rand.nextBoolean();
        }

        public static House4Garden createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 5, 6, 5, facing);
            return StructureComponent.findIntersecting(list, box) == null ? new House4Garden(start, type, rand, box, facing) : null;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            super.writeStructureToNBT(tagCompound);
            tagCompound.setBoolean("Terrace", this.isRoofAccessible);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            super.readStructureFromNBT(tagCompound, manager);
            this.isRoofAccessible = tagCompound.getBoolean("Terrace");
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 6 - 1, 0);
            }
            IBlockState cobble = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE));
            IBlockState planks = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_PLANKS));
            IBlockState stoneStairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 4, 0, 4, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 0, 4, 4, 4, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 1, 4, 1, 3, 4, 3, planks, planks, false);
            this.mcc$put(worldIn, sbb, cobble, 0, 1, 0, 0, 2, 0, 0, 3, 0, 4, 1, 0, 4, 2, 0, 4, 3, 0, 0, 1, 4, 0, 2, 4, 0, 3, 4, 4, 1, 4,
                    4, 2, 4, 4, 3, 4);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 1, 0, 3, 3, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 4, 1, 1, 4, 3, 3, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 4, 3, 3, 4, planks, planks, false);
            this.mcc$put(worldIn, sbb, glass, 0, 2, 2, 2, 2, 4, 4, 2, 2);
            this.mcc$put(worldIn, sbb, planks, 1, 1, 0, 1, 2, 0, 1, 3, 0, 2, 3, 0, 3, 3, 0, 3, 2, 0, 3, 1, 0);
            this.mcc$frontStep(worldIn, stoneStairsN, 2, sbb);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 1, 3, 3, 3, air, air, false);
            if (this.isRoofAccessible) {
                for (int x = 0; x < 5; ++x) {
                    for (int z = 0; z < 5; ++z) if (x == 0 || x == 4 || z == 0 || z == 4) this.setBlockState(worldIn, fence, x, 5, z, sbb);
                }
            }
            if (this.isRoofAccessible) {
                IBlockState ladder = mcc$state(net.minecraft.world.level.block.Blocks.LADDER.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.SOUTH));
                this.mcc$put(worldIn, sbb, ladder, 3, 1, 3, 3, 2, 3, 3, 3, 3, 3, 4, 3);
            }
            this.placeTorch(worldIn, EnumFacing.NORTH, 2, 3, 1, sbb);
            this.mcc$foundation(worldIn, sbb, cobble, 0, 5, 0, 5, 6);
            this.spawnVillagers(worldIn, sbb, 1, 1, 2, 1);
            return true;
        }
    }

    /** A log hut, tall or low, with a table in one of two places or none. */
    public static class WoodHut extends Village {
        private boolean isTallHouse;
        private int tablePosition;

        public WoodHut() {
        }

        public WoodHut(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
            this.isTallHouse = rand.nextBoolean();
            this.tablePosition = rand.nextInt(3);
        }

        public static WoodHut createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 4, 6, 5, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new WoodHut(start, type, rand, box, facing) : null;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            super.writeStructureToNBT(tagCompound);
            tagCompound.setInteger("T", this.tablePosition);
            tagCompound.setBoolean("C", this.isTallHouse);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            super.readStructureFromNBT(tagCompound, manager);
            this.tablePosition = tagCompound.getInteger("T");
            this.isTallHouse = tagCompound.getBoolean("C");
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 6 - 1, 0);
            }
            IBlockState cobble = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE));
            IBlockState planks = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_PLANKS));
            IBlockState stoneStairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState dirt = mcc$of(net.minecraft.world.level.block.Blocks.DIRT);
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 1, 3, 5, 4, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 3, 0, 4, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 1, 2, 0, 3, dirt, dirt, false);
            int ceiling = this.isTallHouse ? 4 : 5;
            this.fillWithBlocks(worldIn, sbb, 1, ceiling, 1, 2, ceiling, 3, log, log, false);
            this.mcc$put(worldIn, sbb, log, 1, 4, 0, 2, 4, 0, 1, 4, 4, 2, 4, 4, 0, 4, 1, 0, 4, 2, 0, 4, 3, 3, 4, 1, 3, 4, 2, 3, 4, 3);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 0, 0, 3, 0, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 3, 1, 0, 3, 3, 0, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 4, 0, 3, 4, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 3, 1, 4, 3, 3, 4, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 1, 0, 3, 3, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 3, 1, 1, 3, 3, 3, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 0, 2, 3, 0, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 4, 2, 3, 4, planks, planks, false);
            this.mcc$put(worldIn, sbb, glass, 0, 2, 2, 3, 2, 2);
            if (this.tablePosition > 0) {
                this.setBlockState(worldIn, fence, this.tablePosition, 1, 3, sbb);
                this.setBlockState(worldIn, mcc$of(net.minecraft.world.level.block.Blocks.OAK_PRESSURE_PLATE), this.tablePosition, 2, 3, sbb);
            }
            this.mcc$put(worldIn, sbb, air, 1, 1, 0, 1, 2, 0);
            this.createVillageDoor(worldIn, sbb, randomIn, 1, 1, 0, EnumFacing.NORTH);
            this.mcc$frontStep(worldIn, stoneStairsN, 1, sbb);
            this.mcc$foundation(worldIn, sbb, cobble, 0, 4, 0, 5, 6);
            this.spawnVillagers(worldIn, sbb, 1, 1, 2, 1);
            return true;
        }
    }

    /** The butcher's house with its pen. */
    public static class Hall extends Village {
        public Hall() {
        }

        public Hall(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static Hall createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 9, 7, 11, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new Hall(start, type, rand, box, facing) : null;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 7 - 1, 0);
            }
            IBlockState cobble = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE));
            IBlockState stairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState stairsS = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.SOUTH));
            IBlockState stairsW = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.WEST));
            IBlockState planks = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_PLANKS));
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState dirt = mcc$of(net.minecraft.world.level.block.Blocks.DIRT);
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            IBlockState plate = mcc$of(net.minecraft.world.level.block.Blocks.OAK_PRESSURE_PLATE);
            IBlockState doubleSlab = legacyconnector.v1_12_2.net.minecraft.init.Blocks.DOUBLE_STONE_SLAB.getDefaultState();
            this.fillWithBlocks(worldIn, sbb, 1, 1, 1, 7, 4, 4, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 2, 1, 6, 8, 4, 10, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 2, 0, 6, 8, 0, 10, dirt, dirt, false);
            this.setBlockState(worldIn, cobble, 6, 0, 6, sbb);
            this.fillWithBlocks(worldIn, sbb, 2, 1, 6, 2, 1, 10, fence, fence, false);
            this.fillWithBlocks(worldIn, sbb, 8, 1, 6, 8, 1, 10, fence, fence, false);
            this.fillWithBlocks(worldIn, sbb, 3, 1, 10, 7, 1, 10, fence, fence, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 1, 7, 0, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 0, 3, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 8, 0, 0, 8, 3, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 0, 7, 1, 0, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 5, 7, 1, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 2, 0, 7, 3, 0, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 2, 5, 7, 3, 5, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 1, 8, 4, 1, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 4, 8, 4, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 5, 2, 8, 5, 3, planks, planks, false);
            this.mcc$put(worldIn, sbb, planks, 0, 4, 2, 0, 4, 3, 8, 4, 2, 8, 4, 3);
            for (int i = -1; i <= 2; ++i) {
                for (int x = 0; x <= 8; ++x) {
                    this.setBlockState(worldIn, stairsN, x, 4 + i, i, sbb);
                    this.setBlockState(worldIn, stairsS, x, 4 + i, 5 - i, sbb);
                }
            }
            this.mcc$put(worldIn, sbb, log, 0, 2, 1, 0, 2, 4, 8, 2, 1, 8, 2, 4);
            this.mcc$put(worldIn, sbb, glass, 0, 2, 2, 0, 2, 3, 8, 2, 2, 8, 2, 3, 2, 2, 5, 3, 2, 5, 5, 2, 0, 6, 2, 5);
            this.setBlockState(worldIn, fence, 2, 1, 3, sbb);
            this.setBlockState(worldIn, plate, 2, 2, 3, sbb);
            this.setBlockState(worldIn, planks, 1, 1, 4, sbb);
            this.setBlockState(worldIn, stairsN, 2, 1, 4, sbb);
            this.setBlockState(worldIn, stairsW, 1, 1, 3, sbb);
            this.fillWithBlocks(worldIn, sbb, 5, 0, 1, 7, 0, 3, doubleSlab, doubleSlab, false);
            this.mcc$put(worldIn, sbb, doubleSlab, 6, 1, 1, 6, 1, 2);
            this.mcc$put(worldIn, sbb, air, 2, 1, 0, 2, 2, 0);
            this.placeTorch(worldIn, EnumFacing.NORTH, 2, 3, 1, sbb);
            this.createVillageDoor(worldIn, sbb, randomIn, 2, 1, 0, EnumFacing.NORTH);
            this.mcc$frontStep(worldIn, stairsN, 2, sbb);
            this.mcc$put(worldIn, sbb, air, 6, 1, 5, 6, 2, 5);
            this.placeTorch(worldIn, EnumFacing.SOUTH, 6, 3, 4, sbb);
            this.createVillageDoor(worldIn, sbb, randomIn, 6, 1, 5, EnumFacing.SOUTH);
            this.mcc$foundation(worldIn, sbb, cobble, 0, 9, 0, 5, 7);
            this.spawnVillagers(worldIn, sbb, 4, 1, 2, 2);
            return true;
        }

        @Override
        protected int chooseProfession(int villagersSpawnedIn, int currentVillagerProfession) {
            return villagersSpawnedIn == 0 ? 4 : super.chooseProfession(villagersSpawnedIn, currentVillagerProfession);
        }
    }

    /** The small field. */
    public static class Field2 extends Village {
        private net.minecraft.world.level.block.Block cropTypeA = net.minecraft.world.level.block.Blocks.WHEAT;
        private net.minecraft.world.level.block.Block cropTypeB = net.minecraft.world.level.block.Blocks.WHEAT;

        public Field2() {
        }

        public Field2(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
            this.cropTypeA = Field1.mcc$randomCrop(rand);
            this.cropTypeB = Field1.mcc$randomCrop(rand);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            super.writeStructureToNBT(tagCompound);
            tagCompound.setString("CA", Field1.mcc$name(cropTypeA));
            tagCompound.setString("CB", Field1.mcc$name(cropTypeB));
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            super.readStructureFromNBT(tagCompound, manager);
            this.cropTypeA = Field1.mcc$crop(tagCompound.getString("CA"));
            this.cropTypeB = Field1.mcc$crop(tagCompound.getString("CB"));
        }

        public static Field2 createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 7, 4, 9, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new Field2(start, type, rand, box, facing) : null;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 4 - 1, 0);
            }
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState farmland = mcc$of(net.minecraft.world.level.block.Blocks.FARMLAND);
            IBlockState water = mcc$of(net.minecraft.world.level.block.Blocks.WATER);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 0, 6, 4, 8, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 1, 2, 0, 7, farmland, farmland, false);
            this.fillWithBlocks(worldIn, sbb, 4, 0, 1, 5, 0, 7, farmland, farmland, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 0, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 6, 0, 0, 6, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 0, 5, 0, 0, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 8, 5, 0, 8, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 3, 0, 1, 3, 0, 7, water, water, false);
            for (int z = 1; z <= 7; ++z) {
                this.setBlockState(worldIn, Field1.mcc$cropState(cropTypeA, randomIn), 1, 1, z, sbb);
                this.setBlockState(worldIn, Field1.mcc$cropState(cropTypeA, randomIn), 2, 1, z, sbb);
                this.setBlockState(worldIn, Field1.mcc$cropState(cropTypeB, randomIn), 4, 1, z, sbb);
                this.setBlockState(worldIn, Field1.mcc$cropState(cropTypeB, randomIn), 5, 1, z, sbb);
            }
            this.mcc$foundation(worldIn, sbb, mcc$of(net.minecraft.world.level.block.Blocks.DIRT), 0, 7, 0, 9, 4);
            return true;
        }
    }

    /** The smith's house. */
    public static class House2 extends Village {
        private boolean hasMadeChest;

        public House2() {
        }

        public House2(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static House2 createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 10, 6, 7, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new House2(start, type, rand, box, facing) : null;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tagCompound) {
            super.writeStructureToNBT(tagCompound);
            tagCompound.setBoolean("Chest", this.hasMadeChest);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tagCompound, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager manager) {
            super.readStructureFromNBT(tagCompound, manager);
            this.hasMadeChest = tagCompound.getBoolean("Chest");
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 6 - 1, 0);
            }
            IBlockState cobble = mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE);
            IBlockState stairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState stairsW = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.WEST));
            IBlockState planks = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_PLANKS));
            IBlockState stoneStairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.COBBLESTONE_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState slab = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE_SLAB.getDefaultState();
            IBlockState lava = legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWING_LAVA.getDefaultState();
            IBlockState bars = mcc$of(net.minecraft.world.level.block.Blocks.IRON_BARS);
            IBlockState furnace = mcc$of(net.minecraft.world.level.block.Blocks.FURNACE);
            IBlockState doubleSlab = legacyconnector.v1_12_2.net.minecraft.init.Blocks.DOUBLE_STONE_SLAB.getDefaultState();
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            IBlockState plate = mcc$of(net.minecraft.world.level.block.Blocks.OAK_PRESSURE_PLATE);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 0, 9, 4, 6, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 9, 0, 6, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 0, 9, 4, 6, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 0, 5, 0, 9, 5, 6, slab, slab, false);
            this.fillWithBlocks(worldIn, sbb, 1, 5, 1, 8, 5, 5, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 0, 2, 3, 0, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 0, 0, 4, 0, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 3, 1, 0, 3, 4, 0, log, log, false);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 6, 0, 4, 6, log, log, false);
            this.setBlockState(worldIn, planks, 3, 3, 1, sbb);
            this.fillWithBlocks(worldIn, sbb, 3, 1, 2, 3, 3, 2, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 4, 1, 3, 5, 3, 3, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 1, 1, 0, 3, 5, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 6, 5, 3, 6, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 5, 1, 0, 5, 3, 0, fence, fence, false);
            this.fillWithBlocks(worldIn, sbb, 9, 1, 0, 9, 3, 0, fence, fence, false);
            this.fillWithBlocks(worldIn, sbb, 6, 1, 4, 9, 4, 6, cobble, cobble, false);
            this.mcc$put(worldIn, sbb, lava, 7, 1, 5, 8, 1, 5);
            this.mcc$put(worldIn, sbb, bars, 9, 2, 5, 9, 2, 4);
            this.fillWithBlocks(worldIn, sbb, 7, 2, 4, 8, 2, 5, air, air, false);
            this.setBlockState(worldIn, cobble, 6, 1, 3, sbb);
            this.mcc$put(worldIn, sbb, furnace, 6, 2, 3, 6, 3, 3);
            this.setBlockState(worldIn, doubleSlab, 8, 1, 1, sbb);
            this.mcc$put(worldIn, sbb, glass, 0, 2, 2, 0, 2, 4, 2, 2, 6, 4, 2, 6);
            this.setBlockState(worldIn, fence, 2, 1, 4, sbb);
            this.setBlockState(worldIn, plate, 2, 2, 4, sbb);
            this.setBlockState(worldIn, planks, 1, 1, 5, sbb);
            this.setBlockState(worldIn, stairsN, 2, 1, 5, sbb);
            this.setBlockState(worldIn, stairsW, 1, 1, 4, sbb);
            if (!this.hasMadeChest && sbb.isVecInside(new BlockPos(this.getXWithOffset(5, 5), this.getYWithOffset(1), this.getZWithOffset(5, 5)))) {
                this.hasMadeChest = true;
                this.generateChest(worldIn, sbb, randomIn, 5, 1, 5, legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.CHESTS_VILLAGE_BLACKSMITH);
            }
            for (int x = 6; x <= 8; ++x) this.mcc$frontStep(worldIn, stoneStairsN, x, sbb);
            this.mcc$foundation(worldIn, sbb, cobble, 0, 10, 0, 7, 6);
            this.spawnVillagers(worldIn, sbb, 7, 1, 1, 1);
            return true;
        }

        @Override
        protected int chooseProfession(int villagersSpawnedIn, int currentVillagerProfession) {
            return 3;
        }
    }

    /** The large house. */
    public static class House3 extends Village {
        public House3() {
        }

        public House3(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static House3 createPiece(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int type) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 9, 7, 12, facing);
            return canVillageGoDeeper(box) && StructureComponent.findIntersecting(list, box) == null ? new House3(start, type, rand, box, facing) : null;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 7 - 1, 0);
            }
            IBlockState cobble = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE));
            IBlockState stairsN = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.NORTH));
            IBlockState stairsS = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.SOUTH));
            IBlockState stairsE = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.EAST));
            IBlockState stairsW = this.getBiomeSpecificBlockState(mcc$stairs(net.minecraft.world.level.block.Blocks.OAK_STAIRS, net.minecraft.core.Direction.WEST));
            IBlockState planks = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_PLANKS));
            IBlockState log = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_LOG));
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState glass = mcc$of(net.minecraft.world.level.block.Blocks.GLASS_PANE);
            this.fillWithBlocks(worldIn, sbb, 1, 1, 1, 7, 4, 4, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 2, 1, 6, 8, 4, 10, air, air, false);
            this.fillWithBlocks(worldIn, sbb, 2, 0, 5, 8, 0, 10, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 1, 7, 0, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 0, 3, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 8, 0, 0, 8, 3, 10, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 0, 7, 2, 0, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 0, 5, 2, 1, 5, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 2, 0, 6, 2, 3, 10, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 3, 0, 10, 7, 3, 10, cobble, cobble, false);
            this.fillWithBlocks(worldIn, sbb, 1, 2, 0, 7, 3, 0, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 1, 2, 5, 2, 3, 5, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 1, 8, 4, 1, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 4, 4, 3, 4, 4, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 0, 5, 2, 8, 5, 3, planks, planks, false);
            this.mcc$put(worldIn, sbb, planks, 0, 4, 2, 0, 4, 3, 8, 4, 2, 8, 4, 3, 8, 4, 4);
            for (int i = -1; i <= 2; ++i) {
                for (int x = 0; x <= 8; ++x) {
                    this.setBlockState(worldIn, stairsN, x, 4 + i, i, sbb);
                    if ((i > -1 || x <= 1) && (i > 0 || x <= 3) && (i > 1 || x <= 4 || x >= 6)) this.setBlockState(worldIn, stairsS, x, 4 + i, 5 - i, sbb);
                }
            }
            this.fillWithBlocks(worldIn, sbb, 3, 4, 5, 3, 4, 10, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 7, 4, 2, 7, 4, 10, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 4, 5, 4, 4, 5, 10, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 6, 5, 4, 6, 5, 10, planks, planks, false);
            this.fillWithBlocks(worldIn, sbb, 5, 6, 3, 5, 6, 10, planks, planks, false);
            for (int x = 4; x >= 1; --x) {
                this.setBlockState(worldIn, planks, x, 2 + x, 7 - x, sbb);
                for (int z = 8 - x; z <= 10; ++z) this.setBlockState(worldIn, stairsE, x, 2 + x, z, sbb);
            }
            this.mcc$put(worldIn, sbb, planks, 6, 6, 3, 7, 5, 4);
            this.setBlockState(worldIn, stairsW, 6, 6, 4, sbb);
            for (int x = 6; x <= 8; ++x) {
                for (int z = 5; z <= 10; ++z) this.setBlockState(worldIn, stairsW, x, 12 - x, z, sbb);
            }
            this.mcc$put(worldIn, sbb, log, 0, 2, 1, 0, 2, 4);
            this.mcc$put(worldIn, sbb, glass, 0, 2, 2, 0, 2, 3);
            this.setBlockState(worldIn, log, 4, 2, 0, sbb);
            this.setBlockState(worldIn, glass, 5, 2, 0, sbb);
            this.mcc$put(worldIn, sbb, log, 6, 2, 0, 8, 2, 1);
            this.mcc$put(worldIn, sbb, glass, 8, 2, 2, 8, 2, 3);
            this.setBlockState(worldIn, log, 8, 2, 4, sbb);
            this.setBlockState(worldIn, planks, 8, 2, 5, sbb);
            this.setBlockState(worldIn, log, 8, 2, 6, sbb);
            this.mcc$put(worldIn, sbb, glass, 8, 2, 7, 8, 2, 8);
            this.mcc$put(worldIn, sbb, log, 8, 2, 9, 2, 2, 6);
            this.mcc$put(worldIn, sbb, glass, 2, 2, 7, 2, 2, 8);
            this.mcc$put(worldIn, sbb, log, 2, 2, 9, 4, 4, 10);
            this.setBlockState(worldIn, glass, 5, 4, 10, sbb);
            this.setBlockState(worldIn, log, 6, 4, 10, sbb);
            this.setBlockState(worldIn, planks, 5, 5, 10, sbb);
            this.mcc$put(worldIn, sbb, air, 2, 1, 0, 2, 2, 0);
            this.placeTorch(worldIn, EnumFacing.NORTH, 2, 3, 1, sbb);
            this.createVillageDoor(worldIn, sbb, randomIn, 2, 1, 0, EnumFacing.NORTH);
            this.fillWithBlocks(worldIn, sbb, 1, 0, -1, 3, 2, -1, air, air, false);
            this.mcc$frontStep(worldIn, stairsN, 2, sbb);
            this.mcc$foundation(worldIn, sbb, cobble, 0, 9, 0, 5, 7);
            this.mcc$foundation(worldIn, sbb, cobble, 2, 9, 5, 11, 7);
            this.spawnVillagers(worldIn, sbb, 4, 1, 2, 2);
            return true;
        }
    }

    /** The lamp post: three fences, a block of black wool and a torch on each side of it. */
    public static class Torch extends Village {
        public Torch() {
        }

        public Torch(Start start, int type, Random rand, StructureBoundingBox box, EnumFacing facing) {
            super(start, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static StructureBoundingBox findPieceBox(Start start, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing) {
            StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0, 3, 4, 2, facing);
            return StructureComponent.findIntersecting(list, box) != null ? null : box;
        }

        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 4 - 1, 0);
            }
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            this.fillWithBlocks(worldIn, sbb, 0, 0, 0, 2, 3, 1, air, air, false);
            for (int y = 0; y < 3; y++) this.setBlockState(worldIn, fence, 1, y, 0, sbb);
            this.setBlockState(worldIn, mcc$of(net.minecraft.world.level.block.Blocks.BLACK_WOOL), 1, 3, 0, sbb);
            this.placeTorch(worldIn, EnumFacing.EAST, 2, 3, 0, sbb);
            this.placeTorch(worldIn, EnumFacing.NORTH, 1, 3, 1, sbb);
            this.placeTorch(worldIn, EnumFacing.WEST, 0, 3, 0, sbb);
            this.placeTorch(worldIn, EnumFacing.SOUTH, 1, 3, -1, sbb);
            return true;
        }
    }

    /** The well at a village's centre; the village start extends it. */
    public static class Well extends Village {
        public Well() {
        }

        public Well(Start start, int type, Random rand, int x, int z) {
            super(start, type);
            this.setCoordBaseMode(EnumFacing.Plane.HORIZONTAL.random(rand));
            this.boundingBox = new StructureBoundingBox(x, 64, z, x + 6 - 1, 78, z + 6 - 1);
        }

        /** The four roads leaving the well. */
        @Override
        public void buildComponent(StructureComponent componentIn, List<StructureComponent> listIn, Random rand) {
            Start start = (Start) componentIn;
            StructureBoundingBox b = this.boundingBox;
            int type = this.getComponentType();
            generateAndAddRoadPiece(start, listIn, rand, b.minX - 1, b.maxY - 4, b.minZ + 1, EnumFacing.WEST, type);
            generateAndAddRoadPiece(start, listIn, rand, b.maxX + 1, b.maxY - 4, b.minZ + 1, EnumFacing.EAST, type);
            generateAndAddRoadPiece(start, listIn, rand, b.minX + 1, b.maxY - 4, b.minZ - 1, EnumFacing.NORTH, type);
            generateAndAddRoadPiece(start, listIn, rand, b.minX + 1, b.maxY - 4, b.maxZ + 1, EnumFacing.SOUTH, type);
        }

        /** A shaft of water in the village's stone, with a fenced roof and a ring around it. */
        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox sbb) {
            if (this.averageGroundLvl < 0) {
                this.averageGroundLvl = this.getAverageGroundLevel(worldIn, sbb);
                if (this.averageGroundLvl < 0) return true;
                this.boundingBox.offset(0, this.averageGroundLvl - this.boundingBox.maxY + 3, 0);
            }
            IBlockState air = mcc$of(net.minecraft.world.level.block.Blocks.AIR);
            IBlockState stone = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.COBBLESTONE));
            IBlockState fence = this.getBiomeSpecificBlockState(mcc$of(net.minecraft.world.level.block.Blocks.OAK_FENCE));
            this.fillWithBlocks(worldIn, sbb, 1, 0, 1, 4, 12, 4, stone, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWING_WATER.getDefaultState(), false);
            this.mcc$put(worldIn, sbb, air, 2, 12, 2, 3, 12, 2, 2, 12, 3, 3, 12, 3);
            this.mcc$put(worldIn, sbb, fence, 1, 13, 1, 1, 14, 1, 4, 13, 1, 4, 14, 1, 1, 13, 4, 1, 14, 4, 4, 13, 4, 4, 14, 4);
            this.fillWithBlocks(worldIn, sbb, 1, 15, 1, 4, 15, 4, stone, stone, false);
            for (int z = 0; z <= 5; ++z) {
                for (int x = 0; x <= 5; ++x) {
                    if (x != 0 && x != 5 && z != 0 && z != 5) continue;
                    this.setBlockState(worldIn, stone, x, 11, z, sbb);
                    this.clearCurrentPositionBlocksUpwards(worldIn, x, 12, z, sbb);
                }
            }
            return true;
        }
    }

    /** A village's first piece: its style, biome and the house kinds still to place. */
    public static class Start extends Well {
        public legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider biomeProvider;
        public int terrainType;
        public PieceWeight lastPlaced;
        public List<PieceWeight> structureVillageWeightedPieceList;
        public List<StructureComponent> pendingHouses = new ArrayList<>();
        public List<StructureComponent> pendingRoads = new ArrayList<>();
        public legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome;

        public Start() {
        }

        /** The village's style and biome, set directly (a village the layer added a building to knows its biome from the jigsaw village's type). */
        public void mcc$setStyle(int style, legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome) {
            this.setStructureType(style);
            this.biome = biome;
        }

        public Start(legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider provider, int type, Random rand, int x, int z, List<PieceWeight> pieces,
                int terrainType) {
            super(null, 0, rand, x, z);
            this.biomeProvider = provider;
            this.structureVillageWeightedPieceList = pieces;
            this.terrainType = terrainType;
            this.biome = provider == null ? null : provider.getBiome(new BlockPos(x, 0, z), legacyconnector.v1_12_2.net.minecraft.init.Biomes.DEFAULT);
            this.startPiece = this;
            var desert = legacyconnector.v1_12_2.net.minecraft.init.Biomes.DESERT;
            if (biome == desert || biome == legacyconnector.v1_12_2.net.minecraft.init.Biomes.DESERT_HILLS) this.setStructureType(1);
            else if (biome == legacyconnector.v1_12_2.net.minecraft.init.Biomes.SAVANNA || biome == legacyconnector.v1_12_2.net.minecraft.init.Biomes.SAVANNA_PLATEAU) this.setStructureType(2);
            else if (biome == legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA || biome == legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA_HILLS) this.setStructureType(3);
            this.isZombieInfested = rand.nextInt(50) == 0;
        }
    }
}
