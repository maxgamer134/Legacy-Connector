package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import com.mojang.math.Transformation;
import java.net.Proxy;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.DataProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.CombatEntry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.joml.Quaternionf;

/**
 * Single Minecraft 1.16 members that later versions renamed, reshaped or folded into another member (round 10 of the 1.16.5 gap work, area
 * "other-mc"; forward stage A1, mc-calls.tsv and mc-fields.tsv blocks {@code r10-other-mc}). Each method says what 1.16 did and what answers it now.
 */
public final class OtherMc1165 {
    private OtherMc1165() {
    }

    /** 1.16's {@code transformation.getRightRot()}: a copy of the right rotation (1.19.3 named the getter after the left one, getRightRotation). */
    public static Quaternionf getRightRot(Transformation transformation) {
        return transformation.getRightRotation();
    }

    /** 1.16's {@code new YggdrasilAuthenticationService(proxy, clientToken)}: authlib 2+ has no client token (it was only sent on log-in). */
    public static YggdrasilAuthenticationService newAuthenticationService(Proxy proxy, String clientToken) {
        return new YggdrasilAuthenticationService(proxy);
    }

    /** 1.16's {@code scoreboard.getOrCreateObjective(name)}: the objective, or a new dummy one shown as its name, in integers. */
    public static Objective getOrCreateObjective(Scoreboard scoreboard, String name) {
        Objective objective = scoreboard.getObjective(name);
        return objective != null ? objective
                : scoreboard.addObjective(name, ObjectiveCriteria.DUMMY, Component.literal(name), ObjectiveCriteria.RenderType.INTEGER, false, null);
    }

    /** 1.16's {@code entry.isCombatRelated()}: whether a living entity caused the damage (1.20 made the entry a record). */
    public static boolean isCombatRelated(CombatEntry entry) {
        return entry.source().getEntity() instanceof LivingEntity;
    }

    /** 1.16's {@code StructureFeatureManager.shouldGenerateFeatures()}: whether structures generate (1.18 named it after what it answers). */
    public static boolean shouldGenerateFeatures(StructureManager manager) {
        return manager.shouldGenerateStructures();
    }

    /** 1.16's {@code shape.isFullWide(x, y, z)}: whether the cell of the shape's own grid that holds the point is full (1.17 inlined it). */
    public static boolean isFullWide(VoxelShape shape, double x, double y, double z) {
        return shape.shape.isFullWide(findIndex(shape, Direction.Axis.X, x), findIndex(shape, Direction.Axis.Y, y), findIndex(shape, Direction.Axis.Z, z));
    }

    /** The shape's {@code findIndex(axis, position)}: the grid cell along the axis that holds the position (-1 before the first). */
    static int findIndex(VoxelShape shape, Direction.Axis axis, double position) {
        var coords = shape.getCoords(axis);
        return net.minecraft.util.Mth.binarySearch(0, coords.size(), i -> position < coords.getDouble(i)) - 1;
    }

    /** 1.16's {@code new LevelSettings(..., dataPacks)}: 1.19.3 added the enabled features to the data pack configuration; vanilla's. */
    public static LevelSettings newLevelSettings(String name, GameType gameType, boolean hardcore, Difficulty difficulty, boolean allowCommands,
            GameRules gameRules, DataPackConfig dataPacks) {
        return new LevelSettings(name, gameType, hardcore, difficulty, allowCommands, gameRules,
                new WorldDataConfiguration(dataPacks, FeatureFlags.DEFAULT_FLAGS));
    }

    /** 1.16's {@code realmsClient.listWorlds()}: the player's realms (1.20 named it listRealms). */
    public static com.mojang.realmsclient.dto.RealmsServerList listWorlds(com.mojang.realmsclient.client.RealmsClient client)
            throws com.mojang.realmsclient.exception.RealmsServiceException {
        return client.listRealms();
    }

    /** 1.16's {@code generator.addProvider(provider)}: added for the run (1.19 asks whether the provider runs; a 1.16 mod decided that itself). */
    public static void addProvider(DataGenerator generator, DataProvider provider) {
        generator.addProvider(true, provider);
    }

    /** 1.16's {@code generator.getOutputFolder()}: the root the providers write to (1.19.3 keeps it in the generator's pack output). */
    public static Path getOutputFolder(DataGenerator generator) {
        return generator.getPackOutput().getOutputFolder();
    }

    /**
     * 1.16's {@code GameType.NOT_SET} (id -1, the previous game mode of a player who never changed it): 1.17 dropped the constant and answers null
     * where 1.16 answered NOT_SET ({@code getPreviousGameModeForPlayer()}, {@code GameType.byNullableId(-1)}).
     */
    public static GameType notSet() {
        return null;
    }

    /**
     * 1.16's {@code map.put(GameType.NOT_SET, value)} ({@code NotSet1165Pass}: the key is the constant itself). NOT_SET is null now, which a
     * hash map takes as 1.16 took the constant; a map refusing null keys ({@code EnumMap}, the usual table from game mode to the mod's own mode)
     * gets no entry, as no player's current game mode is ever NOT_SET (asking it for null answers null).
     */
    public static Object putNotSet(Map<Object, Object> map, Object key, Object value) {
        if (key != null) return map.put(key, value);
        try {
            return map.put(null, value);
        } catch (NullPointerException e) {
            return null;
        }
    }
}
