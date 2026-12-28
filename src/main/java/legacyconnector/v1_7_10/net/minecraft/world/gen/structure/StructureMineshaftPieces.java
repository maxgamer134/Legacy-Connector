package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartChest;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ChestLootBridge1710;

/**
 * 1.7.10's mineshaft: a dirt floored room, corridors with their supports, crossings and stairs, laid out and built as its bytecode did, for the worlds
 * whose terrain a mod's chunk provider makes and for a mod's own generator. The chests in the carts have the modern game's loot table for mineshafts.
 */
public class StructureMineshaftPieces {
    public static void registerStructurePieces() {
        MapGenStructureIO.registerStructureComponent(Corridor.class, "MSCorridor");
        MapGenStructureIO.registerStructureComponent(Cross.class, "MSCrossing");
        MapGenStructureIO.registerStructureComponent(Room.class, "MSRoom");
        MapGenStructureIO.registerStructureComponent(Stairs.class, "MSStairs");
    }

    private static StructureComponent getRandomComponent(List list, Random rand, int x, int y, int z, int mode, int depth) {
        int kind = rand.nextInt(100);
        if (kind >= 80) {
            StructureBoundingBox box = Cross.findValidPlacement(list, rand, x, y, z, mode);
            if (box != null) return new Cross(depth, rand, box, mode);
        } else if (kind >= 70) {
            StructureBoundingBox box = Stairs.findValidPlacement(list, rand, x, y, z, mode);
            if (box != null) return new Stairs(depth, rand, box, mode);
        } else {
            StructureBoundingBox box = Corridor.findValidPlacement(list, rand, x, y, z, mode);
            if (box != null) return new Corridor(depth, rand, box, mode);
        }
        return null;
    }

    private static StructureComponent getNextMineShaftComponent(StructureComponent first, List list, Random rand, int x, int y, int z, int mode, int depth) {
        if (depth > 8) return null;
        if (Math.abs(x - first.getBoundingBox().minX) > 80 || Math.abs(z - first.getBoundingBox().minZ) > 80) return null;
        StructureComponent next = getRandomComponent(list, rand, x, y, z, mode, depth + 1);
        if (next != null) {
            list.add(next);
            next.buildComponent(first, list, rand);
        }
        return next;
    }

    public abstract static class Piece extends StructureComponent {
        public Piece() {
        }

        protected Piece(int componentType) {
            super(componentType);
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return false;
        }
    }

    public static class Corridor extends Piece {
        /**
         * 1.7.10 {@code field_78818_a}: the chests of mineshaft corridors. Entries a mod appends here (reassigning the array, or replacing its content through
         * reflection) are loot-table additions: {@code ChestLootBridge1710} reads the live field through {@link StructureChestFields} when the table loads. It
         * starts empty because the vanilla entries are in the modern loot table already.
         */
        public static WeightedRandomChestContent[] mineshaftChestContents = new WeightedRandomChestContent[0];
        private boolean hasRails;
        private boolean hasSpiders;
        private boolean spawnerPlaced;
        private int sectionCount;

        public Corridor() {
        }

        public Corridor(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.boundingBox = box;
            this.hasRails = rand.nextInt(3) == 0;
            this.hasSpiders = !this.hasRails && rand.nextInt(23) == 0;
            this.sectionCount = (mode == 2 || mode == 0 ? box.getZSize() : box.getXSize()) / 5;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            tag.setBoolean("hr", this.hasRails);
            tag.setBoolean("sc", this.hasSpiders);
            tag.setBoolean("hps", this.spawnerPlaced);
            tag.setInteger("Num", this.sectionCount);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            this.hasRails = tag.getBoolean("hr");
            this.hasSpiders = tag.getBoolean("sc");
            this.spawnerPlaced = tag.getBoolean("hps");
            this.sectionCount = tag.getInteger("Num");
        }

