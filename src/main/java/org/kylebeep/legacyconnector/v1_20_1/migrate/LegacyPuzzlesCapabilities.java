package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * PuzzlesLib 8 (1.20.1) {@code capability.v2}, gone from its 1.21.1 build: a mod's player capability becomes a NeoForge data attachment of the player
 * (saved with it through the component's own {@code write}/{@code read}), and the copy strategy runs on {@code PlayerEvent.Clone} as PuzzlesLib's Forge
 * build ran it. The loader renames the v2 classes to the nested types here ({@code lib-classes.tsv}).
 */
public final class LegacyPuzzlesCapabilities {
    private LegacyPuzzlesCapabilities() {}

    private static final Map<String, DeferredRegister<AttachmentType<?>>> REGISTERS = new ConcurrentHashMap<>();
    private static final Map<Identifier, PlayerKey<?>> KEYS = new ConcurrentHashMap<>();
    private static final List<PlayerKey<?>> PLAYER_KEYS = new CopyOnWriteArrayList<>();
    private static final Identifier SYNC_ID = Identifier.fromNamespaceAndPath("legacyconnector", "puzzleslib/capability_sync");
    private static boolean hooked;

    /** {@code capability.v2.data.CapabilityComponent}: the data a capability holds, saved as a compound tag. */
    public interface CapabilityComponent {
        default void write(CompoundTag tag) {}

        default void read(CompoundTag tag) {}

        default CompoundTag toCompoundTag() {
            CompoundTag tag = new CompoundTag();
            write(tag);
            return tag;
        }
    }

    /** {@code capability.v2.data.CapabilityKey}. */
    public interface CapabilityKey<C extends CapabilityComponent> {
        Identifier getId();

        Class<C> getComponentClass();

        /** The component of that holder, or null when the holder has none. */
        <V> C get(V holder);

        <V> Optional<C> maybeGet(V holder);

        default <V> C orThrow(V holder) {
            return maybeGet(holder).orElseThrow(() -> new IllegalStateException("No capability " + getId() + " on " + holder));
        }

        default <V> boolean isProvidedBy(V holder) {
            return maybeGet(holder).isPresent();
        }
    }

    /** {@code capability.v2.data.PlayerCapabilityKey}. */
    public interface PlayerCapabilityKey<C extends CapabilityComponent> extends CapabilityKey<C> {
        /** Sends the player's own component to that player's client. */
        void syncToRemote(ServerPlayer player);
    }

    /** {@code capability.v2.data.PlayerRespawnCopyStrategy}: whether a respawned player keeps the component of the old player entity. */
    public enum PlayerRespawnCopyStrategy {
        ALWAYS {
            @Override
            public void copy(CapabilityComponent from, CapabilityComponent to, boolean returningFromEnd, boolean keepInventory) {
                actuallyCopy(from, to);
            }
        },
        KEEP_INVENTORY {
            @Override
            public void copy(CapabilityComponent from, CapabilityComponent to, boolean returningFromEnd, boolean keepInventory) {
                if (returningFromEnd || keepInventory) actuallyCopy(from, to);
            }
        },
        RETURNING_FROM_END {
            @Override
            public void copy(CapabilityComponent from, CapabilityComponent to, boolean returningFromEnd, boolean keepInventory) {
                if (returningFromEnd) actuallyCopy(from, to);
            }
        },
        NEVER {
            @Override
            public void copy(CapabilityComponent from, CapabilityComponent to, boolean returningFromEnd, boolean keepInventory) {}
        };

        public abstract void copy(CapabilityComponent from, CapabilityComponent to, boolean returningFromEnd, boolean keepInventory);

        static void actuallyCopy(CapabilityComponent from, CapabilityComponent to) {
            to.read(from.toCompoundTag());
        }
    }

    /** {@code capability.v2.CapabilityController}: one per mod. */
    public interface CapabilityController {
        static CapabilityController from(String modId) {
            return new Controller(modId);
        }

        <C extends CapabilityComponent> PlayerCapabilityKey<C> registerPlayerCapability(String id, Class<C> componentClass, Function<Player, C> factory,
                PlayerRespawnCopyStrategy respawnStrategy);
    }

    /** {@code capability.v2.ForgeCapabilityHelper}: Forge needed a capability token per key; data attachments need none. */
    public static final class ForgeCapabilityHelper {
        private ForgeCapabilityHelper() {}

        public static void setCapabilityToken(CapabilityKey<?> key, legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken<?> token) {}
    }

    record Controller(String modId) implements CapabilityController {
        @Override
        public <C extends CapabilityComponent> PlayerCapabilityKey<C> registerPlayerCapability(String id, Class<C> componentClass, Function<Player, C> factory,
                PlayerRespawnCopyStrategy respawnStrategy) {
            Identifier key = Identifier.fromNamespaceAndPath(modId, id);
            DeferredRegister<AttachmentType<?>> register = REGISTERS.computeIfAbsent(modId, m -> {
                DeferredRegister<AttachmentType<?>> created = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, m);
                IEventBus bus = PuzzlesLibCompat.modBus(m);
                if (bus == null) throw new IllegalStateException("No event bus for mod " + m + " to register capability " + key + " on");
                created.register(bus);
                return created;
            });
            DeferredHolder<AttachmentType<?>, AttachmentType<C>> type = register.register(id, () -> AttachmentType.builder(holder -> create(factory, holder))
                    .serialize(new IAttachmentSerializer<CompoundTag, C>() {
                        @Override
                        public C read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
                            C component = create(factory, holder);
                            component.read(tag);
                            return component;
                        }

                        @Override
                        public CompoundTag write(C component, HolderLookup.Provider registries) {
                            return component.toCompoundTag();
                        }
                    }).build());
            PlayerKey<C> playerKey = new PlayerKey<>(key, componentClass, type, respawnStrategy == null ? PlayerRespawnCopyStrategy.NEVER : respawnStrategy);
            KEYS.put(key, playerKey);
            PLAYER_KEYS.add(playerKey);
            hook();
            return playerKey;
        }
    }

    private static <C> C create(Function<Player, C> factory, IAttachmentHolder holder) {
        if (!(holder instanceof Player player)) throw new IllegalStateException("A player capability was asked of " + holder);
        return factory.apply(player);
    }

    record PlayerKey<C extends CapabilityComponent>(Identifier id, Class<C> componentClass, DeferredHolder<AttachmentType<?>, AttachmentType<C>> type,
            PlayerRespawnCopyStrategy strategy) implements PlayerCapabilityKey<C> {
        @Override
        public Identifier getId() {
            return id;
        }

        @Override
        public Class<C> getComponentClass() {
            return componentClass;
        }

        @Override
        public <V> C get(V holder) {
            return holder instanceof Player player ? player.getData(type.get()) : null;
        }

        @Override
        public <V> Optional<C> maybeGet(V holder) {
            return Optional.ofNullable(get(holder));
        }

        @Override
        public void syncToRemote(ServerPlayer player) {
            LegacyLibChannel.sendTo(player, LegacyLibChannel.wrap(SYNC_ID, new Sync(player.getId(), id, get(player).toCompoundTag())));
        }
    }

    /** A component sent to a client: the entity, the capability and its data. */
    record Sync(int entityId, Identifier key, CompoundTag tag) {}

    private static synchronized void hook() {
        if (hooked) return;
        hooked = true;
        NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, LegacyPuzzlesCapabilities::onClone);
        LegacyLibChannel.register(SYNC_ID, Sync.class, (message, buf) -> {
            Sync sync = (Sync) message;
            buf.writeVarInt(sync.entityId());
            buf.writeIdentifier(sync.key());
            buf.writeNbt(sync.tag());
        }, LegacyPuzzlesCapabilities::readSync, LegacyPuzzlesCapabilities::onSync, null);
    }

    private static Object readSync(FriendlyByteBuf buf) {
        int entity = buf.readVarInt();
        Identifier key = buf.readIdentifier();
        CompoundTag tag = buf.readNbt();
        return new Sync(entity, key, tag == null ? new CompoundTag() : tag);
    }

    private static void onSync(Player clientPlayer, Object message) {
        Sync sync = (Sync) message;
        PlayerKey<?> key = KEYS.get(sync.key());
        if (key == null || clientPlayer == null) return;
        Entity entity = clientPlayer.level().getEntity(sync.entityId());
        CapabilityComponent component = key.get(entity);
        if (component != null) component.read(sync.tag());
    }

    /**
     * The new player entity of a respawn or a return from the End gets a fresh component, and the strategy decides whether the old one's data is copied
     * into it. NeoForge itself copies every attachment on a return from the End; the fresh component undoes that for a strategy that does not copy then.
     */
    static void onClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player player = event.getEntity();
        boolean returningFromEnd = !event.isWasDeath();
        boolean keepInventory = org.kylebeep.legacyconnector.core.OldRules.of(player.level()).get(GameRules.KEEP_INVENTORY);
        for (PlayerKey<?> key : PLAYER_KEYS) copy(key, original, player, returningFromEnd, keepInventory);
    }

    private static <C extends CapabilityComponent> void copy(PlayerKey<C> key, Player original, Player player, boolean returningFromEnd, boolean keepInventory) {
        AttachmentType<C> type = key.type().get();
        player.removeData(type);
        if (!original.hasData(type)) return;
        key.strategy().copy(original.getData(type), player.getData(type), returningFromEnd, keepInventory);
    }
}
