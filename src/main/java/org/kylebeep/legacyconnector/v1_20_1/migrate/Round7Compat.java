package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 1.20.1 members that 1.21.1 dropped or reshaped, ATM 9 gap round 7 (common side; the client side is {@link Round7ClientCompat}). Rows in {@code mc-calls.tsv}.
 */
public final class Round7Compat {
    private Round7Compat() {
    }

    // --- ATM8 client gaps
    /** {@code Mth.average(long[])} (gone in 1.20.3), as 1.20.1 had it: the sum over the count (NaN for no values). */
    public static double average(long[] values) {
        long sum = 0L;
        for (long v : values) sum += v;
        return (double) sum / (double) values.length;
    }
    // --- END ATM8 client gaps

    /** {@code ObfuscationReflectionHelper.remapName(domain, name)}: names are Mojang names at run time, nothing to remap. */
    public static String remapName(Object domain, String name) {
        return name;
    }

    /**
     * {@code ObfuscationReflectionHelper.findField(clazz, name)}: a field of NeoForge's event bus that Forge's bus had and NeoForge's lacks ({@code busID},
     * read by Registrate to release one-time listeners) fails as an inaccessible member, the failure such bus internals' lookups guard against (the
     * mod's own fallback runs: "leaks will occur, not a big deal"), instead of an unchecked UnableToFindFieldException that escaped the guard and
     * failed the class initializer, and every mod built on it at construction.
     *
     * <p>Any other field of the game or of Forge that 1.21.1 does not have: the mod found it in every game it ran in and does not guard the lookup (a guarded one
     * goes to {@link GuardedLookups1201}), so it is found here too, reads as null or 0 and takes no value, as {@link #findMethod} finds a method that is gone.
     * One such name in a static initializer failed the whole class before, also for the names beside it that are there.</p>
     */
    public static java.lang.reflect.Field findField(Class<?> clazz, String name) {
        try {
            return lookup(clazz, name);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException e) {
            String owner = clazz == null ? "" : clazz.getName();
            if (owner.startsWith("net.neoforged.bus.")) {
                throw Round7Compat.<RuntimeException>sneaky(new IllegalAccessException("Legacy Connector: NeoForge's event bus has no field '" + name
                        + "' (a Forge event bus internal)"));
            }
            if (!owner.startsWith("net.minecraft.") && !owner.startsWith("net.neoforged.")) throw e;
            String key = "field " + owner + "." + name;
            org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection(key);
            if (MISSING_FIELDS.add(key)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/SoftLink").warn(
                    "Reflective lookup of {}: missing in 1.21.1, it reads as nothing and takes no value", key);
            return org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.absent();
        }
    }

    private static final java.util.Set<String> MISSING_FIELDS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The field, or what stands for it here; {@code UnableToFindFieldException} when nothing does. */
    static java.lang.reflect.Field lookup(Class<?> clazz, String name) {
        // Forge's field where NeoForge's class has a different one of the same name (the item model shaper's locations): the stand-in
        java.lang.reflect.Field forgeFirst = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.forgeFieldFirst(clazz, name);
        if (forgeFirst != null) return forgeFirst;
        try {
            return retyped(net.neoforged.fml.util.ObfuscationReflectionHelper.findField(clazz, name));
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException e) {
            // Item.maxDamage / maxStackSize became default data components: a stand-in field the rewritten Field.get/set turn into the component
            java.lang.reflect.Field component = legacyconnector.v1_20_1.ComponentFields1201.find(clazz, name);
            if (component != null) return component;
            // Forge's ForgeConfigSpec.childConfig: the stand-in the rewritten Field.get answers with the loaded config
            if (ForgeConfigInternals1201.isChildConfig(clazz, name)) return ForgeConfigInternals1201.childConfigField();
            // Forge's ModConfig.configData: the stand-in whose Field.get/set read and store the config's loaded data
            if (ForgeConfigInternals1201.isConfigData(clazz, name)) return ForgeConfigInternals1201.configDataField();
            java.lang.reflect.Field standIn = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(clazz, name);
            if (standIn != null) return standIn;
            java.lang.reflect.Field moved = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.movedUp(clazz, name);
            if (moved != null) return moved;
            throw e;
        }
    }

    /** {@code found}, or the stand-in for a game field whose type changed ({@link FieldAccessRows1201#retyped}). */
    static java.lang.reflect.Field retyped(java.lang.reflect.Field found) {
        return FieldAccessRows1201.gameField(found) ? org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.retyped(found) : found;
    }

