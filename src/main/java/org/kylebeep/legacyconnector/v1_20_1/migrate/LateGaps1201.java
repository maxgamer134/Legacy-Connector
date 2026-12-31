package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.pools.LegacySinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.SetStewEffectFunction;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

/** Members of 1.16.5 to 1.20.1 that 1.21.1 has in another form; rows in the mc-calls tables. */
public final class LateGaps1201 {
    private LateGaps1201() {
    }

    /** {@code Cat.getVariant()}: 1.21.1 answers the variant's holder. */
    public static CatVariant catVariant(Cat cat) {
        return cat.getVariant().value();
    }

    /** {@code StructurePoolElement.legacy(id, processors)} of 1.17.1 and older: the list is given as a holder now. */
    public static Function<?, LegacySinglePoolElement> legacyElement(String id, StructureProcessorList processors) {
        return StructurePoolElement.legacy(id, Holder.direct(processors));
    }

    /** {@code SinglePoolElement.single(id, processors)} of 1.17.1 and older. */
    public static Function<?, SinglePoolElement> singleElement(String id, StructureProcessorList processors) {
        return StructurePoolElement.single(id, Holder.direct(processors));
    }

    /**
     * {@code VillagerType.registerBiomeType(biome, type)} (Forge 1.20.1): the biome's villagers are of that type. NeoForge's {@code byBiome} asks its data
     * map first and then the vanilla map, so the vanilla map is still where an unlisted biome is looked up.
     */
    @SuppressWarnings("unchecked")
    public static void registerBiomeType(ResourceKey<?> biome, VillagerType type) {
        try {
            var field = VillagerType.class.getDeclaredField("BY_BIOME");
            field.setAccessible(true);
            ((Map<Object, VillagerType>) field.get(null)).put(biome, type);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("VillagerType.BY_BIOME is not reachable", e);
        }
    }

    /** {@code new ClientboundAddPlayerPacket(player)}: since 1.20.2 a player is added with the entity packet. */
    public static ClientboundAddEntityPacket addPlayer(Player player) {
        return new ClientboundAddEntityPacket(player, 0, player.blockPosition());
    }

    /**
     * {@code new ClientboundResourcePackPacket(url, hash, required, prompt)}: 1.20.1 had one server pack, which the next one replaced, so every pack
     * sent this way has the same id.
     */
    public static ClientboundResourcePackPushPacket resourcePack(String url, String hash, boolean required, Component prompt) {
        UUID one = UUID.nameUUIDFromBytes("legacyconnector:server-resource-pack".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new ClientboundResourcePackPushPacket(one, url, hash, required, Optional.ofNullable(prompt));
    }

    /** 1.17's {@code Features$States.AIR}. */
    public static BlockState air() {
        return Blocks.AIR.defaultBlockState();
    }

    public static BlockState calcite() {
        return Blocks.CALCITE.defaultBlockState();
    }

    public static BlockState smoothBasalt() {
        return Blocks.SMOOTH_BASALT.defaultBlockState();
    }

    /** 1.19.2's {@code BlockTags.NON_FLAMMABLE_WOOD} (the layer's data holds 1.19.2's entries). */
    public static TagKey<Block> nonFlammableWood() {
        return TagKey.create(Registries.BLOCK, ResourceLocation.withDefaultNamespace("non_flammable_wood"));
    }

    /** {@code JukeboxBlockEntity.recordIsPlaying(state, jukebox)}. */
    public static boolean recordIsPlaying(BlockState state, JukeboxBlockEntity jukebox) {
        return state.getValue(JukeboxBlock.HAS_RECORD) && jukebox.getSongPlayer().isPlaying();
    }

    /** The 1.19.2 field {@code JukeboxBlockEntity.isPlaying}. */
    public static boolean isPlaying(JukeboxBlockEntity jukebox) {
        return jukebox.getSongPlayer().isPlaying();
    }

    /** A write of that field: false stops the song. True follows a {@code playRecord()} call, which already started it. */
    public static void setPlaying(JukeboxBlockEntity jukebox, boolean playing) {
        if (!playing && jukebox.getLevel() != null) jukebox.getSongPlayer().stop(jukebox.getLevel(), jukebox.getBlockState());
    }

    /** {@code CombatTracker.isTakingDamage()}. */
    public static boolean isTakingDamage(CombatTracker tracker) {
        tracker.recheckStatus();
        try {
            var field = CombatTracker.class.getDeclaredField("takingDamage");
            field.setAccessible(true);
            return field.getBoolean(tracker);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("CombatTracker.takingDamage is not reachable", e);
        }
    }

    /** {@code CompassItem.getLodestonePosition(tag)}: the two keys of 1.20.1, which the layer's stack tag has for a lodestone compass. */
    public static GlobalPos lodestonePosition(CompoundTag tag) {
        if (!tag.contains("LodestonePos") || !tag.contains("LodestoneDimension")) return null;
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("LodestoneDimension"));
        if (dimension == null) return null;
        CompoundTag pos = tag.getCompound("LodestonePos");
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), new BlockPos(pos.getInt("X"), pos.getInt("Y"), pos.getInt("Z")));
    }

    /** {@code MobEffect.setFactorDataFactory(factory)}: every instance gets its data; the padding is also the length of 1.21.1's fade in and out. */
    public static MobEffect setFactorDataFactory(MobEffect effect, Supplier<?> factory) {
        FactorData1201.factory(effect, factory);
        return factory.get() instanceof LegacyFactorData data ? effect.setBlendDuration(data.paddingDuration) : effect;
    }

    /** {@code EnchantRandomlyFunction.Builder.withEnchantment(enchantment)}. */
    public static EnchantRandomlyFunction.Builder withEnchantment(EnchantRandomlyFunction.Builder builder, LegacyEnchantment enchantment) {
        return builder.withEnchantment(HolderCompat.holder(enchantment));
    }

    /** {@code SetStewEffectFunction.Builder.withEffect(effect, duration)}. */
    public static SetStewEffectFunction.Builder withStewEffect(SetStewEffectFunction.Builder builder, MobEffect effect, NumberProvider duration) {
        return builder.withEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect), duration);
    }

    /** 1.20.1's {@code PositionSourceType.toNetwork(source, buf)}: the source with its type, as 1.21.1's stream codec writes it. */
    public static void positionSourceToNetwork(PositionSource source, FriendlyByteBuf buf) {
        PositionSource.STREAM_CODEC.encode(ExplosionCompat.registryBuf(buf), source);
    }

    /** 1.20.1's {@code PositionSourceType.fromNetwork(buf)}. */
    public static PositionSource positionSourceFromNetwork(FriendlyByteBuf buf) {
        return PositionSource.STREAM_CODEC.decode(ExplosionCompat.registryBuf(buf));
    }

    /** 1.21.1's {@code PositionSourceType.codec()} of a mod's own type. */
    public static com.mojang.serialization.MapCodec<?> positionSourceMapCodec(Object type) {
        return EntityCompat.toMapCodec(((LegacyPositionSourceType) type).codec());
    }

    /** 1.21.1's {@code PositionSourceType.streamCodec()} of a mod's own type: its 1.20.1 reader and writer. */
    public static net.minecraft.network.codec.StreamCodec<FriendlyByteBuf, PositionSource> positionSourceStreamCodec(Object type) {
        LegacyPositionSourceType old = (LegacyPositionSourceType) type;
        return net.minecraft.network.codec.StreamCodec.of(old::write, old::read);
    }

    /** {@code GameTestHelper.makeMockSurvivalPlayer()}. */
    public static Player mockSurvivalPlayer(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.SURVIVAL);
    }
}
