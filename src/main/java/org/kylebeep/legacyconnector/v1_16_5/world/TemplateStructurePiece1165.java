package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Random;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * Minecraft 1.16.5's {@code TemplateStructurePiece} (forward stage A1): a structure piece that places a saved template. A 1.16 piece passes only its
 * type and depth to the constructor and calls {@link #setup} once it has loaded its template; 1.17 moved the template's name, manager and settings into
 * the constructor (where 1.21.1 loads the template), which a 1.16 piece cannot give. This stand-in keeps the 1.16 shape on 1.21.1's
 * {@link StructurePiece}: it places the template, runs the piece's data markers ({@link #handleDataMarker}) and turns jigsaw blocks into their final
 * state, as both versions did.
 */
public abstract class TemplateStructurePiece1165 extends StructurePiece {
    protected StructureTemplate template;
    protected StructurePlaceSettings placeSettings;
    protected BlockPos templatePosition;

    /** 1.16's {@code super(type, genDepth)}: the box comes from {@link #setup}. */
    public TemplateStructurePiece1165(StructurePieceType type, int genDepth) {
        super(type, genDepth, new BoundingBox(0, 0, 0, 0, 0, 0));
    }

    /** 1.16's {@code super(type, tag)}: a saved piece; the piece loads its template and calls {@link #setup} itself. */
    public TemplateStructurePiece1165(StructurePieceType type, CompoundTag tag) {
        super(type, Structures1165.withBox(tag));
        this.templatePosition = new BlockPos(tag.getIntOr("TPX", 0), tag.getIntOr("TPY", 0), tag.getIntOr("TPZ", 0));
    }

    protected void setup(StructureTemplate template, BlockPos pos, StructurePlaceSettings settings) {
        this.template = template;
        this.setOrientation(Direction.NORTH);
        this.templatePosition = pos;
        this.placeSettings = settings;
        this.boundingBox = template.getBoundingBox(settings, pos);
    }

    /** 1.16's save hook (no serialization context). */
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("TPX", templatePosition.getX());
        tag.putInt("TPY", templatePosition.getY());
        tag.putInt("TPZ", templatePosition.getZ());
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        addAdditionalSaveData(tag);
    }

    /** 1.16's placement (a mod's piece overrides it and may call it as {@code super.postProcess}: {@link #superPostProcess}). */
    public boolean postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, Random random, BoundingBox box, ChunkPos chunk,
            BlockPos reference) {
        return postProcess(level, generator, random, box, chunk);
    }

    /** 1.15's placement (a 1.15 piece overrides it, and its super call comes here). */
    public boolean postProcess(net.minecraft.world.level.LevelAccessor level, ChunkGenerator generator, Random random, BoundingBox box, ChunkPos chunk) {
        return postProcess(level, random, box, chunk);
    }

    /** 1.14's placement (as above): the template was placed around its own position then. */
    public boolean postProcess(net.minecraft.world.level.LevelAccessor level, Random random, BoundingBox box, ChunkPos chunk) {
        return place1165(org.kylebeep.legacyconnector.v1_15_2.migrate.Misc1152.genLevel(level), random, box, templatePosition);
    }

    /**
     * A mod piece's {@code super.postProcess(...)} (1.16's, answering whether it placed): this class's placement, called directly. The stage tables would
     * otherwise turn the super call into 1.21.1's void form, which calls the 1.16 form virtually, which is the mod's override again
     * (forward/1.16.5/mc-calls.tsv).
     */
    public static boolean superPostProcess(TemplateStructurePiece1165 piece, WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
            Random random, BoundingBox box, ChunkPos chunk, BlockPos reference) {
        return piece.place1165(level, random, box, reference);
    }

    /** 1.16's placement: the template inside {@code box}, then the data markers and jigsaw blocks it placed. */
    private boolean place1165(WorldGenLevel level, Random random, BoundingBox box, BlockPos reference) {
        if (template == null || placeSettings == null) return false;
        RandomSource source = Random1182.source(random);
        placeSettings.setBoundingBox(box);
        this.boundingBox = template.getBoundingBox(placeSettings, templatePosition);
        if (template.placeInWorld(level, templatePosition, reference, placeSettings, source, 2)) {
            for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(templatePosition, placeSettings, Blocks.STRUCTURE_BLOCK)) {
                if (info.nbt() == null) continue;
                StructureMode mode;
                try {
                    mode = StructureMode.valueOf(info.nbt().getStringOr("mode", ""));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (mode == StructureMode.DATA) handleDataMarker(info.nbt().getStringOr("metadata", ""), info.pos(), level, random, box);
            }
            for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(templatePosition, placeSettings, Blocks.JIGSAW)) {
                if (info.nbt() == null) continue;
                BlockState state = Blocks.AIR.defaultBlockState();
                try {
                    state = BlockStateParser.parseForBlock(level.holderLookup(Registries.BLOCK), info.nbt().getStringOr("final_state", ""), true).blockState();
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    // an unreadable final state becomes air, as 1.16 did
                }
                level.setBlock(info.pos(), state, 3);
            }
        }
        return true;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk,
            BlockPos reference) {
        postProcess(level, structures, generator, Random1182.random(random), box, chunk, reference);
    }

    /** A data marker the template placed ({@code metadata} of a structure block in data mode). */
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, Random random, BoundingBox box) {
        handleDataMarker(marker, pos, (net.minecraft.world.level.LevelAccessor) level, random, box);
    }

    /** 1.14 and 1.15's form. */
    protected void handleDataMarker(String marker, BlockPos pos, net.minecraft.world.level.LevelAccessor level, Random random, BoundingBox box) {
    }

    @Override
    public void move(int x, int y, int z) {
        super.move(x, y, z);
        if (templatePosition != null) templatePosition = templatePosition.offset(x, y, z);
    }

    @Override
    public Rotation getRotation() {
        return placeSettings == null ? Rotation.NONE : placeSettings.getRotation();
    }
}
