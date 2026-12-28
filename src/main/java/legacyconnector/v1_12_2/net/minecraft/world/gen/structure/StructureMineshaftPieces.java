package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.BlockPlanks;
import legacyconnector.v1_12_2.net.minecraft.block.BlockRail;
import legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase;
import legacyconnector.v1_12_2.net.minecraft.block.BlockTorch;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartChest;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCaveSpider;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;

/**
 * 1.12.2's mineshaft: a dirt floored room, corridors with their supports, crossings and stairs, of oak or (in the mesa) dark oak, laid out and built as its
 * bytecode did, for the worlds whose terrain a mod's chunk generator makes and for a mod's own generator.
 */
public class StructureMineshaftPieces {
    public static void registerStructurePieces() {
        MapGenStructureIO.registerStructureComponent(Corridor.class, "MSCorridor");
        MapGenStructureIO.registerStructureComponent(Cross.class, "MSCrossing");
        MapGenStructureIO.registerStructureComponent(Room.class, "MSRoom");
        MapGenStructureIO.registerStructureComponent(Stairs.class, "MSStairs");
    }

    private static StructureComponent createRandomShaftPiece(List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int depth, MapGenMineshaft.Type type) {
        int kind = rand.nextInt(100);
        if (kind >= 80) {
            StructureBoundingBox box = Cross.findCrossing(list, rand, x, y, z, facing);
            if (box != null) return new Cross(depth, rand, box, facing, type);
        } else if (kind >= 70) {
            StructureBoundingBox box = Stairs.findStairs(list, rand, x, y, z, facing);
            if (box != null) return new Stairs(depth, rand, box, facing, type);
        } else {
            StructureBoundingBox box = Corridor.findCorridorSize(list, rand, x, y, z, facing);
            if (box != null) return new Corridor(depth, rand, box, facing, type);
        }
        return null;
    }

    private static StructureComponent generateAndAddPiece(StructureComponent first, List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing, int depth) {
        if (depth > 8) return null;
        if (Math.abs(x - first.getBoundingBox().minX) > 80 || Math.abs(z - first.getBoundingBox().minZ) > 80) return null;
        StructureComponent next = createRandomShaftPiece(list, rand, x, y, z, facing, depth + 1, ((Peice) first).mineShaftType);
        if (next != null) {
            list.add(next);
            next.buildComponent(first, list, rand);
        }
        return next;
    }

    /** (1.12.2's own spelling.) */
    public abstract static class Peice extends StructureComponent {
        protected MapGenMineshaft.Type mineShaftType;

        public Peice() {
        }

        public Peice(int componentType, MapGenMineshaft.Type type) {
            super(componentType);
            this.mineShaftType = type;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            tag.setInteger("MST", this.mineShaftType.ordinal());
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag, TemplateManager templates) {
            this.mineShaftType = MapGenMineshaft.Type.byId(tag.getInteger("MST"));
        }

        protected IBlockState getPlanksBlock() {
            return this.mineShaftType == MapGenMineshaft.Type.MESA ? Blocks.PLANKS.getDefaultState().withProperty(BlockPlanks.VARIANT, BlockPlanks.EnumType.DARK_OAK)
                    : Blocks.PLANKS.getDefaultState();
        }

        protected IBlockState getFenceBlock() {
            return this.mineShaftType == MapGenMineshaft.Type.MESA ? Blocks.DARK_OAK_FENCE.getDefaultState() : Blocks.OAK_FENCE.getDefaultState();
        }

        /** Whether there is something to hold up all the way from x1 to x2. */
        protected boolean isSupportingBox(World world, StructureBoundingBox box, int x1, int x2, int y, int z) {
            for (int x = x1; x <= x2; ++x) {
                if (this.getBlockStateFromPos(world, x, y + 1, z, box).getMaterial() == Material.AIR) return false;
            }
            return true;
        }
    }

    public static class Corridor extends Peice {
        private boolean hasRails;
        private boolean hasSpiders;
        private boolean spawnerPlaced;
        private int sectionCount;

        public Corridor() {
        }

