package org.kylebeep.legacyconnector.core;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Self test ({@code -Dlegacyconnector.entitySelfTest=true}) for SILENT failures: things that crash nothing, log no error and that link
 * or translation checks cannot see, but that make the game quietly wrong (the class of bugs behind Sinytra Connector's "a mod bypassed
 * attribute registration, SWIM_SPEED stayed 0 and nobody could swim" report). Runs once at server start, is read-only, and prints
 * {@code SILENT FAILURE CHECKS: N passed, M failed} plus one line per failure (logged at ERROR). Not covered: music/sound playback
 * (client only), proxy login (Velocity modern forwarding), client rendering; see docs/wiki/Development.md.
 */
public final class SilentFailureChecks {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SilentFailures");
    private static final int MAX_NAMES = 12;

    private final List<String> failures = new ArrayList<>();
    private int passed;

    private SilentFailureChecks() {}

    public static void register() {
        if (!Flags.ENTITY_SELF_TEST.on()) return;
        org.kylebeep.legacyconnector.core.degraded.LedgerSummary.register();
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            try {
                new SilentFailureChecks().runAll();
            } catch (RuntimeException | LinkageError ex) {
                LOG.error("SILENT FAILURE CHECKS: the checks themselves threw", ex);
            }
        });
    }

    private void runAll() {
        check("attributes: legacy living-entity hosts", this::hostAttributes);
        check("attributes: player", () -> attributesOf(EntityType.PLAYER, "minecraft:player", false));
        check("network: no login/configuration-phase payload registrations", this::networkPhases);
        check("network: LegacyPayload encoding is idempotent", this::payloadIdempotent);
        check("registry: entity host ids match their registry keys", this::hostRegistryKeys);
        check("registry: non-vanilla blocks, items, sounds resolve", this::registrySanity);
        check("1.7.10 forge hooks: onLivingAttack is true only when an attack was cancelled", this::livingAttackHook);
        check("1.7.10 entity tracker: an entity removed this tick can still be looked up", this::trackerRemovedEntity);
        check("oredict: an ore name registered for (id, damage) tags only that subtype", this::oreTagsPerSubtype);
        check("1.20.1 commands: a translated result consumer gets the parsed context of the command that ran", this::commandResultContext);
        check("1.20.1 packs: a translated write of Pack.required replaces the pack's selection record", this::packSelectionWrite);
        check("1.20.1 registries: a translated read of MappedRegistry.toId sees the registry's ids", this::registryToId);
        LOG.info("SILENT FAILURE CHECKS: {} passed, {} failed", passed, failures.size());
        for (String f : failures) LOG.error("SILENT FAILURE CHECK FAILED: {}", f);
        if (Flags.SELF_TEST_FAIL_FAST.on() && !failures.isEmpty()) {
            LOG.error("SILENT FAILURE CHECKS: legacyconnector.selfTestFailFast is set, halting the server");
            Runtime.getRuntime().halt(3);
        }
    }

    /**
     * 1.2.5 to 1.7.10 mods register ore names per (item id, damage) (RedPower: ruby, copper ingot, tin ingot... are metas of one id). The flattened subtype item of each
     * registration must carry that name's tag, no other subtype may land in it, and two damages of one legacy item must not resolve to one modern item.
     */
    /** The deepslate twin of an ore item is deliberately in the ore's tags (it is the same ore): not an unregistered extra. */
    private static void addTwin(java.util.Set<net.minecraft.world.item.Item> expected, net.minecraft.world.item.Item base) {
        var twin = org.kylebeep.legacyconnector.v1_7_10.bridge.TwinOreItems1710.twinItem(base);
        if (twin != null) expected.add(twin);
    }

    /** Tags whose legacy items are added by what their blocks are (saplings, leaves, logs), not only by registrations (RecipeBridge.generateTags): extras are expected there. */
    private static final java.util.Set<String> AUTO_TAGGED = java.util.Set.of("treeSapling", "treeLeaves", "logWood");

    private List<String> oreTagsPerSubtype() {
        List<String> out = new ArrayList<>();
        // by the modern item and the old one: blocks of two mods may both be one vanilla block (granite)
        Map<Map.Entry<net.minecraft.world.item.Item, Object>, Map<Integer, String>> byModern = new LinkedHashMap<>();
        for (var e : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$registrations().entrySet()) {
            String name = e.getKey();
            var key = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagFor(name));
            java.util.Set<net.minecraft.world.item.Item> inTag = new java.util.HashSet<>();
            BuiltInRegistries.ITEM.getTag(key).ifPresent(set -> set.forEach(h -> inTag.add(h.value())));
            java.util.Set<net.minecraft.world.item.Item> expected = new java.util.HashSet<>();
            for (legacyconnector.v1_7_10.net.minecraft.item.ItemStack s : e.getValue()) {
                if (s == null || s.getItem() == null) continue;
                int damage = s.getItemDamage();
                if (damage == legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                    expected.addAll(s.getItem().mcc$variants.values());
                    for (var v : s.getItem().mcc$variants.values()) addTwin(expected, v);
                    continue;
                }
                net.minecraft.world.item.ItemStack modern = s.mcc$modern();
                if (modern.isEmpty()) continue;
                expected.add(modern.getItem());
                addTwin(expected, modern.getItem());
                if (modern.get(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta()) == null && s.getItem().mcc$variants.size() > 1) {
                    byModern.computeIfAbsent(Map.entry(modern.getItem(), s.getItem()), k -> new LinkedHashMap<>()).putIfAbsent(damage, name);
                    if (!inTag.contains(modern.getItem())) out.add(name + " lacks its own subtype " + BuiltInRegistries.ITEM.getKey(modern.getItem()) + " (damage " + damage + ")");
                }
            }
            // logWood also lists every legacy block that says it is wood (isWood), registered or not (RecipeBridge.generateTags)
            if (name.equals("logWood")) {
                for (String id : org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.woodLogItems()) {
                    var rl = net.minecraft.resources.ResourceLocation.tryParse(id);
                    if (rl != null) BuiltInRegistries.ITEM.getOptional(rl).ifPresent(expected::add);
                }
            }
            // only items of the mods whose legacy registration is checked: modern mods and 1.20.1 in-place mods legitimately share the same tags
            java.util.Set<String> checkedNamespaces = new java.util.HashSet<>();
            for (net.minecraft.world.item.Item item : expected) checkedNamespaces.add(BuiltInRegistries.ITEM.getKey(item).getNamespace());
            for (net.minecraft.world.item.Item item : inTag) {
                String ns = BuiltInRegistries.ITEM.getKey(item).getNamespace();
                if (!expected.contains(item) && !ns.equals("minecraft") && checkedNamespaces.contains(ns) && !AUTO_TAGGED.contains(name)) out.add("tag of " + name + " holds " + BuiltInRegistries.ITEM.getKey(item) + " that no registration names");
            }
        }
        for (var m : byModern.entrySet()) {
            if (m.getValue().size() > 1) out.add(BuiltInRegistries.ITEM.getKey(m.getKey().getKey()) + " stands for several damages " + m.getValue());
        }
        return out;
    }

    /** The command the result consumer check runs: read-only, with an argument node, so a parsed context has nodes and input. */
    static final String CONTEXT_PROBE_COMMAND = "time query gametime";

    /**
     * 1.20.1's {@code withCallback(ResultConsumer)} hands the consumer the dispatcher's parsed context through CommandResultContext1201Mixin (an
     * optional injector: a 1.21.1 change to its target makes it skip without an error). Runs a read-only command through the server's own dispatcher
     * with such a consumer: it must be called once, with the context of that command.
     */
    private List<String> commandResultContext() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        java.util.concurrent.atomic.AtomicReference<com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack>> seen =
                new java.util.concurrent.atomic.AtomicReference<>();
        int[] calls = {0};
        net.minecraft.commands.CommandSourceStack source = org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCalls1201.withCallback(
                server.createCommandSourceStack().withSuppressedOutput(), (ctx, success, result) -> {
                    calls[0]++;
                    seen.set(ctx);
                });
        server.getCommands().performPrefixedCommand(source, CONTEXT_PROBE_COMMAND);
        return contextProblems(calls[0], seen.get());
    }

    /**
     * A mod's {@code @Mutable @Accessor} write of 1.20.1's {@code Pack.required} is translated to {@code RemovedCalls1201.setPackRequired}, which replaces
     * the pack's {@code PackSelectionConfig} through the layer's PackSelectionAccess1201 mixin. Flips {@code required} of an available pack through that
     * path, reads the record back, and writes the old value back the same way: a mixin that did not apply throws (ClassCastException) or leaves the
     * record as it was.
     */
    private List<String> packSelectionWrite() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var packs = server.getPackRepository().getAvailablePacks();
        if (packs.isEmpty()) return List.of("no available pack to write to");
        net.minecraft.server.packs.repository.Pack pack = packs.iterator().next();
        net.minecraft.server.packs.PackSelectionConfig before = pack.selectionConfig();
        org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCalls1201.setPackRequired(pack, !before.required());
        net.minecraft.server.packs.PackSelectionConfig written = pack.selectionConfig();
        org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCalls1201.setPackRequired(pack, before.required());
        return packSelectionProblems(before, written, pack.selectionConfig());
    }

    /**
     * A mod's read of 1.20.1's {@code MappedRegistry.toId} is translated to {@code RegistryInternals1201.toId}, a view over
     * the 1.21.1 map through the layer's MappedRegistryToIdAccess1201 mixin. Read-only: the view must give the item registry's own id of an item.
     */
    private List<String> registryToId() {
        var registry = (net.minecraft.core.MappedRegistry<net.minecraft.world.item.Item>) BuiltInRegistries.ITEM;
        var view = org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryInternals1201.toId(registry);
        return toIdProblems(BuiltInRegistries.ITEM.getId(net.minecraft.world.item.Items.STONE), view.getInt(net.minecraft.world.item.Items.STONE),
                BuiltInRegistries.ITEM.size(), view.size());
    }

    /** What is wrong with the view's answer (empty: the registry's id of the probe item and the registry's size). */
    static List<String> toIdProblems(int id, int viewId, int size, int viewSize) {
        List<String> out = new ArrayList<>();
        if (viewId != id) out.add("the view gave id " + viewId + ", the registry " + id);
        if (viewSize != size) out.add("the view holds " + viewSize + " entries, the registry " + size);
        return out;
    }

    /** What is wrong with a flip of {@code required} and its undo (empty: only {@code required} changed, and the undo gave the old record back). */
    static List<String> packSelectionProblems(net.minecraft.server.packs.PackSelectionConfig before, net.minecraft.server.packs.PackSelectionConfig written,
            net.minecraft.server.packs.PackSelectionConfig restored) {
        List<String> out = new ArrayList<>();
        if (written.required() == before.required()) out.add("the write left required at " + before.required() + ": PackSelectionAccess1201 did not apply");
        else if (written.defaultPosition() != before.defaultPosition() || written.fixedPosition() != before.fixedPosition())
            out.add("the write changed more than required: " + before + " became " + written);
        if (!restored.equals(before)) out.add("writing the old value back gave " + restored + ", not " + before);
        return out;
    }

    /** What is wrong with what the consumer got (empty: one call with the parsed context of the probe command). */
    static List<String> contextProblems(int calls, com.mojang.brigadier.context.CommandContext<?> ctx) {
        if (calls != 1) return List.of("the consumer was called " + calls + " times, expected once");
        if (ctx == null || ctx.getNodes().isEmpty() || !CONTEXT_PROBE_COMMAND.equals(ctx.getInput()))
            return List.of("the consumer got no parsed context (input '" + (ctx == null ? null : ctx.getInput()) + "', "
                    + (ctx == null ? 0 : ctx.getNodes().size()) + " nodes): CommandResultContext1201Mixin did not apply");
        return List.of();
    }

    private void check(String name, Supplier<List<String>> body) {
        List<String> problems;
        try {
            problems = body.get();
        } catch (RuntimeException | LinkageError ex) {
            problems = List.of("threw " + ex);
        }
        if (problems.isEmpty()) {
            passed++;
            LOG.info("  ok: {}", name);
        } else {
            failures.add(name + ": " + cap(problems));
        }
    }

    private static String cap(List<String> names) {
        return names.size() <= MAX_NAMES ? String.join("; ", names)
                : String.join("; ", names.subList(0, MAX_NAMES)) + "; ... and " + (names.size() - MAX_NAMES) + " more";
    }

    // ---------------------------------------------------------------- legacy API semantics

    /**
     * 1.7.10 {@code ForgeHooks.onLivingAttack} returns true when the attack was CANCELLED (EntityLivingBase.attackEntityFrom starts with
     * {@code if (ForgeHooks.onLivingAttack(...)) return false}); mods that re-implement that method copy the test. With no handler it must be false.
     */
    private List<String> livingAttackHook() {
        var level = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().overworld();
        var pig = EntityType.PIG.create(level);
        if (pig == null) return List.of("could not create a pig");
        var view = (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(pig);
        boolean cancelled = legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.onLivingAttack(view,
                legacyconnector.v1_7_10.net.minecraft.util.DamageSource.generic, 1.0F);
        return cancelled ? List.of("onLivingAttack reported a cancelled attack with no handler registered") : List.of();
    }

    /** 1.7.10 kept a dead entity (and its tracker entry) until the end of the tick; HBM's bullets send their teleport packet after an explosion killed them. */
    private List<String> trackerRemovedEntity() {
        var level = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().overworld();
        // in the spawn chunks: those stay loaded (0, 0 is not loaded in a world whose spawn is elsewhere, and the entity would never be added)
        var spawn = level.getSharedSpawnPos();
        net.minecraft.world.entity.Entity pig = null;
        // any tracked entity serves; a mod may refuse a type on purpose (mob-replacement mods cancel vanilla animals joining the world)
        for (var type : List.<EntityType<?>>of(EntityType.PIG, EntityType.ARMOR_STAND)) {
            var candidate = type.create(level);
            if (candidate == null) continue;
            candidate.moveTo(spawn.getX() + 0.5, level.getMaxBuildHeight() - 10, spawn.getZ() + 0.5, 0, 0);
            if (level.addFreshEntity(candidate)) {
                pig = candidate;
                break;
            }
        }
        if (pig == null) {
            LOG.info("  skipped: 1.7.10 entity tracker check (the mods refused every test entity joining the world)");
            return List.of();
        }
        try {
            var view = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(pig);
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            var tracker = new legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker(world);
            int id = view.getEntityId();
            if (tracker.trackedEntityIDs.lookup(id) == null) return List.of("a live entity has no tracker entry");
            legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker.mcc$noteRemoved(view, level);
            pig.discard();
            return tracker.trackedEntityIDs.lookup(id) == null ? List.of("an entity removed this tick has no tracker entry") : List.of();
        } finally {
            pig.discard();
        }
    }

    // ---------------------------------------------------------------- attributes

    private List<String> hostAttributes() {
        List<String> out = new ArrayList<>();
        Map<EntityType<?>, String> living = new LinkedHashMap<>();
        Map<EntityType<?>, String> expectLiving = new LinkedHashMap<>();
        for (var i : org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.all()) {
            expectLiving.put(i.type(), i.id().toString());
            if (i.kind().living()) living.put(i.type(), i.id().toString());
        }
        for (var i : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.all()) {
            expectLiving.put(i.type(), i.id().toString());
            if (i.kind().living()) living.put(i.type(), i.id().toString());
        }
        // the shared fallback types (unknown legacy entities) carry the same maps
        for (EntityType<?> t : org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.allTypes()) {
            if (DefaultAttributes.hasSupplier(t)) living.putIfAbsent(t, String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(t)));
        }
        for (EntityType<?> t : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.allTypes()) {
            if (DefaultAttributes.hasSupplier(t)) living.putIfAbsent(t, String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(t)));
        }
        for (var e : living.entrySet()) out.addAll(attributesOf(e.getKey(), e.getValue(), true));
        return out;
    }

    /** The attributes NeoForge and vanilla code read every tick: absent or zero ones silently break swimming, walking, falling... */
    private List<String> attributesOf(EntityType<?> type, String name, boolean mob) {
        @SuppressWarnings("unchecked")
        EntityType<? extends net.minecraft.world.entity.LivingEntity> living = (EntityType<? extends net.minecraft.world.entity.LivingEntity>) type;
        if (!DefaultAttributes.hasSupplier(living)) return List.of(name + " has no default attribute map");
        AttributeSupplier map = DefaultAttributes.getSupplier(living);
        List<String> out = new ArrayList<>();
        positive(map, Attributes.MAX_HEALTH, name, out);
        positive(map, Attributes.MOVEMENT_SPEED, name, out);
        positive(map, Attributes.STEP_HEIGHT, name, out);
        positive(map, Attributes.GRAVITY, name, out);
        positive(map, Attributes.SAFE_FALL_DISTANCE, name, out);
        positive(map, Attributes.FALL_DAMAGE_MULTIPLIER, name, out);
        positive(map, Attributes.SCALE, name, out);
        positive(map, NeoForgeMod.SWIM_SPEED, name, out);
        positive(map, NeoForgeMod.NAMETAG_DISTANCE, name, out);
        if (mob) {
            positive(map, Attributes.FOLLOW_RANGE, name, out);
            // monsters need attack damage; every legacy mob host shares the monster map, so require it of all of them
            positive(map, Attributes.ATTACK_DAMAGE, name, out);
        } else {
            positive(map, Attributes.ATTACK_DAMAGE, name, out);
            positive(map, Attributes.BLOCK_BREAK_SPEED, name, out);
        }
        return out;
    }

    private static void positive(AttributeSupplier map, net.minecraft.core.Holder<Attribute> attr, String name, List<String> out) {
        String key = attr.unwrapKey().map(k -> k.location().getPath()).orElse("?");
        if (!map.hasAttribute(attr)) {
            out.add(name + " lacks attribute " + key);
            return;
        }
        double v = map.getBaseValue(attr);
        if (!(v > 0) || Double.isInfinite(v)) out.add(name + " attribute " + key + " = " + v);
    }

    // ---------------------------------------------------------------- network

    /**
     * Legacy channels travel as the play-phase payload. Meant for another phase are Forge's login wrapper ({@code LoginExchange}), which carries the login
     * payloads of legacy channels in the configuration phase, where NeoForge 1.21.1 put what Forge sent as login queries, the mod lists of
     * its handshake ({@code ConnectionExchange}), the two of
     * {@code BackportHandshake}: a player whose back-port switches differ is told so before joining, and {@code NumbersSync}: a joining client gets the
     * world's block, item and dimension numbers and the name of its type before the first packet of any mod.
     */
    static boolean configurationPayloadExpected(String phase, ResourceLocation id) {
        return phase.equals("CONFIGURATION") && (id.equals(legacyconnector.v1_20_1.net.minecraftforge.network.LoginExchange.TYPE.id())
                || id.equals(legacyconnector.v1_20_1.net.minecraftforge.network.ConnectionExchange.TYPE.id())
                || id.equals(org.kylebeep.legacyconnector.compat.backport.BackportHandshake.Values.TYPE.id())
                || id.equals(org.kylebeep.legacyconnector.compat.backport.BackportHandshake.Same.TYPE.id())
                || id.equals(org.kylebeep.legacyconnector.core.numbers.NumbersSync.Piece.TYPE.id())
                || id.equals(org.kylebeep.legacyconnector.core.numbers.NumbersSync.WorldTypes.TYPE.id())
                || id.equals(org.kylebeep.legacyconnector.core.numbers.NumbersSync.Dimensions.TYPE.id()));
    }

    @SuppressWarnings("unchecked")
    private List<String> networkPhases() {
        List<String> out = new ArrayList<>();
        try {
            Field f = Class.forName("net.neoforged.neoforge.network.registration.NetworkRegistry").getDeclaredField("PAYLOAD_REGISTRATIONS");
            f.setAccessible(true);
            Map<Object, Map<ResourceLocation, ?>> regs = (Map<Object, Map<ResourceLocation, ?>>) f.get(null);
            boolean playSeen = false;
            for (var proto : regs.entrySet()) {
                for (ResourceLocation id : proto.getValue().keySet()) {
                    if (!id.getNamespace().equals("legacyconnector")) continue;
                    String phase = String.valueOf(proto.getKey());
                    if (phase.equals("PLAY")) playSeen = true;
                    else if (!configurationPayloadExpected(phase, id)) out.add("payload " + id + " registered for the " + phase + " phase");
                }
            }
            if (!playSeen) out.add("the play-phase LegacyPayload is not registered at all");
        } catch (ReflectiveOperationException ex) {
            // NeoForge changed its internals: do not fail the run for that, but say so
            LOG.warn("network phase check skipped, NetworkRegistry internals not readable: {}", ex.toString());
        }
        return out;
    }

    private List<String> payloadIdempotent() {
        byte[] data = new byte[300];
        for (int i = 0; i < data.length; i++) data[i] = (byte) (i * 31);
        byte[] before = data.clone();
        LegacyPayload p = new LegacyPayload("1.7.10", "test:chan", 77, data);
        byte[] a = encode(p), b = encode(p);
        List<String> out = new ArrayList<>();
        if (!java.util.Arrays.equals(a, b)) out.add("two encodings of one LegacyPayload differ");
        if (!java.util.Arrays.equals(before, data)) out.add("encoding mutated the payload's byte array");
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(a));
        LegacyPayload back = LegacyPayload.CODEC.decode(buf);
        if (!back.version().equals(p.version()) || !back.channel().equals(p.channel()) || back.discriminator() != 77
                || !java.util.Arrays.equals(back.data(), before)) out.add("decode(encode(payload)) differs from the payload");
        if (buf.isReadable()) out.add("decoding left unread bytes");
        return out;
    }

    private static byte[] encode(LegacyPayload p) {
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        LegacyPayload.CODEC.encode(buf, p);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), bytes);
        buf.release();
        return bytes;
    }

    // ---------------------------------------------------------------- registries

    private List<String> hostRegistryKeys() {
        List<String> out = new ArrayList<>();
        for (var i : org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.all()) hostKey(i.id(), i.type(), out);
        for (var i : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.all()) hostKey(i.id(), i.type(), out);
        return out;
    }

    private static void hostKey(ResourceLocation id, EntityType<?> type, List<String> out) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id)) out.add(id + " is not in the entity type registry");
        else if (!id.equals(key)) out.add(id + " is registered under " + key);
    }

    private List<String> registrySanity() {
        List<String> out = new ArrayList<>();
        for (var e : BuiltInRegistries.BLOCK.entrySet()) {
            ResourceLocation id = e.getKey().location();
            if (id.getNamespace().equals("minecraft")) continue;
            var b = e.getValue();
            if (b.defaultBlockState() == null) out.add("block " + id + " has no default state");
            if (BuiltInRegistries.BLOCK.getKey(b) == null || !BuiltInRegistries.BLOCK.getKey(b).equals(id)) out.add("block " + id + " registered under another key");
        }
        for (var e : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation id = e.getKey().location();
            if (id.getNamespace().equals("minecraft")) continue;
            var item = e.getValue();
            if (item == net.minecraft.world.item.Items.AIR) out.add("item " + id + " is air");
            else if (item.getDefaultInstance().isEmpty()) out.add("item " + id + " default stack is empty");
            else if (BuiltInRegistries.ITEM.getKey(item) == null || !BuiltInRegistries.ITEM.getKey(item).equals(id)) out.add("item " + id + " registered under another key");
            if (item instanceof net.minecraft.world.item.BlockItem bi && BuiltInRegistries.BLOCK.getKey(bi.getBlock()).equals(BuiltInRegistries.BLOCK.getDefaultKey())
                    && bi.getBlock() != net.minecraft.world.level.block.Blocks.AIR) out.add("item " + id + " places an unregistered block");
        }
        for (var e : BuiltInRegistries.SOUND_EVENT.entrySet()) {
            ResourceLocation id = e.getKey().location();
            if (id.getNamespace().equals("minecraft")) continue;
            // a mod may register an event under one key and name another sound of its own namespace (sounds.json is keyed by the location): fine
            // so is another name for a sound that exists elsewhere (a vanilla one): only a location nobody registered means the namespace got lost
            if (e.getValue() == null || !id.getNamespace().equals(e.getValue().getLocation().getNamespace())
                    && !BuiltInRegistries.SOUND_EVENT.containsKey(e.getValue().getLocation())) out.add("sound " + id + " resolves to " + (e.getValue() == null ? "null" : e.getValue().getLocation()));
        }
        return out;
    }
}
