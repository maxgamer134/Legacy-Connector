package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Where the structures of legacy world generators were recorded ({@link LegacyGeneratorStructures}), kept per dimension in saved data, and
 * {@code /locate structure} answering from it. The game's own locate asks each chunk (the structure set is a spacing-1 grid, so it walks up
 * to 100 rings of chunks, loading every one to the structure-start status); in a mod's own dimension no chunk has a start of them, so the index alone
 * answers and the walk is left out; with the index the nearest recorded structure is found at once,
 * at any distance, without loading chunks. What only old code builds and has not built yet is answered at once, saying so: no chunk of the
 * world can tell more. Every other structure or tag goes to the game's own
 * command (registered by merging a handler into the existing {@code locate structure <structure>} node, as an addon command would).
 */
public final class LegacyStructureIndex extends SavedData {
    private static final String NAME = "legacyconnector_structures";
    private static final DynamicCommandExceptionType INVALID = new DynamicCommandExceptionType(o -> Component.translatable("commands.locate.structure.invalid", o));
    private static final DynamicCommandExceptionType NOT_FOUND = new DynamicCommandExceptionType(o -> Component.translatableEscape("commands.locate.structure.not_found", o));
    private static boolean registered;

    static final String NOT_BUILT = "commands.locate.legacyconnector.not_built";

    /** Structure id to the block positions (x and z, y 0) of the middle of each recorded build. */
    private final Map<ResourceLocation, Set<Long>> origins = new HashMap<>();

    public static SavedData.Factory<LegacyStructureIndex> factory() {
        return new SavedData.Factory<>(LegacyStructureIndex::new, LegacyStructureIndex::load, null);
    }

    /** The index of each open level: the level's saved data may be asked for by the server thread only, builds are recorded by the generation workers. */
    private static final Map<ServerLevel, LegacyStructureIndex> OPEN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The index of a level, on the server thread. */
    static LegacyStructureIndex of(ServerLevel level) {
        LegacyStructureIndex known = OPEN.get(level);
        if (known != null) return known;
        LegacyStructureIndex read = org.kylebeep.legacyconnector.core.SavedDataFiles.open(level.getDataStorage(), factory(), NAME);
        OPEN.put(level, read);
        return read;
    }

    /** For tests: a level whose index is {@code index}. */
    static void open(ServerLevel level, LegacyStructureIndex index) {
        OPEN.put(level, index);
    }