        public Corridor(int componentType, Random rand, StructureBoundingBox box, EnumFacing facing, MapGenMineshaft.Type type) {
            super(componentType, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
            this.hasRails = rand.nextInt(3) == 0;
            this.hasSpiders = !this.hasRails && rand.nextInt(23) == 0;
            this.sectionCount = (facing.getAxis() == EnumFacing.Axis.Z ? box.getZSize() : box.getXSize()) / 5;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("hr", this.hasRails);
            tag.setBoolean("sc", this.hasSpiders);
            tag.setBoolean("hps", this.spawnerPlaced);
            tag.setInteger("Num", this.sectionCount);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag, TemplateManager templates) {
            super.readStructureFromNBT(tag, templates);
            this.hasRails = tag.getBoolean("hr");
            this.hasSpiders = tag.getBoolean("sc");
            this.spawnerPlaced = tag.getBoolean("hps");
            this.sectionCount = tag.getInteger("Num");
        }

        public static StructureBoundingBox findCorridorSize(List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing) {
            StructureBoundingBox box = new StructureBoundingBox(x, y, z, x, y + 2, z);
            for (int sections = rand.nextInt(3) + 2; sections > 0; --sections) {
                int length = sections * 5;
                switch (facing) {
                    case SOUTH:
                        box.maxX = x + 2;
                        box.maxZ = z + (length - 1);
                        break;
                    case WEST:
                        box.minX = x - (length - 1);
                        box.maxZ = z + 2;
                        break;
                    case NORTH:
                        box.maxX = x + 2;
                        box.minZ = z - (length - 1);
                        break;
                    case EAST:
                        box.maxX = x + (length - 1);
                        box.maxZ = z + 2;
                        break;
                    default:
                }
                if (StructureComponent.findIntersecting(list, box) == null) return box;
            }
            return null;
        }

        @Override
        public void buildComponent(StructureComponent first, List<StructureComponent> list, Random rand) {
            int depth = this.getComponentType();
            int turn = rand.nextInt(4);
            StructureBoundingBox b = this.boundingBox;
            switch (this.getCoordBaseMode()) {
                case SOUTH:
                    if (turn <= 1) generateAndAddPiece(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.maxZ + 1, this.getCoordBaseMode(), depth);
                    else if (turn == 2) generateAndAddPiece(first, list, rand, b.minX - 1, b.minY - 1 + rand.nextInt(3), b.maxZ - 3, EnumFacing.WEST, depth);
                    else generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY - 1 + rand.nextInt(3), b.maxZ - 3, EnumFacing.EAST, depth);
                    break;
                case WEST:
                    if (turn <= 1) generateAndAddPiece(first, list, rand, b.minX - 1, b.minY - 1 + rand.nextInt(3), b.minZ, this.getCoordBaseMode(), depth);
                    else if (turn == 2) generateAndAddPiece(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.minZ - 1, EnumFacing.NORTH, depth);
                    else generateAndAddPiece(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.maxZ + 1, EnumFacing.SOUTH, depth);
                    break;
                case NORTH:
                    if (turn <= 1) generateAndAddPiece(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.minZ - 1, this.getCoordBaseMode(), depth);
                    else if (turn == 2) generateAndAddPiece(first, list, rand, b.minX - 1, b.minY - 1 + rand.nextInt(3), b.minZ, EnumFacing.WEST, depth);
                    else generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY - 1 + rand.nextInt(3), b.minZ, EnumFacing.EAST, depth);
                    break;
                case EAST:
                    if (turn <= 1) generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY - 1 + rand.nextInt(3), b.minZ, this.getCoordBaseMode(), depth);
                    else if (turn == 2) generateAndAddPiece(first, list, rand, b.maxX - 3, b.minY - 1 + rand.nextInt(3), b.minZ - 1, EnumFacing.NORTH, depth);
                    else generateAndAddPiece(first, list, rand, b.maxX - 3, b.minY - 1 + rand.nextInt(3), b.maxZ + 1, EnumFacing.SOUTH, depth);
                    break;
                default:
            }
            if (depth >= 8) return;
            if (this.getCoordBaseMode().getAxis() == EnumFacing.Axis.Z) {
                for (int z = b.minZ + 3; z + 3 <= b.maxZ; z += 5) {
                    int side = rand.nextInt(5);
                    if (side == 0) generateAndAddPiece(first, list, rand, b.minX - 1, b.minY, z, EnumFacing.WEST, depth + 1);
                    else if (side == 1) generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY, z, EnumFacing.EAST, depth + 1);
                }
            } else {
                for (int x = b.minX + 3; x + 3 <= b.maxX; x += 5) {
                    int side = rand.nextInt(5);
                    if (side == 0) generateAndAddPiece(first, list, rand, x, b.minY, b.minZ - 1, EnumFacing.NORTH, depth + 1);
                    else if (side == 1) generateAndAddPiece(first, list, rand, x, b.minY, b.maxZ + 1, EnumFacing.SOUTH, depth + 1);
                }
            }
        }

        /** A chest cart on a rail, where there is ground. */
        @Override
        protected boolean generateChest(World world, StructureBoundingBox box, Random rand, int x, int y, int z, ResourceLocation loot) {
            BlockPos pos = new BlockPos(this.getXWithOffset(x, z), this.getYWithOffset(y), this.getZWithOffset(x, z));
            if (!box.isVecInside(pos) || world.getBlockState(pos).getMaterial() != Material.AIR || world.getBlockState(pos.down()).getMaterial() == Material.AIR) return false;
            this.setBlockState(world, Blocks.RAIL.getDefaultState().withProperty(BlockRail.SHAPE,
                    rand.nextBoolean() ? BlockRailBase.EnumRailDirection.NORTH_SOUTH : BlockRailBase.EnumRailDirection.EAST_WEST), x, y, z, box);
            if (world.mcc$access() instanceof net.minecraft.world.level.ServerLevelAccessor server) {
                var cart = new net.minecraft.world.entity.vehicle.minecart.MinecartChest(server.getLevel(), pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
                cart.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$game(loot)), rand.nextLong());
                server.addFreshEntity(cart);
                return true;
            }
            EntityMinecartChest cart = new EntityMinecartChest(world, pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F);
            cart.setLootTable(loot, rand.nextLong());
            world.spawnEntity(cart);
            return true;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            IBlockState air = Blocks.AIR.getDefaultState();
            int end = this.sectionCount * 5 - 1;
            this.fillWithBlocks(world, box, 0, 0, 0, 2, 1, end, air, air, false);
            this.generateMaybeBox(world, box, rand, 0.8F, 0, 2, 0, 2, 2, end, air, air, false, 0);
            if (this.hasSpiders) this.generateMaybeBox(world, box, rand, 0.6F, 0, 0, 0, 2, 1, end, Blocks.WEB.getDefaultState(), air, false, 8);
            for (int section = 0; section < this.sectionCount; ++section) {
                int z = 2 + section * 5;
                this.placeSupport(world, box, 0, 0, z, 2, 2, rand);
                this.placeCobWeb(world, box, rand, 0.1F, 0, 2, z - 1);
                this.placeCobWeb(world, box, rand, 0.1F, 2, 2, z - 1);
                this.placeCobWeb(world, box, rand, 0.1F, 0, 2, z + 1);
                this.placeCobWeb(world, box, rand, 0.1F, 2, 2, z + 1);
                this.placeCobWeb(world, box, rand, 0.05F, 0, 2, z - 2);
                this.placeCobWeb(world, box, rand, 0.05F, 2, 2, z - 2);
                this.placeCobWeb(world, box, rand, 0.05F, 0, 2, z + 2);
                this.placeCobWeb(world, box, rand, 0.05F, 2, 2, z + 2);
                if (rand.nextInt(100) == 0) this.generateChest(world, box, rand, 2, 0, z - 1, LootTableList.CHESTS_ABANDONED_MINESHAFT);
                if (rand.nextInt(100) == 0) this.generateChest(world, box, rand, 0, 0, z + 1, LootTableList.CHESTS_ABANDONED_MINESHAFT);
                if (this.hasSpiders && !this.spawnerPlaced) {
                    int at = z - 1 + rand.nextInt(3);
                    BlockPos pos = new BlockPos(this.getXWithOffset(1, at), this.getYWithOffset(0), this.getZWithOffset(1, at));
                    if (box.isVecInside(pos) && this.getSkyBrightness(world, 1, 0, at, box) < 8) {
                        this.spawnerPlaced = true;
                        world.setBlockState(pos, Blocks.MOB_SPAWNER.getDefaultState(), 2);
                        if (world.getTileEntity(pos) instanceof TileEntityMobSpawner spawner) {
                            spawner.getSpawnerBaseLogic().setEntityId(EntityList.getKey(EntityCaveSpider.class));
                        }
                    }
                }
            }
            for (int x = 0; x <= 2; ++x) {
                for (int z = 0; z <= end; ++z) {
                    if (this.getBlockStateFromPos(world, x, -1, z, box).getMaterial() == Material.AIR && this.getSkyBrightness(world, x, -1, z, box) < 8) {
                        this.setBlockState(world, this.getPlanksBlock(), x, -1, z, box);
                    }
                }
            }
            if (this.hasRails) {
                IBlockState rail = Blocks.RAIL.getDefaultState().withProperty(BlockRail.SHAPE, BlockRailBase.EnumRailDirection.NORTH_SOUTH);
                for (int z = 0; z <= end; ++z) {
                    IBlockState ground = this.getBlockStateFromPos(world, 1, -1, z, box);
                    if (ground.getMaterial() != Material.AIR && ground.isFullBlock()) {
                        this.randomlyPlaceBlock(world, box, rand, this.getSkyBrightness(world, 1, 0, z, box) > 8 ? 0.9F : 0.7F, 1, 0, z, rail);
                    }
                }
            }
            return true;
        }

        /** Two posts and a beam, most with a torch on each side, where there is a roof to hold up. */
        protected void placeSupport(World world, StructureBoundingBox box, int x1, int y1, int z, int y2, int x2, Random rand) {
            if (!this.isSupportingBox(world, box, x1, x2, y2, z)) return;
            IBlockState planks = this.getPlanksBlock();
            IBlockState fence = this.getFenceBlock();
            IBlockState air = Blocks.AIR.getDefaultState();
            this.fillWithBlocks(world, box, x1, y1, z, x1, y2 - 1, z, fence, air, false);
            this.fillWithBlocks(world, box, x2, y1, z, x2, y2 - 1, z, fence, air, false);
            if (rand.nextInt(4) == 0) {
                this.fillWithBlocks(world, box, x1, y2, z, x1, y2, z, planks, air, false);
                this.fillWithBlocks(world, box, x2, y2, z, x2, y2, z, planks, air, false);
            } else {
                this.fillWithBlocks(world, box, x1, y2, z, x2, y2, z, planks, air, false);
                this.randomlyPlaceBlock(world, box, rand, 0.05F, x1 + 1, y2, z - 1, Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.NORTH));
                this.randomlyPlaceBlock(world, box, rand, 0.05F, x1 + 1, y2, z + 1, Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.SOUTH));
            }
        }

        private void placeCobWeb(World world, StructureBoundingBox box, Random rand, float chance, int x, int y, int z) {
            if (this.getSkyBrightness(world, x, y, z, box) < 8) this.randomlyPlaceBlock(world, box, rand, chance, x, y, z, Blocks.WEB.getDefaultState());
        }
    }

    public static class Cross extends Peice {
        private EnumFacing corridorDirection;
        private boolean isMultipleFloors;

        public Cross() {
        }

        public Cross(int componentType, Random rand, StructureBoundingBox box, EnumFacing facing, MapGenMineshaft.Type type) {
            super(componentType, type);
            this.corridorDirection = facing;
            this.boundingBox = box;
            this.isMultipleFloors = box.getYSize() > 3;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            tag.setBoolean("tf", this.isMultipleFloors);
            tag.setInteger("D", this.corridorDirection.getHorizontalIndex());
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag, TemplateManager templates) {
            super.readStructureFromNBT(tag, templates);
            this.isMultipleFloors = tag.getBoolean("tf");
            this.corridorDirection = EnumFacing.byHorizontalIndex(tag.getInteger("D"));
        }

        public static StructureBoundingBox findCrossing(List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing) {
            StructureBoundingBox box = new StructureBoundingBox(x, y, z, x, y + 2, z);
            if (rand.nextInt(4) == 0) box.maxY += 4;
            switch (facing) {
                case SOUTH:
                    box.minX = x - 1;
                    box.maxX = x + 3;
                    box.maxZ = z + 4;
                    break;
                case WEST:
                    box.minX = x - 4;
                    box.minZ = z - 1;
                    box.maxZ = z + 3;
                    break;
                case NORTH:
                    box.minX = x - 1;
                    box.maxX = x + 3;
                    box.minZ = z - 4;
                    break;
                case EAST:
                    box.maxX = x + 4;
                    box.minZ = z - 1;
                    box.maxZ = z + 3;
                    break;
                default:
            }
            return StructureComponent.findIntersecting(list, box) != null ? null : box;
        }

        @Override
        public void buildComponent(StructureComponent first, List<StructureComponent> list, Random rand) {
            int depth = this.getComponentType();
            StructureBoundingBox b = this.boundingBox;
            switch (this.corridorDirection) {
                case SOUTH:
                    generateAndAddPiece(first, list, rand, b.minX + 1, b.minY, b.maxZ + 1, EnumFacing.SOUTH, depth);
                    generateAndAddPiece(first, list, rand, b.minX - 1, b.minY, b.minZ + 1, EnumFacing.WEST, depth);
                    generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY, b.minZ + 1, EnumFacing.EAST, depth);
                    break;
                case WEST:
                    generateAndAddPiece(first, list, rand, b.minX + 1, b.minY, b.minZ - 1, EnumFacing.NORTH, depth);
                    generateAndAddPiece(first, list, rand, b.minX + 1, b.minY, b.maxZ + 1, EnumFacing.SOUTH, depth);
                    generateAndAddPiece(first, list, rand, b.minX - 1, b.minY, b.minZ + 1, EnumFacing.WEST, depth);
                    break;
                case NORTH:
                    generateAndAddPiece(first, list, rand, b.minX + 1, b.minY, b.minZ - 1, EnumFacing.NORTH, depth);
                    generateAndAddPiece(first, list, rand, b.minX - 1, b.minY, b.minZ + 1, EnumFacing.WEST, depth);
                    generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY, b.minZ + 1, EnumFacing.EAST, depth);
                    break;
                case EAST:
                    generateAndAddPiece(first, list, rand, b.minX + 1, b.minY, b.minZ - 1, EnumFacing.NORTH, depth);
                    generateAndAddPiece(first, list, rand, b.minX + 1, b.minY, b.maxZ + 1, EnumFacing.SOUTH, depth);
                    generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY, b.minZ + 1, EnumFacing.EAST, depth);
                    break;
                default:
            }
            if (!this.isMultipleFloors) return;
            int upper = b.minY + 3 + 1;
            if (rand.nextBoolean()) generateAndAddPiece(first, list, rand, b.minX + 1, upper, b.minZ - 1, EnumFacing.NORTH, depth);
            if (rand.nextBoolean()) generateAndAddPiece(first, list, rand, b.minX - 1, upper, b.minZ + 1, EnumFacing.WEST, depth);
            if (rand.nextBoolean()) generateAndAddPiece(first, list, rand, b.maxX + 1, upper, b.minZ + 1, EnumFacing.EAST, depth);
            if (rand.nextBoolean()) generateAndAddPiece(first, list, rand, b.minX + 1, upper, b.maxZ + 1, EnumFacing.SOUTH, depth);
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            StructureBoundingBox b = this.boundingBox;
            if (this.isMultipleFloors) {
                this.fillWithBlocks(world, box, b.minX + 1, b.minY, b.minZ, b.maxX - 1, b.minY + 3 - 1, b.maxZ, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
                this.fillWithBlocks(world, box, b.minX, b.minY, b.minZ + 1, b.maxX, b.minY + 3 - 1, b.maxZ - 1, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
                this.fillWithBlocks(world, box, b.minX + 1, b.maxY - 2, b.minZ, b.maxX - 1, b.maxY, b.maxZ, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
                this.fillWithBlocks(world, box, b.minX, b.maxY - 2, b.minZ + 1, b.maxX, b.maxY, b.maxZ - 1, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
                this.fillWithBlocks(world, box, b.minX + 1, b.minY + 3, b.minZ + 1, b.maxX - 1, b.minY + 3, b.maxZ - 1, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            } else {
                this.fillWithBlocks(world, box, b.minX + 1, b.minY, b.minZ, b.maxX - 1, b.maxY, b.maxZ, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
                this.fillWithBlocks(world, box, b.minX, b.minY, b.minZ + 1, b.maxX, b.maxY, b.maxZ - 1, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            }
            this.placeSupportPillar(world, box, b.minX + 1, b.minY, b.minZ + 1, b.maxY);
            this.placeSupportPillar(world, box, b.minX + 1, b.minY, b.maxZ - 1, b.maxY);
            this.placeSupportPillar(world, box, b.maxX - 1, b.minY, b.minZ + 1, b.maxY);
            this.placeSupportPillar(world, box, b.maxX - 1, b.minY, b.maxZ - 1, b.maxY);
            for (int x = b.minX; x <= b.maxX; ++x) {
                for (int z = b.minZ; z <= b.maxZ; ++z) {
                    if (this.getBlockStateFromPos(world, x, b.minY - 1, z, box).getMaterial() == Material.AIR && this.getSkyBrightness(world, x, b.minY - 1, z, box) < 8) {
                        this.setBlockState(world, this.getPlanksBlock(), x, b.minY - 1, z, box);
                    }
                }
            }
            return true;
        }

        private void placeSupportPillar(World world, StructureBoundingBox box, int x, int y1, int z, int y2) {
            if (this.getBlockStateFromPos(world, x, y2 + 1, z, box).getMaterial() != Material.AIR) {
                this.fillWithBlocks(world, box, x, y1, z, x, y2, z, this.getPlanksBlock(), Blocks.AIR.getDefaultState(), false);
            }
        }
    }

    public static class Room extends Peice {
        /** Where corridors leave the room. */
        private final List<StructureBoundingBox> connectedRooms = new LinkedList<>();

        public Room() {
        }

        public Room(int componentType, Random rand, int x, int z, MapGenMineshaft.Type type) {
            super(componentType, type);
            this.boundingBox = new StructureBoundingBox(x, 50, z, x + 7 + rand.nextInt(6), 54 + rand.nextInt(6), z + 7 + rand.nextInt(6));
        }

        @Override
        public void buildComponent(StructureComponent first, List<StructureComponent> list, Random rand) {
            int depth = this.getComponentType();
            StructureBoundingBox b = this.boundingBox;
            int heights = b.getYSize() - 3 - 1;
            if (heights <= 0) heights = 1;
            for (int at = 0; at < b.getXSize(); at += 4) {
                at += rand.nextInt(b.getXSize());
                if (at + 3 > b.getXSize()) break;
                StructureComponent next = generateAndAddPiece(first, list, rand, b.minX + at, b.minY + rand.nextInt(heights) + 1, b.minZ - 1, EnumFacing.NORTH, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.connectedRooms.add(new StructureBoundingBox(n.minX, n.minY, b.minZ, n.maxX, n.maxY, b.minZ + 1));
                }
            }
            for (int at = 0; at < b.getXSize(); at += 4) {
                at += rand.nextInt(b.getXSize());
                if (at + 3 > b.getXSize()) break;
                StructureComponent next = generateAndAddPiece(first, list, rand, b.minX + at, b.minY + rand.nextInt(heights) + 1, b.maxZ + 1, EnumFacing.SOUTH, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.connectedRooms.add(new StructureBoundingBox(n.minX, n.minY, b.maxZ - 1, n.maxX, n.maxY, b.maxZ));
                }
            }
            for (int at = 0; at < b.getZSize(); at += 4) {
                at += rand.nextInt(b.getZSize());
                if (at + 3 > b.getZSize()) break;
                StructureComponent next = generateAndAddPiece(first, list, rand, b.minX - 1, b.minY + rand.nextInt(heights) + 1, b.minZ + at, EnumFacing.WEST, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.connectedRooms.add(new StructureBoundingBox(b.minX, n.minY, n.minZ, b.minX + 1, n.maxY, n.maxZ));
                }
            }
            for (int at = 0; at < b.getZSize(); at += 4) {
                at += rand.nextInt(b.getZSize());
                if (at + 3 > b.getZSize()) break;
                StructureComponent next = generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY + rand.nextInt(heights) + 1, b.minZ + at, EnumFacing.EAST, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.connectedRooms.add(new StructureBoundingBox(b.maxX - 1, n.minY, n.minZ, b.maxX, n.maxY, n.maxZ));
                }
            }
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            StructureBoundingBox b = this.boundingBox;
            this.fillWithBlocks(world, box, b.minX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, Blocks.DIRT.getDefaultState(), Blocks.AIR.getDefaultState(), true);
            this.fillWithBlocks(world, box, b.minX, b.minY + 1, b.minZ, b.maxX, Math.min(b.minY + 3, b.maxY), b.maxZ, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            for (StructureBoundingBox way : this.connectedRooms) {
                this.fillWithBlocks(world, box, way.minX, way.maxY - 2, way.minZ, way.maxX, way.maxY, way.maxZ, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            }
            this.randomlyRareFillWithBlocks(world, box, b.minX, b.minY + 4, b.minZ, b.maxX, b.maxY, b.maxZ, Blocks.AIR.getDefaultState(), false);
            return true;
        }

        @Override
        public void offset(int x, int y, int z) {
            super.offset(x, y, z);
            for (StructureBoundingBox way : this.connectedRooms) way.offset(x, y, z);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            super.writeStructureToNBT(tag);
            NBTTagList ways = new NBTTagList();
            for (StructureBoundingBox way : this.connectedRooms) ways.appendTag(way.toNBTTagIntArray());
            tag.setTag("Entrances", ways);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag, TemplateManager templates) {
            super.readStructureFromNBT(tag, templates);
            NBTTagList ways = tag.getTagList("Entrances", 11);
            for (int i = 0; i < ways.tagCount(); ++i) this.connectedRooms.add(new StructureBoundingBox(ways.getIntArrayAt(i)));
        }
    }

    public static class Stairs extends Peice {
        public Stairs() {
        }

        public Stairs(int componentType, Random rand, StructureBoundingBox box, EnumFacing facing, MapGenMineshaft.Type type) {
            super(componentType, type);
            this.setCoordBaseMode(facing);
            this.boundingBox = box;
        }

        public static StructureBoundingBox findStairs(List<StructureComponent> list, Random rand, int x, int y, int z, EnumFacing facing) {
            StructureBoundingBox box = new StructureBoundingBox(x, y - 5, z, x, y + 2, z);
            switch (facing) {
                case SOUTH:
                    box.maxX = x + 2;
                    box.maxZ = z + 8;
                    break;
                case WEST:
                    box.minX = x - 8;
                    box.maxZ = z + 2;
                    break;
                case NORTH:
                    box.maxX = x + 2;
                    box.minZ = z - 8;
                    break;
                case EAST:
                    box.maxX = x + 8;
                    box.maxZ = z + 2;
                    break;
                default:
            }
            return StructureComponent.findIntersecting(list, box) != null ? null : box;
        }

        @Override
        public void buildComponent(StructureComponent first, List<StructureComponent> list, Random rand) {
            int depth = this.getComponentType();
            StructureBoundingBox b = this.boundingBox;
            switch (this.getCoordBaseMode()) {
                case SOUTH:
                    generateAndAddPiece(first, list, rand, b.minX, b.minY, b.maxZ + 1, EnumFacing.SOUTH, depth);
                    break;
                case WEST:
                    generateAndAddPiece(first, list, rand, b.minX - 1, b.minY, b.minZ, EnumFacing.WEST, depth);
                    break;
                case NORTH:
                    generateAndAddPiece(first, list, rand, b.minX, b.minY, b.minZ - 1, EnumFacing.NORTH, depth);
                    break;
                case EAST:
                    generateAndAddPiece(first, list, rand, b.maxX + 1, b.minY, b.minZ, EnumFacing.EAST, depth);
                    break;
                default:
            }
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            this.fillWithBlocks(world, box, 0, 5, 0, 2, 7, 1, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            this.fillWithBlocks(world, box, 0, 0, 7, 2, 2, 8, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            for (int i = 0; i < 5; ++i) {
                this.fillWithBlocks(world, box, 0, 5 - i - (i < 4 ? 1 : 0), 2 + i, 2, 7 - i, 2 + i, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
            }
            return true;
        }
    }
}
