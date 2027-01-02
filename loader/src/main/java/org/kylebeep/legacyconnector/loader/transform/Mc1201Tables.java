package org.kylebeep.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.loader.transform.compat.EmbeddiumNames1201;

/**
 * The Minecraft 1.20.1 to 1.21.1 migration tables ({@code legacyconnector/forward/1.20.1/mc-*.tsv}, formats in each file's header):
 * <ul>
 *   <li>{@code mc-classes.tsv}: class renames;</li>
 *   <li>{@code mc-members.tsv}: method and field renames;</li>
 *   <li>{@code mc-calls.tsv}: calls (and constructors) redirected to a static helper in {@link #HELPER_PACKAGE};</li>
 *   <li>{@code mc-fields.tsv}: static fields whose name or type changed;</li>
 *   <li>{@code mc-bridges.tsv}: methods a mod overrides whose signature changed (bridge method generation).
 *       A last column {@code first} here (the ninth) or in {@code mc-calls.tsv} (the seventh) limits the row to jars of the stage's own version: a method
 *       only that version had, whose name a class of an older jar may use for a method of its own;</li>
 *   <li>{@code mc-defaults.tsv}: methods 1.21.1 declares abstract that a 1.20.1 class never had to write (a static helper answers them).</li>
 * </ul>
 */
public final class Mc1201Tables {
    /** The stage whose tables this engine instance reads (stage D, 1.20.1 to 1.21.1, until more stages are enabled). */
    static final ForwardStage STAGE = ForwardStage.D_1201;
    static final String HELPER_PACKAGE = STAGE.helperPackage();

    /** A call redirected to {@code helper.helperName helperDesc} (the receiver is the first parameter of an instance method). */
    record Call(String owner, String name, String desc, String helper, String helperName, String helperDesc) {}
    // helperDesc null: derived at the call site (receiver first for instance calls, the constructed object returned for constructors)

    /** A static field read: {@code GETSTATIC owner.newName:newDesc}, then {@code post}: none, {@code value} (Holder.value + cast) or a helper method. */
    record Field(String owner, String name, String desc, String newName, String newDesc, String post) {}

    /** A changed override; argument tokens: index into the new parameters, {@code this}, {@code Helper.method@index}, or {@code Helper.method@this}. */
    record Bridge(String owner, String oldName, String oldDesc, String newName, String newDesc, List<String> args, String ret, int remember) {}

    /**
     * A method 1.21.1 declares abstract in {@code owner} (or no longer implements there) that a 1.20.1 subclass never wrote: concrete classes get it,
     * answered by {@code helper} (static, receiver as Object first, then the parameters). {@code requires}: a method ({@code name+desc}) the class or a
     * mod ancestor must declare for the default to apply (the helper calls it), or null.
     */
    /** {@code also}: a second type the class must extend, whose own chain must not implement the method either (null: none); see mc-defaults.tsv. */
    /** {@code superHelper}: the helper of a super call, when {@code helper} first looks for the class's own old form, which made that call (null: the same; {@code none}: such a call stays). */
    /** {@code except}: a game class whose old body of the method the layer's mixin brings back (null: none): the classes below it inherit that, and their super calls reach it. */
    record Default(String owner, String name, String desc, String helper, String requires, String also, String superHelper, String except) {}

    final Map<String, String> classes = new HashMap<>();
    /** key: owner.name+desc (desc "*" for any) to the new name. */
    final Map<String, String> members = new HashMap<>();
    final Map<String, Call> calls = new HashMap<>();
    final Map<String, Field> fields = new HashMap<>();
    final List<Bridge> bridges = new ArrayList<>();
    final List<Default> defaults = new ArrayList<>();
    /** Overrides of methods that became final in 1.21.1: owner, name, descriptor, new name ({@code -}: no replacement, the override is disabled). */
    final List<String[]> overrides = new ArrayList<>();
    /** lib-lambdas.tsv: functional interface + sam name + old descriptor to its row (interface, sam, old descriptor, new descriptor, converters). */
    final java.util.Map<String, String[]> lambdas = new java.util.HashMap<>();
    /**
     * coremod-targets.tsv: a vanilla method a legacy JavaScript coremod patches that 1.21.1 no longer has (key {@code owner.name+desc}, slashed) to the
     * 1.21.1 method with the same local slots for what the patch reads ({@code [newOwner, newName, newDesc]}); see {@link JsCoremods1201#guarded(String, Map)}.
     */
    final Map<String, String[]> coremodTargets = new HashMap<>();

