package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.LinkedHashSet;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.kylebeep.legacyconnector.core.worldgen.GeneratedEntities;
import org.kylebeep.legacyconnector.core.worldgen.GenerationFailures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The entities a generator put into the chunk it made ({@code Chunk.addEntity}) go into the game's chunk: 1.12.2 let them join the world, with the join event,
 * when that chunk was loaded. As with every entity made during generation, the chunk keeps what the entity saves and the world makes it from that, once.
 */
public final class GeneratedEntities1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.12.2");

    private GeneratedEntities1122() {}

    public static void intoChunk(ProtoChunk chunk, Chunk made) {
        var hosts = new LinkedHashSet<net.minecraft.world.entity.Entity>();
        for (var section : made.getEntityLists()) {
            for (Entity entity : List.copyOf(section)) {
                if (Entity.mcc$get$world(entity) == null) Entity.mcc$set$world(entity, made.getWorld());
                var modern = entity.mcc$modern();
                if (modern != null) hosts.add(modern);
            }
        }
        GeneratedEntities.keep(chunk, hosts, (entity, e) -> GenerationFailures.report(LOG, "an entity its generator placed", entity, chunk.getPos().toString(), e));
    }
}