        public static StructureBoundingBox findValidPlacement(List list, Random rand, int x, int y, int z, int mode) {
            StructureBoundingBox box = new StructureBoundingBox(x, y, z, x, y + 2, z);
            for (int sections = rand.nextInt(3) + 2; sections > 0; --sections) {
                int length = sections * 5;
                switch (mode) {
                    case 0:
                        box.maxX = x + 2;
                        box.maxZ = z + (length - 1);
                        break;
                    case 1:
                        box.minX = x - (length - 1);
                        box.maxZ = z + 2;
                        break;
                    case 2:
                        box.maxX = x + 2;
                        box.minZ = z - (length - 1);
                        break;
                    case 3:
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
        public void buildComponent(StructureComponent first, List list, Random rand) {
            int depth = this.getComponentType();
            int turn = rand.nextInt(4);
            StructureBoundingBox b = this.boundingBox;
            switch (this.coordBaseMode) {
                case 0:
                    if (turn <= 1) getNextMineShaftComponent(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.maxZ + 1, this.coordBaseMode, depth);
                    else if (turn == 2) getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY - 1 + rand.nextInt(3), b.maxZ - 3, 1, depth);
                    else getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY - 1 + rand.nextInt(3), b.maxZ - 3, 3, depth);
                    break;
                case 1:
                    if (turn <= 1) getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY - 1 + rand.nextInt(3), b.minZ, this.coordBaseMode, depth);
                    else if (turn == 2) getNextMineShaftComponent(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.minZ - 1, 2, depth);
                    else getNextMineShaftComponent(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.maxZ + 1, 0, depth);
                    break;
                case 2:
                    if (turn <= 1) getNextMineShaftComponent(first, list, rand, b.minX, b.minY - 1 + rand.nextInt(3), b.minZ - 1, this.coordBaseMode, depth);
                    else if (turn == 2) getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY - 1 + rand.nextInt(3), b.minZ, 1, depth);
                    else getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY - 1 + rand.nextInt(3), b.minZ, 3, depth);
                    break;
                case 3:
                    if (turn <= 1) getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY - 1 + rand.nextInt(3), b.minZ, this.coordBaseMode, depth);
                    else if (turn == 2) getNextMineShaftComponent(first, list, rand, b.maxX - 3, b.minY - 1 + rand.nextInt(3), b.minZ - 1, 2, depth);
                    else getNextMineShaftComponent(first, list, rand, b.maxX - 3, b.minY - 1 + rand.nextInt(3), b.maxZ + 1, 0, depth);
                    break;
                default:
            }
            if (depth >= 8) return;
            if (this.coordBaseMode == 2 || this.coordBaseMode == 0) {
                for (int z = b.minZ + 3; z + 3 <= b.maxZ; z += 5) {
                    int side = rand.nextInt(5);
                    if (side == 0) getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY, z, 1, depth + 1);
                    else if (side == 1) getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY, z, 3, depth + 1);
                }
            } else {
                for (int x = b.minX + 3; x + 3 <= b.maxX; x += 5) {
                    int side = rand.nextInt(5);
                    if (side == 0) getNextMineShaftComponent(first, list, rand, x, b.minY, b.minZ - 1, 2, depth + 1);
                    else if (side == 1) getNextMineShaftComponent(first, list, rand, x, b.minY, b.maxZ + 1, 0, depth + 1);
                }
            }
        }

        /** A chest cart on a rail. */
        @Override
        protected boolean generateStructureChestContents(World world, StructureBoundingBox box, Random rand, int x, int y, int z,
                WeightedRandomChestContent[] contents, int rolls) {
            int i = this.getXWithOffset(x, z);
            int j = this.getYWithOffset(y);
            int k = this.getZWithOffset(x, z);
            if (!box.isVecInside(i, j, k) || world.getBlock(i, j, k).getMaterial() != Material.air) return false;
            int along = rand.nextBoolean() ? 1 : 0;
            world.setBlock(i, j, k, Blocks.rail, this.getMetadataWithOffset(Blocks.rail, along), 2);
            var table = ChestLootBridge1710.tableFor(ChestGenHooks.mcc$categoryOf(contents));
            if (table != null && world.mcc$access() instanceof net.minecraft.world.level.ServerLevelAccessor server) {
                var cart = new net.minecraft.world.entity.vehicle.minecart.MinecartChest(server.getLevel(), i + 0.5D, j + 0.5D, k + 0.5D);
                cart.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table), rand.nextLong());
                server.addFreshEntity(cart);
                return true;
            }
            EntityMinecartChest cart = new EntityMinecartChest(world, i + 0.5F, j + 0.5F, k + 0.5F);
            WeightedRandomChestContent.generateChestContents(rand, contents, cart, rolls);
            world.spawnEntityInWorld(cart);
            return true;
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            int end = this.sectionCount * 5 - 1;
            this.fillWithBlocks(world, box, 0, 0, 0, 2, 1, end, Blocks.air, Blocks.air, false);
            this.randomlyFillWithBlocks(world, box, rand, 0.8F, 0, 2, 0, 2, 2, end, Blocks.air, Blocks.air, false);
            if (this.hasSpiders) this.randomlyFillWithBlocks(world, box, rand, 0.6F, 0, 0, 0, 2, 1, end, Blocks.web, Blocks.air, false);
            for (int section = 0; section < this.sectionCount; ++section) {
                int z = 2 + section * 5;
                this.fillWithBlocks(world, box, 0, 0, z, 0, 1, z, Blocks.fence, Blocks.air, false);
                this.fillWithBlocks(world, box, 2, 0, z, 2, 1, z, Blocks.fence, Blocks.air, false);
                if (rand.nextInt(4) == 0) {
                    this.fillWithBlocks(world, box, 0, 2, z, 0, 2, z, Blocks.planks, Blocks.air, false);
                    this.fillWithBlocks(world, box, 2, 2, z, 2, 2, z, Blocks.planks, Blocks.air, false);
                } else {
                    this.fillWithBlocks(world, box, 0, 2, z, 2, 2, z, Blocks.planks, Blocks.air, false);
                }
                this.func_151552_a(world, box, rand, 0.1F, 0, 2, z - 1, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.1F, 2, 2, z - 1, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.1F, 0, 2, z + 1, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.1F, 2, 2, z + 1, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.05F, 0, 2, z - 2, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.05F, 2, 2, z - 2, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.05F, 0, 2, z + 2, Blocks.web, 0);
                this.func_151552_a(world, box, rand, 0.05F, 2, 2, z + 2, Blocks.web, 0);
                this.mcc$torch(world, box, rand, z - 1);
                this.mcc$torch(world, box, rand, z + 1);
                ChestGenHooks info = ChestGenHooks.getInfo(ChestGenHooks.MINESHAFT_CORRIDOR);
                if (rand.nextInt(100) == 0) this.generateStructureChestContents(world, box, rand, 2, 0, z - 1, info.getItems(rand), info.getCount(rand));
                if (rand.nextInt(100) == 0) this.generateStructureChestContents(world, box, rand, 0, 0, z + 1, info.getItems(rand), info.getCount(rand));
                if (this.hasSpiders && !this.spawnerPlaced) {
                    int j = this.getYWithOffset(0);
                    int at = z - 1 + rand.nextInt(3);
                    int i = this.getXWithOffset(1, at);
                    int k = this.getZWithOffset(1, at);
                    if (box.isVecInside(i, j, k)) {
                        this.spawnerPlaced = true;
                        world.setBlock(i, j, k, Blocks.mob_spawner, 0, 2);
                        if (world.getTileEntity(i, j, k) instanceof TileEntityMobSpawner spawner) spawner.func_145881_a().setEntityName("CaveSpider");
                    }
                }
            }
            for (int x = 0; x <= 2; ++x) {
                for (int z = 0; z <= end; ++z) {
                    if (this.getBlockAtCurrentPosition(world, x, -1, z, box).getMaterial() == Material.air) {
                        this.placeBlockAtCurrentPosition(world, Blocks.planks, 0, x, -1, z, box);
                    }
                }
            }
            if (this.hasRails) {
                for (int z = 0; z <= end; ++z) {
                    Block ground = this.getBlockAtCurrentPosition(world, 1, -1, z, box);
                    if (ground.getMaterial() != Material.air && ground.mcc$turnsFronts()) {
                        this.func_151552_a(world, box, rand, 0.7F, 1, 0, z, Blocks.rail, this.getMetadataWithOffset(Blocks.rail, 0));
                    }
                }
            }
            return true;
        }

        /** A torch under the ceiling beside a support; placed without a direction it took hold of the first full side as it was added, in this order, or fell. */
        private void mcc$torch(World world, StructureBoundingBox box, Random rand, int z) {
            if (rand.nextFloat() >= 0.05F) return;
            int i = this.getXWithOffset(1, z);
            int j = this.getYWithOffset(2);
            int k = this.getZWithOffset(1, z);
            if (!box.isVecInside(i, j, k)) return;
            int meta = world.isBlockNormalCubeDefault(i - 1, j, k, true) ? 1 : world.isBlockNormalCubeDefault(i + 1, j, k, true) ? 2
                    : world.isBlockNormalCubeDefault(i, j, k - 1, true) ? 3 : world.isBlockNormalCubeDefault(i, j, k + 1, true) ? 4 : 0;
            if (meta != 0) world.setBlock(i, j, k, Blocks.torch, meta, 2);
        }
    }

    public static class Cross extends Piece {
        private int corridorDirection;
        private boolean isMultipleFloors;

        public Cross() {
        }

        public Cross(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.corridorDirection = mode;
            this.boundingBox = box;
            this.isMultipleFloors = box.getYSize() > 3;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            tag.setBoolean("tf", this.isMultipleFloors);
            tag.setInteger("D", this.corridorDirection);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            this.isMultipleFloors = tag.getBoolean("tf");
            this.corridorDirection = tag.getInteger("D");
        }

        public static StructureBoundingBox findValidPlacement(List list, Random rand, int x, int y, int z, int mode) {
            StructureBoundingBox box = new StructureBoundingBox(x, y, z, x, y + 2, z);
            if (rand.nextInt(4) == 0) box.maxY += 4;
            switch (mode) {
                case 0:
                    box.minX = x - 1;
                    box.maxX = x + 3;
                    box.maxZ = z + 4;
                    break;
                case 1:
                    box.minX = x - 4;
                    box.minZ = z - 1;
                    box.maxZ = z + 3;
                    break;
                case 2:
                    box.minX = x - 1;
                    box.maxX = x + 3;
                    box.minZ = z - 4;
                    break;
                case 3:
                    box.maxX = x + 4;
                    box.minZ = z - 1;
                    box.maxZ = z + 3;
                    break;
                default:
            }
            return StructureComponent.findIntersecting(list, box) != null ? null : box;
        }

        @Override
        public void buildComponent(StructureComponent first, List list, Random rand) {
            int depth = this.getComponentType();
            StructureBoundingBox b = this.boundingBox;
            switch (this.corridorDirection) {
                case 0:
                    getNextMineShaftComponent(first, list, rand, b.minX + 1, b.minY, b.maxZ + 1, 0, depth);
                    getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY, b.minZ + 1, 1, depth);
                    getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY, b.minZ + 1, 3, depth);
                    break;
                case 1:
                    getNextMineShaftComponent(first, list, rand, b.minX + 1, b.minY, b.minZ - 1, 2, depth);
                    getNextMineShaftComponent(first, list, rand, b.minX + 1, b.minY, b.maxZ + 1, 0, depth);
                    getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY, b.minZ + 1, 1, depth);
                    break;
                case 2:
                    getNextMineShaftComponent(first, list, rand, b.minX + 1, b.minY, b.minZ - 1, 2, depth);
                    getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY, b.minZ + 1, 1, depth);
                    getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY, b.minZ + 1, 3, depth);
                    break;
                case 3:
                    getNextMineShaftComponent(first, list, rand, b.minX + 1, b.minY, b.minZ - 1, 2, depth);
                    getNextMineShaftComponent(first, list, rand, b.minX + 1, b.minY, b.maxZ + 1, 0, depth);
                    getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY, b.minZ + 1, 3, depth);
                    break;
                default:
            }
            if (!this.isMultipleFloors) return;
            int upper = b.minY + 3 + 1;
            if (rand.nextBoolean()) getNextMineShaftComponent(first, list, rand, b.minX + 1, upper, b.minZ - 1, 2, depth);
            if (rand.nextBoolean()) getNextMineShaftComponent(first, list, rand, b.minX - 1, upper, b.minZ + 1, 1, depth);
            if (rand.nextBoolean()) getNextMineShaftComponent(first, list, rand, b.maxX + 1, upper, b.minZ + 1, 3, depth);
            if (rand.nextBoolean()) getNextMineShaftComponent(first, list, rand, b.minX + 1, upper, b.maxZ + 1, 0, depth);
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            StructureBoundingBox b = this.boundingBox;
            if (this.isMultipleFloors) {
                this.fillWithBlocks(world, box, b.minX + 1, b.minY, b.minZ, b.maxX - 1, b.minY + 3 - 1, b.maxZ, Blocks.air, Blocks.air, false);
                this.fillWithBlocks(world, box, b.minX, b.minY, b.minZ + 1, b.maxX, b.minY + 3 - 1, b.maxZ - 1, Blocks.air, Blocks.air, false);
                this.fillWithBlocks(world, box, b.minX + 1, b.maxY - 2, b.minZ, b.maxX - 1, b.maxY, b.maxZ, Blocks.air, Blocks.air, false);
                this.fillWithBlocks(world, box, b.minX, b.maxY - 2, b.minZ + 1, b.maxX, b.maxY, b.maxZ - 1, Blocks.air, Blocks.air, false);
                this.fillWithBlocks(world, box, b.minX + 1, b.minY + 3, b.minZ + 1, b.maxX - 1, b.minY + 3, b.maxZ - 1, Blocks.air, Blocks.air, false);
            } else {
                this.fillWithBlocks(world, box, b.minX + 1, b.minY, b.minZ, b.maxX - 1, b.maxY, b.maxZ, Blocks.air, Blocks.air, false);
                this.fillWithBlocks(world, box, b.minX, b.minY, b.minZ + 1, b.maxX, b.maxY, b.maxZ - 1, Blocks.air, Blocks.air, false);
            }
            this.fillWithBlocks(world, box, b.minX + 1, b.minY, b.minZ + 1, b.minX + 1, b.maxY, b.minZ + 1, Blocks.planks, Blocks.air, false);
            this.fillWithBlocks(world, box, b.minX + 1, b.minY, b.maxZ - 1, b.minX + 1, b.maxY, b.maxZ - 1, Blocks.planks, Blocks.air, false);
            this.fillWithBlocks(world, box, b.maxX - 1, b.minY, b.minZ + 1, b.maxX - 1, b.maxY, b.minZ + 1, Blocks.planks, Blocks.air, false);
            this.fillWithBlocks(world, box, b.maxX - 1, b.minY, b.maxZ - 1, b.maxX - 1, b.maxY, b.maxZ - 1, Blocks.planks, Blocks.air, false);
            for (int x = b.minX; x <= b.maxX; ++x) {
                for (int z = b.minZ; z <= b.maxZ; ++z) {
                    if (this.getBlockAtCurrentPosition(world, x, b.minY - 1, z, box).getMaterial() == Material.air) {
                        this.placeBlockAtCurrentPosition(world, Blocks.planks, 0, x, b.minY - 1, z, box);
                    }
                }
            }
            return true;
        }
    }

    public static class Room extends Piece {
        /** Where corridors leave the room; like 1.7.10's, they stay at the height the room was laid out at. */
        private List roomsLinkedToTheRoom = new LinkedList();

        public Room() {
        }

        public Room(int componentType, Random rand, int x, int z) {
            super(componentType);
            this.boundingBox = new StructureBoundingBox(x, 50, z, x + 7 + rand.nextInt(6), 54 + rand.nextInt(6), z + 7 + rand.nextInt(6));
        }

        @Override
        public void buildComponent(StructureComponent first, List list, Random rand) {
            int depth = this.getComponentType();
            StructureBoundingBox b = this.boundingBox;
            int heights = b.getYSize() - 3 - 1;
            if (heights <= 0) heights = 1;
            for (int at = 0; at < b.getXSize(); at += 4) {
                at += rand.nextInt(b.getXSize());
                if (at + 3 > b.getXSize()) break;
                StructureComponent next = getNextMineShaftComponent(first, list, rand, b.minX + at, b.minY + rand.nextInt(heights) + 1, b.minZ - 1, 2, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.roomsLinkedToTheRoom.add(new StructureBoundingBox(n.minX, n.minY, b.minZ, n.maxX, n.maxY, b.minZ + 1));
                }
            }
            for (int at = 0; at < b.getXSize(); at += 4) {
                at += rand.nextInt(b.getXSize());
                if (at + 3 > b.getXSize()) break;
                StructureComponent next = getNextMineShaftComponent(first, list, rand, b.minX + at, b.minY + rand.nextInt(heights) + 1, b.maxZ + 1, 0, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.roomsLinkedToTheRoom.add(new StructureBoundingBox(n.minX, n.minY, b.maxZ - 1, n.maxX, n.maxY, b.maxZ));
                }
            }
            for (int at = 0; at < b.getZSize(); at += 4) {
                at += rand.nextInt(b.getZSize());
                if (at + 3 > b.getZSize()) break;
                StructureComponent next = getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY + rand.nextInt(heights) + 1, b.minZ + at, 1, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.roomsLinkedToTheRoom.add(new StructureBoundingBox(b.minX, n.minY, n.minZ, b.minX + 1, n.maxY, n.maxZ));
                }
            }
            for (int at = 0; at < b.getZSize(); at += 4) {
                at += rand.nextInt(b.getZSize());
                if (at + 3 > b.getZSize()) break;
                StructureComponent next = getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY + rand.nextInt(heights) + 1, b.minZ + at, 3, depth);
                if (next != null) {
                    StructureBoundingBox n = next.getBoundingBox();
                    this.roomsLinkedToTheRoom.add(new StructureBoundingBox(b.maxX - 1, n.minY, n.minZ, b.maxX, n.maxY, n.maxZ));
                }
            }
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            StructureBoundingBox b = this.boundingBox;
            this.fillWithBlocks(world, box, b.minX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, Blocks.dirt, Blocks.air, true);
            this.fillWithBlocks(world, box, b.minX, b.minY + 1, b.minZ, b.maxX, Math.min(b.minY + 3, b.maxY), b.maxZ, Blocks.air, Blocks.air, false);
            for (Object o : this.roomsLinkedToTheRoom) {
                StructureBoundingBox way = (StructureBoundingBox) o;
                this.fillWithBlocks(world, box, way.minX, way.maxY - 2, way.minZ, way.maxX, way.maxY, way.maxZ, Blocks.air, Blocks.air, false);
            }
            this.func_151547_a(world, box, b.minX, b.minY + 4, b.minZ, b.maxX, b.maxY, b.maxZ, Blocks.air, false);
            return true;
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
            NBTTagList ways = new NBTTagList();
            for (Object o : this.roomsLinkedToTheRoom) ways.appendTag(((StructureBoundingBox) o).func_151535_h());
            tag.setTag("Entrances", ways);
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag) {
            NBTTagList ways = tag.getTagList("Entrances", 11);
            for (int i = 0; i < ways.tagCount(); ++i) this.roomsLinkedToTheRoom.add(new StructureBoundingBox(ways.getIntArrayAt(i)));
        }
    }

    public static class Stairs extends Piece {
        public Stairs() {
        }

        public Stairs(int componentType, Random rand, StructureBoundingBox box, int mode) {
            super(componentType);
            this.coordBaseMode = mode;
            this.boundingBox = box;
        }

        public static StructureBoundingBox findValidPlacement(List list, Random rand, int x, int y, int z, int mode) {
            StructureBoundingBox box = new StructureBoundingBox(x, y - 5, z, x, y + 2, z);
            switch (mode) {
                case 0:
                    box.maxX = x + 2;
                    box.maxZ = z + 8;
                    break;
                case 1:
                    box.minX = x - 8;
                    box.maxZ = z + 2;
                    break;
                case 2:
                    box.maxX = x + 2;
                    box.minZ = z - 8;
                    break;
                case 3:
                    box.maxX = x + 8;
                    box.maxZ = z + 2;
                    break;
                default:
            }
            return StructureComponent.findIntersecting(list, box) != null ? null : box;
        }

        @Override
        public void buildComponent(StructureComponent first, List list, Random rand) {
            int depth = this.getComponentType();
            StructureBoundingBox b = this.boundingBox;
            switch (this.coordBaseMode) {
                case 0:
                    getNextMineShaftComponent(first, list, rand, b.minX, b.minY, b.maxZ + 1, 0, depth);
                    break;
                case 1:
                    getNextMineShaftComponent(first, list, rand, b.minX - 1, b.minY, b.minZ, 1, depth);
                    break;
                case 2:
                    getNextMineShaftComponent(first, list, rand, b.minX, b.minY, b.minZ - 1, 2, depth);
                    break;
                case 3:
                    getNextMineShaftComponent(first, list, rand, b.maxX + 1, b.minY, b.minZ, 3, depth);
                    break;
                default:
            }
        }

        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            if (this.isLiquidInStructureBoundingBox(world, box)) return false;
            this.fillWithBlocks(world, box, 0, 5, 0, 2, 7, 1, Blocks.air, Blocks.air, false);
            this.fillWithBlocks(world, box, 0, 0, 7, 2, 2, 8, Blocks.air, Blocks.air, false);
            for (int i = 0; i < 5; ++i) {
                this.fillWithBlocks(world, box, 0, 5 - i - (i < 4 ? 1 : 0), 2 + i, 2, 7 - i, 2 + i, Blocks.air, Blocks.air, false);
            }
            return true;
        }
    }
}