    private static LegacyStructureIndex load(CompoundTag tag, HolderLookup.Provider registries) {
        LegacyStructureIndex index = new LegacyStructureIndex();
        CompoundTag all = tag.getCompound("structures");
        for (String key : all.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id == null) continue;
            Set<Long> set = new HashSet<>();
            for (long l : all.getLongArray(key)) set.add(l);
            index.origins.computeIfAbsent(LegacyStructureNames.current(id), k -> new HashSet<>()).addAll(set);
        }
        return index;
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        for (var e : origins.entrySet()) all.put(e.getKey().toString(), new LongArrayTag(e.getValue().stream().mapToLong(Long::longValue).toArray()));
        tag.put("structures", all);
        return tag;
    }

    /** A build of {@code structure} was recorded around this block position. */
    static void record(ServerLevel level, ResourceLocation structure, int x, int z) {
        try {
            LegacyStructureIndex index = OPEN.get(level);
            if (index == null) {
                var server = level.getServer();
                if (!server.isSameThread()) {
                    server.execute(() -> record(level, structure, x, z));
                    return;
                }
                index = of(level);
            }
            synchronized (index) {
                if (index.origins.computeIfAbsent(structure, k -> new HashSet<>()).add(BlockPos.asLong(x, 0, z))) index.setDirty();
            }
        } catch (RuntimeException e) {
            // the index is an aid; the recorded start itself is what the game keeps
        }
    }

    synchronized long nearest(ResourceLocation structure, int x, int z) {
        Set<Long> set = origins.get(structure);
        if (set == null || set.isEmpty()) return Long.MIN_VALUE;
        long best = Long.MIN_VALUE;
        double bestDist = Double.MAX_VALUE;
        for (long l : set) {
            double dx = BlockPos.getX(l) - x, dz = BlockPos.getZ(l) - z;
            double d = dx * dx + dz * dz;
            if (d < bestDist) {
                bestDist = d;
                best = l;
            }
        }
        return best;
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) of(level);
        });
        // after the game registered its own locate command
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (RegisterCommandsEvent e) -> wrap(e.getDispatcher()));
    }

    static void wrap(CommandDispatcher<CommandSourceStack> dispatcher) {
        var locate = dispatcher.getRoot().getChild("locate");
        var structure = locate == null ? null : locate.getChild("structure");
        var argument = structure == null ? null : structure.getChild("structure");
        if (argument == null || argument.getCommand() == null) return;
        Command<CommandSourceStack> original = argument.getCommand();
        dispatcher.register(Commands.literal("locate").then(Commands.literal("structure")
                .then(Commands.argument("structure", ResourceOrTagKeyArgument.resourceOrTagKey(Registries.STRUCTURE)).executes(ctx -> run(ctx, original)))));
    }

    /** Whether this index knows all there are of a structure: what old generators build, and in a mod's own dimension also what the game starts elsewhere. */
    static boolean allRecorded(Structure structure, boolean modDimension) {
        return structure instanceof LegacyGeneratorStructure || modDimension && structure instanceof LegacyStructure;
    }

    /** The structures asked for when this index can answer for all of them: one id, or a tag of recorded structures only. */
    private static Set<ResourceLocation> asked(CommandSourceStack source, ResourceOrTagKeyArgument.Result<Structure> arg, boolean modDimension) {
        var key = arg.unwrap();
        if (key.left().isPresent()) return Set.of(LegacyStructureNames.current(key.left().get().location()));
        var tag = source.registryAccess().registryOrThrow(Registries.STRUCTURE).getTag(key.right().orElseThrow());
        Set<ResourceLocation> ids = new HashSet<>();
        if (tag.isPresent()) {
            for (var holder : tag.get()) {
                if (!allRecorded(holder.value(), modDimension)) return Set.of();
                holder.unwrapKey().ifPresent(k -> ids.add(k.location()));
            }
        }
        return ids;
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Command<CommandSourceStack> original) throws CommandSyntaxException {
        var arg = ResourceOrTagKeyArgument.getResourceOrTagKey(ctx, "structure", Registries.STRUCTURE, INVALID);
        CommandSourceStack source = ctx.getSource();
        BlockPos here = BlockPos.containing(source.getPosition());
        LegacyStructureIndex index = of(source.getLevel());
        long found = Long.MIN_VALUE;
        double nearest = Double.MAX_VALUE;
        ResourceLocation which = null;
        boolean modDimension = LegacyStructureRegistry.runsOldGenerator(source.getLevel());
        Set<ResourceLocation> asked = asked(source, arg, modDimension);
        for (ResourceLocation id : asked) {
            long at = index.nearest(id, here.getX(), here.getZ());
            if (at == Long.MIN_VALUE) continue;
            double dx = BlockPos.getX(at) - (double) here.getX(), dz = BlockPos.getZ(at) - (double) here.getZ();
            if (dx * dx + dz * dz >= nearest) continue;
            nearest = dx * dx + dz * dz;
            found = at;
            which = id;
        }
        if (which != null) {
            int x = BlockPos.getX(found), z = BlockPos.getZ(found);
            int distance = Mth.floor(Mth.sqrt((float) nearest));
            String name = arg.unwrap().left().isPresent() ? arg.asPrintable() : arg.asPrintable() + " (" + which + ")";
            Component coords = ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", x, "~", z)).withStyle(s -> s
                    .withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + x + " ~ " + z))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.coordinates.tooltip"))));
            source.sendSuccess(() -> Component.translatable("commands.locate.structure.success", name, coords, distance), false);
            return distance;
        }
        var unbuilt = unbuilt(source.registryAccess().registryOrThrow(Registries.STRUCTURE), asked, arg.asPrintable(), modDimension);
        if (unbuilt != null) throw unbuilt;
        return original.run(ctx);
    }

    /**
     * The answer when the index knows all there are of what was asked and holds none: the game would read forty thousand chunks to say it
     * could not find any. A structure only a mod's code builds says why, since the world may well have it later. Null when the game is to search.
     */
    static CommandSyntaxException unbuilt(net.minecraft.core.Registry<Structure> structures, Set<ResourceLocation> asked, String name, boolean modDimension) {
        if (asked.isEmpty()) return null;
        boolean generators = true;
        for (ResourceLocation id : asked) {
            Structure structure = structures.get(id);
            if (!allRecorded(structure, modDimension)) return null;
            generators &= structure instanceof LegacyGeneratorStructure;
        }
        if (!generators) return NOT_FOUND.create(name);
        return new SimpleCommandExceptionType(Component.translatableWithFallback(NOT_BUILT,
                "No %s has been built in this world yet. A mod's own code places it, so it can only be found once it has been built.", name)).create();
    }
}
