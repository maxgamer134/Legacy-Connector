package legacyconnector.v1_20_1;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/** Static replacements for Forge 1.20.1 calls whose meaning changed; the 1.20.1 translator redirects the call sites here ({@code CallRewrites1201}). */
public final class Compat1201 {
    private Compat1201() {
    }

    /** Replaces 1.20.1's removed enum lookup while retaining its type/index semantics. */
    public static net.minecraft.world.entity.EquipmentSlot equipmentSlotByTypeAndIndex(
            net.minecraft.world.entity.EquipmentSlot.Type type, int index) {
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.getType() == type && slot.getIndex() == index) return slot;
        }
        throw new IllegalArgumentException("No equipment slot for type " + type + " and index " + index);
    }

    /** A ray cast for no entity: the game's constructor reads the entity at once, so a null one (a ray from a block or a machine) takes the empty context. */
    public static net.minecraft.world.level.ClipContext clipContext(net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to,
            net.minecraft.world.level.ClipContext.Block block, net.minecraft.world.level.ClipContext.Fluid fluid, net.minecraft.world.entity.Entity entity) {
        return new net.minecraft.world.level.ClipContext(from, to, block, fluid, entity == null
                ? net.minecraft.world.phys.shapes.CollisionContext.empty() : net.minecraft.world.phys.shapes.CollisionContext.of(entity));
    }

    private static final java.util.Map<String, String> ENUM_RENAMES = java.util.Map.of(
            "net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation.ADDITION", "ADD_VALUE",
            "net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation.MULTIPLY_BASE", "ADD_MULTIPLIED_BASE",
            "net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation.MULTIPLY_TOTAL", "ADD_MULTIPLIED_TOTAL",
            "net.minecraft.world.entity.EquipmentSlot$Type.ARMOR", "HUMANOID_ARMOR",
            "net.minecraft.world.level.storage.loot.LootContext$EntityTarget.KILLER", "ATTACKER",
            "net.minecraft.world.level.storage.loot.LootContext$EntityTarget.DIRECT_KILLER", "DIRECT_ATTACKER",
            "net.minecraft.world.level.storage.loot.LootContext$EntityTarget.KILLER_PLAYER", "ATTACKING_PLAYER");

    /** {@code Enum.valueOf(Class, name)} for reflective 1.20.1 mods: follows enum constants renamed in 1.21.1. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Enum enumValueOf(Class cls, String name) {
        String renamed = name == null ? null : ENUM_RENAMES.get(cls.getName() + "." + name);
        return Enum.valueOf(cls, renamed != null ? renamed : name);
    }

    /** {@code AttributeModifier.Operation::valueOf} as a method reference. */
    public static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation operationValueOf(String name) {
        return (net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation) enumValueOf(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.class, name);
    }

    /** {@code EquipmentSlot.Type::valueOf} as a method reference. */
    public static net.minecraft.world.entity.EquipmentSlot.Type slotTypeValueOf(String name) {
        return (net.minecraft.world.entity.EquipmentSlot.Type) enumValueOf(net.minecraft.world.entity.EquipmentSlot.Type.class, name);
    }

    /** {@code LootContext.EntityTarget::valueOf} as a method reference. */
    public static net.minecraft.world.level.storage.loot.LootContext.EntityTarget entityTargetValueOf(String name) {
        return (net.minecraft.world.level.storage.loot.LootContext.EntityTarget) enumValueOf(net.minecraft.world.level.storage.loot.LootContext.EntityTarget.class, name);
    }

    /*
     * Chunk-loaded checks of 1.20.1 mods. On a server level vanilla's hasChunk / hasChunkAt / isLoaded are true as soon as a chunk has
     * a full-status ticket, also while it is still being generated or promoted; a mod that checks and then reads the chunk on the
     * server thread then parks that thread until the chunk is done, and a chunk system that moves chunks on only between server ticks
     * (C2ME) never finishes it: the server stood still for good (a world tick that checked the chunks around each player). Mods mean
     * "the chunk is there to read", so on a server level these answer whether the full chunk is ready now (ReadyChunks, any thread).
     */
    public static boolean hasChunk(net.minecraft.world.level.LevelReader level, int cx, int cz) {
        return level instanceof net.minecraft.server.level.ServerLevel sl
                ? org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, cx, cz) : level.hasChunk(cx, cz);
    }

    public static boolean hasChunkAt(net.minecraft.world.level.LevelReader level, int x, int z) {
        return level instanceof net.minecraft.server.level.ServerLevel sl
                ? org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, x >> 4, z >> 4) : level.hasChunkAt(x, z);
    }

    public static boolean hasChunkAt(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos) {
        return level instanceof net.minecraft.server.level.ServerLevel sl
                ? org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, pos.getX() >> 4, pos.getZ() >> 4) : level.hasChunkAt(pos);
    }

    public static boolean isLoaded(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        return level instanceof net.minecraft.server.level.ServerLevel sl
                ? !sl.isOutsideBuildHeight(pos) && org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, pos.getX() >> 4, pos.getZ() >> 4)
                : level.isLoaded(pos);
    }

    public static boolean hasChunk(net.minecraft.world.level.chunk.ChunkSource source, int cx, int cz) {
        return source instanceof net.minecraft.server.level.ServerChunkCache cache && cache.getLevel() instanceof net.minecraft.server.level.ServerLevel sl
                ? org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, cx, cz) : source.hasChunk(cx, cz);
    }

    /**
     * {@code Enum.name()} for 1.20.1 code: constants 1.21.1 renamed report their 1.20.1 name, so name-keyed lookups (Mantle's
     * {@code EnumLoadable} matches {@code name().toLowerCase()} against the JSON, e.g. "addition") and serialized names keep working.
     */
    public static String enumName(Enum<?> value) {
        if (value instanceof net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation op) {
            return switch (op) {
                case ADD_VALUE -> "ADDITION";
                case ADD_MULTIPLIED_BASE -> "MULTIPLY_BASE";
                case ADD_MULTIPLIED_TOTAL -> "MULTIPLY_TOTAL";
            };
        }
        if (value == net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR) return "ARMOR";
        if (value == net.minecraft.world.level.storage.loot.LootContext.EntityTarget.ATTACKER) return "KILLER";
        if (value == net.minecraft.world.level.storage.loot.LootContext.EntityTarget.DIRECT_ATTACKER) return "DIRECT_KILLER";
        if (value == net.minecraft.world.level.storage.loot.LootContext.EntityTarget.ATTACKING_PLAYER) return "KILLER_PLAYER";
        return value.name();
    }

    /** Forge's {@code IEventBus.post} returned true when a listener cancelled the event; NeoForge's returns the event. */
    public static boolean post(IEventBus bus, Event event) {
        bus.post(event);
        return event instanceof ICancellableEvent cancellable && cancellable.isCanceled();
    }

    /** Forge's SKIP_ENTITY ignores an entity collision; a block hit keeps its normal handling and existing cancellation. */
    public static void skipProjectileEntityImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult().getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) event.setCanceled(true);
    }

    /** 1.20.1's {@code ServerPlayer.awardRecipesByKey(ResourceLocation[])} (unlocks recipes by id) takes a list in 1.21.1. */
    public static void awardRecipesByKey(net.minecraft.server.level.ServerPlayer player, net.minecraft.resources.Identifier[] ids) {
        player.awardRecipesByKey(java.util.List.of(ids));
    }

    /** {@code new CompoundIngredient(list) {}} (an anonymous subclass that opened the constructor): NeoForge's final class through its factory. */
    public static net.minecraft.world.item.crafting.Ingredient compoundIngredient(java.util.List<net.minecraft.world.item.crafting.Ingredient> children) {
        return net.neoforged.neoforge.common.crafting.CompoundIngredient.of(children.toArray(new net.minecraft.world.item.crafting.Ingredient[0]));
    }

    /** {@code getChildren()} of a mod's own subclass of the compound ingredient, which {@link #compoundIngredient} builds as a plain ingredient. */
    public static java.util.List<net.minecraft.world.item.crafting.Ingredient> compoundChildren(net.minecraft.world.item.crafting.Ingredient ingredient) {
        return ingredient.getCustomIngredient() instanceof net.neoforged.neoforge.common.crafting.CompoundIngredient compound ? compound.children() : java.util.List.of(ingredient);
    }

    /**
     * Palladium 4.5.x's addon-pack folder is a child of the game directory. Minecraft
     * 1.21.1 requires the repository's symlink validator explicitly; use the same
     * allowed_symlinks.txt policy as the game's own pack discovery.
     */
    public static net.minecraft.server.packs.repository.FolderRepositorySource folderRepositorySource(
            java.nio.file.Path folder,
            net.minecraft.server.packs.PackType packType,
            net.minecraft.server.packs.repository.PackSource packSource) {
        java.nio.file.Path gameDirectory = folder.getParent();
        if (gameDirectory == null) {
            throw new IllegalArgumentException("Palladium addon-pack directory has no game-directory parent: " + folder);
        }
        net.minecraft.world.level.validation.DirectoryValidator validator =
                net.minecraft.world.level.storage.LevelStorageSource.parseValidator(
                        gameDirectory.resolve("allowed_symlinks.txt"));
        return new net.minecraft.server.packs.repository.FolderRepositorySource(
                folder, packType, packSource, validator);
    }

    
    /**
     * Minecraft 1.21.1 uses resource-pack format 34 and data-pack format 48.
     * Keep Palladium's generated pack.mcmeta accurate for the PackType being loaded.
     */
    public static int packFormat(net.minecraft.server.packs.PackType packType) {
        if (packType == null) {
            throw new IllegalArgumentException("Palladium addon-pack type must not be null");
        }
        return packFormat(packType.name());
    }

    /** Palladium extends PackType with ADDON; its pack.mcmeta pack_format follows the resource-pack format. */
    static int packFormat(String packTypeName) {
        return switch (packTypeName) {
            case "CLIENT_RESOURCES", "ADDON" -> 34;
            case "SERVER_DATA" -> 48;
            default -> throw new IllegalArgumentException("Unsupported Palladium addon-pack type: " + packTypeName);
        };
    }

}