    /**
     * {@code ObfuscationReflectionHelper.setPrivateValue(cls, instance, value, name)}. Forge 1.20.1's {@code StairBlock} kept its base as a
     * {@code Supplier<BlockState> stateSupplier} that mods set after building the block on a placeholder (Create's copper stairs: AIR); 1.21.1 keeps the base
     * block and state as fields, which are set from the supplier instead (stone while the base is not registered yet, as for the supplier constructor).
     * Everything else goes to NeoForge's helper.
     */
    @SuppressWarnings("unchecked")
    public static void setPrivateValue(Class<?> clazz, Object instance, Object value, String name) {
        if ("stateSupplier".equals(name) && instance instanceof net.minecraft.world.level.block.StairBlock stairs && value instanceof java.util.function.Supplier<?> supplier
                && clazz != null && clazz.isAssignableFrom(net.minecraft.world.level.block.StairBlock.class)) {
            BlockState base = EntityCompat.stairBase((java.util.function.Supplier<BlockState>) supplier);
            try {
                java.lang.reflect.Field block = net.minecraft.world.level.block.StairBlock.class.getDeclaredField("base");
                java.lang.reflect.Field state = net.minecraft.world.level.block.StairBlock.class.getDeclaredField("baseState");
                block.setAccessible(true);
                state.setAccessible(true);
                block.set(stairs, base.getBlock());
                state.set(stairs, base);
                return;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Legacy Connector: could not set the stair base", e);
            }
        }
        try {
            net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue((Class<Object>) clazz, instance, value, name);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException e) {
            // a field 1.21.1 no longer has: the setter of its access row, as a direct write gets (FieldAccessRows1201; none: nothing to change)
            FieldAccessRows1201.Accessor accessor = FieldAccessRows1201.find(clazz, name);
            if (accessor == null) throw e;
            accessor.set(instance, value);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /** {@code ObfuscationReflectionHelper.findConstructor(clazz, params...)}: a constructor 1.21.1 changed is answered as a direct call of it is. */
    public static <T> java.lang.reflect.Constructor<T> findConstructor(Class<T> clazz, Class<?>... params) {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findConstructor(clazz, params);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnknownConstructorException e) {
            @SuppressWarnings("unchecked")
            java.lang.reflect.Constructor<T> row = (java.lang.reflect.Constructor<T>) CallRows1201.constructor(clazz, params);
            if (row != null) return row;
            throw e;
        }
    }

    /**
     * {@code ObfuscationReflectionHelper.findMethod(clazz, name, params...)}: the static {@code PotionBrewing.addMix(Potion, Item, Potion)} (a mod's way
     * past the protected 1.20.1 method; Blueprint) is answered with the brewing facade's method, which registers the mix on the 1.21.1 builder.
     * The legacy {@code StructurePiece.createChest} overload resolves to the modern overload that accepts a loot table key.
     */
    public static java.lang.reflect.Method findMethod(Class<?> clazz, String name, Class<?>... params) {
        java.lang.reflect.Method adapter = ReflectiveAdapters1201.find(clazz, name, params == null ? new Class<?>[0] : params);
        if (adapter != null) return adapter;
        if (clazz == JigsawPlacement.class && "addPieces".equals(name) && params != null && params.length == 11
                && params[0] == RandomState.class && params[1] == int.class && params[2] == boolean.class
                && params[3] == ChunkGenerator.class && params[4] == StructureTemplateManager.class
                && params[5] == LevelHeightAccessor.class && params[6] == RandomSource.class && params[7] == Registry.class
                && params[8] == PoolElementStructurePiece.class && params[9] == List.class && params[10] == VoxelShape.class) {
            try {
                // MiscCompat also declares client-only methods, which reflection would resolve on a dedicated server.
                return Round7Compat.class.getMethod("jigsawAddPieces", params);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
        if (clazz == StructurePiece.class && "createChest".equals(name) && params != null && params.length == 6
                && params[0] == ServerLevelAccessor.class && params[1] == BoundingBox.class && params[2] == RandomSource.class
                && params[3] == BlockPos.class && params[4] == ResourceLocation.class && params[5] == BlockState.class) {
            try {
                java.lang.reflect.Method method = StructurePiece.class.getDeclaredMethod("createChest", ServerLevelAccessor.class, BoundingBox.class,
                        RandomSource.class, BlockPos.class, ResourceKey.class, BlockState.class);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
        if (clazz == net.minecraft.world.item.alchemy.PotionBrewing.class && params.length == 3
                && params[0] == net.minecraft.world.item.alchemy.Potion.class && params[1] == net.minecraft.world.item.Item.class
                && params[2] == net.minecraft.world.item.alchemy.Potion.class) {
            try {
                return LegacyBrewing.class.getMethod("addPotionMix", net.minecraft.world.item.alchemy.Potion.class,
                        net.minecraft.world.item.Item.class, net.minecraft.world.item.alchemy.Potion.class);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        }
        try {
            return CallRows1201.ofItsVersion(net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(clazz, name, params));
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindMethodException e) {
            // what a direct call of the method is sent to
            java.lang.reflect.Method row = CallRows1201.declaredMethod(clazz, name, params);
            if (row != null) return row;
            // a game member the mod's version had: found, failing when called (a mod's own class still fails the lookup, as on Forge)
            String owner = clazz.getName();
            if (owner.startsWith("net.minecraft.") || owner.startsWith("net.neoforged.") || owner.startsWith("com.mojang.")) {
                return ReflectiveAdapters1201.missing(clazz, name, params);
            }
            throw e;
        }
    }

    public static void jigsawAddPieces(RandomState randomState, int maxDepth, boolean useExpansionHack,
            ChunkGenerator generator, StructureTemplateManager templates, LevelHeightAccessor heightAccessor,
            RandomSource random, Registry<StructureTemplatePool> pools, PoolElementStructurePiece piece,
            List<PoolElementStructurePiece> pieces, VoxelShape shape) {
        MiscCompat.jigsawAddPieces(randomState, maxDepth, useExpansionHack, generator, templates, heightAccessor,
                random, pools, piece, pieces, shape);
    }

    /** {@code DisplayInfo.getFrame()}: the frame type is the advancement type now. */
    public static AdvancementType displayFrame(DisplayInfo info) {
        return info.getType();
    }

    /** {@code DisplayInfo.getBackground()}: the background is an optional texture in a record accessor now (null when absent, as before). */
    public static net.minecraft.resources.ResourceLocation displayBackground(DisplayInfo info) {
        return info.getBackground().orElse(null);
    }

    /** {@code ShieldItem.getColor(stack)}: the base colour is a data component now (null without a banner pattern, as before). */
    public static DyeColor shieldColor(ItemStack stack) {
        return stack.get(DataComponents.BASE_COLOR);
    }
}
