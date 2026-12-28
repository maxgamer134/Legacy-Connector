package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * 1.16's {@code LevelChunk.getEntitySections()}: the chunk kept its entities in 16 maps by section (y 0-255; an entity below or above went into the
 * first or the last, 1.16's clamp). 1.17 moved entities out of the chunk into the level's entity sections. The array is built from the level's
 * entities in the chunk's column, with 1.16's layout and clamp. It is a snapshot: 1.16 mods read it (to find or iterate the entities of a chunk);
 * adding to or removing from it does not add or remove entities, as 1.16's chunk did not either (it was the chunk's own index).
 */
public final class ChunkEntities1165 {
    private ChunkEntities1165() {}

    /** 1.16's section count: 16 sections of y 0-255. */
    private static final int SECTIONS = 16;

    @SuppressWarnings("unchecked")
    public static ClassInstanceMultiMap<Entity>[] getEntitySections(LevelChunk chunk) {
        ClassInstanceMultiMap<Entity>[] sections = new ClassInstanceMultiMap[SECTIONS];
        for (int i = 0; i < SECTIONS; i++) sections[i] = new ClassInstanceMultiMap<>(Entity.class);
        Level level = chunk.getLevel();
        if (level == null) return sections;
        int x = chunk.getPos().getMinBlockX();
        int z = chunk.getPos().getMinBlockZ();
        AABB column = new AABB(x, level.getMinY(), z, x + 16, (level.getMaxY() + 1), z + 16);
        for (Entity e : level.getEntities((Entity) null, column, e -> e.chunkPosition().equals(chunk.getPos()))) {
            int section = Math.max(0, Math.min(SECTIONS - 1, (int) Math.floor(e.getY() / 16.0D)));
            sections[section].add(e);
        }
        return sections;
    }
}
