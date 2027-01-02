package org.kylebeep.legacyconnector.core.degraded;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/**
 * Gameplay gaps: mod code the game should have reached and did not. The loader marks the places and lists them ({@link #add}), the game notes what
 * was done to which content ({@link #trigger}), and {@link #compare} holds one against the other. A method whose occasion never came is "not tried",
 * never a gap. This class has no game types: it is the whole comparison, and a driver that plays a mod by itself needs only {@link #trigger},
 * {@link Reach#reached} and {@link #compare}.
 */
public final class Gaps {
    /** One marked method. {@code kind}: override, stale, listener, mixin, callback; {@code detail}: the game class, event, target or interface. */
    public record Hook(String owner, String name, String desc, String kind, String detail, String mod) {
        public String key() {
            return owner + "#" + name + desc;
        }

        public String shown() {
            return owner.replace('/', '.') + "." + name;
        }
    }

    /** What can be done to content, and which methods the game then calls. {@code sure} methods are called every time; the others mostly. */
    public enum Trigger {
        // modern names, then the legacy ones (1.7.10 and 1.12.2 MCP, Beta's), which the shim lanes' marks carry
        BLOCK_USE_ITEM("block used with an item in hand", "useItemOn!", "use!", "onBlockActivated", "onUse"),
        BLOCK_USE_EMPTY("block used with an empty hand", "useWithoutItem!", "use!", "onBlockActivated!", "onUse!"),
        BLOCK_ATTACK("block hit", "attack!", "onBlockClicked!", "onBlockBreakStart!"),
        BLOCK_BREAK("block broken by a player", "playerWillDestroy!", "onDestroyedByPlayer!", "onRemove!", "breakBlock!",
                "removedByPlayer!", "onBlockDestroyedByPlayer", "onBlockHarvested", "onPlayerDestroy", "onBreak!"),
        /** Only a break that gets the drops: the game runs no harvest code for a creative player, nor with a tool the block refuses. */
        BLOCK_HARVEST("block harvested by a player whose tool gets its drops", "playerDestroy", "harvestBlock"),
        BLOCK_PLACE("block placed by a player", "getStateForPlacement", "setPlacedBy", "onPlace", "onBlockPlaced", "onBlockPlacedBy", "onBlockAdded",
                "onPlaced"),
        ITEM_USE("item used in the air", "use!", "onItemRightClick!"),
        ITEM_USE_ON("item used on a block", "useOn", "onItemUseFirst", "onItemUse", "useOnBlock"),
        ITEM_HIT("entity hit with the item", "onLeftClickEntity!", "hurtEnemy", "hitEntity", "postHit"),
        ITEM_MINE("block broken with the item", "mineBlock", "onBlockDestroyed", "postMine"),
        ITEM_HELD("item carried by a player", "inventoryTick!", "onUpdate!"),
        ITEM_TOOLTIP("item's tooltip shown", "appendHoverText", "addInformation"),
        ENTITY_EXISTS("entity alive for two seconds or more", "tick!", "aiStep!", "baseTick!", "customServerAiStep", "registerGoals", "onUpdate!",
                "onLivingUpdate", "onEntityUpdate", "updateAITasks"),
        ENTITY_HURT("entity hurt", "hurt!", "attackEntityFrom!", "damage!"),
        ENTITY_DIED("entity died", "die!", "onDeath!", "onKilledBy!"),
        ENTITY_INTERACT("entity used by a player", "interact", "mobInteract", "processInteract", "processInitialInteract", "interactFirst"),
        BLOCK_ENTITY_EXISTS("block entity loaded", "tick!", "update!", "updateEntity"),
        MENU_OPEN("menu opened", "stillValid!", "broadcastChanges!", "canInteractWith!", "detectAndSendChanges!", "canUse!", "sendContentUpdates!"),
        SCREEN_OPEN("screen opened", "init!", "render!", "renderBg", "renderLabels", "initGui!", "drawScreen!", "drawGuiContainerBackgroundLayer!",
                "drawGuiContainerForegroundLayer", "drawBackground", "drawForeground"),
        COMMAND("command typed", "processCommand!", "execute!", "HandleCommand!"),
        PACKET("packet received", "onMessage!", "onPacketData!", "HandlePacket!"),
        /** The tick handlers of 1.2.5 to 1.6.4 that a running server has. */
        TICK_HANDLER("tick handler registered", "tickStart", "tickEnd", "OnTickInGame"),
        /** Nothing notes a key press: these only count as tried or not. */
        KEY("key pressed", "keyDown", "keyUp");

        public final String happened;
        final Map<String, Boolean> methods = new LinkedHashMap<>();

        Trigger(String happened, String... names) {
            this.happened = happened;
            for (String n : names) methods.put(n.replace("!", ""), n.endsWith("!"));
        }
    }

