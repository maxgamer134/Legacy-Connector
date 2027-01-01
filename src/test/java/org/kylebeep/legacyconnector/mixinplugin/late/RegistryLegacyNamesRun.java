package org.kylebeep.legacyconnector.mixinplugin.late;

import com.google.common.collect.ImmutableSet;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemStackCodec;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/** {@link RegistryLegacyNamesMixinTest}'s process, whose {@code Registry} has the mixin. */
public final class RegistryLegacyNamesRun {
    private RegistryLegacyNamesRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        try (PrintStream out = new PrintStream(new FileOutputStream(args[0]), true)) {
            out.println("hosted: " + Forge1201Runtime.needed());
            out.println("chunk of registered blocks: " + chunk(Blocks.AIR));
            var blocks = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
            blocks.unfreeze();
            if (blocks.unregisteredIntrusiveHolders == null) blocks.unregisteredIntrusiveHolders = new java.util.IdentityHashMap<>();
            Block never = new Block(BlockBehaviour.Properties.of());
            blocks.unregisteredIntrusiveHolders = null; // closed again, without it
            blocks.frozen = true;
            out.println("chunk with one never registered: " + chunk(never));

            var trade = new VillagerProfession("example", p -> false, p -> false, ImmutableSet.of(), ImmutableSet.of(), null);
            out.println("villager of such a profession: " + VillagerData.CODEC.encodeStart(NbtOps.INSTANCE, new VillagerData(VillagerType.DESERT, trade, 3))
                    .resultOrPartial(e -> {}).map(Tag::toString).orElse("not saved"));

            var kind = new MemoryModuleType<Integer>(Optional.of(Codec.INT));
            Brain<Villager> brain = Brain.<Villager>provider(List.of(MemoryModuleType.UNIVERSAL_ANGER, kind), List.of()).makeBrain(new Dynamic<Tag>(NbtOps.INSTANCE, new CompoundTag()));
            brain.setMemory(MemoryModuleType.UNIVERSAL_ANGER, true);
            brain.setMemory(kind, 7);
            out.println("memories, one of such a kind: " + brain.serializeStart(NbtOps.INSTANCE).resultOrPartial(e -> {})
                    .map(t -> String.join(" ", new java.util.TreeSet<>(((CompoundTag) t).getCompound("memories").getAllKeys()))).orElse("not saved"));
            items(out);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(3);
        }
        System.exit(0);
    }

    /** What {@code ChunkSerializer.write} makes of a chunk with dirt and beside it that block, read again. */
    private static String chunk(Block beside) throws Exception {
        var level = BlocksLevel.of(java.util.Map.of()).withServer().withWorldData().dark(null);
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        Registry.register(biomes, Biomes.PLAINS, VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value());
        var all = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        all.add(biomes.freeze());
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
        Allocated.set(level.getChunkSource().getLightEngine(), LevelLightEngine.class, "levelHeightAccessor", level);
        var packs = Class.forName("net.minecraft.server.MinecraftServer$ReloadableResources").getDeclaredConstructor(CloseableResourceManager.class, ReloadableServerResources.class);
        packs.setAccessible(true);
        Allocated.set(level.getServer(), MinecraftServer.class, "resources", packs.newInstance(null, null));
        var structures = new MappedRegistry<Structure>(Registries.STRUCTURE, Lifecycle.stable());
        Allocated.set(level.getServer(), MinecraftServer.class, "registries", RegistryLayer.createRegistryAccess().replaceFrom(RegistryLayer.WORLDGEN,
                new RegistryAccess.ImmutableRegistryAccess(List.of(structures.freeze())).freeze()));

        var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, level, biomes, null);
        chunk.getSection(0).setBlockState(0, 0, 0, Blocks.DIRT.defaultBlockState(), false);
        chunk.getSection(0).setBlockState(1, 0, 0, beside.defaultBlockState(), false);
        CompoundTag saved;
        try {
            saved = ChunkSerializer.write(level, chunk);
        } catch (IllegalStateException e) { // the game notes it and goes on without the chunk
            e.printStackTrace();
            return "not saved";
        }
        var read = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState())
                .parse(NbtOps.INSTANCE, saved.getList("sections", Tag.TAG_COMPOUND).getCompound(0).getCompound("block_states")).getOrThrow();
        return BuiltInRegistries.BLOCK.getKey(read.get(0, 0, 0).getBlock()) + " beside " + BuiltInRegistries.BLOCK.getKey(read.get(1, 0, 0).getBlock());
    }

    private interface Saver {
        CompoundTag save();
    }

    private static String saved(Saver saver) {
        try {
            return saver.save().toString();
        } catch (RuntimeException e) {
            e.printStackTrace();
            return "not saved";
        }
    }

    /** The game's and NeoForge's containers write by the game's own item codec, a 1.20.1 mod's by {@code ItemStackNbt.save}. */
    private static String containers(Item never) {
        var slots = NonNullList.withSize(2, ItemStack.EMPTY);
        slots.set(0, new ItemStack(net.minecraft.world.item.Items.APPLE, 5));
        slots.set(1, new ItemStack(never));
        var provider = MigrateContext.provider();
        var read = NonNullList.withSize(2, ItemStack.EMPTY);
        MiscCompat.loadAllItems(MiscCompat.saveAllItems(new CompoundTag(), slots), read);
        return saved(() -> ContainerHelper.saveAllItems(new CompoundTag(), slots, provider)) + ", a handler: " + saved(() -> new ItemStackHandler(slots).serializeNBT(provider))
                + ", a 1.20.1 mod's own: " + name(read.get(0)) + " beside " + name(read.get(1));
    }

    private static void items(PrintStream out) throws Exception {
        OpenItemRegistry open = OpenItemRegistry.open();
        Item never = new Item(new Item.Properties());
        open.restore();
        out.println("chest with one such item: " + containers(never));
        Codec<ItemStack> codec = LegacyItemStackCodec.legacyCodec();
        ItemStack tagged = new ItemStack(never, 2), component = new ItemStack(never, 2);
        ItemStackNbt.getOrCreateTag(tagged).putInt("own", 7);
        component.set(DataComponents.MAX_STACK_SIZE, 16);
        out.println("item never registered: " + write(codec, new ItemStack(never)) + ", with a tag " + write(codec, tagged) + ", with a component " + write(codec, component));

        // a mod that looks at the answer keeps what it had
        CompoundTag data = TagParser.parseTag("{Stack:{id:\"minecraft:apple\",Count:5}}");
        try {
            result(codec, tagged).ifSuccess(t -> data.put("Stack", t));
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
        out.println("what the mod had saved: " + name(codec.parse(NbtOps.INSTANCE, data.get("Stack")).getOrThrow()));

        out.println("registered: " + write(codec, new ItemStack(net.minecraft.world.item.Items.APPLE, 5)));
        BuiltInRegistries.ITEM.addAlias(ResourceLocation.withDefaultNamespace("grass"), ResourceLocation.withDefaultNamespace("short_grass"));
        ItemStack renamed = codec.parse(NbtOps.INSTANCE, TagParser.parseTag("{id:\"minecraft:grass\",Count:3}")).getOrThrow();
        out.println("renamed: " + name(renamed) + " written " + ((CompoundTag) result(codec, renamed).getOrThrow()).getString("id"));
        out.println("empty: " + write(codec, ItemStack.EMPTY));
        Tag list = TagParser.parseTag("{L:[{id:\"minecraft:apple\",Count:1},{id:\"nomod:gone\",Count:4},{id:\"minecraft:stick\",Count:2}]}").get("L");
        out.println("list with an unknown item: " + codec.listOf().parse(NbtOps.INSTANCE, list).result()
                .map(l -> l.stream().map(RegistryLegacyNamesRun::name).collect(Collectors.joining(", "))).orElse("error"));
    }

    /** What the codec answers; one that throws gives no answer to keep the old data by. */
    private static DataResult<Tag> result(Codec<ItemStack> codec, ItemStack stack) {
        return codec.encodeStart(NbtOps.INSTANCE, stack);
    }

    private static String write(Codec<ItemStack> codec, ItemStack stack) {
        try {
            return result(codec, stack).result().map(Tag::toString).orElse("error");
        } catch (RuntimeException e) {
            return "thrown " + e.getClass().getSimpleName();
        }
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "none" : stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
