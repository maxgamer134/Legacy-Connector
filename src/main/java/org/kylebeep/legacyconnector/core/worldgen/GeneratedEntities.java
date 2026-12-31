package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.function.BiConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.chunk.ProtoChunk;

/** Entities a legacy generator put into the chunk it was making, on their way into the game's: that one keeps what they save, and the world makes each once. */
public final class GeneratedEntities {
    private GeneratedEntities() {}

    /** Each entity once: riders are saved inside what they ride, also when the generator added only the rider (the old games saved both then). A dead one is not kept. */
    public static void keep(ProtoChunk chunk, Collection<? extends Entity> entities, BiConsumer<Entity, Throwable> failed) {
        var saved = new LinkedHashSet<Entity>();
        for (Entity entity : entities) if (!entity.isRemoved()) saved.add(entity.getRootVehicle());
        for (Entity entity : saved) {
            try {
                entity.getSelfAndPassengers().forEach(e -> {
                    if (e instanceof AbstractVillager trader && trader.offers == null) trader.offers = new MerchantOffers(); // rolled when the world has it
                });
                CompoundTag tag = new CompoundTag();
                if (entity.save(tag)) chunk.addEntity(tag);
            } catch (RuntimeException | LinkageError e) {
                failed.accept(entity, e);
            }
        }
    }
}