    /** Every method some trigger judges. */
    public static java.util.Set<String> methodNames() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (Trigger t : Trigger.values()) out.addAll(t.methods.keySet());
        return out;
    }

    public enum Tier { SURE, SUSPECT }

    /** One gap: which mod, how certain, the mod's method, what was expected and what happened. */
    public record Finding(String mod, Tier tier, Hook hook, String happened, long count) {
        public String line() {
            String why = switch (hook.kind()) {
                case "stale" -> "nothing of 1.21.1 has this method and nothing of the mod calls it";
                case "listener" -> "the listener of " + hook.detail().substring(hook.detail().lastIndexOf('/') + 1) + " never ran";
                case "callback" -> "its " + hook.detail().substring(hook.detail().lastIndexOf('/') + 1) + " callback never ran";
                default -> "it never ran";
            };
            return (tier == Tier.SURE ? "GAP     " : "suspect ") + hook.shown() + ": " + happened + " x" + count + ", " + why;
        }
    }

    public record Result(List<Finding> findings, List<Hook> notTried, int marked, int reached) {}

    /** Classes of one subject, the most derived first, as internal names. */
    private record Subject(List<String> chain, String label, AtomicLong count) {}

    private static final Map<String, List<Hook>> BY_CLASS = new ConcurrentHashMap<>();
    private static final Map<Trigger, Map<List<String>, Subject>> TRIGGERS = new ConcurrentHashMap<>();
    private static final Map<String, AtomicLong> POSTED = new ConcurrentHashMap<>();
    /** Events of the shim's buses, whose listeners are judged by registration too, and the marked listeners that stood in such an event's list. */
    private static final java.util.Set<String> ON_SHIM_BUSES = ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> OFFERED = ConcurrentHashMap.newKeySet();

    private Gaps() {}

    public static void add(Hook hook) {
        BY_CLASS.computeIfAbsent(hook.owner(), k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(hook);
    }

    /** One line of a jar's list of marks. */
    public static void addLine(String line) {
        String[] f = line.split("\t", -1);
        if (f.length >= 6) add(new Hook(f[0], f[1], f[2], f[3], f[4], f[5]));
    }

    /** How many methods of each mod are marked. */
    public static Map<String, Integer> markedPerMod() {
        Map<String, Integer> out = new TreeMap<>();
        for (List<Hook> hooks : BY_CLASS.values()) for (Hook h : hooks) out.merge(h.mod(), 1, Integer::sum);
        return out;
    }

    public static boolean hasHooks() {
        return !BY_CLASS.isEmpty();
    }

    /**
     * Something was done to content whose class is {@code subject}; {@code label} names it for the report (a registry id). Called from inside the
     * game's events and the layer's calls of a mod, so like every other way in from there it never throws: the recorder must not change the game.
     */
    public static void trigger(Trigger trigger, Class<?> subject, String label) {
        if (subject == null || BY_CLASS.isEmpty()) return;
        try {
            List<String> chain = new ArrayList<>(2);
            for (Class<?> c = subject; c != null && c != Object.class; c = c.getSuperclass()) {
                String name = c.getName().replace('.', '/');
                if (!BY_CLASS.containsKey(name)) continue;
                chain.add(name);
                // a tool that breaks the block itself (Forge's onBlockStartBreak answering true) is never told it mined one
                if (trigger == Trigger.ITEM_MINE && DECLARED.get(c).contains("onBlockStartBreak")) return;
            }
            if (!chain.isEmpty()) trigger(trigger, chain, label, 1);
        } catch (Throwable e) {
            failed(e);
        }
    }

    /** A class's name for the report. Not {@code getSimpleName}, which looks for the classes around a nested one. */
    public static String label(Class<?> type) {
        String name = type.getName();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static final java.util.concurrent.atomic.AtomicBoolean FAILED = new java.util.concurrent.atomic.AtomicBoolean();

    static void failed(Throwable e) {
        if (FAILED.compareAndSet(false, true)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gaps").warn("The gameplay recorder failed (said once)", e);
    }

    /**
     * The names of the methods a class declares, read from its bytes. Reflection would load every type in their signatures, which on a dedicated server
     * fails for a client class, and loudly.
     */
    private static final ClassValue<java.util.Set<String>> DECLARED = new ClassValue<>() {
        @Override
        protected java.util.Set<String> computeValue(Class<?> type) {
            java.util.Set<String> out = new java.util.HashSet<>();
            ClassLoader loader = type.getClassLoader();
            if (loader == null) return out;
            try (var in = loader.getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
                if (in != null) new org.objectweb.asm.ClassReader(in).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    @Override
                    public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                        out.add(name);
                        return null;
                    }
                }, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG);
            } catch (Throwable e) {
                // unknown: then as if it declared none
            }
            return out;
        }
    };

    static void trigger(Trigger trigger, List<String> chain, String label, long n) {
        TRIGGERS.computeIfAbsent(trigger, t -> new ConcurrentHashMap<>()).computeIfAbsent(chain, k -> new Subject(chain, label, new AtomicLong())).count().addAndGet(n);
    }

    private static final List<Runnable> SAMPLERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** {@code sampler} notes, while the server runs, what is there that only its lane knows of. */
    public static void addSampler(Runnable sampler) {
        SAMPLERS.add(sampler);
    }

    static void runSamplers() {
        for (Runnable sampler : SAMPLERS) {
            try {
                sampler.run();
            } catch (Throwable e) {
                failed(e);
            }
        }
    }

    /** FML gives these to every mod of a game that runs a server. */
    private static final String[] LIFECYCLE = {"FMLPreInitializationEvent", "FMLInitializationEvent", "FMLPostInitializationEvent",
            "FMLLoadCompleteEvent", "FMLServerAboutToStartEvent", "FMLServerStartingEvent", "FMLServerStartedEvent", "FMLInterModComms$IMCEvent"};

    /** The lifecycle events count as posted: they were before the lists were read, or will be before a report is of use. */
    public static void lifecycle() {
        for (String event : LIFECYCLE) {
            posted("legacyconnector/v1_7_10/cpw/mods/fml/common/event/" + event);
            posted("legacyconnector/v1_12_2/net/minecraftforge/fml/common/event/" + event);
        }
    }

    /** An event of the class a marked listener waits for was posted and not cancelled. */
    public static void posted(String event) {
        POSTED.computeIfAbsent(event, k -> new AtomicLong()).incrementAndGet();
    }

    /** Events of the shim's buses are counted by object: what awaited event classes a posted class is one of. */
    private static volatile java.util.Set<String> awaitedLegacy = java.util.Set.of();
    private static final ClassValue<String[]> AWAITED = new ClassValue<>() {
        @Override
        protected String[] computeValue(Class<?> type) {
            List<String> out = new ArrayList<>(1);
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                String name = c.getName().replace('.', '/');
                if (awaitedLegacy.contains(name)) out.add(name);
            }
            return out.toArray(new String[0]);
        }
    };

    /** Reads which events to count, once the lists are read. */
    public static void watchEvents() {
        awaitedLegacy = awaitedEvents();
    }

    /** An event was posted on one of the shim's buses. Costs one read while nothing is awaited. */
    public static void postedObject(Object event) {
        if (awaitedLegacy.isEmpty()) return;
        try {
            for (String name : AWAITED.get(event.getClass())) {
                ON_SHIM_BUSES.add(name);
                posted(name);
            }
        } catch (Throwable e) {
            failed(e);
        }
    }

    /** Whether events of the shim's buses are awaited, and so {@link #offered} is to be told. */
    public static boolean watching() {
        return !awaitedLegacy.isEmpty();
    }

    /**
     * An event was posted on a shim bus on which the listener {@code key} ({@code owner#name(desc)}) is registered, and it takes that event. A
     * listener never offered was not registered there (a class of the other side, a feature switched off): that its event was posted says nothing.
     */
    public static void offered(String key) {
        OFFERED.add(key);
    }

    /** The events marked listeners still wait for. */
    public static java.util.Set<String> awaitedEvents() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (List<Hook> hooks : BY_CLASS.values()) for (Hook h : hooks) if (h.kind().equals("listener") && !Reach.reached(h.key())) out.add(h.detail());
        return out;
    }

    public static Result compare() {
        return compare(Reach::reached);
    }

    static Result compare(Predicate<String> reached) {
        Map<String, Finding> found = new LinkedHashMap<>();
        for (Trigger t : Trigger.values()) {
            Map<List<String>, Subject> subjects = TRIGGERS.get(t);
            if (subjects == null) continue;
            for (Subject s : subjects.values()) {
                for (var method : t.methods.entrySet()) {
                    // the most derived class of the subject that has the method is the one the game calls; a parent's may rightly stay unrun
                    for (String cls : s.chain()) {
                        List<Hook> here = BY_CLASS.getOrDefault(cls, List.of()).stream().filter(h -> h.name().equals(method.getKey())
                                && (h.kind().equals("override") || h.kind().equals("stale")) && (t != Trigger.BLOCK_ENTITY_EXISTS || h.desc().equals("()V"))).toList();
                        if (here.isEmpty()) continue;
                        if (here.stream().noneMatch(h -> reached.test(h.key()))) {
                            for (Hook h : here) {
                                Tier tier = method.getValue() || h.kind().equals("stale") ? Tier.SURE : Tier.SUSPECT;
                                note(found, new Finding(h.mod(), tier, h, t.happened + " (" + s.label() + ")", s.count().get()));
                            }
                        }
                        break;
                    }
                }
                if (t == Trigger.BLOCK_ENTITY_EXISTS) {
                    // one ticker of the class ran: another is the client's, which nothing runs on a server
                    boolean ticked = s.chain().stream().flatMap(cls -> BY_CLASS.getOrDefault(cls, List.of()).stream())
                            .anyMatch(h -> h.kind().equals("callback") && h.detail().endsWith("BlockEntityTicker") && reached.test(h.key()));
                    if (!ticked) for (String cls : s.chain()) for (Hook h : BY_CLASS.getOrDefault(cls, List.of())) {
                        if (h.kind().equals("callback") && h.detail().endsWith("BlockEntityTicker")) {
                            note(found, new Finding(h.mod(), Tier.SUSPECT, h, t.happened + " (" + s.label() + ")", s.count().get()));
                        }
                    }
                }
            }
        }
        List<Hook> notTried = new ArrayList<>();
        int marked = 0, ran = 0;
        for (List<Hook> hooks : BY_CLASS.values()) {
            for (Hook h : hooks) {
                marked++;
                if (reached.test(h.key())) {
                    ran++;
                    continue;
                }
                if (found.containsKey(h.key())) continue;
                AtomicLong posted = h.kind().equals("listener") ? POSTED.get(h.detail()) : null;
                // a listener may rightly be added only when a setting asks for it: never more than a suspect
                if (posted != null && (!ON_SHIM_BUSES.contains(h.detail()) || OFFERED.contains(h.key()))) found.put(h.key(), new Finding(h.mod(), Tier.SUSPECT, h, "event posted", posted.get()));
                else notTried.add(h);
            }
        }
        List<Finding> findings = new ArrayList<>(found.values());
        findings.sort(Comparator.comparing(Finding::mod).thenComparing(Finding::tier).thenComparing(Finding::count, Comparator.reverseOrder())
                .thenComparing(f -> f.hook().shown()));
        notTried.sort(Comparator.comparing(Hook::mod).thenComparing(Hook::shown));
        return new Result(findings, notTried, marked, ran);
    }

    private static void note(Map<String, Finding> found, Finding f) {
        found.merge(f.hook().key(), f, (a, b) -> new Finding(a.mod(), a.tier().compareTo(b.tier()) <= 0 ? a.tier() : b.tier(), a.hook(),
                a.tier().compareTo(b.tier()) <= 0 ? a.happened() : b.happened(), a.count() + b.count()));
    }

    /** The report: per mod the sure gaps, then the suspects, then what was not tried; {@code mod} null for all. */
    public static List<String> report(Result r, String mod) {
        List<String> out = new ArrayList<>();
        out.add("Gameplay gaps: " + r.findings().stream().filter(f -> f.tier() == Tier.SURE).count() + " sure, "
                + r.findings().stream().filter(f -> f.tier() == Tier.SUSPECT).count() + " suspect; " + r.reached() + " of " + r.marked()
                + " marked methods ran, " + r.notTried().size() + " not tried");
        Map<String, List<Finding>> findings = new TreeMap<>();
        Map<String, List<Hook>> untried = new TreeMap<>();
        for (Finding f : r.findings()) findings.computeIfAbsent(f.mod(), k -> new ArrayList<>()).add(f);
        for (Hook h : r.notTried()) untried.computeIfAbsent(h.mod(), k -> new ArrayList<>()).add(h);
        java.util.Set<String> mods = new java.util.TreeSet<>(findings.keySet());
        mods.addAll(untried.keySet());
        List<String> order = new ArrayList<>(mods);
        order.sort(Comparator.comparingLong((String m) -> -findings.getOrDefault(m, List.of()).stream().filter(f -> f.tier() == Tier.SURE).count())
                .thenComparingInt(m -> -findings.getOrDefault(m, List.of()).size()));
        for (String m : order) {
            if (mod != null && !mod.equalsIgnoreCase(m)) continue;
            out.add("");
            out.add("== " + m);
            for (Finding f : findings.getOrDefault(m, List.of())) out.add("  " + f.line());
            List<Hook> rest = untried.getOrDefault(m, List.of());
            if (rest.isEmpty()) continue;
            Map<String, Long> kinds = rest.stream().collect(java.util.stream.Collectors.groupingBy(Hook::kind, TreeMap::new, java.util.stream.Collectors.counting()));
            out.add("  not tried (no gap): " + rest.size() + " " + kinds);
            rest.stream().filter(h -> h.kind().equals("stale")).limit(10)
                    .forEach(h -> out.add("    " + h.shown() + ": nothing of 1.21.1 has this method and nothing of the mod calls it"));
        }
        return out;
    }

    static void reset() {
        BY_CLASS.clear();
        TRIGGERS.clear();
        POSTED.clear();
        ON_SHIM_BUSES.clear();
        OFFERED.clear();
        awaitedLegacy = java.util.Set.of();
    }
}