    private volatile Map<String, String> standInHosts;

    /** The stand-ins the class map puts in place of a game class they extend themselves (at any distance), to that class ({@link WidenedStandInTests1201}). */
    Map<String, String> standInHosts() {
        Map<String, String> hosts = standInHosts;
        if (hosts != null) return hosts;
        hosts = new HashMap<>();
        for (Map.Entry<String, String> row : classes.entrySet()) {
            if (row.getKey().equals(row.getValue())) continue;
            String c = row.getValue();
            for (int depth = 0; depth < 8 && c != null; depth++) {
                String up = Mc1201Hierarchy.standInSuper(c);
                c = up != null ? up : Mc1201Hierarchy.standInSupers().get(c);
                if (row.getKey().equals(c)) hosts.put(row.getValue(), c);
            }
        }
        return standInHosts = Map.copyOf(hosts);
    }

    private Map<String, Call> specialByDesc, specialInPlace;

    /** The {@code @special} (super call) rule for a method name and descriptor whatever its owner, if exactly one owner has one with a helper; else null. */
    synchronized Call specialRuleFor(String name, String desc) {
        if (specialByDesc == null) specialByDesc = specials(false);
        return specialByDesc.get(name + desc);
    }

    /** The same of the rows that rewrite the call in place ({@code =args}), which name no helper. */
    private synchronized Call inPlaceRuleFor(String name, String desc) {
        if (specialInPlace == null) specialInPlace = specials(true);
        return specialInPlace.get(name + desc);
    }

    private Map<String, Call> specials(boolean inPlace) {
        Map<String, Call> m = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (Map.Entry<String, Call> e : calls.entrySet()) {
            String k = e.getKey();
            if (!k.endsWith("@special") || e.getValue().helper().startsWith("=") != inPlace) continue;
            String key = k.substring(k.indexOf('.') + 1, k.length() - "@special".length());
            if (m.putIfAbsent(key, e.getValue()) != null) ambiguous.add(key);
        }
        for (String a : ambiguous) m.remove(a);
        return m;
    }

    /**
     * Methods with a type of the game in their descriptor that any class may have all the same: a machine's {@code getBlock()}, what is saved with
     * {@code load(CompoundTag)}. Their helpers are for the one class of the row (map data, {@code Block} itself), and answered {@code this} or did not take
     * the receiver.
     */
    private static final Set<String> OF_ANY_CLASS = Set.of("load(Lnet/minecraft/nbt/CompoundTag;)V", "getBlock()Lnet/minecraft/world/level/block/Block;",
            "getStack()Lnet/minecraft/world/item/ItemStack;", "isValid(Lnet/minecraft/world/level/block/Block;)Z",
            "tick(Lnet/minecraft/world/entity/LivingEntity;)Z");

    /**
     * In-place rows a super call into an unknown class takes as well: methods only the game's own kinds have (a block's or an item's tooltip, a block
     * entity's update tag, a living entity's table and walk on fluids), so the parent has them in 1.21.1's shape. The others stay out: {@code load(CompoundTag)},
     * {@code save(CompoundTag)} or {@code getItem()} may be the unknown class's own, and the renamed call would find nothing.
     */
    private static final Set<String> IN_PLACE_FOR_UNKNOWN = Set.of(
            "appendHoverText(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/item/TooltipFlag;)V",
            "appendHoverText(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/BlockGetter;Ljava/util/List;Lnet/minecraft/world/item/TooltipFlag;)V",
            "getUpdateTag()Lnet/minecraft/nbt/CompoundTag;", "getLootTable()Lnet/minecraft/resources/ResourceLocation;",
            "canStandOnFluid(Lnet/minecraft/world/level/material/Fluid;)Z");

