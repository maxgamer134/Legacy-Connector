package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** What the layer keeps by level goes when the level unloads, not only when the server stops. */
class UnloadedLevelLetGoTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Class<?> owner, String name) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    private static void unload(LevelAccessor level) throws ReflectiveOperationException {
        List<Consumer<LevelAccessor>> actions = field(LevelReleases.class, "LEVEL_ACTIONS");
        for (var action : actions) {
            try {
                action.accept(level);
            } catch (RuntimeException | LinkageError e) {
                // an action that reads more of the level than this empty one has
            }
        }
    }

    private static Object record(String name, Object... parts) throws ReflectiveOperationException {
        var made = Class.forName(name).getDeclaredConstructors()[0];
        made.setAccessible(true);
        return made.newInstance(parts);
    }

    private static net.minecraft.server.level.ServerLevel serverLevel() throws ReflectiveOperationException {
        return Allocated.of(net.minecraft.server.level.ServerLevel.class);
    }

    private static net.minecraft.client.multiplayer.ClientLevel clientLevel() throws ReflectiveOperationException {
        var level = Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class);
        Allocated.set(level, net.minecraft.world.level.Level.class, "isClientSide", true);
        return level;
    }

    @Test
    void theStructureCaches() throws Exception {
        var owner = org.kylebeep.legacyconnector.core.worldgen.LegacyStructureRegistry.class;
        Map<Object, Object> levels = field(owner, "LEVELS");
        Map<Object, Object> sets = field(owner, "SETS");
        var level = serverLevel();
        levels.put(new Object(), level);
        sets.put(level, Set.of());
        unload(level);
        assertTrue(levels.isEmpty() && sets.isEmpty());
    }

    @Test
    void theEntitiesOfTheWorldGenerators() throws Exception {
        var owner = org.kylebeep.legacyconnector.v1_7_10.bridge.GeneratedEntities1710.class;
        Map<Object, Object> known = field(owner, "KNOWN");
        java.util.Collection<Object> waiting = field(owner, "WAITING");
        var level = serverLevel();
        known.put(level, new ArrayDeque<>());
        waiting.add(record(owner.getName() + "$Waiting", level, null, null));
        unload(level);
        assertTrue(known.isEmpty() && waiting.isEmpty());
    }

    @Test
    void theTeleportersOf1144() throws Exception {
        var level = serverLevel();
        org.kylebeep.legacyconnector.v1_14_4.migrate.Leftovers1144.customTeleporters(level).add(level);
        unload(level);
        Map<Object, Object> teleporters = field(org.kylebeep.legacyconnector.v1_14_4.migrate.Leftovers1144.class, "TELEPORTERS");
        assertTrue(teleporters.isEmpty());
    }

    @Test
    void theMapGenerators() throws Exception {
        var owner = org.kylebeep.legacyconnector.v1_7_10.bridge.MapGens1710.class;
        Map<Object, Object> held = field(owner, "HELD");
        var level = serverLevel();
        held.put(net.minecraft.world.level.Level.OVERWORLD, record(owner.getName() + "$Held", new WeakReference<>(level), new ArrayList<>()));
        unload(level);
        assertTrue(held.isEmpty());
    }

    @Test
    void theTileEntitiesMadeForBlockRenderers() throws Exception {
        Map<Object, Object> detached = field(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView.class, "DETACHED");
        detached.put(BlockPos.ZERO, new Object());
        unload(clientLevel());
        assertTrue(detached.isEmpty());
    }

    @Test
    void theSoundsBoundToAnEntityOf164() throws Exception {
        Map<Object, Object> bound = field(legacyconnector.v1_6_4.forward.EntitySounds164.class, "BOUND");
        var level = clientLevel();
        var modern = Allocated.of(org.kylebeep.legacyconnector.core.host.LegacyPartEntity.class);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "level", level);
        var entity = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class);
        entity.mcc$entity = modern;
        bound.put(entity, new ArrayList<>());
        unload(level);
        assertTrue(bound.isEmpty());
    }
}
