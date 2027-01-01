package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.Mirror;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.Rotation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.PlacementSettings;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.Template;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager;

/** 1.12.2's fossil, by 1.12.2's algorithm: the chunk's own random picks the bones and their place; a tenth of them is missing, a tenth is coal. */
public class WorldGenFossils extends WorldGenerator {
    private static final ResourceLocation[] FOSSILS = fossils("");
    private static final ResourceLocation[] FOSSILS_COAL = fossils("_coal");

    public WorldGenFossils() {
        super(false);
    }

    private static ResourceLocation[] fossils(String kind) {
        ResourceLocation[] names = new ResourceLocation[8];
        for (int i = 0; i < 4; ++i) {
            names[i] = new ResourceLocation("fossils/fossil_spine_0" + (i + 1) + kind);
            names[i + 4] = new ResourceLocation("fossils/fossil_skull_0" + (i + 1) + kind);
        }
        return names;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Random random = worldIn.getChunk(position).getRandomWithSeed(987234911L);
        var server = worldIn.getMinecraftServer();
        Rotation[] rotations = Rotation.values();
        Rotation rotation = rotations[random.nextInt(rotations.length)];
        int which = random.nextInt(FOSSILS.length);
        TemplateManager manager = worldIn.getSaveHandler().getStructureTemplateManager();
        Template bones = manager.getTemplate(server, FOSSILS[which]);
        Template coal = manager.getTemplate(server, FOSSILS_COAL[which]);
        ChunkPos chunk = new ChunkPos(position);
        StructureBoundingBox box = new StructureBoundingBox(chunk.getXStart(), 0, chunk.getZStart(), chunk.getXEnd(), 256, chunk.getZEnd());
        PlacementSettings settings = new PlacementSettings().setRotation(rotation).setBoundingBox(box).setRandom(random);
        BlockPos size = bones.transformedSize(rotation);
        int x = random.nextInt(16 - size.getX()), z = random.nextInt(16 - size.getZ());
        int ground = 256;
        for (int i = 0; i < size.getX(); ++i) {
            for (int k = 0; k < size.getX(); ++k) { // the width twice, as in 1.12.2
                ground = Math.min(ground, worldIn.getHeight(position.getX() + i + x, position.getZ() + k + z));
            }
        }
        int y = Math.max(ground - 15 - random.nextInt(10), 10);
        BlockPos corner = bones.getZeroPositionWithTransform(position.add(x, y, z), Mirror.NONE, rotation);
        settings.setIntegrity(0.9F);
        bones.addBlocksToWorld(worldIn, corner, settings, 20);
        settings.setIntegrity(0.1F);
        coal.addBlocksToWorld(worldIn, corner, settings, 20);
        return true;
    }
}