    /**
     * Methods without a type of the game in their descriptor whose names no library gives a method of its own, or whose helper takes any receiver
     * ({@code getGravity}). Left out on purpose, as a library's own class may well have one: {@code FlowerBlock.getEffectDuration} and
     * {@code MobEffect.getAttributeModifiers}, beside {@code toString}, {@code init}, {@code codec}, {@code getModelName} and {@code isCapeLoaded}.
     */
    private static final Set<String> ONLY_THE_GAMES = Set.of("getMyRidingOffset()D", "getPassengersRidingOffset()D", "getPortalWaitTime()I", "tickLeash()V",
            "onLeashDistance(F)V", "getGravity()F", "getCurativeItems()Ljava/util/List;", "setKnockback(I)V");

    /**
     * {@link #specialRuleFor} for a super call into a class nobody knows. The helper takes the receiver as the row's class; where name and descriptor do
     * not show that the method is the game's ({@code toString}, a screen's {@code init}, a {@code codec()}), the class may be anything, and the wrong
     * receiver keeps the mod's class from loading at all.
     */
    Call specialRuleForUnknown(String name, String desc) {
        boolean games = desc.contains("net/minecraft/") || desc.contains("net/minecraftforge/") || desc.contains("net/neoforged/") || desc.contains("com/mojang/blaze3d/")
                || desc.contains("legacyconnector/") || ONLY_THE_GAMES.contains(name + desc);
        if (!games || OF_ANY_CLASS.contains(name + desc)) return null;
        Call rule = specialRuleFor(name, desc);
        return rule == null && IN_PLACE_FOR_UNKNOWN.contains(name + desc) ? inPlaceRuleFor(name, desc) : rule;
    }

    private Set<String> watched;

    /** Names of methods the tables mention (calls, overrides and bridges): what another jar's class must say about itself so subclasses can be judged. */
    synchronized Set<String> watchedMethodNames() {
        if (watched != null) return watched;
        Set<String> out = new HashSet<>();
        for (String k : calls.keySet()) {
            int dot = k.indexOf('.');
            int paren = k.indexOf('(');
            if (dot > 0 && paren > dot) out.add(k.substring(dot + 1, paren));
        }
        for (Bridge b : bridges) {
            out.add(b.oldName());
            out.add(b.newName());
        }
        for (String[] o : overrides) out.add(o[1]);
        // a peer's own implementation of a method mc-defaults.tsv would add: unseen, the class got a second one (over a final method: it did not load)
        for (Default d : defaults) {
            out.add(d.name());
            if (d.requires() != null) out.add(d.requires().substring(0, d.requires().indexOf('(')));
        }
        // Forge's Event members (forge-call-rewrites "@event." rules): a peer event class that declares one keeps its own (ForgeApiRewrites1201)
        out.addAll(java.util.List.of("setCanceled", "isCanceled", "isCancelable", "setResult", "getResult", "hasResult", "getPhase"));
        return watched = out;
    }

    private static volatile Mc1201Tables instance;
    /** Package roots (internal names, trailing slash) and single classes (no slash at the end) of libraries whose 1.20.1 jar is translated as the fallback: their {@code lib-*.tsv} rows are off. */
    private static volatile Set<String> fallbackRoots = Set.of();

    /**
     * The 1.20.1 build of a library (GeckoLib 4.8) that the pack carries instead of the native 1.21.1 one is the API its callers link against: the
     * {@code lib-*.tsv} rows that reshape calls to the NATIVE build's API (GeckoLib 4.9) must not apply to it or to the mods calling it, or those
     * call sites would reference members the jar does not have. Set once per launch by the locator, before any jar is translated.
     */
    public static synchronized void setFallbackRoots(Set<String> roots) {
        if (roots.equals(fallbackRoots)) return;
        fallbackRoots = Set.copyOf(roots);
        instance = null;
        bySource.clear();
    }

