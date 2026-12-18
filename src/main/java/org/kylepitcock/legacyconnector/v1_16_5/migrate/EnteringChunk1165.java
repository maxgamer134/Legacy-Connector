package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;

/**
 * Forge 36's {@code EntityEvent.EnteringChunk} (Forge 37 made it {@code EnteringSection}): posted on the game bus whenever NeoForge posts
 * {@code EnteringSection}, as 1.16 posted it for every move into another chunk section. The chunk coordinates are the sections' columns.
 */
public class EnteringChunk1165 extends EntityEvent {
    private static boolean installed;

    private int newChunkX;
    private int newChunkZ;
    private int oldChunkX;
    private int oldChunkZ;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener((EntityEvent.EnteringSection e) -> NeoForge.EVENT_BUS.post(new EnteringChunk1165(e.getEntity(), e.getNewPos().x(),
                e.getNewPos().z(), e.getOldPos().x(), e.getOldPos().z())));
    }

    public EnteringChunk1165(Entity entity, int newChunkX, int newChunkZ, int oldChunkX, int oldChunkZ) {
        super(entity);
        this.newChunkX = newChunkX;
        this.newChunkZ = newChunkZ;
        this.oldChunkX = oldChunkX;
        this.oldChunkZ = oldChunkZ;
    }

    public int getNewChunkX() {
        return newChunkX;
    }

    public void setNewChunkX(int newChunkX) {
        this.newChunkX = newChunkX;
    }

    public int getNewChunkZ() {
        return newChunkZ;
    }

    public void setNewChunkZ(int newChunkZ) {
        this.newChunkZ = newChunkZ;
    }

    public int getOldChunkX() {
        return oldChunkX;
    }

    public void setOldChunkX(int oldChunkX) {
        this.oldChunkX = oldChunkX;
    }

    public int getOldChunkZ() {
        return oldChunkZ;
    }

    public void setOldChunkZ(int oldChunkZ) {
        this.oldChunkZ = oldChunkZ;
    }
}
