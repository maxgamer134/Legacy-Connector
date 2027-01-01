package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;

/** 1.12.2's dungeon, by 1.12.2's algorithm: its chests carry the dungeon's loot table, its spawner a mob of Forge's DungeonHooks. */
public class WorldGenDungeons extends WorldGenerator {
    public WorldGenDungeons() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        int rx = rand.nextInt(2) + 2, west = -rx - 1, east = rx + 1;
        int rz = rand.nextInt(2) + 2, north = -rz - 1, south = rz + 1;
        int openings = 0;
        for (int x = west; x <= east; ++x) {
            for (int y = -1; y <= 4; ++y) {
                for (int z = north; z <= south; ++z) {
                    BlockPos at = position.add(x, y, z);
                    boolean solid = worldIn.getBlockState(at).getMaterial().isSolid();
                    if ((y == -1 || y == 4) && !solid) return false;
                    if ((x == west || x == east || z == north || z == south) && y == 0 && worldIn.isAirBlock(at) && worldIn.isAirBlock(at.up())) ++openings;
                }
            }
        }
        if (openings < 1 || openings > 5) return false;

        for (int x = west; x <= east; ++x) {
            for (int y = 3; y >= -1; --y) {
                for (int z = north; z <= south; ++z) {
                    BlockPos at = position.add(x, y, z);
                    if (x != west && y != -1 && z != north && x != east && z != south) {
                        if (worldIn.getBlockState(at).getBlock() != Blocks.CHEST) worldIn.setBlockToAir(at);
                    } else if (at.getY() >= worldIn.mcc$buildBottom() && !worldIn.getBlockState(at.down()).getMaterial().isSolid()) { // 1.12.2 asked for y 0, its lowest
                        worldIn.setBlockToAir(at);
                    } else {
                        IBlockState wall = worldIn.getBlockState(at);
                        if (!wall.getMaterial().isSolid() || wall.getBlock() == Blocks.CHEST) continue;
                        boolean mossy = y == -1 && rand.nextInt(4) != 0;
                        worldIn.setBlockState(at, (mossy ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).getDefaultState(), 2);
                    }
                }
            }
        }

        for (int chest = 0; chest < 2; ++chest) {
            for (int attempt = 0; attempt < 3; ++attempt) {
                int x = position.getX() + rand.nextInt(rx * 2 + 1) - rx;
                int z = position.getZ() + rand.nextInt(rz * 2 + 1) - rz;
                BlockPos at = new BlockPos(x, position.getY(), z);
                if (!worldIn.isAirBlock(at)) continue;
                int walls = 0;
                for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) if (worldIn.getBlockState(at.offset(side)).getMaterial().isSolid()) ++walls;
                if (walls != 1) continue;
                worldIn.setBlockState(at, Blocks.CHEST.correctFacing(worldIn, at, Blocks.CHEST.getDefaultState()), 2);
                TileEntity tile = worldIn.getTileEntity(at);
                if (tile instanceof TileEntityChest) ((TileEntityChest) tile).setLootTable(LootTableList.CHESTS_SIMPLE_DUNGEON, rand.nextLong());
                break;
            }
        }

        worldIn.setBlockState(position, Blocks.MOB_SPAWNER.getDefaultState(), 2);
        TileEntity tile = worldIn.getTileEntity(position);
        if (tile instanceof TileEntityMobSpawner) {
            ((TileEntityMobSpawner) tile).getSpawnerBaseLogic().setEntityId(legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.getRandomDungeonMob(rand));
        } else {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").error("Failed to fetch mob spawner entity at ({}, {}, {})", position.getX(), position.getY(), position.getZ());
        }
        return true;
    }
}