    public static Set<String> fallbackRoots() {
        return fallbackRoots;
    }

    /** Whether Embeddium is the installed chunk renderer: Sodium's old classes lead to its own ({@link EmbeddiumNames1201}). */
    private static volatile boolean embeddium;

    /** The native mods of this launch, set once by the locator before any jar is translated. */
    public static synchronized void setInstalled(Set<String> modernIds) {
        boolean now = modernIds.contains("embeddium");
        if (now == embeddium) return;
        embeddium = now;
        instance = null;
        bySource.clear();
    }

    static boolean besideEmbeddium() {
        return embeddium;
    }

    /** What the launch chose for the library rows: part of the key of every translation. */
    public static String fallbackRootsKey() {
        return new java.util.TreeSet<>(fallbackRoots) + (embeddium ? "+embeddium" : "");
    }

    /** True when the class belongs to a library this launch translates as the fallback (its own API stands; no reshaping to the native build). */
    public static boolean ofFallbackLibrary(String name) {
        if (name.startsWith("L")) name = name.substring(1);
        for (String r : fallbackRoots) {
            // a single class: itself and what is nested in it, as a name or a descriptor
            if (name.startsWith(r) && (r.endsWith("/") || name.length() == r.length() || name.charAt(r.length()) == '$' || name.charAt(r.length()) == ';')) return true;
        }
        return false;
    }

    /** The class translated code uses for the 1.20.1 class {@code name}, or null when it keeps its name. */
    public static String classOf(String name) {
        return get().classes.get(name);
    }

    static Mc1201Tables get() {
        Mc1201Tables t = instance;
        if (t == null) {
            synchronized (Mc1201Tables.class) {
                if ((t = instance) == null) instance = t = loadChain(ForwardStage.chainFrom(ForwardStage.sourceVersion()));
            }
        }
        return t;
    }

    private static final Map<String, Mc1201Tables> bySource = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The tables of the chain a jar of {@code source} goes through ({@link ForwardStage#chainFrom}): stage D alone for 1.20.1, stage C then D for 1.19.2.
     * The default source ({@code gap.source}, 1.20.1 in the game) is {@link #get()}.
     */
    static Mc1201Tables forSource(String source) {
        if (source.equals(ForwardStage.sourceVersion())) return get();
        return bySource.computeIfAbsent(source, v -> loadChain(ForwardStage.chainFrom(v)));
    }

    static Mc1201Tables load() {
        return load(STAGE);
    }

    /**
     * The tables of a chain of stages (oldest first), for a jar that goes through several of them. The jar is renamed in one pass to the host's names
     * and every rule is then matched against those final names, so the stages' rules are merged as if they ran in order:
     * <ul>
     *   <li>class renames are composed (a rename of stage 1 followed by a rename of stage 2 is one row);</li>
     *   <li>member renames are composed the same way (stage 1 renames {@code a} to {@code b}, stage 2 renames {@code b} to {@code c}: {@code a -> c}), and
     *       a later stage's row for a class that an earlier stage renamed also answers under the old class name;</li>
     *   <li>calls, static fields and lambda rows: an EARLIER stage's row wins on the same key (it rewrites the call before the later stage would see it);
     *       rows are keyed by the final names, like stage D's;</li>
     *   <li>bridges and final-method overrides of all stages apply.</li>
     * </ul>
     * One stage: its own tables, untouched.
     */
    static Mc1201Tables loadChain(List<ForwardStage> chain) {
        if (chain.size() == 1) return load(chain.get(0));
        Mc1201Tables t = new Mc1201Tables();
        List<Map<String, String>> classMaps = new ArrayList<>();
        List<Mc1201Tables> stages = new ArrayList<>();
        for (ForwardStage s : chain) {
            Mc1201Tables one = load(s, stages.isEmpty());
            stages.add(one);
            classMaps.add(one.classes);
            for (var e : one.calls.entrySet()) t.calls.putIfAbsent(e.getKey(), e.getValue());
            for (var e : one.fields.entrySet()) t.fields.putIfAbsent(e.getKey(), e.getValue());
            for (var e : one.lambdas.entrySet()) t.lambdas.putIfAbsent(e.getKey(), e.getValue());
            for (var e : one.coremodTargets.entrySet()) t.coremodTargets.putIfAbsent(e.getKey(), e.getValue());
            t.bridges.addAll(one.bridges);
            t.defaults.addAll(one.defaults);
            t.overrides.addAll(one.overrides);
        }
        t.classes.putAll(ForwardStage.composeRenames(classMaps));
        t.members.putAll(composeMembers(stages));
        alsoUnderSuccessors(t.members, StageInterfaces.successors(chain.get(0).source()));
        return t;
    }

    /**
     * A member row of a class that became an interface also under the class that took its place ({@code mc-interfaces.txt}): a mod class that extended
     * the old class extends that one, and its supers do not lead back to the interface, so a field read through {@code this} kept its old name.
     */
    private static void alsoUnderSuccessors(Map<String, String> members, Map<String, String> successors) {
        Map<String, String> more = new HashMap<>();
        for (var e : members.entrySet()) {
            String key = e.getKey();
            int dot = key.indexOf('.');
            String successor = successors.get(key.substring(0, dot));
            if (successor != null) more.put(successor + key.substring(dot), e.getValue());
        }
        more.forEach(members::putIfAbsent);
    }

    /** Member renames of consecutive stages as one map (see {@link #loadChain}); keys {@code owner.name+desc} in each stage's source names. */
    static Map<String, String> composeMembers(List<Mc1201Tables> stages) {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < stages.size(); i++) {
            Mc1201Tables st = stages.get(i);
            for (var e : st.members.entrySet()) {
                String key = e.getKey();
                int dot = key.indexOf('.');
                String owner = key.substring(0, dot);
                String rest = key.substring(dot + 1);
                int descAt = 0;
                while (descAt < rest.length() && "(:*".indexOf(rest.charAt(descAt)) < 0) descAt++;
                String desc = rest.substring(descAt);
                String renamed = e.getValue();
                String at = owner;
                for (int j = i + 1; j < stages.size(); j++) {
                    at = stages.get(j - 1).classes.getOrDefault(at, at);
                    Mc1201Tables later = stages.get(j);
                    String next = later.members.get(at + "." + renamed + desc);
                    if (next == null) next = later.members.get(at + "." + renamed + (desc.startsWith(":") ? ":*" : "*"));
                    if (next != null) renamed = next;
                }
                out.putIfAbsent(key, renamed);
            }
            // a later stage's row for a class an earlier stage renamed: also under the earlier name (the jar names the class by it until it is remapped)
            if (i > 0) {
                Map<String, String> back = new HashMap<>();
                for (int k = 0; k < i; k++) for (var c : stages.get(k).classes.entrySet()) back.putIfAbsent(c.getValue(), c.getKey());
                for (var e : stages.get(i).members.entrySet()) {
                    String key = e.getKey();
                    String owner = key.substring(0, key.indexOf('.'));
                    String old = back.get(owner);
                    if (old != null) out.putIfAbsent(old + key.substring(owner.length()), e.getValue());
                }
            }
        }
        return out;
    }

    static boolean isInitializer(String name) {
        return name.equals("<init>") || name.equals("<clinit>");
    }

    /** The tables of one stage (engine entry point: the stage is the only thing that differs between 1.20.1 and later stages). */
    static Mc1201Tables load(ForwardStage stage) {
        // a later 1.20 stage reads stage D's tables but its jars are not 1.20.1 ones: rows marked "first" are not theirs
        return load(stage, !org.kylebeep.legacyconnector.loader.Mc120xJars.isRelease(stage.source()));
    }

    /** {@code first}: the jar is of this stage's own version (the chain starts here), so the rows only that version's jars take apply too. */
    private static Mc1201Tables load(ForwardStage stage, boolean first) {
        Mc1201Tables t = new Mc1201Tables();
        // a hand row wins over a generated row for the same class, wherever it stands in the file (the generated rows are re-emitted below the hand ones)
        java.util.Set<String> handClasses = new java.util.HashSet<>();
        for (String[] f : rows(stage, "mc-classes.tsv", 2)) {
            boolean generated = f.length > 2 && f[2].equals("gen");
            if (generated && handClasses.contains(f[0])) continue;
            t.classes.put(f[0], embeddium ? EmbeddiumNames1201.target(f[0], f[1]) : f[1]);
            if (!generated) handClasses.add(f[0]);
        }
        if (embeddium && stage.reads(STAGE.dir())) EmbeddiumNames1201.more(t.classes);
        for (String[] f : rows(stage, "mc-members.tsv", 4)) {
            // a constructor or static initializer is never renamed (renaming one to the other writes a call the JVM rejects: "Bad method name")
            if (isInitializer(f[1]) || isInitializer(f[3])) continue;
            t.members.put(f[0] + "." + f[1] + f[2], f[3]);
        }
        for (String[] f : rows(stage, "mc-calls.tsv", 5)) {
            if (!first && firstOnly(f, 6)) continue;
            String helper = f[3].contains("/") || f[3].startsWith("=") ? f[3] : stage.helperPackage() + f[3];
            String hdesc = f.length > 5 && !f[5].equals("-") ? f[5] : null;
            t.calls.put(f[0] + "." + f[1] + f[2], new Call(f[0], f[1], f[2], helper, f[4], hdesc));
        }
        for (String[] f : rows(stage, "mc-fields.tsv", 6)) t.fields.put(f[0] + "." + f[1] + ":" + f[2], new Field(f[0], f[1], f[2], f[3], f[4], f[5]));
        t.overrides.addAll(rows(stage, "mc-overrides.tsv", 4));
        for (String[] f : rows(stage, "lib-lambdas.tsv", 4)) if (!ofFallbackLibrary(f[0])) t.lambdas.put(f[0] + "." + f[1] + f[2], f);
        for (String[] f : rows(stage, "mc-bridges.tsv", 8)) {
            if (!first && firstOnly(f, 8)) continue;
            List<String> args = f[5].equals("-") ? List.of() : List.of(f[5].split(","));
            t.bridges.add(new Bridge(f[0], f[1], f[2], f[3], f[4], args, f[6].equals("-") ? null : f[6], f[7].equals("-") ? -1 : Integer.parseInt(f[7])));
        }
        for (String[] f : rows(stage, "coremod-targets.tsv", 6)) {
            t.coremodTargets.put(f[0] + "." + f[1] + f[2], f.length > 6 ? new String[] {f[3], f[4], f[5], f[6]} : new String[] {f[3], f[4], f[5]});
        }
        for (String[] f : rows(stage, "mc-defaults.tsv", 4)) {
            t.defaults.add(new Default(f[0], f[1], f[2], f[3], f.length > 4 && !f[4].equals("-") ? f[4] : null, f.length > 5 && !f[5].equals("-") ? f[5] : null,
                    f.length > 6 && !f[6].equals("-") ? f[6] : null, f.length > 7 && !f[7].equals("-") ? f[7] : null));
        }
        return t;
    }

    private static boolean firstOnly(String[] row, int column) {
        if (row.length <= column) return false;
        if (!row[column].equals("first")) throw new IllegalStateException("Unknown last column in a forward table row: " + String.join(" ", row));
        return true;
    }

    /** Old method {@code name+desc} to the owners of the call rules that send its calls, super calls included, to a static helper. */
    private java.util.Map<String, java.util.Set<String>> superRisk;

    /**
     * True when a bridge exists for the old method {@code name+desc} and a call rule of a related owner sends calls of it (super calls included) to a
     * static helper: the helper calls the 1.21.1 method virtually, which the bridge answers with the old method again, so super calls need to be marked
     * ({@code SuperCalls}). The owner matters: one stage's BlockEntity.save(tag) row says nothing about another stage's SavedData.save(tag) bridge, and
     * an owner whose super calls an in-place {@code @special} row rewrites never reaches the helper with one.
     */
    boolean superCallNeedsMark(String owner, String name, String desc, Mc1201Hierarchy h) {
        if (superRisk == null) {
            java.util.Set<String> inPlaceSuper = new java.util.HashSet<>();
            for (var e : calls.entrySet()) {
                if (e.getKey().endsWith("@special") && e.getValue().helper().startsWith("=")) inPlaceSuper.add(e.getValue().owner() + "." + e.getValue().name()
                        + e.getValue().desc().substring(0, e.getValue().desc().length() - "@special".length()));
            }
            java.util.Set<String> bridged = new java.util.HashSet<>();
            for (Bridge b : bridges) bridged.add(b.oldName() + b.oldDesc());
            java.util.Map<String, java.util.Set<String>> out = new java.util.HashMap<>();
            for (var e : calls.entrySet()) {
                Call r = e.getValue();
                if (e.getKey().endsWith("@special") || e.getKey().endsWith("@own") || e.getKey().endsWith("@default") || r.helper().startsWith("=")) continue;
                String key = r.name() + r.desc().replace("@virtual", "").replace("@native", "");
                if (bridged.contains(key) && !inPlaceSuper.contains(r.owner() + "." + key)) out.computeIfAbsent(key, k -> new java.util.HashSet<>()).add(r.owner());
            }
            superRisk = out;
        }
        java.util.Set<String> owners = superRisk.get(name + desc);
        if (owners == null) return false;
        for (String o : owners) if (o.equals(owner) || h.isSubclassOf(owner, o) || h.isSubclassOf(o, owner)) return true;
        return false;
    }

    /**
     * The 1.21.1 name of a method or field (owner in the 1.20.1 class name, name already Mojang's). A field is looked up with ":" and its descriptor,
     * a method with its descriptor; the descriptor {@code *} (fields {@code :*}) matches any.
     */
    String renamedMember(String owner, String name, String desc) {
        if (members.isEmpty()) return name;
        String r = members.get(owner + "." + name + desc);
        if (r == null) r = members.get(owner + "." + name + (desc.startsWith(":") ? ":*" : "*"));
        // a bare name (an @Accessor's explicit value: no descriptor) may name a field
        if (r == null && desc.equals("*")) r = members.get(owner + "." + name + ":*");
        if (r == null && desc.equals("*")) r = anyDescriptor(owner, name);
        if (r == null) r = inheritedRename(owner, name, desc);
        return r != null ? r : name;
    }

    /** "owner.name" to the new names of its rows of every descriptor (a bare name's lookup takes them when they agree). */
    private volatile Map<String, Set<String>> byName;

    /**
     * The new name of a bare name ({@code @Accessor("backgroundLocation")}: no descriptor) that rows rename only for a given descriptor (the field row
     * {@code backgroundLocation:Lnet/minecraft/resources/ResourceLocation;}): the rows' new name when every row of that owner and name gives the same one.
     */
    private String anyDescriptor(String owner, String name) {
        Map<String, Set<String>> m = byName;
        if (m == null) {
            m = new HashMap<>();
            for (Map.Entry<String, String> e : members.entrySet()) {
                String key = e.getKey();
                int dot = key.indexOf('.');
                int end = dot + 1;
                while (end < key.length() && "(:*".indexOf(key.charAt(end)) < 0) end++;
                m.computeIfAbsent(key.substring(0, end), k -> new HashSet<>()).add(e.getValue());
            }
            byName = m;
        }
        Set<String> names = m.get(owner + "." + name);
        return names != null && names.size() == 1 ? names.iterator().next() : null;
    }

    /** The old names the member rows rename: the walk over super types starts only for one of them. */
    private volatile Set<String> renamedNames;

    private Set<String> renamedNames() {
        Set<String> n = renamedNames;
        if (n == null) {
            n = new java.util.HashSet<>();
            for (String key : members.keySet()) {
                int dot = key.indexOf('.');
                int end = dot + 1;
                while (end < key.length() && "(:*".indexOf(key.charAt(end)) < 0) end++;
                n.add(key.substring(dot + 1, end));
            }
            renamedNames = n;
        }
        return n;
    }

    /**
     * The row of a Minecraft super type of {@code owner}, for a renamed member reached through a Minecraft subclass: 1.20.1 code names the class it
     * reads the member through ({@code IntegratedServer.tickTimes} is MinecraftServer's {@code tickTimesNanos}, {@code BlockState.spawnParticlesOnBreak}
     * BlockStateBase's {@code spawnTerrainParticles}), the rows the class that declares it. Null for a mod class (Mc1201Migration follows those), and
     * never past a class that still declares the old name in 1.21.1: that member keeps its name.
     */
    private String inheritedRename(String owner, String name, String desc) {
        if (owner == null || members.isEmpty() || !renamedNames().contains(name)) return null;
        List<String> supers = Mc1201Hierarchy.minecraftSupersOf(owner);
        if (supers.isEmpty() || declaresIn1211(owner, name, desc)) return null;
        for (String s : supers) {
            String r = members.get(s + "." + name + desc);
            if (r == null) r = members.get(s + "." + name + (desc.startsWith(":") ? ":*" : "*"));
            if (r == null && desc.equals("*")) r = members.get(s + "." + name + ":*");
            if (r == null && desc.equals("*")) r = anyDescriptor(s, name);
            if (r != null) return r;
            if (declaresIn1211(s, name, desc)) return null;
        }
        return null;
    }

    /** Whether the 1.21.1 class declares a member of that old name (desc as in {@link #renamedMember}; {@code *} and {@code :*} match any). */
    private static boolean declaresIn1211(String owner, String name, String desc) {
        McMembers1201.Members m = McMembers1201.get(owner);
        if (m == null) return false;
        if (desc.startsWith(":")) {
            if (!desc.equals(":*")) return m.fields().contains(name + desc);
            for (String f : m.fields()) if (f.startsWith(name + ":")) return true;
            return false;
        }
        if (!desc.equals("*")) return m.methods().contains(name + desc);
        for (String x : m.methods()) if (x.startsWith(name + "(")) return true;
        for (String f : m.fields()) if (f.startsWith(name + ":")) return true;
        return false;
    }

    /** The rows of {@code mc-X.tsv} followed by those of {@code lib-X.tsv} (the 1.20.1 library bridges: same formats, kept in their own files). */
    private static List<String[]> rows(ForwardStage stage, String file, int min) {
        List<String[]> out = rows1(stage, file, min);
        if (file.startsWith("mc-")) {
            for (String[] f : rows1(stage, "lib-" + file.substring(3), min)) {
                if (!fallbackRoots.isEmpty() && (ofFallbackLibrary(f[0]) || file.equals("mc-classes.tsv") && ofFallbackLibrary(f[1]))) continue;
                out.add(f);
            }
        }
        return out;
    }

    /** The layer's interfaces that {@code mark:} and {@code self:} bridge rows of any stage add to mod classes. */
    public static Set<String> markerInterfaces() {
        Set<String> out = new HashSet<>();
        for (ForwardStage stage : ForwardStage.ALL) for (String file : List.of("mc-bridges.tsv", "lib-bridges.tsv")) {
            for (String[] f : rows1(stage, file, 8)) {
                if (f[6].startsWith("mark:") || f[6].startsWith("self:")) out.add(Mc1201Migration.helperClass(f[6].substring(f[6].lastIndexOf(':') + 1)));
            }
        }
        return Set.copyOf(out);
    }

    private static List<String[]> rows1(ForwardStage stage, String file, int min) {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = stage.open(file)) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l = r.readLine(); l != null; l = r.readLine()) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] f = l.strip().split("\t", -1);
                if (f.length < min) throw new IllegalStateException("Corrupt row in " + file + ": " + l);
                out.add(f);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt table " + file, e);
        }
        return out;
    }
}
