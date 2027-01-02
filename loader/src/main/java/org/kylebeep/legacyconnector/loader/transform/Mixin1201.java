package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.CaptureSurrogates;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.Refmaps;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mixins of a Forge 1.20.1 mod, made to survive Minecraft 1.21.1 (milestone 2). A 1.20.1 mixin that cannot apply must never abort the launch (Mixin
 * aborts on a required config, and on an injector whose {@code require} is not met whatever the config says), so the translator:
 * <ul>
 *   <li>moves the names inside annotation strings (the refmap is gone): SRG names to Mojang names, class and member renames of {@code mc-classes.tsv} and
 *       {@code mc-members.tsv} in {@code method}, {@code targets} and {@code @At(target)};</li>
 *   <li>drops the {@code require} of every injector (a miss then injects nothing instead of throwing {@code InjectionError});</li>
 *   <li>drops mixin classes whose targets are all Minecraft/NeoForge classes that do not exist in 1.21.1 (or Forge classes that have no equivalent) from
 *       the config, noting each one;</li>
 *   <li>marks the config {@code required: false} with {@code defaultRequire: 0} and no refmap, so an invalid mixin (missing shadow member, bad accessor) is
 *       logged and skipped.</li>
 * </ul>
 */
final class Mixin1201 {
    static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String LOCAL_CAPTURE = "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;";
    private static final Pattern MEMBER = Pattern.compile("^(L[^;]+;)?([^(:\\s]*)(\\(.*|:.*)?$");

    /** Totals for the report line. */
    /** An invoker re-declared with {@code newDesc}; {@code from[j]} is the old parameter that new parameter j gets. */
    record Reshaped(String newDesc, int[] from, String[] supply) {
        /** One line for another jar of the set ({@code ClassInfo.reshapedInvokers}): new descriptor, the map, the suppliers ("-" for none). */
        String encode() {
            StringBuilder f = new StringBuilder(), s = new StringBuilder();
            for (int i = 0; i < from.length; i++) {
                if (i > 0) { f.append(','); s.append(','); }
                f.append(from[i]);
                s.append(supply[i] == null ? "-" : supply[i]);
            }
            return newDesc + "|" + f + "|" + s;
        }

        static Reshaped decode(String line) {
            String[] p = line.split("\\|", -1);
            String[] fs = p[1].isEmpty() ? new String[0] : p[1].split(",", -1);
            String[] ss = p[2].isEmpty() ? new String[0] : p[2].split(",", -1);
            int[] from = new int[fs.length];
            String[] supply = new String[fs.length];
            for (int i = 0; i < fs.length; i++) {
                from[i] = Integer.parseInt(fs[i]);
                supply[i] = "-".equals(ss[i]) ? null : ss[i];
            }
            return new Reshaped(p[0], from, supply);
        }

        Reshaped(String newDesc, int[] from) {
            this(newDesc, from, new String[from.length]);
        }
    }

    /**
     * A new parameter of a reshaped invoker that no old parameter carries, and the static helper that supplies it ("owner.name"): the 1.19.2
     * {@code addQuads(context, builder, ModelBakery, sprites, state, location)} of a geometry became {@code addQuads(context, builder, ModelBaker, sprites,
     * state)}, and the invoker is called from the mod's own addQuads, inside the bake whose baker {@code Bakery1192} holds.
     */
    static final Map<String, String> INVOKER_SUPPLIERS = Map.of(
            "net/minecraft/client/resources/model/ModelBaker", "org/kylebeep/legacyconnector/v1_19_2/client/model/Bakery1192.baker");

    static final class Stats {
        /** the version the jar was written for: its stages say which classes became interfaces ({@link StageInterfaces}); null when not known */
        String source;
        /** where the installed build of a library keeps a class it moved to another package, the name itself for any other class; null when not known */
        java.util.function.UnaryOperator<String> library;
        int mixinClasses;
        int stringsMoved;
        int adapters;
        int requireRemoved;
        int localsRelaxed;
        final List<String> dropped = new ArrayList<>();
        /** internal names of mixin classes dropped from their configs */
        final Set<String> droppedClasses = new HashSet<>();
        /** internal names of mixin classes the layer made beside a mod's own (each original to its copies), added to the original's config section */
        final Map<String, List<String>> addedClasses = new java.util.HashMap<>();
        /** the mixin classes the layer made beside a mod's own (written with the jar's classes) */
        final List<ClassNode> addedNodes = new ArrayList<>();
        /** copies holding a mixin's moved injectors ({@link Mixin1201#splitMoved}): they keep their shadows while they move ({@code ShadowsToSuper} after) */
        final Set<String> splitCopies = new HashSet<>();
        /** mixins moved by a C row whose method body moved unchanged ({@code =}): internal name to {old target, new target}, for the @At owners */
        final Map<String, String[]> sameBodyMoves = new java.util.HashMap<>();
        /** the target proof and handler re-signing of {@link InjectionRepair} */
        final InjectionRepair.Counts repair = new InjectionRepair.Counts();
        /** stood-in static accessors: "owner.name+desc" of the mixin interface method to the MiscCompat helper that replaces its call sites */
        final Map<String, String> standIns = new java.util.HashMap<>();
        /** stood-in instance accessors: "owner.name+desc" of the interface method to the Round6Compat helper taking the instance */
        final Map<String, String> instanceStandIns = new java.util.HashMap<>();

        /** Whether calls of this mixin interface method ({@code owner.name+desc}) go somewhere else ({@link #redirectStandIns}). */
        boolean standsIn(String key) {
            return standIns.containsKey(key) || instanceStandIns.containsKey(key) || retypedAccessors.containsKey(key) || staticInvokers.containsKey(key)
                    || ctorStandIns.containsKey(key) || reshapedInvokers.containsKey(key) || resignedAccessors.containsKey(key);
        }
        /**
         * stood-in instance accessor interfaces: internal name to what {@code instanceof} of the interface becomes once it leaves its config, the accessor's
         * target class or "helperOwner#helper", a static {@code (Object)Z} test ({@link #STAND_IN_INSTANCE_TESTS})
         */
        final Map<String, String> standInInstanceTests = new java.util.HashMap<>();
        /** instance invokers of a static Minecraft method 1.21.1 dropped: "owner.name+desc" to "helperOwner#helper" (the receiver is dropped at the call site) */
        final Map<String, String> staticInvokers = new java.util.HashMap<>();
        /**
         * static constructor invokers whose constructor row rewrites the call in place ({@code =args}): "owner.name+desc" of the interface method to the body
         * (original descriptor, the 1.21.1 constructor call) that each calling class gets as a private static bridge ({@link Mixin1201#redirectStandIns})
         */
        final Map<String, MethodNode> ctorStandIns = new java.util.HashMap<>();
        /** invokers re-declared for the 1.21.1 shape of their target: "owner.name+oldDesc" to the new descriptor and, per new parameter, the old one it takes */
        final Map<String, Reshaped> reshapedInvokers = new java.util.HashMap<>();
        /** accessors of retyped fields: "owner.name+desc" of the interface method to the field's $get$ / $set$ helper row ({@link #standInRetypedAccessors}) */
        final Map<String, Retyped> retypedAccessors = new java.util.HashMap<>();
        /** accessor interfaces of peer jars that left their config with their last accessor: casts to them go, as for this jar's own dropped ones */
        final Set<String> peerInterfacesGone = new HashSet<>();
        /** accessor/invoker interfaces dropped as a whole, by name: their callers must not name them any more ({@link DroppedAccessors1201}) */
        final Map<String, DroppedAccessors1201.Dropped> droppedAccessors = new java.util.TreeMap<>();
        /** "owner.name+desc" of accessors and invokers taken off their interface because 1.21.1 lacks what they reach */
        final Set<String> removedAccessors = new HashSet<>();
        /** accessors re-signed to their field's compatible 1.21.1 type ({@link #resignCompatibleAccessors}): "owner.name+oldDesc" to the new descriptor */
        final Map<String, String> resignedAccessors = new java.util.HashMap<>();
        /** getters re-signed to a wider field type whose value is always their old type ({@link #FIELD_VALUES}): "owner.name+oldDesc" to the class to cast back to */
        final Map<String, String> resignedCasts = new java.util.HashMap<>();
        /** accessors and invokers named like a method of their target ({@link AccessorNames1201}): "owner.name+desc" to the new name */
        final Map<String, String> renamedAccessors = new java.util.HashMap<>();
        /** the interfaces of other jars' interfaces this jar calls: an accessor is also called through one that extends its own */
        final Map<String, List<String>> peerParents = new java.util.HashMap<>();
        /** member renames applied from the tables (the "renamed" class of the proof) */
        int membersRenamed;
        /** selectors spelled in non-Mojang names, read through the jar's refmap ({@link #refmapSpelling}) */
        int refmapSpellings;
        int shadowsRetargeted;
        int unusedShadowsRemoved;
        /** members and classes removed because they mention a class that does not exist at run time ({@link MixinMissingRefs1201}), one report line each */
        final List<String> refDropped = new ArrayList<>();
        /** old descriptors from the jar's refmaps (mixin class to annotation string to descriptor), set by the transformer before the classes are processed */
        Map<String, Map<String, String>> refmaps = Map.of();
        /** the whole refmap values (mixin class to annotation string to SRG member text), for accessors/invokers whose name is implied by the handler's name */
        Map<String, Map<String, String>> refmapNames = Map.of();
        /** The Forge member rename of a selector's or {@code @At} target's member (owner, name, descriptor text or empty), null for none; null when unknown. */
        ForgeMembers forgeMembers;

        interface ForgeMembers {
            String rename(String owner, String name, String rest);
        }
        /** the jar's mixin classes by name, set by the transformer (a mixin extending another mixin of the jar) */
        Map<String, ClassNode> jarMixins = Map.of();

        /** The targets of a mixin class of the jar, moved by the class table as its own processing moves them; null for another class. */
        java.util.function.Function<String, List<String>> parentMixinTargets(Mc1201Tables t) {
            return name -> {
                ClassNode parent = jarMixins.get(name);
                AnnotationNode a = parent == null ? null : find(parent.invisibleAnnotations, MIXIN);
                if (parent != null && a == null) a = find(parent.visibleAnnotations, MIXIN);
                if (a == null) return null;
                List<String> out = new ArrayList<>();
                for (String target : targets(a)) {
                    String moved = t.classes.get(target);
                    out.add(moved != null && !moved.startsWith("org/kylebeep/") ? moved : target);
                }
                return out;
            };
        }

        /**
         * What the proof dropped, for the run-time degraded summary: line 1 the one-line summary (counts and the first targets), then one line per dropped
         * injection / injection point / mixin class. Null when nothing was dropped.
         */
        String droppedSummary() {
            int n = repair.dropped + repair.atDropped + dropped.size() + refDropped.size();
            // neutralised: a member that answers a default (a loss); rerouted: a shadow whose accesses go through the migration helpers, as the same
            // access does in any other class (no loss: listed in its own bucket, the run-time summary does not count it)
            List<String> neutralised = new ArrayList<>();
            List<String> rerouted = new ArrayList<>();
            for (String note : repair.notes) {
                if (note.contains("answers a default")) neutralised.add(note);
                else if (note.contains("goes through the migration help")) rerouted.add(note);
            }
            // covered: a hook of a gone target whose work 1.21.1 does itself (a covered row with its proof): listed, never counted as a loss
            List<String> covered = new ArrayList<>();
            for (String c : repair.coveredTargets) covered.add(c.replace((char) 9, (char) 32));
            if (n == 0 && neutralised.isEmpty() && rerouted.isEmpty() && covered.isEmpty()) return null;
            if (n == 0) {   // no drop (the offline audit reads the members; the run-time summary skips the file's first line when it has no counts)
                StringBuilder only = new StringBuilder("0 mixin injection(s) dropped; ").append(neutralised.size()).append(" member(s) neutralised; ")
                        .append(rerouted.size()).append(" shadow(s) rerouted through helpers")
                        .append(covered.isEmpty() ? "" : "; " + covered.size() + " injection(s) covered by 1.21.1")
                        .append((char) 10);
                for (String note : neutralised) only.append("neutralised ").append(note).append((char) 10);
                for (String note : rerouted) only.append("rerouted ").append(note).append((char) 10);
                for (String c : covered) only.append("covered ").append(c).append((char) 10);
                return only.toString();
            }
            List<String> first = new ArrayList<>();
            for (String d : repair.droppedTargets) {
                String t = d.split("	", -1)[1];
                if (!first.contains(t) && first.size() < 3) first.add(t);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(repair.dropped).append(" mixin injection(s), ").append(repair.atDropped).append(" injection point(s) and ").append(dropped.size())
                    .append(" mixin class(es) were dropped at translation (their 1.20.1 target no longer exists or changed shape in 1.21.1); that part of the mod does nothing");
            if (!first.isEmpty()) sb.append(", e.g. ").append(String.join(", ", first));
            sb.append((char) 10);
            for (String d : repair.droppedTargets) sb.append(d.replace((char) 9, (char) 32)).append((char) 10);
            for (String d : dropped) sb.append("class ").append(d).append((char) 10);
            for (String d : refDropped) sb.append(d).append((char) 10);
            for (String note : neutralised) sb.append("neutralised ").append(note).append((char) 10);
            for (String note : rerouted) sb.append("rerouted ").append(note).append((char) 10);
            for (String c : covered) sb.append("covered ").append(c).append((char) 10);
            if (!refDropped.isEmpty()) sb.append(refDropped.size()).append(" member(s)/class(es) mention a class that does not exist at run time (a library API generation the installed library lacks) and were removed").append((char) 10);
            return sb.toString();
        }

        String summary() {
            return mixinClasses + " mixin class(es), " + stringsMoved + " annotation name(s) moved to 1.21.1, " + requireRemoved + " injector requirement(s) relaxed, " + localsRelaxed + " local capture(s) set to FAILSOFT (a vanilla method whose locals changed skips that injection with a Mixin warning naming the mod's mixin), " + dropped.size()
                    + " mixin(s) dropped (target missing in 1.21.1); target proof: " + repair.summary() + ", " + membersRenamed + " member name(s) renamed, " + (refmapSpellings > 0 ? refmapSpellings + " selector(s) in non-Mojang names read through the refmap, " : "") + shadowsRetargeted + " inherited @Shadow field(s) retargeted to the declaring superclass, " + unusedShadowsRemoved + " @Shadow member(s) 1.21.1 lacks removed (unused, or with the injectors that used them), " + refDropped.size() + " mixin member(s)/class(es) removed for a reference to a class missing at run time";
        }
    }

    private Mixin1201() {}

    static boolean isMixin(ClassNode node) {
        return find(node.invisibleAnnotations, MIXIN) != null || find(node.visibleAnnotations, MIXIN) != null;
    }

    static AnnotationNode find(List<AnnotationNode> list, String desc) {
        if (list != null) for (AnnotationNode a : list) if (desc.equals(a.desc)) return a;
        return null;
    }

    /** A class dropped from its config stays in the jar: without {@code @Mixin} it is a plain class, so a later load of it (Mixin: "Illegal classload request for accessor mixin") cannot fail. */
    static void stripMixinMarker(ClassNode node) {
        // kept under another name: a class a config's plugin lists by itself has to come back as an empty mixin when the jar still refers to it
        for (List<AnnotationNode> list : Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list != null) for (AnnotationNode a : list) if (MIXIN.equals(a.desc)) a.desc = GIVEN_UP;
        }
    }

    /** What {@code @Mixin} of a given-up class is renamed to. */
    static final String GIVEN_UP = "Lorg/kylebeep/legacyconnector/GivenUpMixin;";

    /**
     * The given-up class as a mixin that does nothing: no members, its targets named softly (a target 1.21.1 lacks is a warning then). Null when the class was
     * not a mixin given up by this translation.
     */
    static byte[] emptyMixin(byte[] bytes) {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE);
        AnnotationNode mark = find(node.invisibleAnnotations, GIVEN_UP);
        if (mark == null) mark = find(node.visibleAnnotations, GIVEN_UP);
        if (mark == null) return null;
        List<Object> targets = new ArrayList<>();
        Object priority = null;
        for (int i = 0; mark.values != null && i < mark.values.size(); i += 2) {
            Object key = mark.values.get(i), value = mark.values.get(i + 1);
            if (key.equals("value") && value instanceof List<?> l) for (Object type : l) targets.add(((org.objectweb.asm.Type) type).getClassName());
            else if (key.equals("targets") && value instanceof List<?> l) targets.addAll(l);
            else if (key.equals("priority")) priority = value;
        }
        mark.desc = MIXIN;
        mark.values = new ArrayList<>(List.of("targets", targets));
        if (priority != null) mark.values.addAll(List.of("priority", priority));
        node.superName = "java/lang/Object";
        node.signature = null;
        node.interfaces = new ArrayList<>();
        node.methods = new ArrayList<>();
        node.fields = new ArrayList<>();
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /**
     * Gives a mixin up for one thing 1.21.1 lacks. The interfaces it adds to its target stay when the rest of the class can stand without that thing
     * ({@link MixinInterfaceParts}): the mod casts every object of the target to them, so losing them with the mixin made each cast throw a
     * ClassCastException. True when the whole class goes.
     */
    private static boolean giveUp(ClassNode node, List<String> targets, Mc1201Hierarchy h, Stats st, String why) {
        if (keepInterfaces(node, targets, h)) {
            st.dropped.add(node.name + " (" + why + "; the interfaces it adds stay: " + String.join(", ", node.interfaces) + ")");
            return false;
        }
        st.dropped.add(node.name + " (" + why + ")");
        st.droppedClasses.add(node.name);
        DroppedAccessors1201.remember(node, targets, st.droppedAccessors);
        stripMixinMarker(node);
        return true;
    }

    private static final String FORGE_WRAPPER = "net.minecraftforge.registries.NamespacedWrapper";

    /**
     * Forge 1.20.1's registry was {@code NamespacedWrapper}, a subclass of {@code MappedRegistry}; 1.21.1's registry is {@code MappedRegistry} itself. A
     * mixin that does nothing but hook the wrapper's two named {@code getHolder} lookups moves there. Its selectors are written with their new owner, so
     * the jar's refmap (which names the wrapper) has no say. A mixin with anything else in it is left as it is. True when it moved.
     */
    static boolean retargetNamespacedWrapper(ClassNode node) {
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null || mixin.values == null) return false;
        List<?> targets = null;
        int at = -1;
        for (int i = 0; i < mixin.values.size(); i += 2) {
            if ("value".equals(mixin.values.get(i))) return false;
            if ("targets".equals(mixin.values.get(i)) && mixin.values.get(i + 1) instanceof List<?> l) {
                targets = l;
                at = i + 1;
            }
        }
        if (targets == null || !targets.equals(List.of(FORGE_WRAPPER))) return false;
        if (!node.fields.isEmpty() || node.interfaces != null && !node.interfaces.isEmpty()) return false;
        if (!"net/minecraft/core/MappedRegistry".equals(node.superName) && !"java/lang/Object".equals(node.superName)) return false;
        java.util.Map<AnnotationNode, List<String>> selectors = new java.util.LinkedHashMap<>();
        for (MethodNode m : node.methods) {
            if (m.name.startsWith("<") || (m.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) != 0) continue;
            int hooks = 0;
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (l == null) continue;
                for (AnnotationNode a : l) {
                    if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/") && !org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) {
                        return false; // @Shadow, @Overwrite, @Unique ...
                    }
                    if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                    int k = a.values == null ? -1 : a.values.indexOf("method");
                    if (k < 0 || !(a.values.get(k + 1) instanceof List<?> named) || named.isEmpty()) return false;
                    List<String> moved = new ArrayList<>();
                    for (Object n : named) {
                        String s = (String) n;
                        String desc = s.startsWith("getHolder(") ? s.substring("getHolder".length()) : s.startsWith("m_203636_(") ? s.substring("m_203636_".length()) : null;
                        if (desc == null) return false;
                        moved.add("Lnet/minecraft/core/MappedRegistry;getHolder" + desc);
                    }
                    selectors.put(a, moved);
                    hooks++;
                }
            }
            if (hooks == 0) return false; // a method that would be merged into the registry
        }
        if (selectors.isEmpty()) return false;
        selectors.forEach((a, moved) -> a.values.set(a.values.indexOf("method") + 1, moved));
        mixin.values.set(at, new ArrayList<>(List.of("net.minecraft.core.MappedRegistry")));
        // a mixin may extend its target's super class, not its target
        if ("net/minecraft/core/MappedRegistry".equals(node.superName)) {
            node.superName = "net/neoforged/neoforge/registries/BaseMappedRegistry";
            node.signature = null;
        }
        return true;
    }

    /** Reduces the mixin class to the interfaces it adds; false, with the class unchanged, when none can stay. */
    static boolean keepInterfaces(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 || node.interfaces == null || node.interfaces.isEmpty() || targets.size() != 1) return false;
        ClassNode reduced = new ClassNode();
        node.accept(reduced);
        // a super class the target no longer has goes too, when what is kept uses nothing of it
        String parent = lostSuperClass(node, targets, h) == null ? null : node.superName;
        if (parent != null) reduced.superName = "java/lang/Object";
        if (!MixinInterfaceParts.reduce(reduced, new HostClasses(h))) return false;
        if (parent != null) {
            reduced.superName = parent;
            if (!reparentSplitCopy(reduced)) return false;
        }
        node.superName = reduced.superName;
        node.interfaces = reduced.interfaces;
        node.methods = reduced.methods;
        node.fields = reduced.fields;
        resolveDefaultConflicts(node, targets.get(0), h);
        return true;
    }

    /** The 1.21.1 game classes and the classes of the jar, as {@link MixinInterfaceParts} asks for them. */
    private record HostClasses(Mc1201Hierarchy h) implements MixinInterfaceParts.Classes {
        @Override
        public org.kylebeep.legacyconnector.loader.shim.ClassInfo target(String name) {
            McMembers1201.Members all = McMembers1201.get(name);
            if (all == null || !Boolean.FALSE.equals(Mc1201Hierarchy.minecraftIsInterface(name))) return null;
            List<String> supers = h.supers(name);
            var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(name, supers.isEmpty() ? null : supers.get(0), List.of(), org.objectweb.asm.Opcodes.ACC_PUBLIC);
            McMembers1201.Members hidden = McMembers1201.hidden(name);
            for (String m : all.methods()) {
                info.methods.put(m, (hidden != null && hidden.methods().contains(m) ? 0 : org.objectweb.asm.Opcodes.ACC_PUBLIC)
                        | (Boolean.TRUE.equals(McMembers1201.isStatic(name, m)) ? org.objectweb.asm.Opcodes.ACC_STATIC : 0));
            }
            return info;
        }

        @Override
        public org.kylebeep.legacyconnector.loader.shim.ClassInfo find(String name) {
            ClassNode own = h.modClass(name);
            // another jar's class is only known in part here, so nothing is concluded from it
            return own != null ? org.kylebeep.legacyconnector.loader.shim.ClassInfo.of(own) : target(name);
        }

        @Override
        public boolean hasField(org.kylebeep.legacyconnector.loader.shim.ClassInfo target, String name, String desc) {
            return Boolean.TRUE.equals(hasMember(target.name, name + ":" + desc, false, h, new HashSet<>()));
        }
    }

    /** Mixins into a native library's classes against the installed build ({@link LibraryMixinFit1201}); true when the whole mixin class was given up. */
    private static boolean libraryTargets(ClassNode node, List<String> targets, Mc1201Hierarchy h, Stats st) {
        LibraryMixinFit1201.pickOverloads(node, targets);
        for (String moved : LibraryMixinFit1201.followCalls(node, targets)) st.repair.notes.add("Mixin " + node.name + ": " + moved);
        for (String saved : LibraryMixinFit1201.salvageOverwrites(node, targets)) st.repair.notes.add("Mixin " + node.name + ": " + saved);
        String misfit = LibraryMixinFit1201.misfit(node, targets);
        if (misfit != null) {
            st.dropped.add(node.name + " (" + misfit + ")");
            st.droppedClasses.add(node.name);
            stripMixinMarker(node);
            return true;
        }
        String goneClass = LibraryMixinFit1201.goneClass(targets, h);
        if (goneClass != null) st.dropped.add(node.name + " (target " + goneClass + " is not" + LibraryMixinFit1201.INSTALLED + ")");
        for (String gone : LibraryMixinFit1201.gone(node, targets)) {
            String[] f = gone.split("\t", -1);
            st.repair.dropped++;
            st.repair.droppedTargets.add("method\t" + f[0] + "\tthe hook of " + node.name + " " + f[2] + LibraryMixinFit1201.INSTALLED + "\t" + f[1]);
        }
        for (String member : LibraryMixinFit1201.trimAccessors(node, targets)) {
            st.repair.dropped++;
            st.repair.droppedTargets.add("method\t" + member + "\tthe accessor of " + node.name + " has no such member" + LibraryMixinFit1201.INSTALLED + "\tAccessor;");
        }
        return false;
    }

    /** Fixes the annotations of one class (already renamed to Mojang class names); records it in {@code st} when it must be dropped from its config. */
    static int apply(ClassNode node, Map<String, String> srg, Mc1201Hierarchy h, Mc1201Tables t, Stats st) {
        return apply(node, srg, h, t, st, java.util.function.UnaryOperator.identity());
    }

    /** {@code forge}: the transformer's class mapping, for the Forge owners a selector spells out ({@code Lnet/minecraftforge/common/ForgeHooks;name}). */
    static int apply(ClassNode node, Map<String, String> srg, Mc1201Hierarchy h, Mc1201Tables t, Stats st, java.util.function.UnaryOperator<String> forge) {
        if (retargetNamespacedWrapper(node)) {
            st.repair.notes.add("Mixin " + node.name + ": its getHolder hooks of Forge's NamespacedWrapper apply to the game's registry (MappedRegistry)");
        }
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (l != null) for (AnnotationNode a : l) if (org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) st.stringsMoved += Refmaps.specs(a);
            }
        }
        movedNamesThroughRefmap(node, st, srg);
        moveWhole(node, st, srg);
        moveWithin(node, st, srg);
        ClassNode moved = splitMoved(node, st, srg, h::supers);
        int changed = resolveShadowAliases(node, targetsOf(node), h, st.repair.notes);
        changed += applyOne(node, srg, h, t, st, forge) + guardDataFix(node, st) + guardLootHooks(node, st);
        changed += inheritedOverrides(node, h, st);
        changed += org.kylebeep.legacyconnector.loader.transform.mixin1201.ConstructorPreSuper.apply(node, targetsOf(node), st.repair.notes);
        changed += org.kylebeep.legacyconnector.loader.transform.mixin1201.StaticClash.apply(node, targetsOf(node), McMembers1201::isStatic, st.repair.notes);
        changed += org.kylebeep.legacyconnector.loader.transform.mixin1201.StaticClash.shadows(node, targetsOf(node), McMembers1201::isStatic, st.repair.notes);
        // last: a mixin that was given up must not leave an added one behind
        if (!st.droppedClasses.contains(node.name)) changed += InheritedAccessors1201.apply(node, targetsOf(node), h, st);
        if (moved == null) return changed;
        String from = targetsOf(moved).get(0);
        List<String> selectors = movedSelectors(moved);
        applyOne(moved, srg, h, t, st, forge);
        guardDataFix(moved, st);
        guardLootHooks(moved, st);
        inheritedOverrides(moved, h, st);
        org.kylebeep.legacyconnector.loader.transform.mixin1201.ConstructorPreSuper.apply(moved, targetsOf(moved), st.repair.notes);
        org.kylebeep.legacyconnector.loader.transform.mixin1201.StaticClash.apply(moved, targetsOf(moved), McMembers1201::isStatic, st.repair.notes);
        org.kylebeep.legacyconnector.loader.transform.mixin1201.StaticClash.shadows(moved, targetsOf(moved), McMembers1201::isStatic, st.repair.notes);
        String refused = st.droppedClasses.remove(moved.name) || targetsOf(moved).equals(List.of(from)) ? "they could not be moved"
                : movedSelectors(moved).isEmpty() ? "the translation dropped them (see its notes)"
                : org.kylebeep.legacyconnector.loader.transform.mixin1201.ShadowsToSuper.rewrite(moved, from, targetsOf(moved), h::supers);
        if (refused == null) org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.shareFields(node, moved, from);
        if (refused != null) {
            st.dropped.add(node.name + " (its injectors of " + String.join(", ", selectors) + " target methods 1.21.1 moved to another class, but "
                    + refused + "; they are left out, its other injectors apply)");
            return changed + 1;
        }
        st.addedNodes.add(moved);
        st.addedClasses.computeIfAbsent(node.name, k -> new ArrayList<>()).add(moved.name);
        st.repair.notes.add("Mixin " + node.name + ": its injectors of " + String.join(", ", movedSelectors(moved)) + " moved with their methods to "
                + String.join(", ", targetsOf(moved)) + " (copy " + moved.name + "); its other injectors stay on " + from);
        return changed + 1;
    }

    /**
     * A {@code @Shadow} field under a name the target does not have, with an {@code aliases} entry it does have (a mod's {@code outerThis} for
     * {@code this$0}, as Mixin resolves it): the field and the mixin's accesses take that name, before anything judges the shadow as missing.
     * Returns the number of fields renamed.
     */
    static int resolveShadowAliases(ClassNode node, List<String> targets, Mc1201Hierarchy h, List<String> notes) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        int renamed = 0;
        for (FieldNode f : node.fields) {
            AnnotationNode shadow = find(f.visibleAnnotations, SHADOW);
            if (shadow == null) shadow = find(f.invisibleAnnotations, SHADOW);
            if (shadow == null || shadow.values == null || shadow.values.contains("prefix")) continue;
            int at = shadow.values.indexOf("aliases");
            if (at < 0 || !(shadow.values.get(at + 1) instanceof List<?> aliases)) continue;
            if (!Boolean.FALSE.equals(hasMember(target, f.name + ":" + f.desc, false, h, new java.util.HashSet<>()))) continue;
            for (Object alias : aliases) {
                if (!(alias instanceof String name) || node.fields.stream().anyMatch(o -> o != f && o.name.equals(name))
                        || !Boolean.TRUE.equals(hasMember(target, name + ":" + f.desc, false, h, new java.util.HashSet<>()))) continue;
                for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(node.name) && fi.name.equals(f.name) && fi.desc.equals(f.desc)) fi.name = name;
                }
                notes.add("Mixin " + node.name + ": shadow field " + f.name + " is " + target + "'s " + name + " (its alias)");
                f.name = name;
                shadow.values.remove(at + 1);
                shadow.values.remove(at);
                renamed++;
                break;
            }
        }
        return renamed;
    }

    /**
     * A {@code @Shadow} of a local an anonymous class captured ({@code val$data}) keeps the name players have and gets the one of a development game as
     * its alias ({@link CompilerNames1201}): Mixin takes the alias only where the target lacks the name. Returns the number of aliases added.
     */
    static int aliasCapturedShadows(ClassNode node, List<String> targets) {
        int added = 0;
        for (FieldNode f : node.fields) {
            if (!f.name.startsWith("val$")) continue;
            AnnotationNode shadow = find(f.visibleAnnotations, SHADOW);
            if (shadow == null) shadow = find(f.invisibleAnnotations, SHADOW);
            if (shadow == null) continue;
            for (String target : targets) {
                String other = CompilerNames1201.recompiledField(target, f.name, f.desc);
                if (other == null) continue;
                if (shadow.values == null) shadow.values = new ArrayList<>();
                int at = shadow.values.indexOf("aliases");
                List<Object> aliases = new ArrayList<>();
                if (at >= 0) aliases.addAll((List<?>) shadow.values.get(at + 1));
                if (aliases.contains(other)) continue;
                aliases.add(other);
                if (at >= 0) shadow.values.set(at + 1, aliases);
                else {
                    shadow.values.add("aliases");
                    shadow.values.add(aliases);
                }
                added++;
            }
        }
        return added;
    }

    /**
     * The injectors of a method of which 1.21.1 moved a part to another method of the same class (C rows whose new owner is the old one:
     * {@code SignEditScreen.render} takes the sign's texture in {@code renderSignBackground}): each selector is renamed on its own, so the mixin keeps its
     * shadows and its other injectors. An injector whose locals the row does not vouch for stays as it is and is judged like any other. Returns the
     * number of injectors moved.
     */
    static int moveWithin(ClassNode node, Stats st, Map<String, String> srg) {
        List<String> targets = targetsOf(node);
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        List<String[]> all = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movedMethods(target);
        if (all == null) return 0;
        List<String[]> rows = new ArrayList<>();
        for (String[] r : all) if (r[1].equals(target)) rows.add(r);
        if (rows.isEmpty()) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                    List<String> selectors = org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a), names = new ArrayList<>();
                    for (String s : selectors) {
                        String bare = unowned(s, targets);
                        int paren = bare.indexOf('(');
                        String[] row = movedRow(rowsAt(rows, a), srgName(paren < 0 ? bare : bare.substring(0, paren), srg), paren < 0 ? null : bare.substring(paren), m.desc);
                        boolean safe = row != null && row.length > 3 && ("=".equals(row[2]) || "locals".equals(row[2]) || localReach(a, m, row[2]) == null);
                        String name = safe ? row[3] : s;
                        if (!names.contains(name)) names.add(name);
                    }
                    if (names.equals(selectors)) continue;
                    for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, new ArrayList<Object>(names));
                    st.repair.notes.add("Mixin " + node.name + "." + m.name + ": the part of " + String.join(", ", selectors) + " it hooks is in " + String.join(", ", names)
                            + " of the same class in 1.21.1; the injection follows it");
                    n++;
                }
            }
        }
        return n;
    }

    /** Retargets a mixin of a class the layer has a stand-in of the old shape for ({@link org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap#wholeClass}). */
    static boolean moveWhole(ClassNode node, Stats st, Map<String, String> srg) {
        List<String> targets = targetsOf(node);
        if (targets.size() != 1) return false;
        List<String[]> rows = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.wholeClass(targets.get(0));
        if (rows == null) return false;
        String standIn = null;
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                    for (String n : org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a)) {
                        String bare = unowned(n, targets);
                        int paren = bare.indexOf('(');
                        String[] row = movedRow(rowsAt(rows, a), srgName(paren < 0 ? bare : bare.substring(0, paren), srg), paren < 0 ? null : bare.substring(paren), m.desc);
                        if (row != null) standIn = row[1];
                    }
                }
            }
        }
        if (standIn == null) return false;
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if ("value".equals(mixin.values.get(i))) mixin.values.set(i + 1, new ArrayList<>(List.of(Type.getObjectType(standIn))));
            else if ("targets".equals(mixin.values.get(i))) mixin.values.set(i + 1, new ArrayList<>(List.of(standIn)));
        }
        st.repair.notes.add("Mixin " + node.name + ": written for an old shape of " + targets.get(0) + "; it targets the layer's stand-in of it, " + standIn);
        return true;
    }

    /**
     * The overrides the injections of {@code node} need in a class that only inherits their target method in 1.21.1 (a 1.16 mod's {@code @Inject} at the
     * head of {@code Boat.hurt}, which 1.21.1's Boat inherits from {@code VehicleEntity}): Mixin injects only into methods a class declares, so the layer
     * adds, beside the mod's mixin and in its config section, a mixin of that class whose only member is a public override calling the inherited method.
     * Mixin merges every mixin's methods into a class before any injector of it runs, so the mod's injector finds the override whatever the order of the
     * two; a second such override of the same method (another mod's) is an identical body. Only injections at the method's edges are kept for it
     * ({@link InjectionRepair#inheritedOverride}): an override that only calls the inherited method has a head and a return, nothing else.
     */
    /** Marker of a generated mixin whose target gets copies of inherited bodies at run time (LegacyMixinPlugin; values: name+desc). */
    public static final String INHERITED_BODIES = "Lorg/kylebeep/legacyconnector/mixinplugin/InheritedBodies;";

    static int inheritedOverrides(ClassNode node, Mc1201Hierarchy h, Stats st) {
        // target class -> methods (name+desc) to add, in the order met
        Map<String, java.util.LinkedHashSet<String>> wanted = new java.util.LinkedHashMap<>();
        // target class -> methods whose inherited body the class gets a copy of at run time (injections inside the body)
        Map<String, java.util.LinkedHashSet<String>> copies = new java.util.LinkedHashMap<>();
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    String o = org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.inheritedOverride(a);
                    if (o == null) continue;
                    String[] f = o.split("\t");
                    String target = f[0];
                    int dot = target.indexOf('.');
                    String md = target.substring(dot + 1);
                    if (f.length > 2 && InjectionRepair.COPY.equals(f[2])) copies.computeIfAbsent(target.substring(0, dot), k -> new java.util.LinkedHashSet<>()).add(md);
                    else wanted.computeIfAbsent(target.substring(0, dot), k -> new java.util.LinkedHashSet<>()).add(md);
                }
            }
        }
        // a copy of the body also has the head and the returns: it replaces the super call for the same method
        for (var e : copies.entrySet()) {
            java.util.LinkedHashSet<String> calls = wanted.get(e.getKey());
            if (calls != null) calls.removeAll(e.getValue());
            wanted.computeIfAbsent(e.getKey(), k -> new java.util.LinkedHashSet<>());
        }
        int made = 0;
        for (var e : wanted.entrySet()) {
            String owner = e.getKey();
            List<String> up = h.supers(owner);
            if (up.isEmpty()) continue;
            String superName = up.get(0);
            ClassNode c = new ClassNode();
            c.version = Math.max(node.version, Opcodes.V17);
            c.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT;
            c.name = node.name + "$LcInherited" + (made + 1);
            c.superName = superName;
            c.interfaces = new ArrayList<>();
            AnnotationNode mixin = new AnnotationNode(MIXIN);
            mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(owner)))));
            c.invisibleAnnotations = new ArrayList<>(List.of(mixin));
            java.util.LinkedHashSet<String> bodies = copies.getOrDefault(owner, new java.util.LinkedHashSet<>());
            if (!bodies.isEmpty()) {
                // read by LegacyMixinPlugin before Mixin applies anything to the class: it adds each method with a copy of the body the class inherits
                AnnotationNode marker = new AnnotationNode(INHERITED_BODIES);
                marker.values = new ArrayList<>(List.of("value", new ArrayList<>(bodies)));
                c.invisibleAnnotations.add(marker);
            }
            for (String md : e.getValue()) {
                int paren = md.indexOf('(');
                String name = md.substring(0, paren), desc = md.substring(paren);
                MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
                m.visitCode();
                m.visitVarInsn(Opcodes.ALOAD, 0);
                int slot = 1;
                for (Type a : Type.getArgumentTypes(desc)) {
                    m.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
                    slot += a.getSize();
                }
                // invokespecial on the direct superclass resolves upwards from there: the method the class inherited
                m.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, name, desc, false);
                m.visitInsn(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN));
                m.visitMaxs(slot + 1, slot);
                m.visitEnd();
                c.methods.add(m);
            }
            st.addedNodes.add(c);
            st.addedClasses.computeIfAbsent(node.name, k -> new ArrayList<>()).add(c.name);
            if (!e.getValue().isEmpty())
                st.repair.notes.add("Mixin " + node.name + ": " + owner + " only inherits " + String.join(", ", e.getValue()) + " in 1.21.1; an override calling the"
                        + " inherited method is added there (mixin " + c.name + ") so its injections at the method's edges apply");
            if (!bodies.isEmpty())
                st.repair.notes.add("Mixin " + node.name + ": " + owner + " only inherits " + String.join(", ", bodies) + " in 1.21.1; mixin " + c.name
                        + " gives it a copy of the inherited body at run time, so its injections inside the body apply");
            made++;
        }
        return made;
    }

    /** The layer's stand-ins of the loot data: a legacy hook there must never empty the loot tables after it ({@link #guardLootHooks}). */
    static final Set<String> LOOT_STAND_INS = Set.of("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData");

    /**
     * Each {@code @Inject} handler (void) of a mixin whose targets are all loot stand-ins ({@link #LOOT_STAND_INS}: 1.19.2's LootTables, 1.20.1's
     * LootDataManager) runs in a try/catch ({@code LootHookGuard1201}): when its first parameter is the tables' JSON map, a deep copy is taken before the body,
     * and when the body throws the map is put back from it; the failure is logged once per handler with the mod's mixin, and the load goes on. Other
     * injectors (a @Redirect of the parse loop) are left as they are: skipping their work would drop tables; the stand-in's own fallback covers them.
     * Returns the number guarded.
     */
    static int guardLootHooks(ClassNode node, Stats st) {
        List<String> targets = targetsOf(node);
        if (targets.isEmpty() || !LOOT_STAND_INS.containsAll(targets)) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            boolean inject = false;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (AnnotationNode a : list) inject |= "Lorg/spongepowered/asm/mixin/injection/Inject;".equals(a.desc);
            }
            if (!inject || m.instructions.size() == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) continue;
            if (!Type.getReturnType(m.desc).equals(Type.VOID_TYPE)) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            boolean isStatic = (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0;
            int first = isStatic ? 0 : 1;
            boolean map = args.length > 0 && args[0].getSort() == Type.OBJECT && args[0].getInternalName().equals("java/util/Map");
            int snap = m.maxLocals;
            m.maxLocals = snap + 1;
            String guard = "org/kylebeep/legacyconnector/v1_20_1/migrate/LootHookGuard1201";
            org.objectweb.asm.tree.InsnList before = new org.objectweb.asm.tree.InsnList();
            if (map) {
                before.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, first));
                before.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, guard, "snapshot", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            } else before.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL));
            before.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ASTORE, snap));
            org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode(), end = new org.objectweb.asm.tree.LabelNode(),
                    handler = new org.objectweb.asm.tree.LabelNode();
            before.add(start);
            m.instructions.insert(before);
            m.instructions.add(end);
            m.instructions.add(handler);
            throughLocal(m);
            m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(node.name.replace('/', '.') + "." + m.name));
            if (map) m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, first));
            else m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL));
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, snap));
            m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, guard, "failed",
                    "(Ljava/lang/Throwable;Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V", false));
            m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.RETURN));
            if (m.tryCatchBlocks == null) m.tryCatchBlocks = new ArrayList<>();
            m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
            m.maxStack = Math.max(m.maxStack, 4);
            n++;
        }
        if (n > 0) st.repair.notes.add("Mixin " + node.name + ": " + n + " loot table hook(s) guarded: a failure is logged once and the tables stay as they were before the hook");
        return n;
    }

    /** Vanilla's data fixing: a legacy handler there must never fail vanilla's own load ({@link #guardDataFix}). */
    static final String DATA_FIX_PACKAGE = "net/minecraft/util/datafix/";

    /**
     * Each injector handler of a mixin whose targets are all in vanilla's data fixing ({@link #DATA_FIX_PACKAGE}) runs in a try/catch: an exception is logged
     * once per handler ({@code DataFixGuard1201}) and vanilla's result stands (a void handler returns; a handler that answers its first argument's type, a
     * value modifier, answers that argument unchanged). Other handler shapes are left as they are. Returns the number guarded.
     */
    static int guardDataFix(ClassNode node, Stats st) {
        List<String> targets = targetsOf(node);
        if (targets.isEmpty() || !targets.stream().allMatch(x -> x.startsWith(DATA_FIX_PACKAGE))) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            boolean injector = false;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (AnnotationNode a : list) injector |= org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a);
            }
            if (!injector || m.instructions.size() == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) continue;
            Type ret = Type.getReturnType(m.desc);
            Type[] args = Type.getArgumentTypes(m.desc);
            boolean isStatic = (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0;
            org.objectweb.asm.tree.InsnList fallback = new org.objectweb.asm.tree.InsnList();
            if (ret.equals(Type.VOID_TYPE)) fallback.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.RETURN));
            else if (args.length > 0 && args[0].equals(ret)) {
                fallback.add(new org.objectweb.asm.tree.VarInsnNode(ret.getOpcode(org.objectweb.asm.Opcodes.ILOAD), isStatic ? 0 : 1));
                fallback.add(new org.objectweb.asm.tree.InsnNode(ret.getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
            } else continue;
            org.objectweb.asm.tree.LabelNode start = new org.objectweb.asm.tree.LabelNode(), end = new org.objectweb.asm.tree.LabelNode(),
                    handler = new org.objectweb.asm.tree.LabelNode();
            m.instructions.insert(start);
            m.instructions.add(end);
            m.instructions.add(handler);
            throughLocal(m);
            m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(node.name.replace('/', '.') + "." + m.name));
            m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/DataFixGuard1201", "failed",
                    "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
            m.instructions.add(fallback);
            if (m.tryCatchBlocks == null) m.tryCatchBlocks = new ArrayList<>();
            m.tryCatchBlocks.add(new org.objectweb.asm.tree.TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
            m.maxStack = Math.max(m.maxStack, 2);
            n++;
        }
        if (n > 0) st.repair.notes.add("Mixin " + node.name + ": " + n + " handler(s) on vanilla data fixing guarded: an exception is logged once and vanilla's result stands");
        return n;
    }

    /**
     * Some injectors of a mixin select methods that 1.21.1 moved to another class (C rows), the others stay, or the class has shadows, accessors or
     * overwrites a move would leave behind: the moving injectors and what they reach go into a copy ({@code InjectorCopy}, named {@code $Moved}), which
     * then moves on its own; the original keeps the rest. Null when there is nothing to split (no moving injector, or the whole class moves as it is).
     */
    static ClassNode splitMoved(ClassNode node, Stats st) {
        return splitMoved(node, st, Map.of());
    }

    /** {@code srg}: SRG method names to Mojang ones (a selector still holds the jar's names when classes move). */
    static ClassNode splitMoved(ClassNode node, Stats st, Map<String, String> srg) {
        return splitMoved(node, st, srg, c -> List.of());
    }

    /** {@code supers}: direct supertypes; handlers that move to subclasses of the target may use the mixin's own fields. */
    static ClassNode splitMoved(ClassNode node, Stats st, Map<String, String> srg, java.util.function.Function<String, List<String>> supers) {
        List<String> targets = targetsOf(node);
        if (targets.size() != 1) return null;
        List<String[]> rows = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movedMethods(targets.get(0));
        if (rows == null || rows.isEmpty()) return null;
        boolean moving = false;
        boolean staying = false;
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                    // an injector of several methods of which only some moved (ExpandAbility's swimming redirect of attack, checkMovementStatistics and
                    // tryToStartFallFlying): the copy takes the moved selectors, the original keeps the others
                    List<String> movedHere = movingSelectors(rows, m, a, srg, targets);
                    if (!movedHere.isEmpty()) moving = true;
                    if (movedHere.size() < org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a).size()) staying = true;
                }
            }
        }
        if (!moving) return null;
        boolean members = false;
        for (FieldNode f : node.fields) members |= hasMemberAnnotation(f.visibleAnnotations) || hasMemberAnnotation(f.invisibleAnnotations);
        for (MethodNode m : node.methods) members |= hasMemberAnnotation(m.visibleAnnotations) || hasMemberAnnotation(m.invisibleAnnotations);
        // other classes of the mod cast the old target to an interface the mixin adds: it stays there, only the injectors move (whole when they cannot)
        boolean adds = node.interfaces != null && !node.interfaces.isEmpty();
        if (!staying && !members && !adds) return null;
        var r = org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.copy(node, node.name + "$Moved",
                (m, a) -> {
                    List<String> movedHere = movingSelectors(rows, m, a, srg, targets);
                    return movedHere.isEmpty() ? null : movedHere;
                }, targets, rows.stream().allMatch(row -> extendsClass(row[1], targets.get(0), supers)));
        if (r.refused() != null) {
            st.repair.notes.add("Mixin " + node.name + ": injectors of methods 1.21.1 moved to another class are not split off: the handler " + r.refused());
            return null;
        }
        List<MethodNode> movedHandlers = new ArrayList<>();
        for (MethodNode m : node.methods) {
            boolean had = false;
            boolean left = false;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                List<AnnotationNode> gone = new ArrayList<>();
                for (AnnotationNode a : list) {
                    if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                    List<String> all = org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a);
                    List<String> movedHere = movingSelectors(rows, m, a, srg, targets);
                    if (!movedHere.isEmpty()) had = true;
                    if (movedHere.size() < all.size()) left = true;
                    if (movedHere.isEmpty()) continue;
                    if (movedHere.size() == all.size()) {
                        gone.add(a);
                        continue;
                    }
                    List<Object> keep = new ArrayList<>(all);
                    keep.removeAll(movedHere);
                    for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, keep);
                }
                list.removeAll(gone);
            }
            if (had && !left) movedHandlers.add(m);
        }
        // a handler whose injectors all went to the copy is dead code in the original (Mixin calls a handler only through its injector); left there, a
        // shadow only it used (one the old target no longer has) would drop the original with it
        int removed = removeUncalled(node, movedHandlers);
        if (removed > 0) st.repair.notes.add("Mixin " + node.name + ": " + removed + " handler(s) whose injectors moved to " + r.copy().name + " removed from the original");
        st.splitCopies.add(r.copy().name);
        // the copy's strings are the original's: it reads the same refmap entries
        st.refmaps = alias(st.refmaps, node.name, r.copy().name);
        st.refmapNames = alias(st.refmapNames, node.name, r.copy().name);
        return r.copy();
    }

    private static boolean extendsClass(String cls, String parent, java.util.function.Function<String, List<String>> supers) {
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(supers.apply(cls));
        java.util.Set<String> seen = new java.util.HashSet<>(todo);
        while (!todo.isEmpty()) {
            String c = todo.pop();
            if (c.equals(parent)) return true;
            for (String s : supers.apply(c)) if (seen.add(s)) todo.add(s);
        }
        return false;
    }

    /** Removes the private methods of {@code candidates} that no instruction or method handle of the class names; returns how many. */
    static int removeUncalled(ClassNode node, List<MethodNode> candidates) {
        java.util.Set<String> named = new java.util.HashSet<>();
        for (MethodNode m : node.methods) {
            if (candidates.contains(m)) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals(node.name)) named.add(c.name + c.desc);
                if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) {
                    for (Object arg : d.bsmArgs) if (arg instanceof org.objectweb.asm.Handle hd && hd.getOwner().equals(node.name)) named.add(hd.getName() + hd.getDesc());
                }
            }
        }
        int n = 0;
        for (MethodNode m : candidates) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_PRIVATE) == 0 || named.contains(m.name + m.desc)) continue;
            node.methods.remove(m);
            n++;
        }
        return n;
    }

    /**
     * {@code @Mixin(targets = "...")} strings the jar's refmap maps to another class: a Forge jar built from an Architectury common module names its
     * private targets in Yarn ({@code net.minecraft.world.chunk.WorldChunk$DirectBlockEntityTickInvoker}), which Mixin reads through the refmap the layer
     * removes; the refmap's (Mojang) class replaces the string.
     */
    static int refmapStringTargets(AnnotationNode mixin, Map<String, String> refmap) {
        if (refmap == null || refmap.isEmpty() || mixin.values == null) return 0;
        int n = 0;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if (!"targets".equals(mixin.values.get(i)) || !(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            List<Object> out = new ArrayList<>(list.size());
            for (Object o : list) {
                String v = o instanceof String str ? refmap.get(str) : null;
                if (v != null && !v.isEmpty() && v.indexOf(';') < 0 && v.indexOf('(') < 0 && v.indexOf(':') < 0
                        && !v.replace('.', '/').equals(((String) o).replace('.', '/'))) {
                    out.add(v.replace('.', '/'));
                    n++;
                } else {
                    out.add(o);
                }
            }
            mixin.values.set(i + 1, out);
        }
        return n;
    }

    /**
     * Selectors and points written in other names than Mojang's (Yarn) as the jar's refmap gives them, for a mixin of a class of which methods moved: the
     * passes that move a method to another class run before the annotations are renamed and compare these texts with the tables. An owner that is the
     * mixin's own target is left off a selector. A text whose refmap value names the same member stays as it is.
     */
    static int movedNamesThroughRefmap(ClassNode node, Stats st, Map<String, String> srg) {
        Map<String, String> names = st.refmapNames.get(node.name);
        if (names == null || names.isEmpty()) return 0;
        List<String> targets = targetsOf(node);
        if (targets.size() != 1) return 0;
        var rows = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movedMethods(targets.get(0));
        if (rows == null || rows.isEmpty()) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) n += throughRefmap(a, targets.get(0), names, srg);
                }
            }
        }
        return n;
    }

    private static int throughRefmap(AnnotationNode a, String owner, Map<String, String> names, Map<String, String> srg) {
        int n = 0;
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
            Object v = a.values.get(i + 1);
            if ("method".equals(a.values.get(i)) && v instanceof List<?> l) {
                List<Object> out = new ArrayList<>();
                for (Object o : l) {
                    String s = o instanceof String t ? refmapped(t, names, srg) : null;
                    if (s != null && s.startsWith("L" + owner + ";")) s = s.substring(owner.length() + 2);
                    if (s != null) n++;
                    out.add(s != null ? s : o);
                }
                a.values.set(i + 1, out);
            } else if ("target".equals(a.values.get(i)) && v instanceof String t) {
                String s = refmapped(t, names, srg);
                if (s == null) continue;
                a.values.set(i + 1, s);
                n++;
            } else if (v instanceof AnnotationNode nested) {
                n += throughRefmap(nested, owner, names, srg);
            } else if (v instanceof List<?> l) {
                for (Object o : l) if (o instanceof AnnotationNode nested) n += throughRefmap(nested, owner, names, srg);
            }
        }
        return n;
    }

    /** The refmap's value for the text when it is a method or field of another name than the text's; else null. */
    private static String refmapped(String text, Map<String, String> names, Map<String, String> srg) {
        String value = names.get(text);
        if (value == null || value.indexOf('(') < 0 && value.indexOf(':') < 0) return null;
        return srgName(memberName(value), srg).equals(srgName(memberName(text), srg)) ? null : value;
    }

    /** The member's name in {@code Lowner;name(desc)ret}, {@code Lowner;name:desc}, {@code name(desc)ret} or {@code name}. */
    private static String memberName(String text) {
        int end = text.indexOf('(');
        if (end < 0) end = text.indexOf(':');
        if (end < 0) end = text.length();
        return text.substring(text.lastIndexOf(';', end - 1) + 1, end);
    }

    private static <V> Map<String, V> alias(Map<String, V> map, String name, String alias) {
        if (!map.containsKey(name)) return map;
        Map<String, V> out = new java.util.HashMap<>(map);
        out.put(alias, map.get(name));
        return out;
    }

    /** Whether every selector of the injector names a moved method (true), none does (false), or some do (null: not split). */
    /** The selectors of an injector that name methods 1.21.1 moved to another class. */
    private static List<String> movingSelectors(List<String[]> rows, MethodNode m, AnnotationNode a, Map<String, String> srg, List<String> targets) {
        List<String> out = new ArrayList<>();
        for (String n : org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a)) {
            String bare = unowned(n, targets);
            int paren = bare.indexOf('(');
            if (movedRow(rowsAt(rows, a), srgName(paren < 0 ? bare : bare.substring(0, paren), srg), paren < 0 ? null : bare.substring(paren), m.desc) != null) out.add(n);
        }
        return out;
    }

    private static List<String> movedSelectors(ClassNode copy) {
        List<String> out = new ArrayList<>();
        for (MethodNode m : copy.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                    for (String s : org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a)) if (!out.contains(s)) out.add(s);
                }
            }
        }
        return out;
    }

    private static int applyOne(ClassNode node, Map<String, String> srg, Mc1201Hierarchy h, Mc1201Tables t, Stats st, java.util.function.UnaryOperator<String> forge) {
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return 0;
        st.mixinClasses++;
        int refmapped = refmapStringTargets(mixin, st.refmapNames.get(node.name));
        if (refmapped > 0) st.repair.notes.add("Mixin " + node.name + ": " + refmapped + " string target(s) in other names than Mojang's read through the refmap (as Mixin does)");
        int nested = nestedStringTargets(mixin, h);
        if (nested > 0) st.repair.notes.add("Mixin " + node.name + ": " + nested + " string target(s) naming a nested class with a dot read as the nested class (as Mixin does through the refmap)");
        int renamed = forgeStringTargets(mixin, forge);
        if (renamed > 0) st.repair.notes.add("Mixin " + node.name + ": " + renamed + " string target(s) naming a Forge class follow it to NeoForge's");
        List<String> targets = targets(mixin);
        if (targets.size() == 1) {
            int unread = org.kylebeep.legacyconnector.loader.transform.mixin1201.UnreadArguments1201.apply(node, targets.get(0));
            if (unread > 0) st.repair.notes.add("Mixin " + node.name + ": " + unread + " hook(s) into the native 1.21.1 build of " + targets.get(0) + " take the callback alone (the arguments they never read changed)");
            // static invokers of the old target's members stand in before the class moves (their rows are keyed by the old target)
            // (only a class with injectors can move: a pure accessor class of an owner with a moved method takes the usual path)
            if (org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movedMethods(targets.get(0)) != null && hasInjector(node)) {
                standInBeforeMove(node, targets.get(0), st, t);
            }
            String moved = retargetMovedMethod(node, mixin, targets.get(0), st, h, srg);
            if (moved == RETARGETED) {
                st.shadowsRetargeted++;
                targets = targets(mixin);
            } else if (moved != null) {
                // the method moved, but an injector could hook something else in the new method: nothing rather than the wrong local
                if (giveUp(node, targets, h, st, moved)) return 1;
            }
        }
        st.unusedShadowsRemoved += detachCapabilityProviderSuper(node);
        Ctx ctx = new Ctx(srg, t, targets, st, forge, st.refmapNames.get(node.name));
        // the refmap's 1.20.1 descriptors of the selectors, read before the strings are rewritten
        java.util.Map<AnnotationNode, List<String>> hints = InjectionRepair.refmapHints(node, st.refmaps.get(node.name), d -> mapDescriptor(d, t, forge, st.library));
        // class level: string targets
        fixAnnotation(mixin, ctx);
        targets = targets(mixin);
        // a Minecraft interface 1.21.1 removed (1.20.1 RiderShieldingMount): the target class would fail to load when Mixin adds it, which takes the game down at its bootstrap
        if (node.interfaces != null && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) {
            node.interfaces.removeIf(i -> i.startsWith("net/minecraft/") && isMissing(i, h));
        }
        for (MethodNode m : node.methods) {
            fixAll(m.invisibleAnnotations, ctx);
            fixAll(m.visibleAnnotations, ctx);
        }
        st.requireRemoved += InjectorGroups1201.apply(node);
        for (FieldNode f : node.fields) {
            fixAll(f.invisibleAnnotations, ctx);
            fixAll(f.visibleAnnotations, ctx);
        }
        // a method whose body moved unchanged (C row "="): its calls on this named the old class, they name the new one now
        String[] sameBody = st.sameBodyMoves.remove(node.name);
        if (sameBody != null) moveAtOwners(node, sameBody[0], sameBody[1]);
        for (MethodNode m : node.methods) defineSynchedDataHandler(m);
        for (MethodNode m : node.methods) nameImpliedAccessor(m, st.refmapNames.get(node.name), ctx, h);
        String gameClass = targets.size() == 1 ? accessedGameClass(node, targets.get(0), h) : null;
        if (gameClass != null && retargetMixin(mixin, gameClass)) {
            st.repair.notes.add("Mixin " + node.name + ": its accessors reach members of " + gameClass + ", the super class of the layer's stand-in " + targets.get(0));
            targets = targets(mixin);
        }
        // an interface the mixin adds whose default methods 1.21.1 also gives the target through a NeoForge extension interface: explicit methods
        if (targets.size() == 1) {
            int resolved = resolveDefaultConflicts(node, targets.get(0), h);
            if (resolved > 0) st.repair.notes.add("Mixin " + node.name + ": " + resolved + " default method(s) of an added interface that a 1.21.1 interface of "
                    + targets.get(0) + " also declares: the mod's default is called explicitly");
        }
        // chat injections whose 1.21.1 target dropped or added parameters keep their original handler behind an adapter (ChatMixin1201)
        if (targets.size() == 1) st.stringsMoved += ChatMixin1201.apply(node, targets.get(0));
        // hooks on the entity tracker's calls with its players, of versions before those were connections (TrackedPlayerHooks1165)
        if (targets.size() == 1) TrackedPlayerHooks1165.apply(node, targets.get(0), t, st.repair.notes);
        // hooks on RecipeManager.apply that read or edit the recipe JSON see it in their own version's shape (RecipeJsonHooks1201)
        if (targets.size() == 1) {
            int views = RecipeJsonHooks1201.apply(node, targets.get(0));
            if (views > 0) st.repair.notes.add("Mixin " + node.name + ": " + views + " recipe JSON hook(s) see the recipes in the legacy shape");
            int scans = ScanHooks1201.apply(node, targets.get(0));
            if (scans > 0) st.repair.notes.add("Mixin " + node.name + ": " + scans + " hook(s) on the reading of data folders know them by their former names");
        }
        if (targets.size() == 1) {
            boolean stoodIn = false;
            List<MethodNode> stoodInMethods = new ArrayList<>();
            for (MethodNode m : node.methods) if (standInRemovedStaticMember(m, targets.get(0), node.name, st, t)) stoodInMethods.add(m);
            stoodIn = !stoodInMethods.isEmpty();
            // a plain static method left in an accessor interface makes Mixin reject the whole class ("is invalid", BYG's WoodTypeAccess: its constructor
            // invoker stood in, its register invoker not): the other static invokers of public static methods 1.21.1 still has call them directly
            if (stoodIn) for (MethodNode m : node.methods) directStaticInvoker(m, targets.get(0), node.name, st);
            // nothing left for Mixin to do in an interface that only held such accessors: leave it a plain interface (static helpers), out of the config
            if (stoodIn && node.methods.stream().allMatch(m -> (m.access & (org.objectweb.asm.Opcodes.ACC_ABSTRACT)) == 0 && !hasMixinAnnotation(m))) {
                st.droppedClasses.add(node.name);
                // a plain interface from here on: Mixin refuses a class that still carries @Mixin but is in no config ("is invalid")
                stripMixinMarker(node);
                return 1;
            }
            // the interface keeps accessors Mixin applies (BYG's HoeItemAccess: its constructor invoker stood in, its TILLABLES accessors not): a plain static
            // method next to them makes Mixin reject the class ("is not an interface", then "is invalid"), so the stood-in methods leave it; every call
            // of them in the jar goes to the helper or to a bridge of the calling class already (redirectStandIns)
            if (stoodIn && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) node.methods.removeAll(stoodInMethods);
        }
        if (targets.size() == 1 && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) {
            boolean instanceStoodIn = false;
            List<MethodNode> stoodIn = new ArrayList<>();
            for (MethodNode m : node.methods) reshapeBridgedInvoker(m, targets.get(0), node.name, st, t, h);
            for (MethodNode m : node.methods) if (standInRemovedInstanceAccessor(m, targets.get(0), node.name, st, t) || standInRemovedInstanceInvoker(m, targets.get(0), node.name, st, t, h)) stoodIn.add(m);
            instanceStoodIn = !stoodIn.isEmpty();
            // the stood-in method must leave the interface: an abstract method without @Accessor makes Mixin treat the rest as a plain interface mixin, which cannot target a class
            if (instanceStoodIn) node.methods.removeAll(stoodIn);
            // an accessor interface left without annotations has nothing to apply: a plain interface out of the config (the call sites go to the helper)
            if (instanceStoodIn && node.methods.stream().allMatch(m -> !hasMixinAnnotation(m))) {
                st.droppedClasses.add(node.name);
                stripMixinMarker(node);
                return 1;
            }
        }
        // an @Accessor of a field 1.21.1 retyped (LootPool.entries: array to List) whose reads and writes have helper rows: call sites go to the helpers
        if (targets.size() == 1 && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 && standInRetypedAccessors(node, targets.get(0), h, t, st) > 0
                && node.methods.stream().allMatch(m -> (m.invisibleAnnotations == null || m.invisibleAnnotations.isEmpty()) && (m.visibleAnnotations == null || m.visibleAnnotations.isEmpty()))) {
            st.droppedClasses.add(node.name);
            stripMixinMarker(node);
            return 1;
        }
        // a constructor @Invoker ("<init>": an enum mixin adding a constant from its own static initializer) whose constructor 1.21.1 reshaped: the
        // initializer calls it while the target class loads, so the target's static initializer failed and the game with it (a chat-icon enum whose
        // constructor took texture coordinates in 1.20.1 and a sprite in 1.21.1); the mixin goes as a whole, the report names it
        // the chat icon enum is the one such case 1.21.1 offers a constructor of the same meaning for: the invoker is re-declared onto it
        if (ChatIconEnumMixin1201.apply(node, targets) > 0) st.repair.notes.add("Mixin " + node.name + ": chat icon constructor invoker re-declared for the 1.21.1 constructor (sprite "
                + ChatIconEnumMixin1201.SPRITE + " in place of the texture position)");
        // where every argument of the new constructor is known (a pose: name, ordinal and the network id, which is the ordinal), the invoker calls that one
        for (String done : knownEnumConstructors(node, targets)) st.repair.notes.add("Mixin " + node.name + ": enum constant factory " + done + " calls the 1.21.1 constructor"
                + (lateEnumConstants(node, targets.get(0), done) ? "; a constant is added after the enum's network id table is built and is sent as the first constant" : ""));
        String ctor = missingConstructorInvoker(node, targets);
        if (ctor != null) {
            if (giveUp(node, targets, h, st, "constructor invoker " + ctor + ": " + targets.get(0) + " has no such constructor in 1.21.1")) return 0;
        }
        // an abstract @Accessor in a mixin CLASS (it implements the mod's own duck interface, which callers use) of a field the call tables emulate: a body
        // calling the helper, as a plain read or write of the field is rewritten (an interface accessor's callers are redirected instead, above)
        for (String done : classAccessorBodies(node, targets, t)) st.repair.notes.add("Mixin " + node.name + ": accessor " + done + " reads the field through its helper");
        // an @Accessor / @Invoker whose target member 1.21.1 lacks (renamed, retyped or reshaped) fails the WHOLE mixin at apply time ("No candidates were found")
        for (String done : resignCompatibleAccessors(node, targets, h, st)) st.repair.notes.add("Mixin " + node.name + ": accessor " + done);
        for (String done : renamedInvokers(node, targets, t)) st.repair.notes.add("Mixin " + node.name + ": invoker " + done);
        List<MethodNode> declared = new ArrayList<>(node.methods);
        List<String> unresolvable = removeUnresolvableAccessors(node, targets, h);
        if (unresolvable.contains(STATIC_INIT_CALLS_REMOVED)) {
            // its static initializer (merged into the target's) would throw and fail the target class: the mixin goes, the target keeps working
            st.dropped.add(node.name + " (its static initializer calls " + String.join(", ", unresolvable.subList(0, unresolvable.indexOf(STATIC_INIT_CALLS_REMOVED)))
                    + ", which has no target in 1.21.1)");
            st.droppedClasses.add(node.name);
            stripMixinMarker(node);
            return 0;
        }
        if (!unresolvable.isEmpty()) {
            rememberRemovedAccessors(node, declared, st.removedAccessors);
            st.repair.notes.add("Mixin " + node.name + ": accessor/invoker " + String.join(", ", unresolvable) + " has no target in 1.21.1 and was removed (a call of it answers false, 0, null or an empty collection, a write does nothing; the rest of the mixin applies)");
            // The interface stays a mixin of its (existing) target with the unresolvable methods removed: a class of the mod's mixin package that is in no
            // config cannot be loaded at all (Mixin: "is in a defined mixin package ... and cannot be referenced directly"), and a cast to the accessor
            // (Botania's ((RecipeManagerAccessor) manager)) loads it, which stopped the game; with the interface mixed in the cast holds and only a call fails.
        }
        for (String done : AccessorNames1201.rename(node, targets, h, st.renamedAccessors))
            st.repair.notes.add("Mixin " + node.name + ": accessor/invoker " + done + " renamed, 1.21.1 has a method of that name");
        st.shadowsRetargeted += renameShadowMembers(node, targets, t);
        aliasCapturedShadows(node, targets);
        st.shadowsRetargeted += renameModTargetOverrides(node, targets, h, t);
        st.shadowsRetargeted += retargetInheritedShadowFields(node, targets, h);
        st.shadowsRetargeted += retargetInheritedShadowMethods(node, targets, h);
        wrapShadowMapViews(node, targets, h, st.repair.notes);
        st.unusedShadowsRemoved += rerouteShadowedCalls(node, targets, h, t);
        st.shadowsRetargeted += rerouteInheritedShadowCalls(node, h, t);
        // repeated: a shadow whose only user was another missing shadow (the old override a bridge pass kept as a shadow) goes once that one has gone
        for (int pass = 0, n; pass < 4 && (n = removeUnusedMissingShadows(node, targets, h, st.repair.notes, t)) > 0; pass++) st.unusedShadowsRemoved += n;
        String lost = "Mixin " + node.name + ": injector ";
        for (String n : List.copyOf(st.repair.notes)) {
            if (!n.startsWith(lost)) continue;
            st.repair.dropped++;
            // "<handler> dropped: <why>": named in the report like every other drop
            String[] f = n.substring(lost.length()).split(" dropped: ", 2);
            st.repair.droppedTargets.add("method\t" + targets.get(0) + "\tthe hook " + node.name + "." + f[0] + ": " + (f.length > 1 ? f[1] : "") + "\tinjector");
        }
        String shadow = missingShadow(node, targets, h);
        if (shadow != null) {
            if (giveUp(node, targets, h, st, "@Shadow " + shadow + " does not exist in " + targets.get(0))) return 0;
        }
        int mutable = markFinalWritesMutable(node, targets);
        if (mutable > 0) st.repair.notes.add("Mixin " + node.name + ": " + mutable + " write(s) of a field that is final in 1.21.1 marked @Mutable (the legacy game's"
                + " Java 8 classes let them through)");
        // a class mixin cannot target a Minecraft class that is an interface in 1.21.1 (SpriteResourceLoader): Mixin refuses it at config load
        if (!targets.isEmpty() && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0
                && targets.stream().allMatch(Mc1201Migration.CLASSES_THAT_BECAME_INTERFACES::contains)) {
            st.dropped.add(node.name + " (target " + targets.get(0) + " is an interface in 1.21.1)");
            st.droppedClasses.add(node.name);
            return 0;
        }
        // a class mixin extends its target's super class (to call its methods); a target that 1.21.1 reshaped (Forge's DifferenceIngredient, an
        // Ingredient subclass, is a NeoForge ICustomIngredient record) no longer has that super class, and Mixin refuses the whole mixin. Its members
        // were written against the old parent, so the mixin goes as a counted loss (re-parenting it could merge them over the target's own methods)
        if (IngredientMixins1201.isIngredientBase(node.superName)) {
            // a mixin of one of Forge's custom ingredients: onto the class that carries that ingredient in 1.21.1
            List<String> before = targets;
            String why = IngredientMixins1201.retarget(node, mixin, targets, h);
            if (why == null) {
                targets = targets(mixin);
                st.repair.notes.add("Mixin " + node.name + ": Forge custom ingredient mixin moved from " + before + " onto " + targets + " (the 1.21.1 carriers), parent "
                        + node.superName);
            } else {
                st.repair.notes.add("Mixin " + node.name + ": not moved onto a 1.21.1 custom ingredient: " + why);
            }
        }
        String lostParent = lostSuperClass(node, targets, h, st.parentMixinTargets(t));
        // a split copy, or a mixin of a layer stand-in (a loot manager mixin that extends the 1.19.2 manager's JSON reload listener parent only to
        // compile): the stand-in extends Object, and a mixin that uses nothing of its parent but the constructor extends Object too
        // (or a mixin moved by a C row to the very class it extended for the constructor: MobRenderer's leash hooks to EntityRenderer)
        if (lostParent != null && (st.splitCopies.contains(node.name) || targets.stream().allMatch(Mixin1201::takesMixins) || targets.equals(List.of(node.superName)))) {
            String was = node.superName;
            if (reparentSplitCopy(node)) {
                st.repair.notes.add("Mixin " + node.name + ": extended " + was + " (not a parent of " + lostParent + " in 1.21.1) and used none of it; it extends Object now");
                lostParent = null;
            }
        }
        // a HUD or screen mixin that extends GuiComponent (the layer's LegacyGuiComponent) only to draw with its helpers: 1.20 took GuiComponent out of the
        // targets' parents; the helpers become static calls and the mixin extends Object
        if (lostParent != null && GUI_COMPONENT.equals(node.superName) && reparentGuiComponentMixin(node)) {
            st.repair.notes.add("Mixin " + node.name + ": extended GuiComponent (not a parent of " + lostParent + " in 1.21.1); its drawing helpers are static calls"
                    + " and it extends Object now");
            lostParent = null;
        }
        if (lostParent != null) {
            if (giveUp(node, targets, h, st, "its super class " + node.superName + " is not a super class of " + lostParent + " in 1.21.1")) return 0;
        }
        // a mixin of a 1.20.1 class the layer hosts with a stand-in interface that a 1.21.1 class is made to implement (I row): onto that class
        if (targets.size() == 1 && (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) {
            String host = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.implementedBy(targets.get(0));
            if (host != null && retargetMixin(mixin, host)) {
                st.repair.notes.add("Mixin " + node.name + ": moved from the layer's stand-in " + targets.get(0) + " onto " + host + " (the 1.21.1 class that is it)");
                targets = targets(mixin);
            }
        }
        // a mixin of a class that still exists, which the layer replaced with a stand-in below it for the mods' own subclasses (MeleeAttackGoal): the game's
        // objects are of the class itself, so the mixin belongs there; the proof below then asks for its members in that class
        if (targets.size() == 1 && isMissing(targets.get(0), h) && !StandInTargets1201.listed(targets.get(0))) {
            String real = StandInTargets1201.keptClass(targets.get(0), x -> !isMissing(x, h));
            if (real != null && !StandInTargets1201.names(node, targets.get(0)) && retargetMixin(mixin, real)) {
                st.repair.notes.add("Mixin " + node.name + ": moved from the layer's stand-in " + targets.get(0) + " onto " + real + ", the 1.21.1 class it extends");
                targets = targets(mixin);
            }
            String working = targets.size() == 1 ? StandInTargets1201.workingClass(node, targets.get(0), x -> !isMissing(x, h)) : null;
            if (working != null && retargetMixin(mixin, working)) {
                st.repair.notes.add("Mixin " + node.name + ": moved from the layer's stand-in " + targets.get(0) + " onto " + working + ", which does its work in 1.21.1");
                targets = targets(mixin);
            }
        }
        // a mixin class into a class of its version that is an interface by now (1.15's TagCollection)
        List<String> interfaces = (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 ? List.of() : targets.stream().filter(x -> interfaceNow(x, h, st)).toList();
        if (!interfaces.isEmpty()) {
            String successor = targets.size() == 1 && st.source != null ? StageInterfaces.successors(st.source).get(targets.get(0)) : null;
            if (successor != null && StandInTargets1201.listed(successor) && StandInTargets1201.unmet(node, successor, h) == null && retargetMixin(mixin, successor)) {
                st.repair.notes.add("Mixin " + node.name + ": moved from " + targets.get(0) + ", an interface in 1.21.1, onto " + successor + ", the class in its place");
                targets = targets(mixin);
            } else if (interfaces.size() == targets.size() && asInterfaceMixin(node)) {
                st.repair.notes.add("Mixin " + node.name + ": an interface mixin now, as " + targets.get(0) + " is an interface in 1.21.1 (it only has static members)");
            } else if (interfaces.size() == targets.size()) {
                st.dropped.add(node.name + " (target " + targets.get(0) + " is an interface in 1.21.1" + (successor != null ? "; the class in its place, "
                        + successor + ", is only what a mod's own subclass extends" : "") + ")");
                st.droppedClasses.add(node.name);
                stripMixinMarker(node);
                return 0;
            } else {
                // Mixin refuses the whole mixin for one target of the wrong kind
                removeTargets(mixin, interfaces);
                st.repair.notes.add("Mixin " + node.name + ": no longer targets " + String.join(", ", interfaces) + " (an interface in 1.21.1); its other targets stay");
                targets = targets(mixin);
            }
        }
        // a mixin whose targets are all gone from 1.21.1 cannot apply
        if (!targets.isEmpty()) {
            boolean anyPresent = false;
            String missing = null;
            String unmet = null;
            for (String target : targets) {
                if (!isMissing(target, h)) {
                    anyPresent = true;
                } else if (targets.size() == 1 && StandInTargets1201.listed(target)) {
                    // a class the layer hosts with its own stand-in (Checkbox is LegacyCheckbox): applies there when the stand-in declares what it reaches
                    unmet = StandInTargets1201.unmet(node, target, h);
                    if (unmet == null) {
                        anyPresent = true;
                        st.repair.notes.add("Mixin " + node.name + ": applies to the layer's stand-in " + target + " (the 1.20.1 class it hosts; every member the mixin reaches is declared there)");
                    } else {
                        missing = target;
                    }
                } else {
                    missing = target;
                }
            }
            if (!anyPresent && missing != null && StandInMixins1201.adapt(node, targets)) {
                // a library mixin into the stand-in's 1.20.1 class whose methods the stand-in provides: kept, forwarding to them
                st.repair.notes.add("Mixin " + node.name + ": its methods forward to the stand-in " + missing + " (compat/stand-in-mixins.tsv)");
                return 1;
            }
            if (!anyPresent && missing != null && targets.size() == 1 && constructorInvokersOfStandIn(node, missing, st, t)) {
                st.repair.notes.add("Mixin " + node.name + ": its callers construct the stand-in " + missing + " themselves");
                st.droppedClasses.add(node.name);
                stripMixinMarker(node);
                return 1;
            }
            if (!anyPresent && missing != null) {
                String cover = targets.size() == 1 && unmet == null
                        ? org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.coveredClass(missing) : null;
                if (cover != null) {
                    st.repair.covered++;
                    st.repair.coveredTargets.add("class " + missing + "\t" + cover);
                    st.repair.notes.add("Mixin " + node.name + " removed, its target " + missing + " is covered by 1.21.1 (" + cover + ")");
                }
                else st.dropped.add(node.name + " (target " + missing + (unmet != null ? ", a layer stand-in that does not declare the mixin's " + unmet : "") + ")");
                st.droppedClasses.add(node.name);
                DroppedAccessors1201.remember(node, targets, st.droppedAccessors);
                stripMixinMarker(node);
                return 0;
            }
        }
        // names of methods 1.21.1 only renamed (the call rows of the jar's stages): selectors, call targets and overwrites take the new one
        st.repair.repaired += MixinCallRenames1201.apply(node, targets, new McHostIndex1201(h), t, st.repair.notes);
        // an @Overwrite whose target method is gone or reshaped fails the WHOLE mixin at apply time ("was not located in the target class"): the method alone goes
        removeUnlocatedOverwrites(node, targets, new McHostIndex1201(h), st);
        widenPrivateOverwrites(node, targets, new McHostIndex1201(h));
        int shadows = narrowShadowsOfPutBacks(node, targets);
        if (shadows > 0) st.repair.notes.add("Mixin " + node.name + ": " + shadows + " @Shadow(s) of a method the layer puts back given the put-back's access");
        // a redirect of the Abilities.mayfly read (survival flight toggle): 1.21.1 players call mayFly() instead
        int mayFly = MayflyRedirect1201.apply(node, targets);
        if (mayFly > 0) st.repair.notes.add("Mixin " + node.name + ": " + mayFly + " redirect(s) of the Abilities.mayfly field read moved onto the player's mayFly() call (NeoForge's flight check)");
        // target proof: every injector against the 1.21.1 classes; added parameters re-signed, gone or unrepairable injections removed one by one
        int before = st.repair.handlersChanged;
        InjectionRepair.run(node, targets, new McHostIndex1201(h, t.classes::get, st.repair.source), hints, st.repair);
        for (String gone : NativeOverwrites1201.drop(node, targets)) {
            String[] f = gone.split("\t");
            st.repair.dropped++;
            st.repair.notes.add("Mixin " + node.name + ": injection into " + f[0] + " dropped: an installed mod replaces that method");
            st.repair.droppedTargets.add("method\t" + f[0] + "\tan installed mod replaces that method; Mixin allows other mods only its start and its returns\t" + f[1]);
        }
        CaptureSurrogates.add(node);
        StaticTargets1201.apply(node, targets, new McHostIndex1201(h, t.classes::get), st.repair.notes);
        int layerTyped = LayerHandlers1201.apply(node);
        if (layerTyped > 0) st.repair.notes.add("Mixin " + node.name + ": " + layerTyped + " handler(s) of calls the game makes with its own classes take those"
                + " (the mod's types are converted inside)");
        if (libraryTargets(node, targets, h, st)) return 0;
        // last: nothing after this reads the selectors. The number of a lambda is not the same in every NeoForge build a player may have
        org.kylebeep.legacyconnector.loader.transform.mixin1201.LambdaPrints.pin(node, targets);
        return st.repair.handlersChanged - before;
    }

    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    /**
     * A private method of a mixin that replaces a private method of its 1.21.1 target ({@code @Overwrite}, or a copy without annotation, which Mixin also
     * merges as an overwrite): Mixin refuses an overwrite narrower than its target ("cannot reduce visibility"), and an access transformer of any jar in the
     * game may widen the target at run time, which the translation cannot see. The overwrite is made public: never narrower than the target, and the
     * method that replaces the target carries its own access either way. A method the layer puts back ({@code E} row) instead gets the access its row
     * names. Returns the number widened.
     */
    static int widenPrivateOverwrites(ClassNode node, List<String> targets, org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex idx) {
        if (targets.size() != 1 || !idx.hasClass(targets.get(0)) || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return 0;
        int widened = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_PRIVATE) == 0 || (m.access & (org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC)) != 0
                    || m.name.startsWith("<") || m.name.indexOf('$') >= 0) continue;
            boolean other = false;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!a.desc.equals(OVERWRITE) && (a.desc.startsWith("Lorg/spongepowered/") || a.desc.startsWith("Lcom/llamalad7/"))) other = true;
                }
            }
            if (other) continue;
            org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex.Lookup lk = idx.methods(targets.get(0), m.name);
            if (lk == null || lk.gone() || !lk.declared().contains(m.desc)) continue;
            // a method the layer's own mixin puts back (E row) has the access its row gives, which no access transformer changes: the overwrite takes
            // exactly that one. Wider, Mixin would upgrade the put-back's visibility, which it looks up in the class's original members and does not find
            // (startup crash); narrower, Mixin refuses to reduce it
            if (org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(targets.get(0), m.name).contains(m.desc)) {
                String access = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulatedAccess(targets.get(0), m.name, m.desc);
                int flag = access == null ? org.objectweb.asm.Opcodes.ACC_PRIVATE : switch (access) {
                    case "public" -> org.objectweb.asm.Opcodes.ACC_PUBLIC;
                    case "protected" -> org.objectweb.asm.Opcodes.ACC_PROTECTED;
                    case "package" -> 0;
                    default -> org.objectweb.asm.Opcodes.ACC_PRIVATE;
                };
                if (flag == org.objectweb.asm.Opcodes.ACC_PRIVATE) continue;
                m.access = (m.access & ~(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_PROTECTED | org.objectweb.asm.Opcodes.ACC_PUBLIC)) | flag;
                widened++;
                continue;
            }
            m.access = (m.access & ~org.objectweb.asm.Opcodes.ACC_PRIVATE) | org.objectweb.asm.Opcodes.ACC_PUBLIC;
            widened++;
        }
        return widened;
    }

    /**
     * A {@code @Shadow} of a method the layer's own mixin puts back ({@code E} row) wider than the put-back (a 1.16-1.18 mod shadows Forge's public
     * static {@code ItemBlockRenderTypes.canRenderInLayer}, which the layer can only put back private): Mixin would upgrade the put-back's visibility,
     * which it looks up among the class's original members and does not find ("Meta method ... not located", a startup crash). The shadow takes the
     * put-back's access; its calls are merged into the target with it, where that access is enough. Returns the number narrowed.
     */
    static int narrowShadowsOfPutBacks(ClassNode node, List<String> targets) {
        if (targets.size() != 1 || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return 0;
        final int visibility = org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_PROTECTED | org.objectweb.asm.Opcodes.ACC_PUBLIC;
        int narrowed = 0;
        for (MethodNode m : node.methods) {
            if (!hasAnnotation(m, SHADOW)) continue;
            String name = m.name.startsWith("shadow$") ? m.name.substring("shadow$".length()) : m.name;
            if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(targets.get(0), name).contains(m.desc)) continue;
            String access = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulatedAccess(targets.get(0), name, m.desc);
            int flag = access == null ? org.objectweb.asm.Opcodes.ACC_PRIVATE : switch (access) {
                case "public" -> org.objectweb.asm.Opcodes.ACC_PUBLIC;
                case "protected" -> org.objectweb.asm.Opcodes.ACC_PROTECTED;
                case "package" -> 0;
                default -> org.objectweb.asm.Opcodes.ACC_PRIVATE;
            };
            if (rank(m.access & visibility) <= rank(flag)) continue;
            m.access = (m.access & ~visibility) | flag;
            narrowed++;
        }
        return narrowed;
    }

    /** private 0, package 1, protected 2, public 3. */
    private static int rank(int access) {
        if ((access & org.objectweb.asm.Opcodes.ACC_PUBLIC) != 0) return 3;
        if ((access & org.objectweb.asm.Opcodes.ACC_PROTECTED) != 0) return 2;
        return (access & org.objectweb.asm.Opcodes.ACC_PRIVATE) != 0 ? 0 : 1;
    }

    private static boolean hasAnnotation(MethodNode m, String desc) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) if (a.desc.equals(desc)) return true;
        }
        return false;
    }

    /**
     * {@code @Overwrite} methods whose target is proven absent from the 1.21.1 class (no method of that name, or none with that descriptor): Mixin refuses the
     * whole mixin class for one of them, so each is removed (the call sites of the mod keep linking to nothing; nobody calls an overwrite directly). Overwrites that
     * name aliases, or whose class has several targets, stay: nothing is claimed.
     */
    static int removeUnlocatedOverwrites(ClassNode node, List<String> targets, org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex idx, Stats st) {
        if (targets.size() != 1 || !idx.hasClass(targets.get(0))) return 0;
        int removed = 0;
        List<MethodNode> resigned = new ArrayList<>(), bridges = new ArrayList<>();
        // asked before the overwritten method moves, which the bridge's call then no longer names
        for (MethodNode m : node.methods) if (compilerBridge(node, m)) bridges.add(m);
        for (java.util.Iterator<MethodNode> it = node.methods.iterator(); it.hasNext(); ) {
            MethodNode m = it.next();
            AnnotationNode ow = find(m.invisibleAnnotations, OVERWRITE);
            if (ow == null) ow = find(m.visibleAnnotations, OVERWRITE);
            if (ow == null || ow.values != null && ow.values.contains("aliases")) continue;
            org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex.Lookup lk = idx.methods(targets.get(0), m.name);
            if (lk == null) continue;
            if (bridges.contains(m) && !lk.declared().contains(m.desc)) {
                // javac copies @Overwrite to the bridge of a generic method: the target's own bridge calls the method that is overwritten. A forward the
                // layer made from the target's bridge to this one would replace that and lead nowhere
                it.remove();
                continue;
            }
            String why = null;
            if (lk.gone()) why = "method " + m.name + " does not exist in " + targets.get(0).replace('/', '.') + " (1.21.1)";
            else if (!lk.declared().isEmpty() && !lk.declared().contains(m.desc)) why = "signature of " + m.name + m.desc + " changed in 1.21.1";
            if (why == null) continue;
            // an M row of mixin-targets.tsv gives the 1.21.1 shape (and an R row its new name): the overwrite moves there, rebuilding the old arguments
            String oldSpec = m.name + m.desc, oldName = m.name;
            int oldAccess = m.access, extra = resigned.size();
            try {
                String moved = movedOverwrite(node, m, ow, targets.get(0), idx, resigned);
                if (moved != null) {
                    st.repair.handlersChanged++;
                    st.repair.notes.add("Mixin " + node.name + ": @Overwrite " + oldSpec + " moved to " + moved + " (1.21.1), which rebuilds the old"
                            + " arguments and runs the mod's method");
                    continue;
                }
            } catch (RuntimeException e) {
                // this overwrite alone is lost (below): an exception from here would fail the translation of the whole jar
                m.name = oldName;
                m.access = oldAccess;
                while (resigned.size() > extra) resigned.remove(resigned.size() - 1);
                why += "; moving it there failed (" + String.valueOf(e).replace('\t', ' ').replace('\n', ' ') + ")";
            }
            MethodNode bridge = newShape(node, m, lk.declared());
            if (bridge != null) {
                // the layer already gave the class the 1.21.1 shape of this method, which calls the mod's (mc-bridges.tsv): Mixin puts it in the target's place, so
                // the mod's method stays, as one of the mixin's own (without it the bridge would leave the target an empty method)
                for (List<AnnotationNode> l : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) if (l != null) l.remove(ow);
                if (m.name.equals("defineSynchedData") && m.desc.equals("()V")) defineAfterTheTarget(node, m, bridge);
                st.repair.handlersChanged++;
                st.repair.notes.add("Mixin " + node.name + ": @Overwrite " + m.name + m.desc + " kept, called by the 1.21.1 method " + bridge.name + bridge.desc);
                continue;
            }
            it.remove();
            removed++;
            String cover = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.covered(targets.get(0) + "." + m.name + m.desc, null, m);
            if (cover != null) {
                st.repair.covered++;
                st.repair.coveredTargets.add(targets.get(0) + "." + m.name + m.desc + "\t" + cover);
                st.repair.notes.add("Mixin " + node.name + ": @Overwrite " + m.name + m.desc + " removed, covered by 1.21.1 (" + cover + ")");
                continue;
            }
            st.repair.dropped++;
            st.repair.droppedTargets.add("method\t" + targets.get(0) + "." + m.name + m.desc + "\t" + why + "\tOverwrite;");
            st.repair.notes.add("Mixin " + node.name + ": @Overwrite " + m.name + m.desc + " dropped: " + why + " (that method keeps vanilla's behaviour; the rest of the mixin applies)");
        }
        for (MethodNode b : bridges) {
            if (node.methods.contains(b)) continue;
            node.methods.removeIf(m -> (m.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) != 0 && m.name.equals(b.name) && calls(m, node.name, b.name, b.desc)
                    && idx.methods(targets.get(0), m.name).declared().contains(m.desc));
        }
        node.methods.addAll(resigned);
        return removed;
    }

    /** The 1.21.1 method an overwrite moved to by its row, or null (nothing changed) without one that can carry it. */
    private static String movedOverwrite(ClassNode node, MethodNode m, AnnotationNode ow, String target,
            org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex idx, List<MethodNode> resigned) {
        List<String> supers = idx.allSupers(target);
        var row = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.method(target, m.name, m.desc, supers);
        if (row == null) return null;
        String newName = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.renamed(target, m.name, supers);
        var nl = idx.methods(target, newName);
        return nl != null && nl.declared().contains(row.newDesc())
                && org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.overwrite(node, m, ow, row, newName, resigned) ? newName + row.newDesc() : null;
    }

    /** A bridge javac made for a generic method the mixin itself declares (same name, the real method beside it). */
    private static boolean compilerBridge(ClassNode node, MethodNode m) {
        int bridge = org.objectweb.asm.Opcodes.ACC_BRIDGE | org.objectweb.asm.Opcodes.ACC_SYNTHETIC;
        if ((m.access & bridge) != bridge) return false;
        for (MethodNode o : node.methods) if (o != m && (o.access & bridge) == 0 && o.name.equals(m.name) && calls(m, node.name, o.name, o.desc)) return true;
        return false;
    }

    /** The synthetic method of a mixin that has a descriptor the target declares and calls the overwrite {@code old} of the same name; null without one. */
    private static MethodNode newShape(ClassNode node, MethodNode old, java.util.Collection<String> declared) {
        for (MethodNode m : node.methods)
            if (m != old && (m.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) != 0 && m.name.equals(old.name) && declared.contains(m.desc)
                    && calls(m, node.name, old.name, old.desc)) return m;
        return null;
    }

    /**
     * An overwritten {@code defineSynchedData()} defines the entity data 1.20.1 knew, and 1.21.1's entity has more (the wolf's variant): it runs after the
     * target's own method instead of in its place, without its call of the superclass's, and an id both define takes the mod's default.
     */
    private static void defineAfterTheTarget(ClassNode node, MethodNode old, MethodNode bridge) {
        String name = old.name + "$mcc1201overwrite";
        for (org.objectweb.asm.tree.AbstractInsnNode in : old.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi)) continue;
            if (mi.name.equals("defineSynchedData") && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL && !mi.owner.equals(node.name)) {
                for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(mi.desc))
                    old.instructions.insertBefore(mi, new org.objectweb.asm.tree.InsnNode(t.getSize() == 2 ? org.objectweb.asm.Opcodes.POP2 : org.objectweb.asm.Opcodes.POP));
                old.instructions.set(mi, new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
            } else if (mi.name.equals("define") && (mi.owner.equals("net/minecraft/network/syncher/SynchedEntityData") || mi.owner.equals(MISC_COMPAT))) {
                old.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, MISC_COMPAT, "defineOver",
                        "(Lnet/minecraft/network/syncher/SynchedEntityData;Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;)V", false));
            }
        }
        for (org.objectweb.asm.tree.AbstractInsnNode in : bridge.instructions)
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(old.name) && mi.desc.equals(old.desc)) mi.name = name;
        old.name = name;
        bridge.name = "defineSynchedData$mcc1201after";
        bridge.access = org.objectweb.asm.Opcodes.ACC_PRIVATE;
        bridge.desc = "(" + BUILDER + CALLBACK + ")V";
        bridge.signature = null;
        bridge.localVariables = null;
        bridge.maxLocals++;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "TAIL"));
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("defineSynchedData(" + BUILDER + ")V")), "at", new ArrayList<>(List.of(at))));
        bridge.visibleAnnotations = new ArrayList<>(List.of(inject));
    }

    private static final String MISC_COMPAT = "org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat";

    private static boolean calls(MethodNode m, String owner, String name, String desc) {
        for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(owner) && mi.name.equals(name) && mi.desc.equals(desc)) return true;
        }
        return false;
    }

    /**
     * Static members of Minecraft 1.20.1 that 1.21.1 removed or reshaped, which a mod reaches through a static mixin accessor/invoker, and the {@code MiscCompat}
     * helper that stands in for them (owner.name to method; a field's helper takes no arguments, a method's has the invoker's own descriptor).
     */
    private static final Map<String, String> REMOVED_STATIC_MEMBERS = Map.of(
            "net/minecraft/advancements/CriteriaTriggers.CRITERIA", "criteriaTriggerMap",
            "net/minecraft/advancements/CriteriaTriggers.register", "registerTrigger",
            "net/minecraft/world/level/levelgen/structure/pools/JigsawPlacement.addPieces", "jigsawAddPieces",
            // 1.21.1's realms player screen has no options background of its own; the constant is answered and can be set (Cumulus's menu themes)
            "com/mojang/realmsclient/gui/screens/RealmsPlayerScreen.OPTIONS_BACKGROUND", "realmsOptionsBackground",
            // a value with '#' names its own helper class
            "net/minecraft/world/item/ArmorItem.ARMOR_MODIFIER_UUID_PER_TYPE", "org/kylebeep/legacyconnector/v1_20_1/migrate/Round12Compat#armorModifierUuids",
            // 1.21.1's createNewSavedData returns the map id instead of writing it into the stack
            "net/minecraft/world/item/MapItem.createAndStoreSavedData", "org/kylebeep/legacyconnector/v1_20_1/migrate/ReshapedInvokers1201#createAndStoreSavedData",
            // the host has it, but refuses a name the game took for a rule of its own since (doWardenSpawning)
            "net/minecraft/world/level/GameRules.register", "org/kylebeep/legacyconnector/v1_20_1/migrate/LaterNames1201#gameRule");

    /**
     * Static fields of Minecraft 1.20.1 that 1.21.1 removed, read and written by a static {@code @Accessor} pair: "owner.FIELD" to "helperClass#name". The getter
     * calls {@code name()} and the setter {@code name(value)}, both with the accessor's own descriptor ({@code TabButton.TEXTURE_LOCATION}: Cumulus Menus swaps
     * the tab sheet for its menu themes; 1.21.1 draws tab buttons from sprites, {@code TabButtonCompat} draws a set sheet the 1.20.1 way).
     */
    static final Map<String, String> REMOVED_STATIC_FIELDS = Map.of(
            "net/minecraft/client/gui/components/TabButton.TEXTURE_LOCATION", "org/kylebeep/legacyconnector/v1_20_1/migrate/TabButtonCompat#textureLocation",
            // the menu textures a theme swaps: MenuBackgrounds1201 keeps them, its mixins draw them where 1.21.1 draws the menu background and separators
            "net/minecraft/client/gui/screens/Screen.BACKGROUND_LOCATION", "org/kylebeep/legacyconnector/v1_20_1/migrate/MenuBackgrounds1201#menuBackgroundLocation",
            "net/minecraft/client/gui/screens/worldselection/CreateWorldScreen.LIGHT_DIRT_BACKGROUND", "org/kylebeep/legacyconnector/v1_20_1/migrate/MenuBackgrounds1201#lightDirtBackground",
            "net/minecraft/client/gui/screens/worldselection/CreateWorldScreen.HEADER_SEPERATOR", "org/kylebeep/legacyconnector/v1_20_1/migrate/MenuBackgrounds1201#headerSeparator",
            "net/minecraft/client/gui/screens/worldselection/CreateWorldScreen.FOOTER_SEPERATOR", "org/kylebeep/legacyconnector/v1_20_1/migrate/MenuBackgrounds1201#footerSeparator");


    /** Instance fields of Minecraft 1.20.1 that 1.21.1 removed, read by a mixin accessor interface: "owner.field" to the {@code Round6Compat} helper (takes the instance). */
    private static final Map<String, String> REMOVED_INSTANCE_FIELDS = Map.ofEntries(
            Map.entry("net/minecraft/server/level/WorldGenRegion.structureManager", "worldGenRegionStructureManager"),
            Map.entry("net/minecraft/server/level/WorldGenRegion.cache", "worldGenRegionCache"),
            Map.entry("net/minecraft/client/renderer/ShaderInstance.blend", "shaderInstanceBlend"),
            Map.entry("com/mojang/blaze3d/vertex/VertexFormat.offsets", "vertexFormatOffsets"),
            Map.entry("net/minecraft/world/entity/AreaEffectCloud.effects", "areaEffectCloudEffects"),
            Map.entry("net/minecraft/network/syncher/SynchedEntityData.itemsById", "synchedEntityDataItemsById"),
            Map.entry("net/minecraft/network/syncher/SynchedEntityData.lock", "synchedEntityDataLock"),
            Map.entry("net/minecraft/world/level/storage/loot/LootPool.entries", "lootPoolEntries"),
            Map.entry("net/minecraft/world/level/block/entity/RandomizableContainerBlockEntity.lootTable", "containerLootTableOf"),
            Map.entry("net/minecraft/world/item/ArmorItem.defaultModifiers", "armorDefaultModifiers"),
            Map.entry("net/minecraft/client/gui/components/PlayerTabOverlay.visibilityId", "tabOverlayVisibilityId"),
            // Forge's chunk-keyed model data cache; NeoForge keys it by section (a read-only lookup view)
            Map.entry("net/neoforged/neoforge/client/model/data/ModelDataManager.modelDataCache", "modelDataCacheOf"),
            // Forge's StrictNBTIngredient.stack (the class maps onto Ingredient): the stack of a LegacyStrictNBTIngredient subclass, else the ingredient's first item
            Map.entry("net/minecraft/world/item/crafting/Ingredient.stack", "strictIngredientStack"),
            // Forge's PartialNBTIngredient.nbt / items (that class maps onto Ingredient too): the partial ingredient's data and items
            Map.entry("net/minecraft/world/item/crafting/Ingredient.nbt", "partialIngredientNbt"),
            Map.entry("net/minecraft/world/item/crafting/Ingredient.items", "partialIngredientItems"));

    /**
     * Stood-in fields whose 1.21.1 owner stands for a narrower 1.20.1 class: "owner.field" to the static {@code (Object)Z} test that {@code instanceof} of the
     * accessor interface becomes. Forge's StrictNBTIngredient maps onto Ingredient, so "is a strict NBT ingredient" is no test of the class (every ingredient
     * would pass): it asks for the strict data-component ingredient or a 1.20.1 subclass ({@code Round6Compat.isStrictIngredient}).
     */
    static final Map<String, String> STAND_IN_INSTANCE_TESTS = Map.of(
            "net/minecraft/world/item/crafting/Ingredient.stack", "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat#isStrictIngredient",
            "net/minecraft/world/item/crafting/Ingredient.nbt", "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat#isPartialIngredient",
            "net/minecraft/world/item/crafting/Ingredient.items", "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat#isPartialIngredient");

    /** The setters of {@link #REMOVED_INSTANCE_FIELDS} fields whose type 1.21.1 changed: "owner.field" to the {@code Round6Compat} helper (takes the instance, then the value). */
    private static final Map<String, String> REMOVED_INSTANCE_FIELD_SETTERS = Map.of(
            "net/minecraft/world/level/storage/loot/LootPool.entries", "setLootPoolEntries",
            "net/minecraft/world/level/block/entity/RandomizableContainerBlockEntity.lootTable", "setContainerLootTableOf",
            "net/minecraft/world/item/ArmorItem.defaultModifiers", "setArmorDefaultModifiers",
            // the colour of 1.20.1's common base of the dust options, which 1.21.1 split over its two subclasses (the base is a layer class now)
            "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyDustParticleOptionsBase.color", "setDustColor");

    /**
     * An abstract {@code @Accessor getX()} of a field in {@link #REMOVED_INSTANCE_FIELDS} cannot apply (Mixin fails with "No candidates", or the class is dropped and
     * the call site gets an AbstractMethodError). The annotation goes and the mixin leaves its config (a plain interface); call sites ({@code ((Accessor) x).getX()}) go
     * to the migrate helper directly ({@link #redirectStandIns}), the cast included.
     */
    static boolean standInRemovedInstanceAccessor(MethodNode m, String target, String mixinClass, Stats st) {
        return standInRemovedInstanceAccessor(m, target, mixinClass, st, null);
    }

    /**
     * Also an accessor of a field that the stages' call tables rewrite ({@code $get$field} / {@code $set$field} rows of mc-calls.tsv, helper taking the
     * receiver first) when neither hand list has it: its call sites call that helper, exactly as a plain read or write of the field is rewritten.
     */
    static boolean standInRemovedInstanceAccessor(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables) {
        boolean setter = m.desc.endsWith(")V") && Type.getArgumentTypes(m.desc).length == 1;
        if ((m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 || !(m.desc.startsWith("()") || setter)) return false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) name = s;
        if (name == null) { // @Accessor without a value names the field after the method: getBlend / isBlend -> blend
            String n = m.name.startsWith("get") && m.name.length() > 3 ? m.name.substring(3) : m.name.startsWith("is") && m.name.length() > 2 ? m.name.substring(2)
                    : m.name.startsWith("set") && m.name.length() > 3 ? m.name.substring(3) : null;
            if (n != null) name = inflect(n);
        }
        if (name == null) return false;
        String helper = (setter ? REMOVED_INSTANCE_FIELD_SETTERS : REMOVED_INSTANCE_FIELDS).get(target + "." + name);
        // a field 1.21.1 still has under this name with another descriptor is a retyping: standInRetypedAccessors gives its callers the helper directly
        McMembers1201.Members host = McMembers1201.get(target);
        final String fieldName = name;
        String fieldDesc = setter ? Type.getArgumentTypes(m.desc)[0].getDescriptor() : Type.getReturnType(m.desc).getDescriptor();
        boolean retyped = host != null && host.fields().stream().anyMatch(f -> f.startsWith(fieldName + ":"))
                && !host.fields().contains(fieldName + ":" + fieldDesc); // same name, another descriptor (same descriptor, new meaning: the row applies)
        // a hand-listed field whose 1.21.1 type is the accessor's own (a Forge 1.16.5 List accessor of LootPool's entries, which 1.20.1 kept as an array):
        // the field answers the accessor natively, and the helper's descriptor (the 1.20.1 type) would not match the call sites
        if (helper != null && host != null && host.fields().contains(fieldName + ":" + fieldDesc)) return false;
        if (helper == null && tables != null && !retyped) {
            Mc1201Tables.Call rule = tables.calls.get(target + (setter ? ".$set$" : ".$get$") + name + m.desc);
            if (rule != null && !rule.helper().startsWith("=")) {
                String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
                String hd = rule.helperDesc() != null ? rule.helperDesc() : "(L" + target + ";" + m.desc.substring(1);
                helper = helperOwner + "|" + rule.helperName() + "|" + hd;
            }
        }
        if (helper == null) return false;
        owner.remove(a);
        st.instanceStandIns.put(mixinClass + "." + m.name + m.desc, helper);
        String test = STAND_IN_INSTANCE_TESTS.get(target + "." + name);
        if (test != null) st.standInInstanceTests.put(mixinClass, test);
        else st.standInInstanceTests.putIfAbsent(mixinClass, target);
        return true;
    }

    /**
     * An abstract instance {@code @Invoker} of a method whose signature changed, where a bridge row ({@code mc-bridges.tsv}) maps the old parameters onto
     * the new ones by position only (moved or dropped, none made up): the invoker is re-declared with the 1.21.1 descriptor, so Mixin finds the target,
     * and the call sites pass the old arguments through a bridge that reorders them ({@link #redirectStandIns}). Such an invoker exists because the
     * target is not public (MoreRed invokes the protected {@code ElementsModel.addQuads}, which lost its last parameter): a helper could not call it.
     */
    static boolean reshapeBridgedInvoker(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables, Mc1201Hierarchy h) {
        if (tables == null || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) return false;
        AnnotationNode a = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) a = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null || name.startsWith("<")) return false;
        for (Mc1201Tables.Bridge b : tables.bridges) {
            if (!b.oldName().equals(name) || !b.oldDesc().equals(m.desc) || !b.newName().equals(name)) continue;
            // a bridge row with a result adapter, or one that calls the old method through an interface (self:/mark:), reshapes only by type below
            boolean typed = b.ret() != null && (b.ret().startsWith("self:") || b.ret().startsWith("mark:"));
            if (b.ret() != null && !typed) continue;
            if (!target.equals(b.owner()) && !h.isSubclassOf(target, b.owner())) continue;
            if (!Type.getReturnType(b.oldDesc()).equals(Type.getReturnType(b.newDesc()))) continue;
            Type[] oldArgs = Type.getArgumentTypes(b.oldDesc()), newArgs = Type.getArgumentTypes(b.newDesc());
            int[] from = typed ? null : positionalMap(b, oldArgs, newArgs);
            String[] supply = new String[newArgs.length];
            if (from == null && !typed) {
                // a new parameter no old one carries, which the call table's own row for the method computes from an old argument
                // ({@code LivingEntityRenderer.setupRotations} gained a scale: {@code RoundCompat.defaultScale@4})
                Mc1201Tables.Call c = tables.calls.get(b.owner() + "." + name + b.oldDesc() + "@virtual");
                // a plain row applies to virtual calls as well (1.19.2 renderSlot: the graphics from the pose stack, Gui1192.graphics@0)
                if (c == null) c = tables.calls.get(b.owner() + "." + name + b.oldDesc());
                if (c != null && "=args".equals(c.helper()) && b.newDesc().equals(c.helperDesc())) from = argsMap(c.helperName(), oldArgs, newArgs, supply);
            }
            if (from == null && !typed) continue;
            if (from == null) {
                from = typeMap(oldArgs, newArgs, supply);
                if (from == null) continue;
            }
            st.reshapedInvokers.put(mixinClass + "." + m.name + m.desc, new Reshaped(b.newDesc(), from, supply));
            m.desc = b.newDesc();
            m.signature = null;
            m.parameters = null;
            m.invisibleParameterAnnotations = null;
            m.visibleParameterAnnotations = null;
            return true;
        }
        // no row: a GUI method that drew with a PoseStack and takes a GuiGraphics in 1.21.1, or one that drew without either and gained a
        // GuiGraphics in front (EditBox.renderHighlight(int, int, int, int), 1.21.1 renderHighlight(GuiGraphics, int, int, int, int))
        Reshaped g = graphicsInvoker(target, name, m.desc, h);
        if (g == null) return false;
        st.reshapedInvokers.put(mixinClass + "." + m.name + m.desc, g);
        m.desc = g.newDesc();
        m.signature = null;
        m.parameters = null;
        m.invisibleParameterAnnotations = null;
        m.visibleParameterAnnotations = null;
        return true;
    }

    private static final String GUI_GRAPHICS = "net/minecraft/client/gui/GuiGraphics";
    /** The runtime's GUI graphics helpers: {@code graphics(PoseStack)} (the graphics drawing with that stack), {@code frameGraphics()} (the frame's). */
    private static final String GUI_HELPERS = "org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192";

    /**
     * The 1.21.1 shape of an invoked method whose old descriptor the host lacks, when the only change is the GUI drawing context: its
     * {@code PoseStack} parameters are {@code GuiGraphics} now (the call passes {@code Gui1192.graphics(poseStack)}), or it gained a
     * {@code GuiGraphics} as first parameter (the call passes {@code Gui1192.frameGraphics()}); null when not exactly one overload is so.
     * The injector side of the same change is {@code InjectionRepair.graphicsOverload}.
     */
    static Reshaped graphicsInvoker(String target, String name, String oldDesc, Mc1201Hierarchy h) {
        if (h == null || !Boolean.FALSE.equals(hasMember(target, name + oldDesc, true, h, new java.util.HashSet<>()))) return null;
        List<String> cands = new ArrayList<>();
        collectOverloads(target, name, h, cands, new java.util.HashSet<>());
        if (cands.isEmpty()) return null;
        Type[] o = Type.getArgumentTypes(oldDesc);
        Type ret = Type.getReturnType(oldDesc);
        String swapped = org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair.graphicsOverload(oldDesc, cands, ret.getSort() == Type.VOID);
        if (swapped != null) {
            Type[] n = Type.getArgumentTypes(swapped);
            int[] from = new int[n.length];
            String[] supply = new String[n.length];
            for (int i = 0; i < n.length; i++) {
                if (n[i].equals(o[i])) from[i] = i;
                else {
                    from[i] = -1;
                    supply[i] = GUI_HELPERS + ".graphics@" + i;
                }
            }
            return new Reshaped(swapped, from, supply);
        }
        String added = null;
        for (String d : cands) {
            Type[] n = Type.getArgumentTypes(d);
            if (n.length != o.length + 1 || !Type.getReturnType(d).equals(ret)) continue;
            if (n[0].getSort() != Type.OBJECT || !n[0].getInternalName().equals(GUI_GRAPHICS)) continue;
            if (!java.util.Arrays.asList(n).subList(1, n.length).equals(java.util.Arrays.asList(o))) continue;
            if (added != null) return null;
            added = d;
        }
        if (added == null) return null;
        int[] from = new int[o.length + 1];
        String[] supply = new String[o.length + 1];
        from[0] = -1;
        supply[0] = GUI_HELPERS + ".frameGraphics";
        for (int i = 0; i < o.length; i++) from[i + 1] = i;
        return new Reshaped(added, from, supply);
    }

    /** The descriptors of the methods named {@code name} that {@code owner} and its Minecraft supers declare. */
    private static void collectOverloads(String owner, String name, Mc1201Hierarchy h, List<String> out, java.util.Set<String> seen) {
        if (!seen.add(owner) || owner.startsWith("java/")) return;
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm != null) for (String key : mm.methods()) if (key.startsWith(name + "(") && !out.contains(key.substring(name.length()))) out.add(key.substring(name.length()));
        for (String s : h.supers(owner)) collectOverloads(s, name, h, out, seen);
    }

    /**
     * For each new parameter the first unused old parameter of the same type, in order; a new parameter none carries is supplied by its
     * {@link #INVOKER_SUPPLIERS} helper ({@code -1} in the map, the helper in {@code supply}), else null. Old parameters left over are dropped.
     */
    static int[] typeMap(Type[] oldArgs, Type[] newArgs, String[] supply) {
        int[] from = new int[newArgs.length];
        boolean[] used = new boolean[oldArgs.length];
        for (int j = 0; j < newArgs.length; j++) {
            from[j] = -1;
            for (int i = 0; i < oldArgs.length; i++) {
                if (!used[i] && oldArgs[i].equals(newArgs[j])) {
                    from[j] = i;
                    used[i] = true;
                    break;
                }
            }
            if (from[j] >= 0) continue;
            if (newArgs[j].getSort() != Type.OBJECT) return null;
            supply[j] = INVOKER_SUPPLIERS.get(newArgs[j].getInternalName());
            if (supply[j] == null) return null;
        }
        return from;
    }

    /**
     * For each new parameter the old one the row gives it, or null when a row token is anything but a position, "null" or a helper computing the old
     * parameter from new ones ({@code Helper.method@N}), or a new parameter gets none.
     */
    /**
     * The argument map of an {@code =args} call row (one token per NEW parameter: an old index, or {@code Helper.method@N} computing it from old argument N,
     * {@code Helper.method@a+b+c+d} from several: four colour floats packed into one int):
     * for each new parameter its old one, or -1 with {@code supply[j]} = "owner/Helper.method@N"; null when a token is anything else or a type differs.
     */
    static int[] argsMap(String row, Type[] oldArgs, Type[] newArgs, String[] supply) {
        String[] tokens = row.split(",", -1);
        if (tokens.length != newArgs.length) return null;
        int[] from = new int[newArgs.length];
        for (int j = 0; j < tokens.length; j++) {
            String tok = tokens[j].trim();
            if (tok.matches("\\d+")) {
                int i = Integer.parseInt(tok);
                if (i >= oldArgs.length || !oldArgs[i].equals(newArgs[j])) return null;
                from[j] = i;
                continue;
            }
            if (!tok.matches("[\\w$./]+\\.[\\w$]+@\\d+(\\+\\d+)*")) return null;
            int at = tok.lastIndexOf('@');
            for (String a : tok.substring(at + 1).split("\\+")) if (Integer.parseInt(a) >= oldArgs.length) return null;
            String cls = tok.substring(0, tok.lastIndexOf('.', at));
            from[j] = -1;
            supply[j] = (cls.contains("/") ? cls : Mc1201Tables.HELPER_PACKAGE + cls) + tok.substring(tok.lastIndexOf('.', at));
        }
        return from;
    }

    static int[] positionalMap(Mc1201Tables.Bridge b, Type[] oldArgs, Type[] newArgs) {
        List<String> tokens = b.args();
        if (tokens.isEmpty()) {
            if (oldArgs.length > newArgs.length) return null;
            tokens = new ArrayList<>();
            for (int i = 0; i < oldArgs.length; i++) tokens.add(Integer.toString(i));
        }
        if (tokens.size() != oldArgs.length) return null;
        int[] from = new int[newArgs.length];
        java.util.Arrays.fill(from, -1);
        for (int i = 0; i < tokens.size(); i++) {
            String tok = tokens.get(i);
            // an old parameter the bridge computes from the new ones (Helper.method@N) is not passed to the new method either: dropped like "null"
            if (tok.equals("null") || tok.matches("[\\w$.]+@\\d+")) continue;
            if (!tok.matches("\\d+")) return null;
            int j = Integer.parseInt(tok);
            if (j >= newArgs.length || from[j] >= 0 || !oldArgs[i].equals(newArgs[j])) return null;
            from[j] = i;
        }
        for (int f : from) if (f < 0) return null;
        return from;
    }

    /**
     * An abstract instance {@code @Invoker} of a Minecraft method whose 1.20.1 shape 1.21.1 lacks, while the call table ({@code mc-calls.tsv}) already redirects a plain
     * call of that method to a static helper taking the receiver first (Botania's {@code RecipeManagerAccessor.botania_getAll} invokes the private
     * {@code RecipeManager.byType(RecipeType)} returning a Map, which now returns holders). The annotation goes and call sites of the invoker
     * ({@link #redirectStandIns}) call that helper, exactly as a direct call of the method would.
     */
    static boolean standInRemovedInstanceInvoker(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables, Mc1201Hierarchy h) {
        if (tables == null || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) return false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null || name.startsWith("<") || name.matches("[fm]_\\d+_.*")) return false;
        // a row for invokers alone comes first: plain calls of the method are renamed in place, which an invoker's caller cannot do (1.16's Screen.addButton)
        Mc1201Tables.Call rule = tables.calls.get(target + "." + name + m.desc + "@invoker");
        if (rule == null) rule = tables.calls.get(target + "." + name + m.desc);
        // an invoker's call is a virtual one: a row only for virtual calls applies too (1.18.2 LivingEntity.getExperienceReward(Player), whose
        // super calls go elsewhere: Ars Nouveau's ExpInvokerMixin, found in 1.18.2 by its descriptor alone)
        if (rule == null) rule = tables.calls.get(target + "." + name + m.desc + "@virtual");
        // or the row of a super class: the target inherited or overrode the method (PathfinderMob, the row is Mob.onLeashDistance)
        String receiver = target;
        for (String c = target; rule == null && h != null; ) {
            List<String> sup = h.supers(c);
            if (sup.isEmpty() || !sup.get(0).startsWith("net/minecraft/") || Boolean.TRUE.equals(h.isInterface(sup.get(0)))) break;
            c = sup.get(0);
            rule = tables.calls.get(c + "." + name + m.desc);
            if (rule == null) rule = tables.calls.get(c + "." + name + m.desc + "@virtual");
            if (rule != null) receiver = c;
        }
        if (rule == null || rule.helper().startsWith("=")) return false;
        if (!Boolean.FALSE.equals(hasMember(target, name + m.desc, true, h, new java.util.HashSet<>()))) return false; // the host has it: Mixin applies the invoker
        String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
        Type[] args = Type.getArgumentTypes(m.desc);
        StringBuilder d = new StringBuilder("(L").append(receiver).append(';');
        for (Type t : args) d.append(t.getDescriptor());
        d.append(')').append(Type.getReturnType(m.desc).getDescriptor());
        // a row that spells the helper's descriptor out takes the invoker only when it is that same receiver-first shape (Botania's
        // AccessorLivingEntity.callCreateLootContext, row LivingEntity.createLootContext -> Loot1192.entityLootContext(LivingEntity, boolean, DamageSource))
        String call = d.toString();
        if (rule.helperDesc() != null && !rule.helperDesc().equals(call)) {
            // or the same shape with a super class of the target as the receiver (the target class is not public: MineshaftPieces.MineShaftPiece,
            // whose helper Mineshaft1165 takes a StructurePiece)
            if (!receiverWidened(rule.helperDesc(), call, target, h)) return false;
            call = rule.helperDesc();
        }
        owner.remove(a);
        st.instanceStandIns.put(mixinClass + "." + m.name + m.desc, helperOwner + "|" + rule.helperName() + "|" + call);
        st.standInInstanceTests.putIfAbsent(mixinClass, target);
        return true;
    }

    /** {@code helperDesc} is {@code call} with its first parameter (the receiver, {@code target}) replaced by a super class of {@code target}. */
    static boolean receiverWidened(String helperDesc, String call, String target, Mc1201Hierarchy h) {
        Type[] want = Type.getArgumentTypes(helperDesc);
        Type[] have = Type.getArgumentTypes(call);
        if (want.length != have.length || want.length == 0 || !Type.getReturnType(helperDesc).equals(Type.getReturnType(call))) return false;
        for (int i = 1; i < want.length; i++) if (!want[i].equals(have[i])) return false;
        if (want[0].getSort() != Type.OBJECT) return false;
        String receiver = want[0].getInternalName();
        return receiver.equals(target) || (h != null && h.isSubclassOf(target, receiver));
    }

    /**
     * A static {@code @Accessor} / {@code @Invoker} with a body (the interface-mixin idiom {@code static Map getX() { throw new AssertionError(); }}) of a Minecraft
     * member that 1.21.1 no longer has cannot apply: Mixin skips the mixin and the call site then fails with {@code NoSuchMethodError getX$mixin$md$...}. For the
     * members in {@link #REMOVED_STATIC_MEMBERS} the annotation is dropped and the body calls the migrate helper, so callers keep working.
     */
    /** Removed static fields whose static setter accessor ({@code static void set(T)}) has a helper too: the getter's helper with {@code set} in front. */
    private static final java.util.Set<String> SETTABLE = java.util.Set.of("com/mojang/realmsclient/gui/screens/RealmsPlayerScreen.OPTIONS_BACKGROUND");

    static boolean standInRemovedStaticMember(MethodNode m, String target, String mixinClass, Stats st) {
        return standInRemovedStaticMember(m, target, mixinClass, st, null);
    }

    /**
     * Also every static {@code @Invoker} of a Minecraft method that 1.21.1 lacks and the call table ({@code mc-calls.tsv}) already redirects to a static helper
     * ({@code PotionBrewing.addMix} to {@code LegacyBrewing.addPotionMix}, ...): the invoker calls that helper, exactly as a plain call of the method would.
     */
    static boolean standInRemovedStaticMember(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables) {
        int acc = m.access;
        if ((acc & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 && (acc & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0 && tables != null)
            return standInInstanceInvokerOfStatic(m, target, mixinClass, st, tables);
        if ((acc & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (acc & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) return false;
        boolean invoker = false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
        if (a == null) a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;"); }
        if (a == null) a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) return false;
        invoker = a.desc.endsWith("Invoker;");
        boolean setter = !invoker && Type.getArgumentTypes(m.desc).length == 1 && Type.getReturnType(m.desc) == Type.VOID_TYPE;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) name = s;
        if (name == null && invoker) name = invokerTargetName(m.name);
        if (name == null && !invoker) name = accessorTargetName(m.name);
        if (name == null) return false;
        String field = invoker ? null : REMOVED_STATIC_FIELDS.get(target + "." + name);
        if (!invoker && field == null && tables != null && m.desc.startsWith("()")) {
            // a static getter of a field 1.21.1 removed whose reads the field table ({@code mc-fields.tsv}) already gives to a helper without arguments
            // ({@code PotionBrewing.POTION_MIXES} to {@code LegacyBrewing.potionMixes}: Quark's AccessorPotionBrewing): the accessor calls that helper,
            // exactly as a plain read of the field would
            Mc1201Tables.Field row = tables.fields.get(target + "." + name + ":" + Type.getReturnType(m.desc).getDescriptor());
            if (row != null && "none".equals(row.newDesc()) && row.post().lastIndexOf('.') > 0) {
                int dot = row.post().lastIndexOf('.');
                String cls = row.post().substring(0, dot);
                field = (cls.contains("/") ? cls : Mc1201Tables.HELPER_PACKAGE + cls) + "#" + row.post().substring(dot + 1);
            }
        }
        if (!invoker && setter && field == null && tables != null) {
            // a static setter of a field 1.21.1 removed whose writes the call table ({@code mc-calls.tsv}, a {@code $put$} row) already gives to a helper
            // ({@code Chicken.FOOD_ITEMS} to {@code AnimalFood1201.setChicken}: a mod adding its seeds to the chicken food through a static setter accessor):
            // the accessor calls that helper, exactly as a plain write of the field would
            Mc1201Tables.Call put = tables.calls.get(target + ".$put$" + name + m.desc);
            McMembers1201.Members host = McMembers1201.get(target);
            // 1.21.1 may have a field of that name and type with other contents (HoeItem.TILLABLES): the reads that go to a helper say so
            Mc1201Tables.Field read = tables.fields.get(target + "." + name + ":" + Type.getArgumentTypes(m.desc)[0].getDescriptor());
            boolean replaced = read != null && "none".equals(read.newDesc());
            if (put != null && !put.helper().startsWith("=") && put.helperName() != null && (put.helperDesc() == null || put.helperDesc().equals(m.desc))
                    && host != null && (replaced || !host.fields().contains(name + ":" + Type.getArgumentTypes(m.desc)[0].getDescriptor()))) {
                field = (put.helper().contains("/") ? put.helper() : Mc1201Tables.HELPER_PACKAGE + put.helper()) + "#" + put.helperName();
            }
        }
        if (!invoker && !setter && field == null && !m.desc.startsWith("()")) return false;
        String helperOwner = "org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat";
        String helper = field != null ? field : REMOVED_STATIC_MEMBERS.get(target + "." + name);
        if (setter && field == null) {
            helper = REMOVED_STATIC_MEMBERS.get(target + "." + name);
            if (helper == null || !SETTABLE.contains(target + "." + name) || helper.contains("#")) return false;
            helper = "set" + Character.toUpperCase(helper.charAt(0)) + helper.substring(1);
        }
        // a static getter @Accessor of a field the stages' mc-fields rows moved or retyped (1.18.2's PoiType.ARMORER is 1.19's PoiTypes.ARMORER key), when
        // neither hand list above has it: the accessor reads it exactly as a plain read of the field is rewritten
        if (helper == null && !invoker && !setter && tables != null) {
            Mc1201Tables.Field rule = tables.fields.get(target + "." + name + ":" + Type.getReturnType(m.desc).getDescriptor());
            if (rule != null) return standInMovedStaticField(m, owner, a, target, name, mixinClass, st, rule);
        }
        if (helper == null && invoker && tables != null && name.equals("<init>")) {
            // a constructor invoker ({@code @Invoker("<init>") static WoodType create(String)}) of a constructor 1.21.1 lacks: the constructor row's factory
            String ctor = m.desc.substring(0, m.desc.indexOf(')') + 1) + "V";
            Mc1201Tables.Call rule = tables.calls.get(target + ".<init>" + ctor);
            McMembers1201.Members host = McMembers1201.get(target);
            // a row that rewrites the constructor call in place ({@code =args}, {@code =swap}, ...: DoorBlock(Properties) is DoorBlock(BlockSetType, Properties)):
            // no helper to call, the invoker builds the object itself with the 1.21.1 constructor
            if (rule != null && rule.helper().startsWith("=") && ("L" + target + ";").equals(Type.getReturnType(m.desc).getDescriptor()) && host != null
                    && !host.methods().contains("<init>" + ctor)) {
                return standInInPlaceConstructorInvoker(m, owner, a, target, mixinClass, st, rule, host);
            }
            if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null && !rule.helperDesc().equals(m.desc)
                    || !("L" + target + ";").equals(Type.getReturnType(m.desc).getDescriptor()) || host == null || host.methods().contains("<init>" + ctor)) return false;
            helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
            helper = rule.helperName();
        }
        if (helper == null && invoker && tables != null) {
            Mc1201Tables.Call rule = tables.calls.get(target + "." + name + m.desc);
            if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null && !rule.helperDesc().equals(m.desc)) return false;
            if (Boolean.TRUE.equals(McMembers1201.isStatic(target, name + m.desc))) return false; // the host still has it: Mixin applies the invoker
            helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
            helper = rule.helperName();
        }
        if (helper == null) return false;
        if (helper.contains("#")) {
            helperOwner = helper.substring(0, helper.indexOf('#'));
            helper = helper.substring(helper.indexOf('#') + 1);
        }
        owner.remove(a);
        // a setter's @Mutable goes with its @Accessor: the method is plain code now
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) l.removeIf(x -> x.desc.equals("Lorg/spongepowered/asm/mixin/Mutable;"));
        }
        st.standIns.put(mixinClass + "." + m.name + m.desc, helperOwner + "#" + helper);
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        int slot = 0;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helperOwner,
                helper, invoker || setter || field != null ? m.desc : "()" + Type.getReturnType(m.desc).getDescriptor(), false));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(m.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        m.maxStack = Math.max(slot, 2);
        m.maxLocals = slot;
        return true;
    }

    /**
     * A static constructor {@code @Invoker} ({@code @Invoker("<init>") static DoorBlock create(Properties)}) of a constructor 1.21.1 lacks whose call-table row
     * rewrites the call in place ({@code =args}, {@code =swap}, {@code =pop}, ...): there is no helper to send the callers to, so the invoker's body becomes
     * {@code return new Target(args...)} with the row applied, exactly what a plain {@code new Target(args...)} in the mod becomes (the class was migrated
     * before its mixins are handled, so the row is applied here). The interface leaves its config like the other stand-ins, so its callers cannot call it:
     * they get a private static bridge with the same body ({@link #redirectStandIns}, {@link Stats#ctorStandIns}). Nothing changes when the 1.21.1 class
     * lacks the rewritten constructor or declares it private or package-private. A protected one (the reason the mod had an invoker) is built through
     * {@code ProtectedAccess1201.construct} ({@link ProtectedCalls1201#rewriteProtectedConstructors}): a plain NEW of it from the mod's classes is illegal.
     */
    private static boolean standInInPlaceConstructorInvoker(MethodNode m, List<AnnotationNode> owner, AnnotationNode a, String target, String mixinClass, Stats st,
            Mc1201Tables.Call rule, McMembers1201.Members host) {
        MethodNode body = inPlaceConstructorBody(target, m.desc, rule);
        if (body == null) return false;
        String made = constructorOf(body);
        if (made == null || !host.methods().contains(made)) return false;
        McMembers1201.Members hidden = McMembers1201.hidden(target);
        if (hidden != null && hidden.methods().contains(made)) return false;   // private or package-private: only the generated invoker reaches it
        // a protected constructor (LegacySinglePoolElement's, which an invoker exists for): the mod's classes may not NEW it, the body builds it reflectively
        ProtectedCalls1201.rewriteProtectedConstructors(mixinClass, body);
        owner.remove(a);
        st.ctorStandIns.put(mixinClass + "." + m.name + m.desc, body);
        MethodNode copy = copyOf(body, m.access, m.name);
        m.instructions = copy.instructions;
        m.tryCatchBlocks = new ArrayList<>();
        if (m.localVariables != null) m.localVariables.clear();
        m.maxStack = body.maxStack;
        m.maxLocals = body.maxLocals;
        return true;
    }

    /**
     * An interface that only holds static constructor {@code @Invoker}s ({@code @Invoker("<init>") static RecordItem create(int, SoundEvent, Properties)}) of a
     * class the layer hosts with its own stand-in: each becomes {@code return new StandIn(args...)}, with the constructor's call row applied when there is
     * one, which is what a plain {@code new} of the class in the mod becomes. The interface leaves its config, and its callers get a private copy of the body
     * ({@link Stats#ctorStandIns}). False, and nothing changed, when the interface holds anything else.
     */
    private static boolean constructorInvokersOfStandIn(ClassNode node, String target, Stats st, Mc1201Tables tables) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0 || node.methods.isEmpty() || !target.startsWith("org/kylebeep/legacyconnector/")) return false;
        Map<MethodNode, MethodNode> bodies = new java.util.LinkedHashMap<>();
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) return false;
            AnnotationNode a = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (a == null) a = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (a == null || a.values == null || !a.values.contains("<init>") || !("L" + target + ";").equals(Type.getReturnType(m.desc).getDescriptor())) return false;
            Mc1201Tables.Call rule = tables == null ? null : tables.calls.get(target + ".<init>" + m.desc.substring(0, m.desc.indexOf(')') + 1) + "V");
            if (rule != null && !rule.helper().startsWith("=")) return false;
            MethodNode body = inPlaceConstructorBody(target, m.desc, rule);
            if (body == null) return false;
            bodies.put(m, body);
        }
        bodies.forEach((m, body) -> {
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
                if (l != null) l.removeIf(x -> x.desc.equals("Lorg/spongepowered/asm/mixin/gen/Invoker;"));
            }
            st.ctorStandIns.put(node.name + "." + m.name + m.desc, body);
            m.instructions = copyOf(body, m.access, m.name).instructions;
            m.tryCatchBlocks = new ArrayList<>();
            if (m.localVariables != null) m.localVariables.clear();
            m.maxStack = body.maxStack;
            m.maxLocals = body.maxLocals;
        });
        return true;
    }

    /**
     * A static getter {@code @Accessor} of a field an mc-fields row rewrites: the body is {@code return Target.FIELD;} with the row applied (the new field and its
     * conversion back to the old type, {@link Mc1201Migration#rewriteField}). Callers of the dropped interface get a private copy of that body, as constructor
     * invokers do ({@code ctorStandIns}).
     */
    private static boolean standInMovedStaticField(MethodNode m, List<AnnotationNode> owner, AnnotationNode a, String target, String name, String mixinClass,
            Stats st, Mc1201Tables.Field rule) {
        Type type = Type.getReturnType(m.desc);
        MethodNode body = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC,
                "lc$fieldAccessor", m.desc, null, null);
        org.objectweb.asm.tree.FieldInsnNode read = new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETSTATIC, target, name, type.getDescriptor());
        body.instructions.add(read);
        body.instructions.add(new org.objectweb.asm.tree.InsnNode(type.getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        try {
            Mc1201Migration.rewriteField(body, read, rule);
        } catch (RuntimeException e) {
            return false;
        }
        body.maxStack = 4;
        body.maxLocals = 0;
        owner.remove(a);
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (l != null) l.removeIf(x -> x.desc.equals("Lorg/spongepowered/asm/mixin/Mutable;"));
        }
        st.ctorStandIns.put(mixinClass + "." + m.name + m.desc, body);
        MethodNode copy = copyOf(body, m.access, m.name);
        m.instructions = copy.instructions;
        m.tryCatchBlocks = new ArrayList<>();
        if (m.localVariables != null) m.localVariables.clear();
        m.maxStack = body.maxStack;
        m.maxLocals = body.maxLocals;
        return true;
    }

    /**
     * {@code static Target name(args) { return new Target(args); }} with the in-place row applied to the constructor call; null when the row does not apply
     * (a malformed {@code =args} row, or one that renames the call away from a constructor). Without a row the call stays as it is.
     */
    static MethodNode inPlaceConstructorBody(String target, String invokerDesc, Mc1201Tables.Call rule) {
        String ctor = invokerDesc.substring(0, invokerDesc.indexOf(')') + 1) + "V";
        MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC,
                "lc$ctorInvoker", invokerDesc, null, null);
        b.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, target));
        b.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DUP));
        int slot = 0;
        for (Type t : Type.getArgumentTypes(invokerDesc)) {
            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        org.objectweb.asm.tree.MethodInsnNode call = new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESPECIAL, target, "<init>", ctor, false);
        b.instructions.add(call);
        b.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ARETURN));
        b.maxLocals = slot;
        try {
            if (rule != null) Mc1201Migration.rewriteInPlace(b, call, rule);
        } catch (RuntimeException e) {
            return null;   // a row this call shape does not fit (the plain rewrite would throw the same at a real call site)
        }
        if (!call.name.equals("<init>") || !call.owner.equals(target)) return null;
        int now = 0;
        for (Type t : Type.getArgumentTypes(call.desc)) now += t.getSize();
        // NEW + DUP, the new arguments, the old ones a helper takes, a post hook's DUP and arguments: a generous bound (ClassWriter(0) keeps it as is)
        b.maxStack = 4 + 2 * (slot + now);
        return b;
    }

    /** {@code <init>desc} of the constructor the body calls on its NEW, or null. */
    private static String constructorOf(MethodNode body) {
        for (org.objectweb.asm.tree.AbstractInsnNode in : body.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL && mi.name.equals("<init>")) {
                return "<init>" + mi.desc;
            }
        }
        return null;
    }

    /** A fresh copy of a generated method (own instruction nodes) under another access and name. */
    private static MethodNode copyOf(MethodNode src, int access, String name) {
        MethodNode c = new MethodNode(access, name, src.desc, null, null);
        src.instructions.resetLabels();
        for (org.objectweb.asm.tree.AbstractInsnNode in : src.instructions) in.accept(c);
        c.maxStack = src.maxStack;
        c.maxLocals = src.maxLocals;
        return c;
    }

    /**
     * An instance {@code @Invoker} of a STATIC Minecraft method (Mixin allows it; mods call it on any instance of the target, even one built only for that, as in
     * {@code ((PotionBrewingAccessor) new PotionBrewing()).callAddMix(...)}) whose method 1.21.1 lacks and the call table redirects to a static helper: the
     * annotation goes, the method gets a body calling the helper, and the call sites call the helper without the receiver ({@link #redirectStandIns}).
     * The tables cannot tell a static 1.20.1 method from an instance one, so this takes only rows keyed {@code desc@static} (the same helper as the plain
     * row); an invoker of an instance method goes to {@link #standInRemovedInstanceInvoker} (helper with the receiver first).
     */
    private static boolean standInInstanceInvokerOfStatic(MethodNode m, String target, String mixinClass, Stats st, Mc1201Tables tables) {
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String s) name = s;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null) return false;
        Mc1201Tables.Call rule = tables.calls.get(target + "." + name + m.desc + "@static");
        if (rule == null || rule.helper().startsWith("=") || rule.helperDesc() != null && !rule.helperDesc().equals(m.desc)) return false;
        if (McMembers1201.isStatic(target, name + m.desc) != null) return false;   // the host still has it (static or not): Mixin applies the invoker
        String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
        owner.remove(a);
        st.staticInvokers.put(mixinClass + "." + m.name + m.desc, helperOwner + "#" + rule.helperName());
        m.access &= ~org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        m.instructions.clear();
        int slot = 1;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helperOwner, rule.helperName(), m.desc, false));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(m.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        m.maxStack = Math.max(slot, 2);
        m.maxLocals = slot;
        return true;
    }

    /**
     * A static {@code @Invoker} of a method that 1.21.1 declares public and static on its target, rewritten to call it directly (what the generated invoker
     * would do); for an interface whose other members {@link #standInRemovedStaticMember} replaced, so it can leave the config. False when it does not apply.
     */
    static boolean directStaticInvoker(MethodNode m, String target, String mixinClass, Stats st) {
        if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0) return false;
        List<AnnotationNode> owner = m.invisibleAnnotations;
        AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
        if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Invoker;"); }
        if (a == null) return false;
        String name = null;
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
        if (name == null) name = invokerTargetName(m.name);
        if (name == null || name.startsWith("<")) return false;
        if (!Boolean.TRUE.equals(McMembers1201.isStatic(target, name + m.desc))) return false;
        McMembers1201.Members hidden = McMembers1201.hidden(target);
        if (hidden != null && hidden.methods().contains(name + m.desc)) return false;   // private or package-private: only the generated invoker reaches it
        owner.remove(a);
        // the interface may leave the config: its callers go straight to the method ({@link #redirectStandIns})
        st.standIns.put(mixinClass + "." + m.name + m.desc, target + "#" + name);
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        int slot = 0;
        for (Type t : Type.getArgumentTypes(m.desc)) {
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, target, name, m.desc, false));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(m.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        m.maxStack = Math.max(slot, 2);
        m.maxLocals = slot;
        return true;
    }

    /**
     * The static invokers that {@link #standInRemovedStaticMember} stands in in a mixin interface of ANOTHER jar (a library nested in the jar being
     * translated, translated on its own): the jar's calls of them go to the helper too ({@link #redirectStandIns}), since that interface leaves its config.
     * {@code node} is a scratch copy (its methods are rewritten); only {@code st.standIns} is filled.
     */
    static void foreignStandIns(ClassNode node, Mc1201Tables t, Stats st) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) return;
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return;
        List<String> targets = targets(mixin);
        if (targets.size() != 1) return;
        Set<MethodNode> stoodIn = new HashSet<>();
        for (MethodNode m : node.methods) if (standInRemovedStaticMember(m, targets.get(0), node.name, st, t)) stoodIn.add(m);
        if (!stoodIn.isEmpty()) directStaticInvokers(node, stoodIn, targets.get(0), st);
    }

    /** The interface's methods without the stood-in ones, after its own translation made the other static invokers direct calls (on copies). */
    private static List<MethodNode> directStaticInvokers(ClassNode node, Set<MethodNode> stoodIn, String target, Stats st) {
        List<MethodNode> rest = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (stoodIn.contains(m)) continue;
            MethodNode copy = new MethodNode(m.access, m.name, m.desc, m.signature, null);
            if (m.visibleAnnotations != null) copy.visibleAnnotations = new ArrayList<>(m.visibleAnnotations);
            if (m.invisibleAnnotations != null) copy.invisibleAnnotations = new ArrayList<>(m.invisibleAnnotations);
            rest.add(directStaticInvoker(copy, target, node.name, st) ? copy : m);
        }
        return rest;
    }

    /**
     * The accessors and invokers of a mixin interface of a PEER jar (another legacy jar of the set, translated on its own) that its translation stands in:
     * the static ones ({@link #foreignStandIns}) and the instance ones ({@link #standInRemovedInstanceAccessor}, {@link #standInRemovedInstanceInvoker}), which
     * leave the interface. An add-on calling its base mod's accessor (a stove of an add-on asking the base mod's {@code RecipeManagerAccessor}) then calls
     * the same helper ({@link #redirectStandIns}) and does not fail with NoSuchMethodError. {@code node} is a scratch copy; only the stand-in maps are filled.
     */
    static void peerStandIns(ClassNode node, Mc1201Tables t, Mc1201Hierarchy h, Stats st) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) return;
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        if (mixin == null) return;
        List<String> targets = targets(mixin);
        if (targets.size() != 1) return;
        Set<MethodNode> stoodIn = new HashSet<>();
        for (MethodNode m : node.methods) if (standInRemovedStaticMember(m, targets.get(0), node.name, st, t)) stoodIn.add(m);
        List<MethodNode> others = stoodIn.isEmpty() ? node.methods : directStaticInvokers(node, stoodIn, targets.get(0), st);
        boolean instance = false;
        for (MethodNode m : others) {
            // an invoker the peer's own translation re-declares with the 1.21.1 descriptor (its jar's calls go through a bridge): this jar's calls do too.
            // A copy is reshaped: the peer's class is only read here
            MethodNode copy = new MethodNode(m.access, m.name, m.desc, null, null);
            copy.visibleAnnotations = m.visibleAnnotations;
            copy.invisibleAnnotations = m.invisibleAnnotations;
            if (reshapeBridgedInvoker(copy, targets.get(0), node.name, st, t, h)) continue;
            if (standInRemovedInstanceAccessor(m, targets.get(0), node.name, st, t) || standInRemovedInstanceInvoker(m, targets.get(0), node.name, st, t, h)) instance |= stoodIn.add(m);
            else {
                String now = AccessorNames1201.newName(m, targets, h);
                if (now != null) st.renamedAccessors.put(node.name + "." + m.name + m.desc, now);
            }
        }
        // accessors of a field 1.21.1 kept with another type (TitleScreen.splash, a SplashRenderer now): the peer's translation takes them off the interface
        // too, on a copy here (the scan still reads the class's method list)
        ClassNode rest = new ClassNode();
        rest.name = node.name;
        rest.access = node.access;
        rest.methods = new ArrayList<>(others);
        rest.methods.removeAll(stoodIn);
        // the two cases in which the peer's own translation takes the interface out of its config
        boolean abstractLeft = rest.methods.stream().anyMatch(m -> (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0);
        if (!stoodIn.isEmpty() && (instance || !abstractLeft) && rest.methods.stream().noneMatch(Mixin1201::hasMixinAnnotation)) st.peerInterfacesGone.add(node.name);
        if (standInRetypedAccessors(rest, targets.get(0), h, t, st) > 0 && rest.methods.stream().noneMatch(Mixin1201::hasMixinAnnotation)) st.peerInterfacesGone.add(node.name);
    }

    /** The field an {@code @Accessor} without a value names, the way Mixin infers it: {@code getRecipes}, {@code isOpen}, {@code setRecipes} to the lower-camel rest. */
    static String accessorTargetName(String method) {
        for (String prefix : new String[] {"get", "is", "set"}) {
            if (method.length() > prefix.length() && method.startsWith(prefix) && Character.isUpperCase(method.charAt(prefix.length()))) {
                return inflect(method.substring(prefix.length())); // getBY_NAME -> BY_NAME, as Mixin reads it
            }
        }
        return null;
    }

    /**
     * The target of an {@code @Invoker} without a value, as Mixin reads it: {@code callFoo} / {@code invokeFoo} target {@code foo}, and a name without
     * such a prefix targets the method of that very name ({@code @Invoker static ConfiguredFeature register(String, ConfiguredFeature)}).
     */
    static String invokerTargetName(String method) {
        for (String prefix : new String[] {"invoke", "call"}) {
            if (method.length() > prefix.length() && method.startsWith(prefix) && Character.isUpperCase(method.charAt(prefix.length()))) {
                return Character.toLowerCase(method.charAt(prefix.length())) + method.substring(prefix.length() + 1);
            }
        }
        return method.startsWith("<") ? null : method;
    }

    /**
     * Whether a method still carries an annotation Mixin acts on (its own or MixinExtras'). Others (JetBrains {@code @NotNull} on a stood-in accessor) do not keep
     * an interface in the config: it counted as a plain interface mixin, which cannot target a class ("is not an interface").
     */
    static boolean hasMixinAnnotation(MethodNode m) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/")) return true;
        }
        return false;
    }

    /**
     * Calls of a re-declared invoker with its old descriptor go through a static bridge of the calling class, which passes each old argument to its new
     * position (and leaves the dropped ones out) and calls the invoker with the 1.21.1 descriptor.
     */
    static int redirectReshapedInvokers(Iterable<ClassNode> nodes, Stats st) {
        if (st.reshapedInvokers.isEmpty()) return 0;
        int n = 0;
        for (ClassNode c : nodes) {
            java.util.Set<String> bridges = new HashSet<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
                Reshaped r = st.reshapedInvokers.get(mi.owner + "." + mi.name + mi.desc);
                if (r == null) continue;
                String bridgeName = "lc$reshapedInvoker$" + mi.name;
                String bridgeDesc = "(L" + mi.owner + ";" + mi.desc.substring(1);
                if (bridges.add(bridgeName + bridgeDesc)) {
                    MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, bridgeName, bridgeDesc, null, null);
                    Type[] oldArgs = Type.getArgumentTypes(mi.desc);
                    int[] slots = new int[oldArgs.length];
                    int slot = 1;
                    for (int i = 0; i < oldArgs.length; i++) { slots[i] = slot; slot += oldArgs[i].getSize(); }
                    b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
                    Type[] newArgs = Type.getArgumentTypes(r.newDesc());
                    for (int k = 0; k < r.from().length; k++) {
                        int j = r.from()[k];
                        if (j >= 0) {
                            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(oldArgs[j].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slots[j]));
                            continue;
                        }
                        // a new parameter no old one carries: its supplier (Bakery1192.baker for the baker of the bake in progress)
                        String helper = r.supply()[k];
                        String takes = "";
                        int at = helper.lastIndexOf('@');
                        if (at > 0) {
                            // computed from old arguments (Helper.method@N, Helper.method@a+b+c+d)
                            StringBuilder t = new StringBuilder();
                            for (String a : helper.substring(at + 1).split("\\+")) {
                                int i = Integer.parseInt(a);
                                b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(oldArgs[i].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slots[i]));
                                t.append(oldArgs[i].getDescriptor());
                            }
                            takes = t.toString();
                            helper = helper.substring(0, at);
                        }
                        int dot = helper.lastIndexOf('.');
                        b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helper.substring(0, dot),
                                helper.substring(dot + 1), "(" + takes + ")" + newArgs[k].getDescriptor(), false));
                    }
                    b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKEINTERFACE, mi.owner, mi.name, r.newDesc(), true));
                    b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(mi.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
                    b.maxStack = slot + 1;
                    b.maxLocals = slot;
                    added.add(b);
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, bridgeDesc,
                        (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                n++;
            }
            c.methods.addAll(added);
        }
        return n;
    }

    /**
     * The name of a mixin class that left its config, read from its class literal ({@code X.class.getName()}, a renderer library logs its accessor so): the literal
     * would load a class of a mixin package that no config lists (Mixin's IllegalClassLoadError), the name is a constant.
     */
    static int droppedClassNames(Iterable<ClassNode> nodes, Stats st) {
        if (st.droppedClasses.isEmpty()) return 0;
        int n = 0;
        for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.LdcInsnNode ldc) || !(ldc.cst instanceof org.objectweb.asm.Type type) || type.getSort() != org.objectweb.asm.Type.OBJECT
                    || !st.droppedClasses.contains(type.getInternalName())) continue;
            org.objectweb.asm.tree.AbstractInsnNode next = ldc.getNext();
            while (next != null && next.getOpcode() < 0) next = next.getNext();
            if (!(next instanceof org.objectweb.asm.tree.MethodInsnNode mi) || !"java/lang/Class".equals(mi.owner) || !"()Ljava/lang/String;".equals(mi.desc)) continue;
            String binary = type.getClassName();
            String simple = binary.substring(binary.lastIndexOf('.') + 1);
            String name = switch (mi.name) {
                case "getName", "getTypeName", "getCanonicalName" -> binary.replace('$', mi.name.equals("getName") ? '$' : '.');
                case "getSimpleName" -> simple.substring(simple.lastIndexOf('$') + 1);
                default -> null;
            };
            if (name == null) continue;
            m.instructions.remove(mi);
            ldc.cst = name;
            n++;
        }
        return n;
    }

    /**
     * A method reference to a stood-in accessor or invoker ({@code ((Invoker) bakery)::callX} handed on as a function) becomes a reference to a static method
     * of the calling class that makes the plain call, which the passes after this one redirect like every other call site.
     */
    static int standInReferences(Iterable<ClassNode> nodes, Stats st) {
        int n = 0;
        for (ClassNode c : nodes) {
            Map<String, String> names = new java.util.HashMap<>();
            List<MethodNode> added = new ArrayList<>();
            boolean itf = (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0;
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (!(in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy)) continue;
                for (int i = 0; i < indy.bsmArgs.length; i++) {
                    if (!(indy.bsmArgs[i] instanceof org.objectweb.asm.Handle h) || h.getOwner().equals(c.name)) continue;
                    boolean isStatic = h.getTag() == org.objectweb.asm.Opcodes.H_INVOKESTATIC;
                    if (!isStatic && h.getTag() != org.objectweb.asm.Opcodes.H_INVOKEINTERFACE) continue;
                    String key = h.getOwner() + "." + h.getName() + h.getDesc();
                    if (!st.standsIn(key)) continue;
                    String desc = isStatic ? h.getDesc() : "(L" + h.getOwner() + ";" + h.getDesc().substring(1);
                    String name = names.get(key);
                    if (name == null) {
                        name = "lc$accessorRef$" + names.size();
                        names.put(key, name);
                        MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, name, desc, null, null);
                        int slot = 0;
                        for (Type t : Type.getArgumentTypes(desc)) {
                            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
                            slot += t.getSize();
                        }
                        b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(isStatic ? org.objectweb.asm.Opcodes.INVOKESTATIC : org.objectweb.asm.Opcodes.INVOKEINTERFACE,
                                h.getOwner(), h.getName(), h.getDesc(), h.isInterface()));
                        b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
                        b.maxStack = Math.max(slot, 2);
                        b.maxLocals = slot;
                        added.add(b);
                    }
                    indy.bsmArgs[i] = new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC, c.name, name, desc, itf);
                    n++;
                }
            }
            c.methods.addAll(added);
        }
        return n;
    }

    /**
     * Call sites of the stood-in accessors go to the helper directly: the mixin class is out of its config, and a class in a mixin package that no config lists
     * cannot be loaded (Mixin's IllegalClassLoadError), so nothing may reference it.
     */
    static int redirectStandIns(Iterable<ClassNode> nodes, Stats st) {
        if (st.standIns.isEmpty() && st.instanceStandIns.isEmpty() && st.retypedAccessors.isEmpty() && st.staticInvokers.isEmpty() && st.ctorStandIns.isEmpty()
                && st.reshapedInvokers.isEmpty() && st.resignedAccessors.isEmpty() && st.renamedAccessors.isEmpty()) return 0;
        int n = standInReferences(nodes, st);
        n += redirectRetypedAccessors(nodes, st);
        // re-signed accessors: the same interface method under the field's 1.21.1 type (a setter's argument and a getter's result stay valid as they are)
        if (!st.resignedAccessors.isEmpty()) for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi)) continue;
            String now = st.resignedAccessors.get(mi.owner + "." + mi.name + mi.desc);
            if (now == null) continue;
            String cast = st.resignedCasts.get(mi.owner + "." + mi.name + mi.desc);
            if (cast != null) m.instructions.insert(mi, new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, cast));
            mi.desc = now;
            n++;
        }
        n += AccessorNames1201.redirect(nodes, st.renamedAccessors, st.peerParents);
        // constructor invokers rewritten in place: each calling class gets the invoker's body as a private static bridge (the interface cannot be loaded)
        if (!st.ctorStandIns.isEmpty()) for (ClassNode c : nodes) {
            Map<String, String> bridges = new java.util.HashMap<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) continue;
                String key = mi.owner + "." + mi.name + mi.desc;
                MethodNode body = st.ctorStandIns.get(key);
                if (body == null || c.name.equals(mi.owner)) continue;   // the interface's own body is the stand-in already
                String bridgeName = bridges.get(key);
                if (bridgeName == null) {
                    bridgeName = "lc$ctorInvoker$" + mi.name + (bridges.isEmpty() ? "" : "$" + bridges.size());
                    bridges.put(key, bridgeName);
                    added.add(copyOf(body, org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, bridgeName));
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, mi.desc,
                        (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                n++;
            }
            c.methods.addAll(added);
        }
        n += redirectReshapedInvokers(nodes, st);
        // instance invokers of a dropped static method: the call drops its receiver through a static bridge of the calling class
        for (ClassNode c : nodes) {
            java.util.Set<String> bridges = new HashSet<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
                String helper = st.staticInvokers.get(mi.owner + "." + mi.name + mi.desc);
                if (helper == null) continue;
                String bridgeName = "lc$staticInvoker$" + mi.name;
                String bridgeDesc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                if (bridges.add(bridgeName + bridgeDesc)) {
                    MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, bridgeName, bridgeDesc, null, null);
                    int slot = 1;
                    for (Type t : Type.getArgumentTypes(mi.desc)) {
                        b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(t.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
                        slot += t.getSize();
                    }
                    int hash = helper.indexOf('#');
                    b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helper.substring(0, hash), helper.substring(hash + 1), mi.desc, false));
                    b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(mi.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
                    b.maxStack = Math.max(slot, 2);
                    b.maxLocals = slot;
                    added.add(b);
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, bridgeDesc,
                        (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                n++;
            }
            c.methods.addAll(added);
        }
        for (ClassNode c : nodes) {
            java.util.Set<String> bridges = new HashSet<>();
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode m : c.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
                String helper = st.instanceStandIns.get(mi.owner + "." + mi.name + mi.desc);
                if (helper == null) continue;
                // ((Accessor) region).getX(): the cast cannot hold (the interface is no longer mixed in), the helper takes the plain object
                if (in.getPrevious() instanceof org.objectweb.asm.tree.TypeInsnNode cast && cast.getOpcode() == org.objectweb.asm.Opcodes.CHECKCAST && cast.desc.equals(mi.owner)) m.instructions.remove(cast);
                if (helper.indexOf('|') > 0) { // an invoker the call table answers: owner|name|descriptor
                    // the helper takes the target class first, but with the accessor cast gone the receiver is typed as whatever the code held
                    // (Blocks.DISPENSER is a Block; a local typed as the interface is Object in the frames): a static bridge of the calling class casts it
                    String[] p = helper.split("\\|", 3);
                    String bridgeName = "lc$invoker$" + mi.name;
                    String bridgeDesc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                    if (bridges.add(bridgeName + bridgeDesc)) added.add(invokerBridge(bridgeName, bridgeDesc, p));
                    m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, c.name, bridgeName, bridgeDesc,
                            (c.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0));
                    n++;
                    continue;
                }
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat",
                        helper, "(Ljava/lang/Object;" + (Type.getArgumentTypes(mi.desc).length == 1 ? Type.getArgumentTypes(mi.desc)[0].getDescriptor() : "") + ")" + Type.getReturnType(mi.desc).getDescriptor(), false));
                n++;
            }
            }
            c.methods.addAll(added);
        }
        // the cast to a stood-in accessor interface stays where the object goes into a local first ((Accessor) data stored, then used): it cannot hold and would load the interface
        java.util.Set<String> standInOwners = new java.util.HashSet<>();
        for (String k : st.instanceStandIns.keySet()) standInOwners.add(k.substring(0, k.indexOf('.')));
        for (String k : st.staticInvokers.keySet()) standInOwners.add(k.substring(0, k.indexOf('.')));
        // an interface of this jar that keeps other accessors is still mixed in: without the cast in front of their calls the verifier loads the interface
        // with the calling class, also where the mod's own mixin plugin left it out and the code never runs (Mixin refuses to load it then)
        for (ClassNode c : nodes) if (!st.droppedClasses.contains(c.name)) standInOwners.remove(c.name);
        // a retyped-field accessor interface left without annotations is out of its config: casts to it cannot load it either (one that still applies stays)
        for (String k : st.retypedAccessors.keySet()) { String o = k.substring(0, k.indexOf('.')); if (st.droppedClasses.contains(o) || st.peerInterfacesGone.contains(o)) standInOwners.add(o); }
        if (!standInOwners.isEmpty()) {
            for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.TypeInsnNode cast && cast.getOpcode() == org.objectweb.asm.Opcodes.CHECKCAST && standInOwners.contains(cast.desc)) { m.instructions.remove(cast); n++; }
                // "x instanceof Accessor" would load the interface too (GTCEu asks it of ingredients): an interface out of its config was mixed into the
                // target and nothing else, so the test is the target class, or the target's own test where the 1.21.1 class is wider than the 1.20.1 one
                else if (in instanceof org.objectweb.asm.tree.TypeInsnNode io && io.getOpcode() == org.objectweb.asm.Opcodes.INSTANCEOF && st.droppedClasses.contains(io.desc)
                        && st.standInInstanceTests.containsKey(io.desc)) {
                    String test = st.standInInstanceTests.get(io.desc);
                    int hash = test.indexOf('#');
                    if (hash < 0) io.desc = test;
                    else m.instructions.set(io, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, test.substring(0, hash), test.substring(hash + 1), "(Ljava/lang/Object;)Z", false));
                    n++;
                }
                // the frames still type the local as the interface: the verifier would load it to check the assignment
                else if (in instanceof org.objectweb.asm.tree.FrameNode fr) {
                    for (List<Object> l : java.util.Arrays.asList(fr.local, fr.stack)) {
                        if (l != null) for (int i = 0; i < l.size(); i++) if (l.get(i) instanceof String t && standInOwners.contains(t)) l.set(i, "java/lang/Object");
                    }
                }
            }
            // a method or field typed with an interface that left its config (a helper whose parameter is "(Accessor) manager"): the verifier loads the
            // interface to check that what is passed fits, and Mixin refuses every class of a config's package, so those descriptors take Object; every use
            // of the object goes to a helper that takes Object already
            java.util.Set<String> outOfConfig = new HashSet<>();
            for (String o : standInOwners) if (st.droppedClasses.contains(o) || st.peerInterfacesGone.contains(o)) outOfConfig.add(o);
            if (!outOfConfig.isEmpty()) n += retypeToObject(nodes, outOfConfig);
        }
        for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) continue;
            String helper = st.standIns.get(mi.owner + "." + mi.name + mi.desc);
            if (helper == null) continue;
            int hash = helper.indexOf('#');
            mi.owner = hash < 0 ? "org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat" : helper.substring(0, hash);
            mi.name = helper.substring(hash + 1);
            mi.itf = false;
            n++;
        }
        return n;
    }

    /**
     * Descriptors, signatures and array types of the given classes' code that name one of {@code types} take {@code java/lang/Object} in their place
     * (the types are mixin interfaces out of their config, which cannot be loaded). Returns the members and instructions changed.
     */
    static int retypeToObject(Iterable<ClassNode> nodes, java.util.Set<String> types) {
        int n = 0;
        for (ClassNode c : nodes) {
            if (types.contains(c.name)) continue;
            for (org.objectweb.asm.tree.FieldNode f : c.fields) {
                String d = retype(f.desc, types);
                if (!d.equals(f.desc)) { f.desc = d; n++; }
                f.signature = retype(f.signature, types);
            }
            java.util.Set<String> declared = new HashSet<>();
            for (MethodNode m : c.methods) declared.add(m.name + m.desc);
            for (MethodNode m : c.methods) {
                String d = retype(m.desc, types);
                // two overloads that differ only in the interface would collide: leave such a method as it is
                if (!d.equals(m.desc) && declared.add(m.name + d)) { m.desc = d; n++; }
                m.signature = retype(m.signature, types);
                if (m.localVariables != null) for (org.objectweb.asm.tree.LocalVariableNode lv : m.localVariables) {
                    lv.desc = retype(lv.desc, types);
                    lv.signature = retype(lv.signature, types);
                }
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) {
                        String r = retype(mi.desc, types);
                        if (!r.equals(mi.desc)) { mi.desc = r; n++; }
                    } else if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi) {
                        String r = retype(fi.desc, types);
                        if (!r.equals(fi.desc)) { fi.desc = r; n++; }
                    } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                        indy.desc = retype(indy.desc, types);
                        for (int i = 0; i < indy.bsmArgs.length; i++) {
                            if (indy.bsmArgs[i] instanceof Type t && t.getSort() == Type.METHOD) indy.bsmArgs[i] = Type.getMethodType(retype(t.getDescriptor(), types));
                            else if (indy.bsmArgs[i] instanceof org.objectweb.asm.Handle h) indy.bsmArgs[i] = new org.objectweb.asm.Handle(h.getTag(), h.getOwner(),
                                    h.getName(), retype(h.getDesc(), types), h.isInterface());
                        }
                    } else if (in instanceof org.objectweb.asm.tree.TypeInsnNode ti && ti.getOpcode() == org.objectweb.asm.Opcodes.ANEWARRAY && types.contains(ti.desc)) {
                        ti.desc = "java/lang/Object";
                        n++;
                    } else if (in instanceof org.objectweb.asm.tree.MultiANewArrayInsnNode ma) {
                        ma.desc = retype(ma.desc, types);
                    }
                }
            }
        }
        return n;
    }

    private static String retype(String desc, java.util.Set<String> types) {
        if (desc == null) return null;
        for (String t : types) if (desc.contains(t)) desc = desc.replace("L" + t + ";", "Ljava/lang/Object;");
        return desc;
    }

    /** {@code (Object receiver, args...)}: casts the receiver to the helper's first parameter type and calls the helper (owner, name, descriptor). */
    private static MethodNode invokerBridge(String name, String desc, String[] helper) {
        MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        Type[] helperArgs = Type.getArgumentTypes(helper[2]);
        b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
        if (helperArgs.length > 0 && helperArgs[0].getSort() == Type.OBJECT && !helperArgs[0].getInternalName().equals("java/lang/Object")) {
            b.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, helperArgs[0].getInternalName()));
        }
        int slot = 1;
        Type[] args = Type.getArgumentTypes(desc);
        for (int i = 1; i < args.length; i++) {
            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(args[i].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
            slot += args[i].getSize();
        }
        b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helper[0], helper[1], helper[2], false));
        b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
        b.maxStack = Math.max(slot, 2);
        b.maxLocals = slot;
        return b;
    }

    /** An accessor of a retyped field: the Minecraft class, the helper (internal owner, name, descriptor taking the target first) and whether it writes. */
    record Retyped(String target, String owner, String name, String desc, boolean setter) {
        /** One line for another jar of the set ({@code ClassInfo.retypedAccessors}). */
        String encode() {
            return target + "|" + owner + "|" + name + "|" + desc + "|" + setter;
        }

        static Retyped decode(String line) {
            String[] p = line.split("\\|", -1);
            return new Retyped(p[0], p[1], p[2], p[3], Boolean.parseBoolean(p[4]));
        }
    }

    /**
     * {@code @Accessor} methods of a field whose type 1.21.1 changed ({@code LootPool.entries}: an array in 1.20.1, a List in 1.21.1) cannot apply: Mixin finds no
     * field of that type, and dropping the mixin leaves its callers loading a class of a mixin package that no config lists (Mixin's IllegalClassLoadError). When
     * {@code mc-calls.tsv} has the field's {@code $get$name} / {@code $set$name} rows (the helpers any other 1.20.1 class's reads and writes of it use), the
     * accessor leaves the interface and its call sites go to those helpers ({@link #redirectRetypedAccessors}). Returns the accessors replaced.
     */
    /**
     * Fields whose erased type 1.21.1 kept while the type arguments changed: Forge 1.20.1 patched the colour handler maps to be keyed by registry delegates
     * ({@code Map<Holder.Reference<Block>, BlockColor>}), NeoForge 1.21.1 keys them by the block or item; {@code TrackedEntity.seenBy} held players until
     * 1.16 and holds their connections since; the recipe book's {@code RecipeCollection} held recipes until 1.20.1 and
     * holds their holders since, and so does {@code RecipeManager.byName}. {@code Camera.rotation} (and the renderers' {@code cameraOrientation}) is in a frame
     * half a turn from the old one, and the camera's angles no longer turn the view by themselves ({@code OldCameraFrame}). {@code DimensionSpecialEffects.EFFECTS} is kept and unread. Their accessors and shadows go to the {@code $get$} / {@code $set$} rows like a retyped field's (a converting view); a jar
     * of a version without such a row keeps the field.
     */
    static final java.util.Set<String> REKEYED_FIELDS = java.util.Set.of("net/minecraft/client/color/block/BlockColors.blockColors",
            "net/minecraft/client/color/item/ItemColors.itemColors", "net/minecraft/server/level/ChunkMap$TrackedEntity.seenBy",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.recipes",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.craftable",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.fitsDimensions",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.known",
            "net/minecraft/client/renderer/DimensionSpecialEffects.EFFECTS",
            "net/minecraft/client/Camera.rotation", "net/minecraft/client/Camera.xRot", "net/minecraft/client/Camera.yRot",
            "net/minecraft/client/renderer/entity/EntityRenderDispatcher.cameraOrientation",
            "net/minecraft/world/item/crafting/RecipeManager.byName");

    /** The same for methods: descriptor unchanged, other elements expected. A mixin's own call of such a shadow takes the call row as in any other class. */
    static final java.util.Set<String> REKEYED_METHODS = java.util.Set.of("net/minecraft/world/level/block/state/StateHolder.populateNeighbours(Ljava/util/Map;)V");

    /**
     * A mixin that adds a mod interface to a Minecraft class, where 1.21.1 gives that class an interface (NeoForge's extension interfaces) with a default
     * method of the same name and descriptor: the class then inherits two defaults and every call of the method throws IncompatibleClassChangeError
     * ("Conflicting default methods"; NeoForge 21 adopted a 1.20.1 library's attribute tooltip API as IAttributeExtension, and the library's own
     * interface still adds its copies). The mixin gets an explicit public method that calls the mod interface's default ({@code Interface.super.m(...)}):
     * in 1.20.1 that default was the only one, so the mod and everything calling the method behave as they did. Nothing is added when the target class or
     * one of its super classes declares the method (a class method wins over defaults) or the mixin declares it itself. Returns the methods added.
     */
    static int resolveDefaultConflicts(ClassNode node, String target, Mc1201Hierarchy h) {
        if (node.interfaces == null || node.interfaces.isEmpty() || !h.isMinecraft(target)) return 0;
        // an interface mixin puts its interfaces on a game interface (Porting Lib's LevelReaderExtensions on LevelReader): the method it gets is then a
        // default of that interface, which is more specific than both
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 && !Boolean.TRUE.equals(h.isInterface(target))) return 0;
        java.util.Set<String> own = new java.util.HashSet<>();
        for (MethodNode m : node.methods) own.add(m.name + m.desc);
        int added = 0;
        for (String iface : node.interfaces) {
            for (MethodNode d : h.interfaceDefaults(iface)) {
                if (d.name.startsWith("<") || !own.add(d.name + d.desc)) continue;
                if (!inheritsInterfaceMethod(target, d.name + d.desc, h) && !LayerDefaults1201.gives(target, d.name + d.desc, h)) continue;
                MethodNode bridge = new MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, d.name, d.desc, d.signature, null);
                bridge.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                int slot = 1;
                for (Type a : Type.getArgumentTypes(d.desc)) {
                    bridge.visitVarInsn(a.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot);
                    slot += a.getSize();
                }
                bridge.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, iface, d.name, d.desc, true);
                bridge.visitInsn(Type.getReturnType(d.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN));
                bridge.visitMaxs(0, 0);
                node.methods.add(bridge);
                added++;
            }
        }
        return added;
    }

    /** Whether the Minecraft class {@code target} gets the method {@code nameDesc} only from an interface of its 1.21.1 tree (no class declares it). */
    static boolean inheritsInterfaceMethod(String target, String nameDesc, Mc1201Hierarchy h) {
        List<String> interfaces = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String c = target; c != null && seen.add(c); ) {
            McMembers1201.Members m = McMembers1201.get(c);
            if (m != null && m.methods().contains(nameDesc)) return false;
            List<String> sup = h.supers(c);
            String next = null;
            for (int i = 0; i < sup.size(); i++) {
                if (i == 0 && !Boolean.TRUE.equals(h.isInterface(sup.get(0)))) next = sup.get(0);
                else interfaces.add(sup.get(i));
            }
            c = next;
        }
        for (int i = 0; i < interfaces.size(); i++) {
            String in = interfaces.get(i);
            if (!seen.add(in)) continue;
            McMembers1201.Members m = McMembers1201.get(in);
            if (m != null && m.methods().contains(nameDesc)) return true;
            interfaces.addAll(h.supers(in));
        }
        return false;
    }

    static int standInRetypedAccessors(ClassNode node, String target, Mc1201Hierarchy h, Mc1201Tables t, Stats st) {
        if (!ofTheGame(target) || McMembers1201.get(target) == null) return 0;
        List<MethodNode> gone = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) continue;
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) continue;
            String field = null;
            if (acc.values != null) for (int i = 0; i + 1 < acc.values.size(); i += 2) if ("value".equals(acc.values.get(i)) && acc.values.get(i + 1) instanceof String v) field = v;
            if (field == null) { // @Accessor without a value: getEntries / setEntries / isX name the field
                String n = m.name;
                n = n.startsWith("get") || n.startsWith("set") ? n.substring(3) : n.startsWith("is") ? n.substring(2) : "";
                if (!n.isEmpty()) field = inflect(n);
            }
            if (field == null) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            boolean setter = args.length == 1 && Type.getReturnType(m.desc).getSort() == Type.VOID;
            String desc = setter ? args[0].getDescriptor() : args.length == 0 ? Type.getReturnType(m.desc).getDescriptor() : null;
            if (desc == null || desc.equals("J") || desc.equals("D")) continue;
            Mc1201Tables.Call row = t.calls.get(target + (setter ? ".$set$" + field + "(" + desc + ")V" : ".$get$" + field + "()" + desc));
            if (row == null || row.helper().startsWith("=")) continue;
            // a field 1.21.1 still has under this name with another type, one whose type is the same class with other type arguments that Forge had
            // patched (REKEYED_FIELDS), or one it lacks entirely when the row names the helper's own descriptor (1.16's
            // SimpleReloadableResourceManager.namespacedPacks: Repurposed Structures reads every pack's copy of a file through it at server start)
            boolean rekeyed = REKEYED_FIELDS.contains(target + "." + field);
            if (!rekeyed && !(row.helperDesc() != null && Boolean.FALSE.equals(hasFieldNamed(target, field, h, new java.util.HashSet<>())))
                    && (!Boolean.FALSE.equals(hasMember(target, field + ":" + desc, false, h, new java.util.HashSet<>()))
                    || !Boolean.TRUE.equals(hasFieldNamed(target, field, h, new java.util.HashSet<>())))) continue;
            String hdesc = row.helperDesc() != null ? row.helperDesc() : setter ? "(L" + target + ";" + desc + ")V" : "(L" + target + ";)" + desc;
            // the cast before the helper is to what the helper takes: the reader of a gone field may take a wider type than the mixin's target (the
            // server's resource manager is not a ReloadableResourceManager)
            String receiver = Type.getArgumentTypes(hdesc)[0].getInternalName();
            st.retypedAccessors.put(node.name + "." + m.name + m.desc, new Retyped(receiver, row.helper(), row.helperName(), hdesc, setter));
            st.repair.notes.add("Mixin " + node.name + ": accessor " + m.name + m.desc + " of " + target + "." + field + " (another type in 1.21.1) goes to "
                    + row.helper().substring(row.helper().lastIndexOf('/') + 1) + "." + row.helperName());
            gone.add(m);
        }
        node.methods.removeAll(gone);
        return gone.size();
    }

    /**
     * Call sites of the accessors {@link #standInRetypedAccessors} replaced: {@code ((Accessor) pool).getEntries()} becomes {@code helper((LootPool) pool)}, a
     * setter {@code helper((LootPool) pool, value)}. When the interface left its config, the casts to it go too ({@link #redirectStandIns} drops them with the
     * other stood-in owners), since loading it would fail.
     */
    static int redirectRetypedAccessors(Iterable<ClassNode> nodes, Stats st) {
        if (st.retypedAccessors.isEmpty()) return 0;
        int n = 0;
        for (ClassNode c : nodes) for (MethodNode m : c.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEINTERFACE) continue;
            Retyped r = st.retypedAccessors.get(mi.owner + "." + mi.name + mi.desc);
            if (r == null) continue;
            org.objectweb.asm.tree.InsnList l = new org.objectweb.asm.tree.InsnList();
            if (r.setter()) l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
            l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, r.target()));
            if (r.setter()) l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
            l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, r.owner(), r.name(), r.desc(), false));
            m.instructions.insertBefore(mi, l);
            m.instructions.remove(mi);
            n++;
        }
        return n;
    }

    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    /** The accessors and invokers among {@code declared} that the interface {@code node} no longer has: their callers are answered ({@link DroppedAccessors1201#redirectRemoved}). */
    static void rememberRemovedAccessors(ClassNode node, List<MethodNode> declared, Set<String> into) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) return;
        for (MethodNode m : declared) if (!node.methods.contains(m) && isAccessorOrInvoker(m)) into.add(node.name + "." + m.name + m.desc);
    }

    private static boolean isAccessorOrInvoker(MethodNode m) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (find(list, "Lorg/spongepowered/asm/mixin/gen/Accessor;") != null || find(list, "Lorg/spongepowered/asm/mixin/gen/Invoker;") != null) return true;
        }
        return false;
    }

    /**
     * Removes the {@code @Accessor} / {@code @Invoker} methods of a single-target Minecraft mixin whose member is provably absent from 1.21.1 (the index
     * answers false, not unknown): an invoker by name and exact descriptor, an accessor by field name and type. Returns the names removed.
     */
    /** The descriptor of the first {@code @Invoker("<init>")} whose constructor the single Minecraft target lacks in 1.21.1, or null (also when unknown). */
    static String missingConstructorInvoker(ClassNode node, List<String> targets) {
        if (targets.size() != 1) return null;
        String target = targets.get(0);
        McMembers1201.Members host = ofTheGame(target) ? McMembers1201.get(target) : null;
        if (host == null) return null;
        for (MethodNode m : node.methods) {
            AnnotationNode inv = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null) inv = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null || inv.values == null) continue;
            String name = null;
            for (int i = 0; i + 1 < inv.values.size(); i += 2) if ("value".equals(inv.values.get(i)) && inv.values.get(i + 1) instanceof String v) name = v;
            if (!"<init>".equals(name)) continue;
            String ctor = "<init>" + m.desc.substring(0, m.desc.indexOf(')') + 1) + "V";
            if (!host.methods().contains(ctor)) return ctor;
        }
        return null;
    }

    /**
     * The constructor {@code @Invoker}s of an enum mixin that {@link #enumConstructorInvokerRewritten} can answer without inventing a value. The others stay
     * for {@link #missingConstructorInvoker}: a constant with an empty texture or color in it stopped the game later.
     */
    static List<String> knownEnumConstructors(ClassNode node, List<String> targets) {
        List<String> out = new ArrayList<>();
        if (targets.size() != 1 || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return out;
        McMembers1201.Members host = ofTheGame(targets.get(0)) ? McMembers1201.get(targets.get(0)) : null;
        if (host == null) return out;
        for (MethodNode m : node.methods) {
            AnnotationNode inv = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null) inv = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null || inv.values == null || !inv.values.contains("<init>")) continue;
            if (host.methods().contains("<init>" + m.desc.substring(0, m.desc.indexOf(')') + 1) + "V")) continue;
            if (enumConstructorInvokerRewritten(m, inv, targets.get(0), true)) out.add(m.name + m.desc);
        }
        return out;
    }

    /**
     * Whether an enum mixin's factory is called after the target's own static initializer: from the mixin's own one, or a hook at its end. 1.21.1 builds the
     * id table right after {@code $VALUES}; an id added later is not in it, where 1.20.1 looked the number up in the constants themselves.
     */
    static boolean lateEnumConstants(ClassNode node, String target, String factory) {
        McMembers1201.Members host = McMembers1201.get(target);
        if (host == null || !host.methods().contains("id()I")) return false;
        Set<String> reach = new HashSet<>(Set.of(factory));
        for (boolean more = true; more; ) {
            more = false;
            for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions)
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && reach.contains(mi.name + mi.desc)
                        || in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode lambda && java.util.Arrays.stream(lambda.bsmArgs).anyMatch(
                                a -> a instanceof org.objectweb.asm.Handle to && to.getOwner().equals(node.name) && reach.contains(to.getName() + to.getDesc()))) more |= reach.add(m.name + m.desc);
        }
        for (MethodNode m : node.methods) {
            if (!reach.contains(m.name + m.desc)) continue;
            if (m.name.equals("<clinit>")) return true;
            AnnotationNode inject = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/injection/Inject;");
            if (inject == null) inject = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/injection/Inject;");
            if (inject == null || inject.values == null || !String.valueOf(inject.values.get(inject.values.indexOf("method") + 1)).contains("<clinit>")) continue;
            Object at = inject.values.get(inject.values.indexOf("at") + 1);
            for (Object o : at instanceof List<?> l ? l : List.of(at))
                if (o instanceof AnnotationNode a && a.values != null && (a.values.contains("TAIL") || a.values.contains("RETURN"))) return true;
        }
        return false;
    }

    static final String MUTABLE = "Lorg/spongepowered/asm/mixin/Mutable;";

    /**
     * A legacy mixin that writes a field the 1.21.1 target declares final: an {@code @Accessor} setter, or a {@code @Shadow} field assigned outside a
     * constructor. The legacy game's classes were Java 8 class files, where the JVM let any method of the class write its own final field, so the write
     * landed (FTB Library's {@code Item.craftingRemainingItem} setter); 1.21.1's are Java 21 class files, where it throws IllegalAccessError ("Update to
     * non-static final field ... attempted from a different method"). Mixin's own answer is {@code @Mutable}, which takes ACC_FINAL off the target field:
     * the setter or shadow gets it. A field's finality comes from the index of hidden members (private, package-private and protected, finals marked
     * {@code #f}) and the index of public final fields. A target that is one of the layer's own classes (a stand-in the forward tables host a 1.16
     * class as: BYG's setter of 1.16's {@code FillerBlockType.NETHERRACK} lands on {@code OrePredicates1171.NETHERRACK}) has no index here: every
     * setter and written shadow gets {@code @Mutable}, which on a field that is not final changes nothing. Returns how many were marked.
     */
    static int markFinalWritesMutable(ClassNode node, List<String> targets) {
        if (targets.size() != 1) return 0;
        boolean layer = targets.get(0).startsWith("org/kylebeep/legacyconnector/");
        if (!layer && !ofTheGame(targets.get(0))) return 0;
        Set<String> finals = new java.util.HashSet<>();
        if (!layer) {
            McMembers1201.Members hidden = McMembers1201.hidden(targets.get(0));
            finals.addAll(McMembers1201.publicFinalFields(targets.get(0)));
            if (hidden != null) for (String f : hidden.fields()) if (f.endsWith("#f")) finals.add(f.substring(0, f.length() - 2));
            if (finals.isEmpty()) return 0;
        }
        java.util.function.Predicate<String> isFinal = layer ? f -> true : finals::contains;
        int marked = 0;
        for (MethodNode m : node.methods) {
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null || hasAnnotation(m.invisibleAnnotations, m.visibleAnnotations, MUTABLE)) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            if (args.length != 1 || Type.getReturnType(m.desc).getSort() != Type.VOID) continue;
            String name = null;
            if (acc.values != null) for (int i = 0; i + 1 < acc.values.size(); i += 2) if ("value".equals(acc.values.get(i)) && acc.values.get(i + 1) instanceof String v) name = v;
            if (name == null && m.name.startsWith("set") && m.name.length() > 3) name = inflect(m.name.substring(3));
            if (name == null || !isFinal.test(name + ":" + args[0].getDescriptor())) continue;
            // Mixin reads @Mutable from the runtime-visible annotations only (ClassInfo: Annotations.getVisible)
            if (m.visibleAnnotations == null) m.visibleAnnotations = new ArrayList<>();
            m.visibleAnnotations.add(new AnnotationNode(MUTABLE));
            marked++;
        }
        for (FieldNode f : node.fields) {
            if (!hasAnnotation(f.invisibleAnnotations, f.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;")
                    || hasAnnotation(f.invisibleAnnotations, f.visibleAnnotations, MUTABLE) || !isFinal.test(f.name + ":" + f.desc)) continue;
            boolean written = false;
            for (MethodNode m : node.methods) {
                if (m.name.equals("<init>") || m.name.equals("<clinit>") || m.instructions == null) continue;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                    if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && (fi.getOpcode() == org.objectweb.asm.Opcodes.PUTFIELD || fi.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC)
                            && fi.owner.equals(node.name) && fi.name.equals(f.name) && fi.desc.equals(f.desc)) { written = true; break; }
                }
                if (written) break;
            }
            if (!written) continue;
            if (f.visibleAnnotations == null) f.visibleAnnotations = new ArrayList<>();
            f.visibleAnnotations.add(new AnnotationNode(MUTABLE));
            marked++;
        }
        return marked;
    }

    /**
     * The abstract instance {@code @Accessor} methods of a mixin class (not an interface) whose field 1.21.1 lacks under that name and type, or keeps with
     * another meaning, where the call tables have a {@code $get$}/{@code $set$} row for it (1.16's {@code RecipeManager.recipes}, a map by type and id, kept as a view by
     * {@code Round6Compat.recipes}): the method gets a body calling that helper with {@code this} (the target once merged) and is no longer an accessor.
     * Such a mixin implements its mod's interface through these methods, so its callers cannot be redirected one by one; without the body the
     * accessor was removed and every call through the interface failed with AbstractMethodError. Returns the methods given a body.
     */
    static List<String> classAccessorBodies(ClassNode node, List<String> targets, Mc1201Tables tables) {
        List<String> out = new ArrayList<>();
        if (tables == null || targets.size() != 1 || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return out;
        String target = targets.get(0);
        McMembers1201.Members host = McMembers1201.get(target);
        if (host == null) return out;
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) continue;
            boolean setter = m.desc.endsWith(")V") && Type.getArgumentTypes(m.desc).length == 1;
            if (!m.desc.startsWith("()") && !setter) continue;
            List<AnnotationNode> owner = m.invisibleAnnotations;
            AnnotationNode a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (a == null) { owner = m.visibleAnnotations; a = find(owner, "Lorg/spongepowered/asm/mixin/gen/Accessor;"); }
            if (a == null) continue;
            String name = null;
            if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
            if (name == null) {
                String n = m.name.startsWith("get") || m.name.startsWith("set") ? m.name.substring(3) : m.name.startsWith("is") ? m.name.substring(2) : "";
                if (!n.isEmpty()) name = inflect(n);
            }
            if (name == null) continue;
            String fieldDesc = setter ? Type.getArgumentTypes(m.desc)[0].getDescriptor() : Type.getReturnType(m.desc).getDescriptor();
            Mc1201Tables.Call rule = tables.calls.get(target + (setter ? ".$set$" : ".$get$") + name + m.desc);
            // the field is there and no row gives it another meaning: the accessor applies as it is. A row for a field 1.21.1 kept under the same name
            // (TagLoader.directory: "tags/items" in 1.16, "tags/item" now) answers the accessor as it answers the mod's own reads of the field
            if (rule == null || rule.helper().startsWith("=")) continue;
            String helperOwner = rule.helper().contains("/") ? rule.helper() : Mc1201Tables.HELPER_PACKAGE + rule.helper();
            String helperDesc = rule.helperDesc() != null ? rule.helperDesc() : "(L" + target + ";" + m.desc.substring(1);
            owner.remove(a);
            m.access &= ~org.objectweb.asm.Opcodes.ACC_ABSTRACT;
            m.instructions.clear();
            m.tryCatchBlocks = new ArrayList<>();
            m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
            // cast to what the helper takes (the target unless the row says otherwise; none for Object: a receiver the layer stands in for)
            Type receiver = Type.getArgumentTypes(helperDesc).length > 0 ? Type.getArgumentTypes(helperDesc)[0] : Type.getObjectType(target);
            if (receiver.getSort() == Type.OBJECT && !receiver.getInternalName().equals("java/lang/Object")) {
                m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, receiver.getInternalName()));
            }
            if (setter) m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Type.getArgumentTypes(m.desc)[0].getOpcode(org.objectweb.asm.Opcodes.ILOAD), 1));
            m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helperOwner, rule.helperName(), helperDesc, false));
            Type ret = Type.getReturnType(m.desc);
            Type helperRet = Type.getReturnType(helperDesc);
            if (ret.getSort() >= Type.ARRAY && !ret.equals(helperRet)) m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, ret.getInternalName()));
            m.instructions.add(new org.objectweb.asm.tree.InsnNode(ret.getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
            m.maxStack = 3;
            m.maxLocals = Math.max(m.maxLocals, setter ? 1 + Type.getArgumentTypes(m.desc)[0].getSize() : 1);
            out.add(m.name + m.desc);
        }
        return out;
    }

    /**
     * An {@code @Accessor} of a field that kept its name while 1.21.1 changed its type to a compatible one: a setter whose field type is now a super type of
     * its argument (1.16's {@code Template.size} was a {@code BlockPos}, {@code StructureTemplate.size} is a {@code Vec3i}), a getter whose field type is now
     * a sub type of its result. Mixin matches an accessor by field name and exact type, so it found none and the method went; it is re-signed to the field's
     * type instead, and its call sites follow ({@link #redirectStandIns}): the values the mod passes and expects stay valid. Returns what was re-signed.
     */
    /**
     * 1.21.1 fields declared with a wider type than the one class every assignment stores ({@code forward/1.20.1/mc-field-values.tsv}, checked against the
     * game jar by {@code tools/dev/check_field_values.py}): "owner.field" to that class.
     */
    static final Map<String, String> FIELD_VALUES = loadFieldValues();

    private static Map<String, String> loadFieldValues() {
        Map<String, String> out = new java.util.HashMap<>();
        try (java.io.InputStream in = Mixin1201.class.getResourceAsStream("/legacyconnector/forward/1.20.1/mc-field-values.tsv")) {
            if (in == null) return Map.of();
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                if (f.length >= 3) out.put(f[0] + "." + f[1], f[2]);
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return Map.copyOf(out);
    }

    /**
     * An {@code @Invoker} of a method whose calls the tables only rename ({@code =} and the new name: 1.16's {@code ServerLevel.findAddedOrPendingEntity} is
     * {@code getEntity}): the invoker names the new method. Without it the invoker was removed as one without a target and answered nothing.
     */
    static List<String> renamedInvokers(ClassNode node, List<String> targets, Mc1201Tables tables) {
        List<String> out = new ArrayList<>();
        if (tables == null || targets.size() != 1) return out;
        String target = targets.get(0);
        McMembers1201.Members host = ofTheGame(target) ? McMembers1201.get(target) : null;
        if (host == null) return out;
        for (MethodNode m : node.methods) {
            AnnotationNode a = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (a == null) a = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (a == null) continue;
            String name = null;
            if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
            if (name == null) name = invokerTargetName(m.name);
            if (name == null || name.startsWith("<") || host.methods().contains(name + m.desc)) continue;
            Mc1201Tables.Call row = tables.calls.get(target + "." + name + m.desc);
            if (row == null || !"=".equals(row.helper()) || row.helperDesc() != null && !row.helperDesc().equals(m.desc)
                    || !host.methods().contains(row.helperName() + m.desc)) continue;
            List<Object> values = new ArrayList<>();
            values.add("value");
            values.add(row.helperName());
            for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
                if (!"value".equals(a.values.get(i))) {
                    values.add(a.values.get(i));
                    values.add(a.values.get(i + 1));
                }
            }
            a.values = values;
            out.add(m.name + m.desc + " names " + row.helperName() + " (" + name + " in the mod's version)");
        }
        return out;
    }

    static List<String> resignCompatibleAccessors(ClassNode node, List<String> targets, Mc1201Hierarchy h, Stats st) {
        List<String> out = new ArrayList<>();
        if (targets.size() != 1 || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) return out;
        String target = targets.get(0);
        McMembers1201.Members host = ofTheGame(target) ? McMembers1201.get(target) : null;
        if (host == null) return out;
        for (MethodNode m : node.methods) {
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) continue;
            String name = null;
            if (acc.values != null) for (int i = 0; i + 1 < acc.values.size(); i += 2) if ("value".equals(acc.values.get(i)) && acc.values.get(i + 1) instanceof String v) name = v;
            if (name == null) {
                String n = m.name.startsWith("get") || m.name.startsWith("set") ? m.name.substring(3) : m.name.startsWith("is") ? m.name.substring(2) : "";
                if (!n.isEmpty()) name = inflect(n);
            }
            if (name == null) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            Type ret = Type.getReturnType(m.desc);
            boolean setter = args.length == 1 && ret.getSort() == Type.VOID;
            if (!setter && args.length != 0) continue;
            Type mine = setter ? args[0] : ret;
            if (mine.getSort() != Type.OBJECT || host.fields().contains(name + ":" + mine.getDescriptor())) continue;
            String other = null;
            for (String f : host.fields()) {
                if (!f.startsWith(name + ":")) continue;
                if (other != null) { other = null; break; } // two fields of that name: not this case
                other = f.substring(name.length() + 1);
            }
            if (other == null || !other.startsWith("L") || !other.endsWith(";")) continue;
            String field = other.substring(1, other.length() - 1);
            boolean compatible = setter ? h.isSubclassOf(mine.getInternalName(), field) : h.isSubclassOf(field, mine.getInternalName());
            // a getter of a field 1.21.1 declares with a wider type but always fills with one class that is still the getter's type (PufferfishRenderer.big:
            // an EntityModel, always a new PufferfishBigModel): re-signed the same way, and the call sites cast the value back, which always succeeds
            String holds = setter || compatible ? null : FIELD_VALUES.get(target + "." + name);
            boolean narrowed = holds != null && h.isSubclassOf(mine.getInternalName(), field) && h.isSubclassOf(holds, mine.getInternalName());
            // a getter of a field retyped to a sibling (TabNavigationBar.layout: GridLayout, now LinearLayout) whose callers use the value only as a type both
            // share (YACL calls Layout's arrangeElements, setX, getWidth on it): those calls stay valid on the new type
            if (!compatible && !narrowed && !setter) compatible = usedOnlyAs(node.name, m, field, h);
            if (!compatible && !narrowed) continue;
            String now = setter ? "(" + other + ")V" : "()" + other;
            st.resignedAccessors.put(node.name + "." + m.name + m.desc, now);
            if (narrowed) st.resignedCasts.put(node.name + "." + m.name + m.desc, mine.getInternalName());
            out.add(m.name + m.desc + " re-signed to " + now + " (the field's 1.21.1 type)");
            m.desc = now;
            m.signature = null;
        }
        return out;
    }

    /**
     * Whether every call of the getter {@code iface.m} in the jar's classes uses its result only as a type that {@code type} also is: the receiver or an
     * argument of a call whose declared type is a super type of {@code type} (directly, or through a local that holds nothing else), a null test, or popped.
     * A value stored anywhere else, returned, cast or compared otherwise fails it. False when a calling method cannot be analysed.
     */
    static boolean usedOnlyAs(String iface, MethodNode m, String type, Mc1201Hierarchy h) {
        for (ClassNode c : h.modClasses()) {
            for (MethodNode mm : c.methods) {
                Set<org.objectweb.asm.tree.AbstractInsnNode> from = new HashSet<>();
                for (org.objectweb.asm.tree.AbstractInsnNode in : mm.instructions.toArray())
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(iface) && mi.name.equals(m.name) && mi.desc.equals(m.desc)) from.add(in);
                if (from.isEmpty()) continue;
                org.objectweb.asm.tree.analysis.Frame<org.objectweb.asm.tree.analysis.SourceValue>[] frames;
                try {
                    frames = new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.SourceInterpreter()).analyze(c.name, mm);
                } catch (org.objectweb.asm.tree.analysis.AnalyzerException | RuntimeException e) {
                    return false;
                }
                if (!usesOnlyAs(mm, frames, from, type, h)) return false;
            }
        }
        return true;
    }

    /** {@link #usedOnlyAs} for one method: {@code from} holds the calls, then the stores, loads and copies of their results. */
    static boolean usesOnlyAs(MethodNode mm, org.objectweb.asm.tree.analysis.Frame<org.objectweb.asm.tree.analysis.SourceValue>[] frames,
            Set<org.objectweb.asm.tree.AbstractInsnNode> from, String type, Mc1201Hierarchy h) {
        org.objectweb.asm.tree.AbstractInsnNode[] insns = mm.instructions.toArray();
        for (boolean grew = true; grew; ) {   // the values that are the result: through astore/aload of a local only it fills, and dup
            grew = false;
            for (int k = 0; k < insns.length; k++) {
                var f = frames[k];
                org.objectweb.asm.tree.AbstractInsnNode in = insns[k];
                if (f == null || from.contains(in)) continue;
                int op = in.getOpcode();
                Set<org.objectweb.asm.tree.AbstractInsnNode> src = null;
                if (op == org.objectweb.asm.Opcodes.ASTORE || op == org.objectweb.asm.Opcodes.DUP) src = f.getStack(f.getStackSize() - 1).insns;
                else if (op == org.objectweb.asm.Opcodes.ALOAD) src = f.getLocal(((org.objectweb.asm.tree.VarInsnNode) in).var).insns;
                if (src == null || src.isEmpty() || java.util.Collections.disjoint(src, from)) continue;
                if (!from.containsAll(src)) return false;   // a local or copy that holds the result and something else
                from.add(in);
                grew = true;
            }
        }
        for (int k = 0; k < insns.length; k++) {
            var f = frames[k];
            org.objectweb.asm.tree.AbstractInsnNode in = insns[k];
            if (f == null || in.getOpcode() < 0) continue;
            int size = f.getStackSize();
            int op = in.getOpcode();
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) {
                Type[] args = Type.getArgumentTypes(mi.desc);
                boolean receiver = op != org.objectweb.asm.Opcodes.INVOKESTATIC;
                int n = args.length + (receiver ? 1 : 0);
                for (int i = 0; i < n; i++) {
                    if (java.util.Collections.disjoint(f.getStack(size - n + i).insns, from)) continue;
                    String as = receiver && i == 0 ? mi.owner : args[i - (receiver ? 1 : 0)].getSort() == Type.OBJECT ? args[i - (receiver ? 1 : 0)].getInternalName() : null;
                    if (as == null || mi.name.equals("<init>") && receiver && i == 0) return false;
                    if (!as.equals(type) && !as.equals("java/lang/Object") && !h.isSubclassOf(type, as)) return false;
                }
                continue;
            }
            if (op == org.objectweb.asm.Opcodes.ASTORE || op == org.objectweb.asm.Opcodes.ALOAD || op == org.objectweb.asm.Opcodes.DUP
                    || op == org.objectweb.asm.Opcodes.POP || op == org.objectweb.asm.Opcodes.IFNULL || op == org.objectweb.asm.Opcodes.IFNONNULL) continue;
            // anything else that takes the result (a return, a field, an array, a cast, a comparison): it may need the old type. The slots it takes are the
            // ones the next frame no longer holds as they were; after a jump, return or throw (no next frame to compare) the top three count
            int taken = Math.min(3, size);
            var next = k + 1 < frames.length ? frames[k + 1] : null;
            boolean falls = !(in instanceof org.objectweb.asm.tree.JumpInsnNode) && !(in instanceof org.objectweb.asm.tree.TableSwitchInsnNode)
                    && !(in instanceof org.objectweb.asm.tree.LookupSwitchInsnNode) && !(op >= org.objectweb.asm.Opcodes.IRETURN && op <= org.objectweb.asm.Opcodes.RETURN)
                    && op != org.objectweb.asm.Opcodes.ATHROW;
            if (falls && next != null) {
                int kept = 0;
                while (kept < size && kept < next.getStackSize() && next.getStack(kept) == f.getStack(kept)) kept++;
                taken = size - kept;
            }
            for (int i = size - taken; i < size; i++) if (!java.util.Collections.disjoint(f.getStack(i).insns, from)) return false;
        }
        return true;
    }

    static List<String> removeUnresolvableAccessors(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        List<String> out = new ArrayList<>();
        if (targets.size() != 1) return out;
        String target = targets.get(0);
        if (!ofTheGame(target) && !target.startsWith("net/neoforged/neoforge/") || McMembers1201.get(target) == null) return out;
        List<MethodNode> gone = new ArrayList<>();
        for (MethodNode m : node.methods) {
            AnnotationNode inv = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            if (inv == null) inv = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            AnnotationNode a = inv != null ? inv : acc;
            if (a == null) continue;
            String name = null;
            if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
            if (name == null && acc != null && inv == null) { // @Accessor without a value: getEffect / setEffect / isX name the field
                String n = m.name;
                n = n.startsWith("get") || n.startsWith("set") ? n.substring(3) : n.startsWith("is") ? n.substring(2) : "";
                if (!n.isEmpty()) name = inflect(n);
            }
            // @Invoker without a value: Mixin takes the name from the method (callRenderSlot, invokeBeginLayer); left unknown, one gone invoker failed the
            // whole accessor interface and took its working accessors with it (AbstractMethodError at their callers)
            if (name == null && inv != null) name = invokerTargetName(m.name);
            if (inv != null && "<init>".equals(name)) {
                // a constructor invoker (static, returns the target): constructors are not inherited, so only the target's own count
                String ctor = "<init>" + Type.getMethodDescriptor(Type.VOID_TYPE, Type.getArgumentTypes(m.desc));
                if (!McMembers1201.get(target).methods().contains(ctor) && !enumConstructorInvokerRewritten(m, a, target)) gone.add(m);
                continue;
            }
            if (name == null || name.startsWith("<") || name.matches("[fm]_\\d+_.*")) continue; // an SRG name not mapped here: unknown, not absent
            Boolean found;
            if (inv != null) {
                found = hasMember(target, name + m.desc, true, h, new java.util.HashSet<>());
            } else {
                Type[] args = Type.getArgumentTypes(m.desc);
                String desc = args.length == 1 && Type.getReturnType(m.desc).getSort() == Type.VOID ? args[0].getDescriptor()
                        : args.length == 0 ? Type.getReturnType(m.desc).getDescriptor() : null;
                if (desc == null) continue;
                found = hasMember(target, name + ":" + desc, false, h, new java.util.HashSet<>());
            }
            if (found != null && !found) gone.add(m);
        }
        for (MethodNode m : gone) out.add(m.name + m.desc);
        node.methods.removeAll(gone);
        if (!gone.isEmpty()) {
            // an injector handler of this mixin that calls a removed member would throw NoSuchMethodError where it is injected (in a static initializer
            // that fails the whole class): the handler goes too, so its injection does not happen
            Set<String> removed = new java.util.HashSet<>(out);
            List<MethodNode> handlers = new ArrayList<>();
            for (MethodNode m : node.methods) {
                boolean clinit = m.name.equals("<clinit>");
                if (!clinit && !isInjectorHandler(m)) continue;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && removed.contains(mi.name + mi.desc)) {
                        handlers.add(m);
                        break;
                    }
                }
            }
            // the mixin's static initializer (merged into the target's) cannot go alone: it may set up what the rest uses. The caller drops the mixin
            for (MethodNode m : handlers) if (m.name.equals("<clinit>")) out.add(STATIC_INIT_CALLS_REMOVED);
            handlers.removeIf(m -> m.name.equals("<clinit>"));
            node.methods.removeAll(handlers);
            for (MethodNode m : handlers) out.add(m.name + m.desc + " (an injector calling it)");
        }
        return out;
    }

    /**
     * A static constructor {@code @Invoker} of a Minecraft enum (the idiom that adds an enum constant, {@code create(name, ordinal, ...)}) whose 1.20.1
     * constructor 1.21.1 changed: the invoker becomes a private static method that calls the 1.21.1 constructor (merged into the enum, so the private
     * constructor is reachable). Name and ordinal pass through; the other parameters of the new constructor are matched from the end by type with the
     * old ones (the trailing ones, such as width and height, kept their place). A first new number is the ordinal (the network id 1.21.1 gave
     * {@code Pose} and others, whose tables refuse an id used twice), a first new text the name in lower case, the rest null or zero. Only when the
     * enum has exactly one such constructor. Other code finds the constant by name ({@code valueOf}), so removing the invoker failed the whole enum.
     */
    static boolean enumConstructorInvokerRewritten(MethodNode m, AnnotationNode invoker, String target) {
        return enumConstructorInvokerRewritten(m, invoker, target, false);
    }

    /** {@code exact}: only when each argument is one the mod gave, or the number an enum with an {@code id()} (1.21.1's network id) counts its constants by. */
    static boolean enumConstructorInvokerRewritten(MethodNode m, AnnotationNode invoker, String target, boolean exact) {
        if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0) return false;
        McMembers1201.Members mm = McMembers1201.get(target);
        if (mm == null || !mm.methods().contains("values()[L" + target + ";")) return false;
        Type[] old = Type.getArgumentTypes(m.desc);
        if (old.length < 2 || !old[0].getDescriptor().equals("Ljava/lang/String;") || old[1].getSort() != Type.INT
                || !Type.getReturnType(m.desc).getInternalName().equals(target)) return false;
        String ctor = null;
        for (String md : mm.methods()) {
            if (!md.startsWith("<init>(Ljava/lang/String;I")) continue;
            if (ctor != null) return false;
            ctor = md.substring("<init>".length());
        }
        if (ctor == null) return false;
        Type[] now = Type.getArgumentTypes(ctor);
        // the slot of each old parameter, and which new parameter takes which old one (matched from the end, same type)
        int[] slot = new int[old.length];
        for (int i = 0, s = 0; i < old.length; s += old[i].getSize(), i++) slot[i] = s;
        int[] from = new int[now.length];
        from[0] = 0; from[1] = 1;
        int o = old.length - 1;
        for (int n = now.length - 1; n >= 2; n--) {
            from[n] = -1;
            if (o >= 2 && old[o].equals(now[n])) from[n] = o--;
        }
        if (exact) {
            if (o >= 2) return false;
            int added = 0;
            for (int n = 2; n < now.length; n++) if (from[n] < 0 && (now[n].getSort() != Type.INT || ++added > 1 || !mm.methods().contains("id()I"))) return false;
        }
        org.objectweb.asm.tree.InsnList body = new org.objectweb.asm.tree.InsnList();
        body.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.NEW, target));
        body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DUP));
        boolean id = false, text = false;
        for (int n = 0; n < now.length; n++) {
            if (n == 0) {
                // a name 1.21.1 has itself by now: valueOf must keep answering the game's constant
                body.add(new org.objectweb.asm.tree.LdcInsnNode(Type.getObjectType(target)));
                body.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, slot[0]));
                body.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ILOAD, slot[1]));
                body.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/EnumConstants1201", "free",
                        "(Ljava/lang/Class;Ljava/lang/String;I)Ljava/lang/String;", false));
            } else if (from[n] >= 0) body.add(new org.objectweb.asm.tree.VarInsnNode(old[from[n]].getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot[from[n]]));
            else if (now[n].getSort() == Type.INT && !id) {
                body.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ILOAD, slot[1]));
                id = true;
            } else if (now[n].getDescriptor().equals("Ljava/lang/String;") && !text) {
                body.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, slot[0]));
                body.add(new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETSTATIC, "java/util/Locale", "ROOT", "Ljava/util/Locale;"));
                body.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, "java/lang/String", "toLowerCase", "(Ljava/util/Locale;)Ljava/lang/String;", false));
                text = true;
            } else switch (now[n].getSort()) {
                case Type.OBJECT, Type.ARRAY -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL));
                case Type.LONG -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.LCONST_0));
                case Type.FLOAT -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.FCONST_0));
                case Type.DOUBLE -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DCONST_0));
                default -> body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ICONST_0));
            }
        }
        body.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESPECIAL, target, "<init>", ctor, false));
        body.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ARETURN));
        if (m.invisibleAnnotations != null) m.invisibleAnnotations.remove(invoker);
        if (m.visibleAnnotations != null) m.visibleAnnotations.remove(invoker);
        m.access = (m.access & ~(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PROTECTED | org.objectweb.asm.Opcodes.ACC_ABSTRACT))
                | org.objectweb.asm.Opcodes.ACC_PRIVATE;
        m.instructions = body;
        m.tryCatchBlocks = new ArrayList<>();
        m.localVariables = null;
        m.maxStack = 0; m.maxLocals = 0; // recomputed when the class is written (COMPUTE_MAXS / COMPUTE_FRAMES)
        return true;
    }

    /**
     * The member name Mixin infers from an accessor or invoker name after its prefix ({@code getEntries} -> {@code entries}): an entirely uppercase
     * rest ({@code getCACHED_PARAMETERS}, a constant) stays as it is, as Mixin's own inflection does. Lowercasing it made existing members look absent.
     */
    static String inflect(String rest) {
        return rest.equals(rest.toUpperCase(java.util.Locale.ROOT)) ? rest : Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
    }

    /** In the list of {@link #removeUnresolvableAccessors}: the mixin's static initializer calls a removed member, so the whole mixin is dropped. */
    static final String STATIC_INIT_CALLS_REMOVED = "<clinit> (the mixin's static initializer calls it)";

    /** A method carrying a Mixin or MixinExtras injector annotation (@Inject, @Redirect, @ModifyVariable, @WrapOperation, ...). */
    private static boolean isInjectorHandler(MethodNode m) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !a.desc.contains("/injection/At") && !a.desc.contains("/injection/Slice")
                        || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) return true;
            }
        }
        return false;
    }

    /**
     * The first {@code @Shadow} member of the mixin that its single Minecraft target (and the classes above it) does not have in 1.21.1, or null. Mixin would
     * refuse the whole mixin with an {@code InvalidMixinException} at apply time; dropping it from the config names the reason in the report instead.
     */
    static String missingShadow(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1) return null;
        String target = targets.get(0);
        if (!ofTheGame(target) && !target.startsWith("net/neoforged/neoforge/") || McMembers1201.get(target) == null) return null;
        // (Forge's custom ingredients: see removeUnusedMissingShadows)
        if (IngredientMixins1201.isIngredientBase(node.superName)) return null;
        for (MethodNode m : node.methods) {
            if (!hasShadow(m.invisibleAnnotations) && !hasShadow(m.visibleAnnotations)) continue;
            if (shadowHasPrefix(m.invisibleAnnotations) || shadowHasPrefix(m.visibleAnnotations)) continue;
            Boolean found = hasMember(target, m.name + m.desc, true, h, new java.util.HashSet<>());
            if (found != null && !found) return m.name + m.desc;
        }
        for (MethodNode m : node.methods) {
            // an @Accessor of a field whose type changed in 1.21.1 (LootPool.entries: array to List) cannot be found by Mixin either
            AnnotationNode acc = find(m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) acc = find(m.visibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
            if (acc == null) continue;
            String field = null;
            if (acc.values != null) for (int i = 0; i + 1 < acc.values.size(); i += 2) if ("value".equals(acc.values.get(i)) && acc.values.get(i + 1) instanceof String s) field = s;
            if (field == null) {
                String n = m.name;
                if (n.startsWith("get") || n.startsWith("set")) n = n.substring(3);
                else if (n.startsWith("is")) n = n.substring(2);
                else continue;
                if (n.isEmpty()) continue;
                field = inflect(n);
            }
            Type[] args = Type.getArgumentTypes(m.desc);
            String desc = args.length == 1 && Type.getReturnType(m.desc).getSort() == Type.VOID ? args[0].getDescriptor()
                    : args.length == 0 ? Type.getReturnType(m.desc).getDescriptor() : null;
            if (desc == null) continue;
            Boolean found = hasMember(target, field + ":" + desc, false, h, new java.util.HashSet<>());
            // the name may not be the field's own (a mapped name): only a field with this name and another type is a change we know of
            Boolean byName = hasFieldNamed(target, field, h, new java.util.HashSet<>());
            if (found != null && !found && Boolean.TRUE.equals(byName)) return m.name + m.desc + " (@Accessor " + field + ")";
        }
        for (FieldNode f : node.fields) {
            if (!hasShadow(f.invisibleAnnotations) && !hasShadow(f.visibleAnnotations)) continue;
            if (shadowHasPrefix(f.invisibleAnnotations) || shadowHasPrefix(f.visibleAnnotations)) continue;
            Boolean found = hasMember(target, f.name + ":" + f.desc, false, h, new java.util.HashSet<>());
            if (found != null && !found) return f.name + ":" + f.desc;
        }
        return null;
    }

    /**
     * A {@code @Shadow} member 1.21.1 no longer has would cost the whole mixin. One that the mixin's own code never touches (declared and left over) is just
     * removed; one that only some injector handlers use takes those handlers with it, so the other injectors of the class still apply. A missing member that
     * ordinary mixin code uses stays, and the mixin is dropped. Returns the number of shadow members removed.
     */
    static int removeUnusedMissingShadows(ClassNode node, List<String> targets, Mc1201Hierarchy h, List<String> notes, Mc1201Tables t) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (target.startsWith("org/kylebeep/legacyconnector/")) return rerouteStandInShadows(node, target, notes, t);
        // NeoForge's classes are in the 1.21.1 index too (the targets that Forge's classes map onto: ModelDataManager's retyped cache)
        if (!ofTheGame(target) && !target.startsWith("net/neoforged/neoforge/") || McMembers1201.get(target) == null) return 0;
        // a mixin of one of Forge's custom ingredients goes through IngredientMixins1201, which decides about its missing shadows itself (not moved)
        if (IngredientMixins1201.isIngredientBase(node.superName)) return 0;
        java.util.Map<String, Set<MethodNode>> users = new java.util.HashMap<>();
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(node.name)) users.computeIfAbsent(fi.name + ":" + fi.desc, k -> new java.util.HashSet<>()).add(m);
                else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name)) users.computeIfAbsent(mi.name + mi.desc, k -> new java.util.HashSet<>()).add(m);
                else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode id) {
                    for (Object arg : id.bsmArgs) {
                        if (!(arg instanceof org.objectweb.asm.Handle handle) || !handle.getOwner().equals(node.name)) continue;
                        users.computeIfAbsent(handle.getName() + handle.getDesc(), k -> new java.util.HashSet<>()).add(m);
                        users.computeIfAbsent(handle.getName() + ":" + handle.getDesc(), k -> new java.util.HashSet<>()).add(m);
                    }
                }
            }
        }
        List<FieldNode> goneFields = new java.util.ArrayList<>();
        List<MethodNode> goneMethods = new java.util.ArrayList<>();
        Set<MethodNode> handlers = new java.util.LinkedHashSet<>();
        Set<MethodNode> stubbed = new java.util.LinkedHashSet<>();
        List<String> missing = new java.util.ArrayList<>();   // the shadows named in the notes, so a dropped injector says which member it lacked
        for (FieldNode f : node.fields) {
            if (REKEYED_FIELDS.contains(target + "." + f.name) && plainShadow(f.invisibleAnnotations, f.visibleAnnotations) && rerouteShadowedField(node, f, target, t)) {
                goneFields.add(f);
                notes.add("Mixin " + node.name + ": shadow field " + f.name + " (other elements in 1.21.1) goes through the migration helpers");
                continue;
            }
            if (!plainShadow(f.invisibleAnnotations, f.visibleAnnotations) || !Boolean.FALSE.equals(hasMember(target, f.name + ":" + f.desc, false, h, new java.util.HashSet<>()))) continue;
            String was = Type.getType(f.desc).getClassName();
            if (rerouteOuterShadow(node, f, target, h)) {
                notes.add("Mixin " + node.name + ": shadow of the outer " + was + " reads 1.21.1's outer " + Type.getType(f.desc).getClassName() + " and its owner ("
                        + OUTER_LOOKUPS.get(target.substring(0, target.lastIndexOf('$')))[1] + ")");
                continue;
            }
            String moved = MOVED_FIELDS.get(target + ":" + f.desc), shadowName = f.name;
            if (rerouteMovedField(node, f, target, h)) {
                String[] r = moved.split("\\|");
                notes.add("Mixin " + node.name + ": shadow field " + shadowName + " (" + was + ") reads 1.21.1's " + r[0] + "." + r[3]);
                continue;
            }
            Set<MethodNode> u = users.getOrDefault(f.name + ":" + f.desc, Set.of());
            if (ownLogger(node, f, target)) {
                goneFields.add(f);
                notes.add("Mixin " + node.name + ": shadow field " + shadowName + " (" + was + ") is a logger of the target's name (" + target + " no longer has it as declared)");
                continue;
            }
            if (keepConstructorOnlyShadow(f, u, node.name)) {
                notes.add("Mixin " + node.name + ": shadow field " + f.name + " (" + target + " no longer has it as declared) was only set by the mixin's field initializers; it is the mixin's own field now, which the game does not read");
                continue;
            }
            if (rerouteShadowedField(node, f, target, t)) {
                goneFields.add(f);
                notes.add("Mixin " + node.name + ": shadow field " + f.name + " (retyped in 1.21.1) goes through the migration helpers");
                continue;
            }
            if (shadowOfReplacedClass(node, f, target, h)) {
                notes.add("Mixin " + node.name + ": shadow field " + shadowName + " (" + was + ") is read as 1.21.1's " + Type.getType(f.desc).getClassName());
                continue;
            }
            // the field has a stand-in helper (AreaEffectCloud.effects): reads go to it, the shadow goes
            String helper = REMOVED_INSTANCE_FIELDS.get(target + "." + f.name);
            if (helper != null && redirectFieldReads(node, f, helper)) {
                goneFields.add(f);
                continue;
            }
            if (classifyUsers(u, users, handlers, stubbed)) {
                goneFields.add(f);
                missing.add(f.name + " (" + was + ")");
            }
        }
        for (MethodNode s : node.methods) {
            if (!plainShadow(s.invisibleAnnotations, s.visibleAnnotations) || !Boolean.FALSE.equals(hasMember(target, s.name + s.desc, true, h, new java.util.HashSet<>()))) continue;
            String gained = retargetShadowWithAddedParameters(node, s, target, h);
            if (gained != null) {
                notes.add("Mixin " + node.name + ": shadow method " + s.name + " now " + gained + " in 1.21.1 (the added trailing parameters get default values at the mixin's calls)");
                continue;
            }
            String converted = retargetShadowWithConvertedTypes(node, s, target, h);
            if (converted != null) {
                notes.add("Mixin " + node.name + ": shadow method " + s.name + " now " + converted + " in 1.21.1 (the mixin's calls convert the arguments and the result, CallAdapter1201)");
                continue;
            }
            Set<MethodNode> u = users.getOrDefault(s.name + s.desc, Set.of());
            if (classifyUsers(u, users, handlers, stubbed)) {
                goneMethods.add(s);
                missing.add(s.name + s.desc);
            }
        }
        stubbed.removeAll(handlers);
        List<MethodNode> inOrder = new ArrayList<>(node.methods); // the sets have the order of identity hashes, another one at every launch
        node.fields.removeAll(goneFields);
        node.methods.removeAll(goneMethods);
        node.methods.removeAll(handlers);
        for (MethodNode m : inOrder) {
            if (!stubbed.contains(m)) continue;
            // a method the target declares or inherits itself: a merged copy answering a default would replace the game's working one (a world whose clip
            // is null for everybody, a tick that does nothing). The same for a compiler-made one (a javac bridge of a mixin that extends the target's
            // superclass; PlayerRenderer's setupRotations bridge: no player body rotation), whose dispatch the target's own does
            if (!m.name.startsWith("<") && Boolean.TRUE.equals(hasMember(target, m.name + m.desc, true, h, new java.util.HashSet<>()))) {
                node.methods.remove(m);
                notes.add("Mixin " + node.name + ": " + ((m.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) != 0 ? "compiler-made " : "") + "method " + m.name + m.desc
                        + " removed: it used a @Shadow member that " + target + " no longer has, and the game's own method stays");
                continue;
            }
            stubToDefault(m);
            notes.add("Mixin " + node.name + ": method " + m.name + " answers a default: it used a @Shadow member that " + target + " no longer has");
        }
        for (MethodNode m : inOrder) if (handlers.contains(m)) notes.add("Mixin " + node.name + ": injector " + m.name + " dropped: it uses a @Shadow member that " + target + " no longer has"
                + (missing.isEmpty() ? "" : " (missing: " + String.join(", ", missing) + ")"));
        return goneFields.size() + goneMethods.size();
    }


    /**
     * A {@code @Shadow} method whose 1.21.1 overload is the old one with parameters appended at the end (EntityRenderer.renderNameTag gained the partial
     * tick): the shadow takes the new descriptor and each call the mixin makes pushes a default (0, false, null) for the appended parameters. Returns the
     * new descriptor, or null when the target chain has no single such overload.
     */
    private static String retargetShadowWithAddedParameters(ClassNode node, MethodNode s, String target, Mc1201Hierarchy h) {
        if (s.name.startsWith("<") || (s.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) return null;
        // a compiler-made bridge or overload of the mixin itself with the same name is the bridge-chain case (stubbed below), not this one
        for (MethodNode o : node.methods) if (o != s && o.name.equals(s.name)) return null;
        String oldDesc = s.desc, inner = oldDesc.substring(1, oldDesc.indexOf(')')), ret = oldDesc.substring(oldDesc.indexOf(')') + 1);
        java.util.Set<String> found = new java.util.TreeSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(java.util.List.of(target));
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            String o = todo.poll();
            if (!seen.add(o)) continue;
            McMembers1201.Members mm = McMembers1201.get(o);
            if (mm != null) {
                for (String key : mm.methods()) {
                    if (!key.startsWith(s.name + "(")) continue;
                    String d = key.substring(s.name.length());
                    if (d.startsWith("(" + inner) && d.endsWith(")" + ret) && d.indexOf(')') > inner.length() + 1) found.add(d);
                }
            }
            todo.addAll(h.supers(o));
        }
        if (found.size() != 1) return null;
        // a shadow nothing calls is left to the unused-shadow removal (the old override a bridge pass kept as a shadow)
        boolean called = false;
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray())
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(s.name) && mi.desc.equals(oldDesc)) called = true;
        if (!called) return null;
        String nd = found.iterator().next();
        Type[] extra = java.util.Arrays.copyOfRange(Type.getArgumentTypes(nd), Type.getArgumentTypes(oldDesc).length, Type.getArgumentTypes(nd).length);
        s.desc = nd;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || !mi.owner.equals(node.name) || !mi.name.equals(s.name) || !mi.desc.equals(oldDesc)) continue;
                for (Type t : extra) {
                    org.objectweb.asm.tree.AbstractInsnNode push = switch (t.getSort()) {
                        case Type.LONG -> new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.LCONST_0);
                        case Type.FLOAT -> new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.FCONST_0);
                        case Type.DOUBLE -> new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DCONST_0);
                        case Type.OBJECT, Type.ARRAY -> new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL);
                        default -> new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ICONST_0);
                    };
                    m.instructions.insertBefore(mi, push);
                    m.maxStack += 2;
                }
                mi.desc = nd;
            }
        }
        return "has the descriptor " + nd;
    }

    /**
     * A {@code @Shadow} method whose 1.21.1 counterpart has the same name and parameters of types that convert (a registry value became its {@code Holder}:
     * {@code Frog.setVariant(FrogVariant)} is {@code setVariant(Holder<FrogVariant>)}; also supertype/subtype, {@code Optional} and widening changes, the
     * rules of {@link CallAdapter1201}). The shadow takes the new descriptor and each call the mixin makes converts its arguments (a value is wrapped in its
     * registered holder, a holder unwrapped) and its result the way a call of a mod class is reconnected. Returns the new descriptor, or null when the target
     * chain has no single cheapest plan.
     */
    static String retargetShadowWithConvertedTypes(ClassNode node, MethodNode s, String target, Mc1201Hierarchy h) {
        if (s.name.startsWith("<")) return null;
        boolean isStatic = (s.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0;
        for (MethodNode o : node.methods) if (o != s && o.name.equals(s.name)) return null;
        CallAdapter1201.Lookup lookup = new CallAdapter1201.Lookup() {
            @Override public java.util.Collection<String> candidates(String owner, String name) { return java.util.List.of(); }
            @Override public boolean assignable(String from, String to) {
                if (from == null || to == null) return false;
                if (from.equals(to)) return true;
                if (from.startsWith("[") || to.startsWith("[")) return false;
                return h.isSubclassOf(from, to);
            }
        };
        CallAdapter1201.Plan best = null;
        boolean tie = false;
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(java.util.List.of(target));
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            String o = todo.poll();
            if (!seen.add(o)) continue;
            McMembers1201.Members mm = McMembers1201.get(o);
            if (mm != null) {
                for (String key : mm.methods()) {
                    if (!key.startsWith(s.name + "(")) continue;
                    String d = key.substring(s.name.length());
                    if (d.equals(s.desc)) continue;
                    Boolean st = McMembers1201.isStatic(o, key);
                    if (st == null || st != isStatic) continue;
                    // an erased generic bridge (VariantHolder.setVariant(Object)) takes anything but casts it to the real type inside: not a counterpart
                    if (erasedBridgeOf(s.desc, d)) continue;
                    CallAdapter1201.Plan p = CallAdapter1201.plan(s.desc, d, false, !isStatic, node.name, lookup);
                    if (p == null) continue;
                    if (best == null || p.cost() < best.cost()) {
                        best = p;
                        tie = false;
                    } else if (p.cost() == best.cost() && !p.desc().equals(best.desc())) tie = true;
                }
            }
            todo.addAll(h.supers(o));
        }
        if (best == null || tie) return null;
        String oldDesc = s.desc;
        boolean called = false;
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray())
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(s.name) && mi.desc.equals(oldDesc)) called = true;
        // a shadow nothing calls is left to the unused-shadow removal
        if (!called) return null;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(s.name) && mi.desc.equals(oldDesc)) CallAdapter1201.apply(m, mi, best);
            }
        }
        s.desc = best.desc();
        return "has the descriptor " + best.desc() + " (" + best.change() + ")";
    }

    /** Whether {@code newDesc} takes {@code java.lang.Object} where {@code oldDesc} takes something else (the erased bridge of a generic method). */
    private static boolean erasedBridgeOf(String oldDesc, String newDesc) {
        Type[] o = Type.getArgumentTypes(oldDesc), n = Type.getArgumentTypes(newDesc);
        for (int i = 0; i < n.length && i < o.length; i++) {
            if (n[i].getDescriptor().equals("Ljava/lang/Object;") && !o[i].getDescriptor().equals("Ljava/lang/Object;")) return true;
        }
        return false;
    }

    /**
     * Inner classes 1.21.1 moved under another outer class: outer class now -> the old outer's descriptor, the helper (owner.method) that gives the old outer
     * of the new one. 1.19.3 moved the sprite's animation classes into {@code SpriteContents}.
     */
    static final Map<String, String[]> OUTER_LOOKUPS = Map.of(
            "net/minecraft/client/renderer/texture/SpriteContents", new String[] {"Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;",
                    "org/kylebeep/legacyconnector/v1_19_2/client/SpriteOwners1192.sprite"});

    /**
     * A {@code @Shadow} of the outer instance of an inner class that 1.21.1 moved under another outer class ({@link #OUTER_LOOKUPS}: the 1.19.2 sprite's
     * {@code AnimatedTexture} reads its sprite; in 1.21.1 its outer is the sprite's {@code SpriteContents}): the shadow becomes 1.21.1's outer field, and each
     * read goes through the helper that gives the old outer. False when the class has no such outer field, or the mixin writes the shadow.
     */
    /**
     * Fields 1.21.1 moved into an object the class holds: {@code owner:descriptor} -> {@code holder field|holder type|new owner|new name}. 1.19.3 moved the
     * sprite's {@code animatedTexture} into its {@code SpriteContents}. Keyed by type, not name: the class had one field of it.
     */
    static final Map<String, String> MOVED_FIELDS = Map.of(
            "net/minecraft/client/renderer/texture/TextureAtlasSprite:Lnet/minecraft/client/renderer/texture/SpriteContents$AnimatedTexture;",
            "contents|Lnet/minecraft/client/renderer/texture/SpriteContents;|net/minecraft/client/renderer/texture/SpriteContents|animatedTexture");

    /**
     * Calls of a method an inner class lost when 1.21.1 moved it under another outer class ({@link #OUTER_LOOKUPS}): {@code owner.name+desc} -> the helper
     * (owner.method) that takes the new outer and does the same through public 1.21.1 API. The 1.19.2 {@code AnimatedTexture.uploadFirstFrame()} uploaded at
     * its sprite's origin; now the origin is passed in, which {@code TextureAtlasSprite.uploadFirstFrame()} does.
     */
    static final Map<String, String> OUTER_CALLS = Map.of(
            "net/minecraft/client/renderer/texture/SpriteContents$AnimatedTexture.uploadFirstFrame()V",
            "org/kylebeep/legacyconnector/v1_19_2/client/SpriteOwners1192.uploadFirstFrame");

    /**
     * A {@code @Shadow} of a field 1.21.1 moved into an object the target holds ({@link #MOVED_FIELDS}): the shadow becomes the holder field, and each read
     * reads the moved field from it. Only where the mixin's code runs in the new owner's package (the moved field is package-private). The mixin's calls of
     * methods the moved object's class lost ({@link #OUTER_CALLS}) go to their helpers through its outer field. False when the mixin writes the shadow.
     */
    static boolean rerouteMovedField(ClassNode node, FieldNode f, String target, Mc1201Hierarchy h) {
        String row = MOVED_FIELDS.get(target + ":" + f.desc);
        if (row == null) return false;
        String[] r = row.split("\\|");
        String pkg = target.substring(0, target.lastIndexOf('/') + 1);
        if (!r[2].startsWith(pkg) || r[2].indexOf('/', pkg.length()) >= 0) return false;
        if (!Boolean.TRUE.equals(hasMember(target, r[0] + ":" + r[1], false, h, new java.util.HashSet<>()))
                || !Boolean.TRUE.equals(hasMember(r[2], r[3] + ":" + f.desc, false, h, new java.util.HashSet<>()))) return false;
        FieldNode holder = null;
        for (FieldNode o : node.fields) if (o != f && o.name.equals(r[0])) {
            if (!o.desc.equals(r[1])) return false;
            holder = o;
        }
        java.util.List<org.objectweb.asm.tree.FieldInsnNode> reads = new java.util.ArrayList<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name) || !fi.name.equals(f.name) || !fi.desc.equals(f.desc)) continue;
            if (fi.getOpcode() != org.objectweb.asm.Opcodes.GETFIELD) return false;
            reads.add(fi);
        }
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && reads.contains(fi)) {
                m.instructions.insert(fi, new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETFIELD, r[2], r[3], f.desc));
                fi.name = r[0];
                fi.desc = r[1];
            } else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKEVIRTUAL) {
                String helper = OUTER_CALLS.get(mi.owner + "." + mi.name + mi.desc);
                int d = mi.owner.lastIndexOf('$');
                if (helper == null || d < 0 || !mi.owner.startsWith(pkg) || !Type.getReturnType(mi.desc).equals(Type.VOID_TYPE) || Type.getArgumentTypes(mi.desc).length != 0) continue;
                String outerDesc = "L" + mi.owner.substring(0, d) + ";";
                if (!Boolean.TRUE.equals(hasMember(mi.owner, "this$0:" + outerDesc, false, h, new java.util.HashSet<>()))) continue;
                int dot = helper.lastIndexOf('.');
                m.instructions.insertBefore(mi, new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETFIELD, mi.owner, "this$0", outerDesc));
                m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, helper.substring(0, dot), helper.substring(dot + 1),
                        "(" + outerDesc + ")V", false));
            }
        }
        if (holder != null) node.fields.remove(f);
        else {
            f.name = r[0];
            f.desc = r[1];
            f.signature = null;
        }
        return true;
    }

    static boolean rerouteOuterShadow(ClassNode node, FieldNode f, String target, Mc1201Hierarchy h) {
        int d = target.lastIndexOf('$');
        if (d < 0) return false;
        String outer = target.substring(0, d);
        String[] row = OUTER_LOOKUPS.get(outer);
        String outerDesc = "L" + outer + ";";
        if (row == null || !row[0].equals(f.desc) || !Boolean.TRUE.equals(hasMember(target, "this$0:" + outerDesc, false, h, new java.util.HashSet<>()))) return false;
        for (FieldNode o : node.fields) if (o != f && o.name.equals("this$0")) return false;
        java.util.List<org.objectweb.asm.tree.FieldInsnNode> reads = new java.util.ArrayList<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name) || !fi.name.equals(f.name) || !fi.desc.equals(f.desc)) continue;
            if (fi.getOpcode() != org.objectweb.asm.Opcodes.GETFIELD) return false;
            reads.add(fi);
        }
        int dot = row[1].lastIndexOf('.');
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !reads.contains(fi)) continue;
            fi.name = "this$0";
            fi.desc = outerDesc;
            m.instructions.insert(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, row[1].substring(0, dot), row[1].substring(dot + 1),
                    "(" + outerDesc + ")" + row[0], false));
        }
        f.name = "this$0";
        f.desc = outerDesc;
        f.signature = null;
        return true;
    }

    /**
     * A mixin into one of the layer's stand-ins for a class 1.21.1 dropped (1.15's {@code Tag.Builder}): a field of the original that the stand-in answers
     * through a {@code $get$name} row (it keeps its entries in another form) would cost the whole mixin as a shadow, so the mixin's accesses go to the row's
     * helper, like those of any other class of the mod.
     */
    static int rerouteStandInShadows(ClassNode node, String target, List<String> notes, Mc1201Tables t) {
        int done = 0;
        for (FieldNode f : List.copyOf(node.fields)) {
            if (!plainShadow(f.invisibleAnnotations, f.visibleAnnotations) || !rerouteShadowedField(node, f, target, t)) continue;
            node.fields.remove(f);
            notes.add("Mixin " + node.name + ": shadow field " + f.name + " (of a class 1.21.1 dropped) goes through the migration helpers");
            done++;
        }
        return done;
    }

    /**
     * A {@code @Shadow} field whose type changed in 1.21.1 (LootPool.entries: array to List) and whose reads and writes have {@code $get$name} / {@code $set$name}
     * rows in {@code mc-calls.tsv} (the same helpers any other 1.20.1 class gets): the mixin's own accesses go to them with the shadowed object as receiver, so the
     * rest of the mixin (an interface it makes the target implement) still applies. False (nothing changed) when a row is missing.
     */
    static boolean rerouteShadowedField(ClassNode node, FieldNode f, String target, Mc1201Tables t) {
        Mc1201Tables.Call get = t.calls.get(target + ".$get$" + f.name + "()" + f.desc);
        Mc1201Tables.Call set = t.calls.get(target + ".$set$" + f.name + "(" + f.desc + ")V");
        Mc1201Tables.Field row = get == null ? t.fields.get(target + "." + f.name + ":" + f.desc) : null;
        if (get == null) get = helperOfStaticField(row);
        // a static field 1.21.1 renamed or retyped (ModelBakery.MISSING_MODEL_LOCATION): the read is of the new one, through the row's helper
        boolean retyped = get == null && (f.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 && row != null && row.newDesc().startsWith("L") && row.post().lastIndexOf('.') > 0;
        if (retyped) {
            int dot = row.post().lastIndexOf('.');
            String cls = row.post().substring(0, dot);
            get = new Mc1201Tables.Call(row.owner(), row.name(), row.desc(), cls.contains("/") ? cls : Mc1201Tables.HELPER_PACKAGE + cls, row.post().substring(dot + 1), "(" + row.newDesc() + ")" + row.desc());
        }
        // a field the mixin only reads needs only the read helper (1.16's final BoatRenderer.model, ModelPart.children)
        boolean writes = false;
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            writes |= in instanceof org.objectweb.asm.tree.FieldInsnNode fi && (fi.getOpcode() == org.objectweb.asm.Opcodes.PUTFIELD || fi.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC) && fi.owner.equals(node.name)
                    && fi.name.equals(f.name) && fi.desc.equals(f.desc);
        }
        if (get == null || writes && set == null || get.helper().startsWith("=") || set != null && set.helper().startsWith("=")) return false;
        boolean wide = f.desc.equals("J") || f.desc.equals("D");
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name) || !fi.name.equals(f.name) || !fi.desc.equals(f.desc)) continue;
            int op = fi.getOpcode();
            org.objectweb.asm.tree.InsnList l = new org.objectweb.asm.tree.InsnList();
            if (op == org.objectweb.asm.Opcodes.GETFIELD) {
                l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, target));
                l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, get.helper(), get.helperName(),
                        get.helperDesc() != null ? get.helperDesc() : "(L" + target + ";)" + f.desc, false));
            } else if (op == org.objectweb.asm.Opcodes.PUTFIELD && m.name.equals("<init>")) {
                // the field initialiser of the shadow (javac's copy of "= 0.1F" in the mixin's constructor): Mixin merges a constructor's field writes
                // into the target's constructors and parses each as an initialiser ending in a PUTFIELD, so anything else there (a helper call, a POP)
                // makes it reject the whole mixin. The value is the default the target class had; 1.21.1 answers that through the read helper, so the
                // whole initialiser goes (this, the constant, the write); a write of a computed value keeps its effects and drops the value
                org.objectweb.asm.tree.AbstractInsnNode value = fi.getPrevious(), self = value == null ? null : value.getPrevious();
                if (constantPush(value) && self instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() == org.objectweb.asm.Opcodes.ALOAD && v.var == 0) {
                    m.instructions.remove(self);
                    m.instructions.remove(value);
                    m.instructions.remove(fi);
                    continue;
                }
                l.add(new org.objectweb.asm.tree.InsnNode(wide ? org.objectweb.asm.Opcodes.POP2 : org.objectweb.asm.Opcodes.POP));
                l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
            } else if (op == org.objectweb.asm.Opcodes.PUTFIELD) {
                if (wide) {
                    // (self, two-slot value): the value goes under the receiver, which is cast, and then back on top of it
                    l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DUP2_X1));
                    l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP2));
                    l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, target));
                    l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DUP_X2));
                    l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
                } else {
                    l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
                    l.add(new org.objectweb.asm.tree.TypeInsnNode(org.objectweb.asm.Opcodes.CHECKCAST, target));
                    l.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.SWAP));
                }
                l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, set.helper(), set.helperName(),
                        set.helperDesc() != null ? set.helperDesc() : "(L" + target + ";" + f.desc + ")V", false));
            } else if (op == org.objectweb.asm.Opcodes.GETSTATIC) {
                // a static field 1.21.1 no longer has (OreFeatures.NETHERRACK, a local of the data bootstrap now): the helper is its value
                if (retyped) l.add(new org.objectweb.asm.tree.FieldInsnNode(org.objectweb.asm.Opcodes.GETSTATIC, target, row.newName().equals("-") ? f.name : row.newName(), row.newDesc()));
                l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, get.helper(), get.helperName(),
                        get.helperDesc() != null ? get.helperDesc() : "()" + f.desc, false));
            } else if (op == org.objectweb.asm.Opcodes.PUTSTATIC) {
                l.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, set.helper(), set.helperName(),
                        set.helperDesc() != null ? set.helperDesc() : "(" + f.desc + ")V", false));
            } else continue;
            m.instructions.insertBefore(fi, l);
            m.instructions.remove(fi);
        }
        return true;
    }

    /**
     * A {@code @Shadow} field of a game class that mods get a stand-in for, where the stand-in extends that class (AbstractSkeleton.meleeGoal, a
     * {@code MeleeAttackGoal}): the target's own field holds the game's object, which is no stand-in. When the mixin only reads it, and only as what the
     * game's class is too ({@link #usesOnlyAs}), the shadow and its reads take the field's real type. Returns whether it did (nothing changed otherwise).
     * The same for a field whose type 1.21.1 widened to a class above the old one (RangedCrossbowAttackGoal.mob, a Monster and now a Mob;
     * ChorusFlowerBlock.plant, a ChorusPlantBlock and now a Block): no cast is put in, since the wider field may hold what the old type is not.
     */
    static boolean shadowOfReplacedClass(ClassNode node, FieldNode f, String target, Mc1201Hierarchy h) {
        if (!f.desc.startsWith("Lorg/kylebeep/legacyconnector/") && !f.desc.startsWith("Llegacyconnector/") && !f.desc.startsWith("Lnet/minecraft/")) return false;
        McMembers1201.Members own = McMembers1201.get(target);
        String prefix = f.name + ":", now = own == null ? null : own.fields().stream().filter(x -> x.startsWith(prefix)).findFirst().map(x -> x.substring(prefix.length())).orElse(null);
        if (now == null || !now.startsWith("L")) return false;
        String type = now.substring(1, now.length() - 1);
        if (!h.isSubclassOf(f.desc.substring(1, f.desc.length() - 1), type)) return false;
        List<org.objectweb.asm.tree.FieldInsnNode> reads = new ArrayList<>();
        List<org.objectweb.asm.tree.MethodInsnNode> calls = new ArrayList<>();
        for (MethodNode m : node.methods) {
            Set<org.objectweb.asm.tree.AbstractInsnNode> from = new HashSet<>();
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name) || !fi.name.equals(f.name) || !fi.desc.equals(f.desc)) continue;
                if (fi.getOpcode() != org.objectweb.asm.Opcodes.GETFIELD && fi.getOpcode() != org.objectweb.asm.Opcodes.GETSTATIC) return false;
                reads.add(fi);
                org.objectweb.asm.tree.AbstractInsnNode next = fi.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                // a cast or a check of its own right after the read asks the object, whatever the field's type is
                if (next != null && (next.getOpcode() == org.objectweb.asm.Opcodes.CHECKCAST || next.getOpcode() == org.objectweb.asm.Opcodes.INSTANCEOF)) continue;
                // a call without arguments of a method the wider class has too (plant.defaultBlockState()) is made on that class
                if (next instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKEVIRTUAL && mi.desc.startsWith("()")
                        && mi.owner.equals(f.desc.substring(1, f.desc.length() - 1)) && Boolean.TRUE.equals(hasMember(type, mi.name + mi.desc, true, h, new HashSet<>()))) {
                    calls.add(mi);
                    continue;
                }
                from.add(fi);
            }
            if (from.isEmpty()) continue;
            try {
                if (!usesOnlyAs(m, new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.SourceInterpreter()).analyze(node.name, m), from, type, h)) return false;
            } catch (org.objectweb.asm.tree.analysis.AnalyzerException | RuntimeException e) {
                return false;
            }
        }
        for (org.objectweb.asm.tree.FieldInsnNode fi : reads) fi.desc = now;
        for (org.objectweb.asm.tree.MethodInsnNode mi : calls) mi.owner = type;
        f.desc = now;
        f.signature = null;
        return true;
    }

    /**
     * The helper an {@code mc-fields.tsv} row gives the reads of a static field 1.21.1 no longer has (CreativeModeInventoryScreen.selectedTab, an index
     * until 1.19.3), as a call; null for any other row.
     */
    private static Mc1201Tables.Call helperOfStaticField(Mc1201Tables.Field row) {
        if (row == null || !"none".equals(row.newDesc()) || row.post().lastIndexOf('.') <= 0) return null;
        int dot = row.post().lastIndexOf('.');
        String cls = row.post().substring(0, dot);
        return new Mc1201Tables.Call(row.owner(), row.name(), row.desc(), cls.contains("/") ? cls : Mc1201Tables.HELPER_PACKAGE + cls, row.post().substring(dot + 1), "()" + row.desc());
    }

    /** An instruction that pushes a constant and nothing else (a field initialiser's value). */
    private static boolean constantPush(org.objectweb.asm.tree.AbstractInsnNode in) {
        if (in == null) return false;
        int op = in.getOpcode();
        return in instanceof org.objectweb.asm.tree.LdcInsnNode || op >= org.objectweb.asm.Opcodes.ACONST_NULL && op <= org.objectweb.asm.Opcodes.DCONST_1
                || op == org.objectweb.asm.Opcodes.BIPUSH || op == org.objectweb.asm.Opcodes.SIPUSH;
    }

    /**
     * A {@code @Shadow} method 1.21.1 no longer has, whose call has a helper in {@code mc-calls.tsv} (Entity.gameEvent(GameEvent) became gameEvent(Holder)): the
     * mixin's own calls go to that helper with the shadowed object as receiver, exactly as the same call does in any other class, and the shadow is removed.
     * Without this the whole mixin dropped, and with it everything else it did (an interface it makes the target implement). Returns the shadows replaced.
     */
    static int rerouteShadowedCalls(ClassNode node, List<String> targets, Mc1201Hierarchy h, Mc1201Tables t) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!ofTheGame(target) || McMembers1201.get(target) == null) return 0;
        List<MethodNode> gone = new ArrayList<>(), bridges = new ArrayList<>();
        for (MethodNode s : node.methods) {
            if (!plainShadow(s.invisibleAnnotations, s.visibleAnnotations)) continue;
            // a method only the layer puts back (E row) is merged by a mixin of its own, which a shadow cannot attach to (Mixin looks for it in the
            // class as it was): such a shadow still goes through the call row, whose helper asks the put-back
            boolean putBackOnly = McMembers1201.get(target) != null && !McMembers1201.get(target).methods().contains(s.name + s.desc)
                    && org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(target, s.name).contains(s.desc);
            if (!putBackOnly && !REKEYED_METHODS.contains(target + "." + s.name + s.desc) && !Boolean.FALSE.equals(hasMember(target, s.name + s.desc, true, h, new java.util.HashSet<>()))) continue;
            Mc1201Tables.Call call = null;
            List<String> owners = new ArrayList<>();
            owners.add(target);
            owners.addAll(h.supers(target));
            for (String o : owners) {
                call = t.calls.get(o + "." + s.name + s.desc);
                // (a row that spares super calls: a mixin's call of its shadow is a virtual call on the target; not for an old override's bridge chain,
                // several methods of one name, which removeUnusedMissingShadows takes out as a whole)
                if (call == null && node.methods.stream().filter(m -> m.name.equals(s.name)).count() == 1) call = t.calls.get(o + "." + s.name + s.desc + "@virtual");
                if (call != null) break;
            }
            if (call != null && call.helper().startsWith("=")) {
                if (shadowHandles(node, s).isEmpty() && rewriteShadowedCalls(node, s, target, call, h)) gone.add(s);
                continue;
            }
            if (call == null) continue;
            // a static method's helper takes its arguments alone (Minecraft.crash(report)), as at the same call in any other class
            boolean isStatic = (s.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0;
            String hdesc = call.helperDesc();
            if (hdesc == null) hdesc = isStatic ? s.desc : "(L" + call.owner() + ";" + s.desc.substring(1);
            for (MethodNode m : node.methods) {
                if (m == s) continue;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(s.name) && mi.desc.equals(s.desc)
                            && (isStatic ? mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESTATIC
                                    : mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKEVIRTUAL || mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL
                                    // a mixin into a game interface is an interface itself
                                    || mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKEINTERFACE)) {
                        m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, call.helper(), call.helperName(), hdesc, false));
                    }
                }
            }
            retargetShadowHandles(node, s, call, hdesc, bridges);
            gone.add(s);
        }
        node.methods.removeAll(gone);
        node.methods.addAll(bridges);
        return gone.size();
    }

    /**
     * The same for a shadow declared in a mixin super class of the jar ({@code SwetMixin extends SlimeMixin extends ... LivingEntityMixin}, which shadows
     * {@code getAttribute(Attribute)}): the call names the sub mixin, which declares nothing, and the super mixin's shadow goes on its own. The row of the
     * super mixin's target answers the call. Works whichever of the two classes is translated first; returns the calls replaced.
     */
    static int rerouteInheritedShadowCalls(ClassNode node, Mc1201Hierarchy h, Mc1201Tables t) {
        List<ClassNode> supers = new ArrayList<>();
        Set<String> seen = new HashSet<>(Set.of(node.name));
        for (ClassNode c = h.modClass(node.superName); c != null && isMixin(c) && seen.add(c.name); c = h.modClass(c.superName)) supers.add(c);
        if (supers.isEmpty()) return 0;
        int n = 0;
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKEVIRTUAL || !mi.owner.equals(node.name)
                    || declares(node, mi)) continue;
            Mc1201Tables.Call call = null;
            for (ClassNode c : supers) {
                // a method of the super mixin itself is no shadow: the call reaches it
                if (c.methods.stream().anyMatch(o -> o.name.equals(mi.name) && o.desc.equals(mi.desc) && !plainShadow(o.invisibleAnnotations, o.visibleAnnotations))) break;
                List<String> targets = targetsOf(c);
                if (targets.size() != 1 || !ofTheGame(targets.get(0)) || McMembers1201.get(targets.get(0)) == null) continue;
                if (!Boolean.FALSE.equals(hasMember(targets.get(0), mi.name + mi.desc, true, h, new HashSet<>()))) continue;
                List<String> owners = new ArrayList<>(List.of(targets.get(0)));
                owners.addAll(h.supers(targets.get(0)));
                for (String o : owners) if (call == null) call = t.calls.get(o + "." + mi.name + mi.desc);
                if (call != null) break;
            }
            if (call == null || call.helper().startsWith("=")) continue;
            m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, call.helper(), call.helperName(),
                    call.helperDesc() != null ? call.helperDesc() : "(L" + call.owner() + ";" + mi.desc.substring(1), false));
            n++;
        }
        return n;
    }

    private static boolean declares(ClassNode node, org.objectweb.asm.tree.MethodInsnNode call) {
        for (MethodNode m : node.methods) if (m.name.equals(call.name) && m.desc.equals(call.desc)) return true;
        return false;
    }

    /** The method references ({@code this::shadowed}) of the mixin that name its shadow method. */
    private static List<org.objectweb.asm.tree.InvokeDynamicInsnNode> shadowHandles(ClassNode node, MethodNode s) {
        List<org.objectweb.asm.tree.InvokeDynamicInsnNode> out = new ArrayList<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (!(in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode id)) continue;
            for (Object arg : id.bsmArgs) {
                if (arg instanceof org.objectweb.asm.Handle x && x.getOwner().equals(node.name) && x.getName().equals(s.name) && x.getDesc().equals(s.desc)) {
                    out.add(id);
                    break;
                }
            }
        }
        return out;
    }

    /**
     * A method reference on a rerouted shadow ({@code this::findDimensionEntryPoint}) is no call instruction. A static one names the helper itself; an
     * instance one captures the mixin's own type, which the helper's {@code Object} parameter would not match, so it names a private method of the mixin
     * (added to {@code bridges}) that hands on to the helper.
     */
    private static void retargetShadowHandles(ClassNode node, MethodNode s, Mc1201Tables.Call call, String helperDesc, List<MethodNode> bridges) {
        List<org.objectweb.asm.tree.InvokeDynamicInsnNode> uses = shadowHandles(node, s);
        if (uses.isEmpty()) return;
        org.objectweb.asm.Handle to;
        if ((s.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) {
            to = new org.objectweb.asm.Handle(org.objectweb.asm.Opcodes.H_INVOKESTATIC, call.helper(), call.helperName(), helperDesc, false);
        } else {
            MethodNode b = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_SYNTHETIC, "lcShadow$" + s.name, s.desc, null, null);
            b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
            int slot = 1;
            for (Type a : Type.getArgumentTypes(s.desc)) {
                b.instructions.add(new org.objectweb.asm.tree.VarInsnNode(a.getOpcode(org.objectweb.asm.Opcodes.ILOAD), slot));
                slot += a.getSize();
            }
            b.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, call.helper(), call.helperName(), helperDesc, false));
            b.instructions.add(new org.objectweb.asm.tree.InsnNode(Type.getReturnType(s.desc).getOpcode(org.objectweb.asm.Opcodes.IRETURN)));
            b.maxLocals = slot;
            b.maxStack = Math.max(slot, Type.getReturnType(s.desc).getSize());
            bridges.add(b);
            // (before Java 11 a class calls its own private method with invokespecial only)
            int tag = (node.version & 0xFFFF) < org.objectweb.asm.Opcodes.V11 ? org.objectweb.asm.Opcodes.H_INVOKESPECIAL : org.objectweb.asm.Opcodes.H_INVOKEVIRTUAL;
            to = new org.objectweb.asm.Handle(tag, node.name, b.name, b.desc, false);
        }
        for (org.objectweb.asm.tree.InvokeDynamicInsnNode id : uses) {
            for (int i = 0; i < id.bsmArgs.length; i++) {
                if (id.bsmArgs[i] instanceof org.objectweb.asm.Handle x && x.getOwner().equals(node.name) && x.getName().equals(s.name) && x.getDesc().equals(s.desc)) id.bsmArgs[i] = to;
            }
        }
    }

    /**
     * The same for a method that only changed its parameters and whose row rewrites the call in place ({@code =args}, {@code =pop}: ServerPlaceRecipe's
     * handleRecipeClicked takes the recipe's holder, clearGrid lost its flag): the mixin's calls get the new form and the shadow takes the new name and
     * descriptor. True when the shadow is to go because the mixin already declares the new one; nothing changes when 1.21.1 lacks the new form.
     */
    private static boolean rewriteShadowedCalls(ClassNode node, MethodNode s, String target, Mc1201Tables.Call row, Mc1201Hierarchy h) {
        String oldName = s.name, oldDesc = s.desc;
        List<MethodNode> users = new ArrayList<>();
        List<org.objectweb.asm.tree.MethodInsnNode> calls = new ArrayList<>();
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(oldName) && mi.desc.equals(oldDesc)) {
                    users.add(m);
                    calls.add(mi);
                }
            }
        }
        if (calls.isEmpty()) return false;
        // what the row makes of one call, tried on a throwaway method first
        MethodNode trial = new MethodNode(org.objectweb.asm.Opcodes.ACC_PUBLIC, "trial", "()V", null, null);
        var probe = new org.objectweb.asm.tree.MethodInsnNode(calls.get(0).getOpcode(), node.name, oldName, oldDesc, false);
        trial.instructions.add(probe);
        Mc1201Migration.rewriteInPlace(trial, probe, row);
        if (probe.name.equals(oldName) && probe.desc.equals(oldDesc) || !probe.owner.equals(node.name)
                || !Boolean.TRUE.equals(hasMember(target, probe.name + probe.desc, true, h, new java.util.HashSet<>()))) return false;
        for (int i = 0; i < calls.size(); i++) {
            MethodNode m = users.get(i);
            Mc1201Migration.rewriteInPlace(m, calls.get(i), row);
            m.maxStack += Type.getArgumentsAndReturnSizes(probe.desc) >> 2;
        }
        for (MethodNode o : node.methods) if (o != s && o.name.equals(probe.name) && o.desc.equals(probe.desc)) return true;
        s.name = probe.name;
        s.desc = probe.desc;
        s.signature = null;
        return false;
    }

    private static final String CAPABILITY_PROVIDER = "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityProvider";

    /**
     * A 1.20.1 mixin into Entity / BlockEntity / ItemStack / Level declares {@code extends CapabilityProvider<Target>}, the superclass those classes have in Forge, so
     * that its code compiles against them. In 1.21.1 none of them has it, and Mixin refuses a mixin whose superclass is not in the target's hierarchy (the whole mixin
     * is lost, with the interfaces it makes the target implement). A mixin class is never instantiated: its superclass becomes Object and its constructor calls
     * Object's. The mixin's own calls of the provider's members that answer a constant in the layer's {@code CapabilityProvider} (no capabilities are kept on
     * those objects: {@code serializeCaps()} is null, {@code deserializeCaps} does nothing, {@code areCapsCompatible} is true; IPN reads a stack's
     * {@code serializeCaps()}) get that answer in place: after the detach the mixin has no such member. Returns 1 when it changed the class.
     */
    static int detachCapabilityProviderSuper(ClassNode node) {
        if (!CAPABILITY_PROVIDER.equals(node.superName) || (node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0) return 0;
        node.superName = "java/lang/Object";
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL && mi.owner.equals(CAPABILITY_PROVIDER) && mi.name.equals("<init>")) {
                    Type[] args = Type.getArgumentTypes(mi.desc);
                    org.objectweb.asm.tree.InsnList pops = new org.objectweb.asm.tree.InsnList();
                    for (int i = args.length - 1; i >= 0; i--) pops.add(new org.objectweb.asm.tree.InsnNode(args[i].getSize() == 2 ? org.objectweb.asm.Opcodes.POP2 : org.objectweb.asm.Opcodes.POP));
                    m.instructions.insertBefore(mi, pops);
                    m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
                }
            }
        }
        Set<String> own = new HashSet<>();
        for (MethodNode m : node.methods) own.add(m.name + m.desc);
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESTATIC
                        || !(mi.owner.equals(node.name) || mi.owner.equals(CAPABILITY_PROVIDER)) || own.contains(mi.name + mi.desc)) continue;
                Integer answer = CAPABILITY_PROVIDER_CONSTANTS.get(mi.name + mi.desc);
                if (answer == null) continue;
                org.objectweb.asm.tree.InsnList with = new org.objectweb.asm.tree.InsnList();
                for (int i = Type.getArgumentTypes(mi.desc).length; i >= 0; i--) with.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP)); // arguments, then the receiver
                if (answer != org.objectweb.asm.Opcodes.NOP) with.add(new org.objectweb.asm.tree.InsnNode(answer));
                m.instructions.insertBefore(mi, with);
                m.instructions.remove(mi);
            }
        }
        return 1;
    }

    /** Members of the layer's CapabilityProvider whose answer is a constant: name+descriptor to the instruction that pushes it (NOP: void). */
    static final Map<String, Integer> CAPABILITY_PROVIDER_CONSTANTS = Map.of(
            "serializeCaps()Lnet/minecraft/nbt/CompoundTag;", org.objectweb.asm.Opcodes.ACONST_NULL,
            "deserializeCaps(Lnet/minecraft/nbt/CompoundTag;)V", org.objectweb.asm.Opcodes.NOP,
            "areCapsCompatible(L" + CAPABILITY_PROVIDER + ";)Z", org.objectweb.asm.Opcodes.ICONST_1,
            "areCapsCompatible(Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityDispatcher;)Z", org.objectweb.asm.Opcodes.ICONST_1);

    /**
     * Sorts the methods that use a gone {@code @Shadow} member: injector handlers nobody else calls are dropped; a plain or {@code @Unique} helper that only such
     * handlers call goes with them (the feature is skipped, nothing throws); any other plain method (an implemented interface method) answers a default.
     * False when a user is something else (the shadow then stays and the mixin is dropped as before).
     */
    private static boolean classifyUsers(Set<MethodNode> u, java.util.Map<String, Set<MethodNode>> users, Set<MethodNode> handlers, Set<MethodNode> stubbed) {
        for (MethodNode m : u) if (!isLoneHandler(m, users) && !isPlainMethod(m)) return false;
        for (MethodNode m : u) {
            if (isLoneHandler(m, users)) { handlers.add(m); continue; }
            Set<MethodNode> callers = users.getOrDefault(m.name + m.desc, Set.of());
            if (!callers.isEmpty() && (m.access & org.objectweb.asm.Opcodes.ACC_PUBLIC) == 0 && callers.stream().allMatch(c -> isLoneHandler(c, users))) {
                handlers.add(m);
                handlers.addAll(callers);
            } else stubbed.add(m);
        }
        return true;
    }

    /**
     * A missing {@code @Shadow} field that only the mixin's constructors write (a field initializer, {@code tooltipFont = null}), never read: it becomes a
     * field of the mixin's own, which nothing reads. The writes stay as they are: Mixin reads the constructor's initializers and refuses the whole mixin
     * when it finds a POP among them ("Could not parse initialiser"). False when anything else touches it.
     */
    static boolean keepConstructorOnlyShadow(FieldNode f, Set<MethodNode> users, String owner) {
        if (users.isEmpty()) return false;
        for (MethodNode m : users) if (!m.name.equals("<init>")) return false;
        for (MethodNode m : users) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(owner) && fi.name.equals(f.name) && fi.desc.equals(f.desc)
                    && fi.getOpcode() != org.objectweb.asm.Opcodes.PUTFIELD) return false;
        }
        for (List<AnnotationNode> l : Arrays.asList(f.visibleAnnotations, f.invisibleAnnotations)) {
            if (l != null) l.removeIf(a -> a.desc.equals(SHADOW) || a.desc.startsWith("Lorg/spongepowered/asm/mixin/") || a.desc.startsWith("Lcom/llamalad7/"));
        }
        if (f.visibleAnnotations == null) f.visibleAnnotations = new ArrayList<>();
        f.visibleAnnotations.add(new AnnotationNode("Lorg/spongepowered/asm/mixin/Unique;"));
        f.access = f.access & ~(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PROTECTED | org.objectweb.asm.Opcodes.ACC_FINAL)
                | org.objectweb.asm.Opcodes.ACC_PRIVATE;
        return true;
    }

    /**
     * A split copy ({@code $Moved}) of a mixin that extends a class only to look like its old target (a tooltip mixin of {@code Screen} that extends
     * {@code AbstractContainerEventHandler}) moves to a new target that class is not a parent of. When nothing the copy keeps uses a member it does not declare
     * itself (the parent contributes nothing but its constructor), the copy extends {@code Object} instead. A constructor that only hands its arguments to
     * the parent's (a mixin's constructor never runs) then calls {@code Object()}. False when it uses an inherited member or a constructor does more.
     */
    /** The layer's stand-in for 1.19.2's {@code GuiComponent}. */
    static final String GUI_COMPONENT = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyGuiComponent";
    private static final String GUI_1192 = "org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192";

    /** The instance methods of {@link #GUI_COMPONENT}, each the static {@code Gui1192} helper of the same name that takes the component first. */
    private static final Set<String> GUI_COMPONENT_INSTANCE = Set.of(
            "hLine(Lcom/mojang/blaze3d/vertex/PoseStack;IIII)V", "vLine(Lcom/mojang/blaze3d/vertex/PoseStack;IIII)V",
            "fillGradient(Lcom/mojang/blaze3d/vertex/PoseStack;IIIIII)V", "blit(Lcom/mojang/blaze3d/vertex/PoseStack;IIIIII)V",
            "blitOutlineBlack(IILjava/util/function/BiConsumer;)V", "getBlitOffset()I", "setBlitOffset(I)V");

    /**
     * Re-parents a mixin that extends {@code GuiComponent} onto Object: inherited instance helpers become {@code Gui1192} calls taking the mixin (the
     * target object at run time, so the blit offset is kept per target), inherited static ones calls of the stand-in, the {@code blitOffset} field its
     * getter and setter, the super constructor Object's. False (and nothing changed) when the mixin uses anything else of its parent.
     */
    static boolean reparentGuiComponentMixin(ClassNode node) {
        if (!GUI_COMPONENT.equals(node.superName)) return false;
        Set<String> own = new HashSet<>();
        for (FieldNode f : node.fields) own.add(f.name + ":" + f.desc);
        for (MethodNode m : node.methods) own.add(m.name + m.desc);
        List<org.objectweb.asm.tree.AbstractInsnNode> uses = new ArrayList<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && (mi.owner.equals(node.name) || mi.owner.equals(GUI_COMPONENT))) {
                if (mi.owner.equals(node.name) && own.contains(mi.name + mi.desc)) continue;
                if (mi.name.equals("<init>")) {
                    if (!mi.owner.equals(GUI_COMPONENT) || !mi.desc.equals("()V") || !m.name.equals("<init>")) return false;
                } else if (mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC && !GUI_COMPONENT_INSTANCE.contains(mi.name + mi.desc)) {
                    return false;
                }
                uses.add(mi);
            } else if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && (fi.owner.equals(node.name) || fi.owner.equals(GUI_COMPONENT))) {
                if (fi.owner.equals(node.name) && own.contains(fi.name + ":" + fi.desc)) continue;
                boolean isStatic = fi.getOpcode() == org.objectweb.asm.Opcodes.GETSTATIC || fi.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC;
                if (!isStatic && !(fi.name.equals("blitOffset") && fi.desc.equals("I"))) return false;
                uses.add(fi);
            }
        }
        for (org.objectweb.asm.tree.AbstractInsnNode in : uses) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi) {
                if (mi.name.equals("<init>")) {
                    mi.owner = "java/lang/Object";
                } else if (mi.getOpcode() == org.objectweb.asm.Opcodes.INVOKESTATIC) {
                    mi.owner = GUI_COMPONENT;
                    mi.itf = false;
                } else {
                    mi.setOpcode(org.objectweb.asm.Opcodes.INVOKESTATIC);
                    mi.owner = GUI_1192;
                    mi.desc = "(Ljava/lang/Object;" + mi.desc.substring(1);
                    mi.itf = false;
                }
            } else {
                org.objectweb.asm.tree.FieldInsnNode fi = (org.objectweb.asm.tree.FieldInsnNode) in;
                if (fi.getOpcode() == org.objectweb.asm.Opcodes.GETSTATIC || fi.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC) {
                    fi.owner = GUI_COMPONENT;
                } else {
                    boolean get = fi.getOpcode() == org.objectweb.asm.Opcodes.GETFIELD;
                    MethodNode holder = null;
                    for (MethodNode m : node.methods) if (m.instructions.contains(fi)) holder = m;
                    holder.instructions.set(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, GUI_1192,
                            get ? "getBlitOffset" : "setBlitOffset", get ? "(Ljava/lang/Object;)I" : "(Ljava/lang/Object;I)V", false));
                }
            }
        }
        node.superName = "java/lang/Object";
        return true;
    }

    static boolean reparentSplitCopy(ClassNode node) {
        String parent = node.superName;
        if (parent == null || parent.equals("java/lang/Object")) return false;
        java.util.Set<String> own = new java.util.HashSet<>();
        for (FieldNode f : node.fields) own.add(f.name + ":" + f.desc);
        for (MethodNode m : node.methods) own.add(m.name + m.desc);
        java.util.Map<org.objectweb.asm.tree.MethodInsnNode, MethodNode> superInits = new java.util.LinkedHashMap<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && (mi.owner.equals(node.name) || mi.owner.equals(parent))) {
                if (mi.name.equals("<init>") && mi.owner.equals(parent)) {
                    if (!m.name.equals("<init>") || !mi.desc.equals("()V") && !onlyForwardsToSuper(m, mi)) return false;
                    superInits.put(mi, m);
                } else if (!mi.owner.equals(node.name) || !own.contains(mi.name + mi.desc)) return false;
            } else if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && (fi.owner.equals(node.name) || fi.owner.equals(parent))) {
                if (!fi.owner.equals(node.name) || !own.contains(fi.name + ":" + fi.desc)) return false;
            }
        }
        for (var e : superInits.entrySet()) {
            org.objectweb.asm.tree.MethodInsnNode mi = e.getKey();
            if (!mi.desc.equals("()V")) {
                // drop the argument loads (onlyForwardsToSuper: they follow this directly): the call takes only this
                for (org.objectweb.asm.tree.AbstractInsnNode in = mi.getPrevious(); in != null; ) {
                    org.objectweb.asm.tree.AbstractInsnNode prev = in.getPrevious();
                    if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.var == 0) break;
                    if (in.getOpcode() >= 0) e.getValue().instructions.remove(in);
                    in = prev;
                }
                mi.desc = "()V";
            }
            mi.owner = "java/lang/Object";
        }
        node.superName = "java/lang/Object";
        return true;
    }

    /** A constructor that starts with {@code this}, its own arguments in order and the parent's constructor (labels and line numbers aside); its field initialisers may follow. */
    private static boolean onlyForwardsToSuper(MethodNode m, org.objectweb.asm.tree.MethodInsnNode superInit) {
        List<org.objectweb.asm.tree.AbstractInsnNode> code = new ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) if (in.getOpcode() >= 0) code.add(in);
        org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(superInit.desc);
        if (code.indexOf(superInit) != args.length + 1) return false;
        if (!(code.get(0) instanceof org.objectweb.asm.tree.VarInsnNode self) || self.var != 0 || self.getOpcode() != org.objectweb.asm.Opcodes.ALOAD) return false;
        int slot = 1;
        for (int i = 0; i < args.length; i++) {
            if (!(code.get(i + 1) instanceof org.objectweb.asm.tree.VarInsnNode v) || v.var != slot || v.getOpcode() != args[i].getOpcode(org.objectweb.asm.Opcodes.ILOAD)) return false;
            slot += args[i].getSize();
        }
        return true;
    }

    /** The logger types a shadow can have, each with the factory call that makes one by name. */
    private static final Map<String, String> LOGGER_FACTORIES = Map.of(
            "Lorg/apache/logging/log4j/Logger;", "org/apache/logging/log4j/LogManager",
            "Lorg/slf4j/Logger;", "org/slf4j/LoggerFactory",
            "Ljava/util/logging/Logger;", "java/util/logging/Logger");

    /**
     * A shadow of the target's logger, which 1.21.1 dropped from the class ({@code Level.LOGGER}) or keeps with another library's type (log4j's became slf4j's):
     * a logger carries nothing but its name, so each read becomes the factory's logger of the target's name, and the code around it stays as the mod wrote it.
     * False (nothing changed) when it is another field or the mixin also writes it.
     */
    private static boolean ownLogger(ClassNode node, FieldNode f, String target) {
        String factory = LOGGER_FACTORIES.get(f.desc);
        if (factory == null) return false;
        Map<org.objectweb.asm.tree.FieldInsnNode, MethodNode> reads = new java.util.LinkedHashMap<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name) || !fi.name.equals(f.name) || !fi.desc.equals(f.desc)) continue;
            if (fi.getOpcode() != org.objectweb.asm.Opcodes.GETSTATIC && fi.getOpcode() != org.objectweb.asm.Opcodes.GETFIELD) return false;
            reads.put(fi, m);
        }
        reads.forEach((fi, m) -> {
            if (fi.getOpcode() == org.objectweb.asm.Opcodes.GETFIELD) m.instructions.insertBefore(fi, new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.POP));
            m.instructions.insertBefore(fi, new org.objectweb.asm.tree.LdcInsnNode(target.replace('/', '.')));
            m.instructions.set(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, factory, "getLogger", "(Ljava/lang/String;)" + f.desc, false));
        });
        return true;
    }

    /** Reads of a gone shadow field that has a helper ({@link #REMOVED_INSTANCE_FIELDS}) call it; false (nothing changed) when the field is also written. */
    private static boolean redirectFieldReads(ClassNode node, FieldNode f, String helper) {
        List<org.objectweb.asm.tree.FieldInsnNode> reads = new ArrayList<>();
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(node.name) && fi.name.equals(f.name) && fi.desc.equals(f.desc)) {
                if (fi.getOpcode() != org.objectweb.asm.Opcodes.GETFIELD) return false;
                reads.add(fi);
            }
        }
        for (MethodNode m : node.methods) for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && reads.contains(fi))
                m.instructions.set(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat", helper, "(Ljava/lang/Object;)" + f.desc, false));
        }
        return true;
    }

    /** A method with no Mixin annotation at all, no abstract/native/constructor: ordinary code of the mixin (an implemented interface method, a helper). */
    private static boolean isPlainMethod(MethodNode m) {
        if ((m.access & (org.objectweb.asm.Opcodes.ACC_ABSTRACT | org.objectweb.asm.Opcodes.ACC_NATIVE)) != 0 || m.name.startsWith("<")) return false;
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (ours(a.desc) && !a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;")) return false;
        }
        return true;
    }

    private static void stubToDefault(MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        Type r = Type.getReturnType(m.desc);
        int op;
        switch (r.getSort()) {
            case Type.VOID -> op = -1;
            case Type.LONG -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.LCONST_0)); op = org.objectweb.asm.Opcodes.LRETURN; }
            case Type.FLOAT -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.FCONST_0)); op = org.objectweb.asm.Opcodes.FRETURN; }
            case Type.DOUBLE -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.DCONST_0)); op = org.objectweb.asm.Opcodes.DRETURN; }
            case Type.OBJECT, Type.ARRAY -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ACONST_NULL)); op = org.objectweb.asm.Opcodes.ARETURN; }
            default -> { m.instructions.add(new org.objectweb.asm.tree.InsnNode(org.objectweb.asm.Opcodes.ICONST_0)); op = org.objectweb.asm.Opcodes.IRETURN; }
        }
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(op < 0 ? org.objectweb.asm.Opcodes.RETURN : op));
        m.maxStack = 2;
    }

    /** An injector handler that no other code of the mixin refers to, so it can be removed on its own. */
    private static boolean isLoneHandler(MethodNode m, java.util.Map<String, Set<MethodNode>> users) {
        if (!users.getOrDefault(m.name + m.desc, Set.of()).isEmpty()) return false;
        List<AnnotationNode> all = new java.util.ArrayList<>();
        if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
        if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
        return all.stream().anyMatch(a -> InjectionRepair.isInjector(a.desc));
    }

    static boolean plainShadow(List<AnnotationNode> invisible, List<AnnotationNode> visible) {
        return (hasShadow(invisible) || hasShadow(visible)) && !shadowHasPrefix(invisible) && !shadowHasPrefix(visible);
    }

    /**
     * A {@code @Shadow} field that 1.21.1 moved from the mixin's target into a superclass (ClientPacketListener.minecraft went to ClientCommonPacketListenerImpl):
     * Mixin only finds shadow fields declared in the target class itself ("@Shadow field x was not located in the target class"). The shadow field is removed and
     * the mixin's own field accesses name the declaring superclass instead; after the merge the code runs in the target, a subclass, so the access is the same.
     * Returns the number of fields retargeted.
     */
    static int retargetInheritedShadowFields(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!ofTheGame(target) || McMembers1201.get(target) == null) return 0;
        McMembers1201.Members own = McMembers1201.get(target);
        java.util.Map<String, String> owners = new java.util.HashMap<>(); // field name + ":" + desc -> declaring superclass
        for (FieldNode f : node.fields) {
            if (!hasShadow(f.invisibleAnnotations) && !hasShadow(f.visibleAnnotations)) continue;
            if (shadowHasPrefix(f.invisibleAnnotations) || shadowHasPrefix(f.visibleAnnotations)) continue;
            String key = f.name + ":" + f.desc;
            if (own.fields().contains(key)) continue;
            String declaring = null;
            for (String s : h.supers(target)) {
                declaring = declaringClass(s, key, h, new java.util.HashSet<>());
                if (declaring != null) break;
            }
            if (declaring != null && ofTheGame(declaring)) owners.put(key, declaring);
        }
        if (owners.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.FieldInsnNode fi) || !fi.owner.equals(node.name)) continue;
                String declaring = owners.get(fi.name + ":" + fi.desc);
                if (declaring != null) fi.owner = declaring;
            }
        }
        node.fields.removeIf(f -> owners.containsKey(f.name + ":" + f.desc) && (hasShadow(f.invisibleAnnotations) || hasShadow(f.visibleAnnotations)));
        return owners.size();
    }

    /**
     * A mixin's {@code @Shadow} of a Minecraft map field whose key type 1.21.1 changed reads through a view keyed the 1.20.1 way that writes through. Found
     * by comparing the shadow's own generic signature (the 1.20.1 key type) with the 1.21.1 field's ({@code mc-map-keys.tsv.gz}, tools/dev/gen_mc_map_keys.py),
     * on the target or the superclass that declares it; the view is chosen by the pair of key types ({@link #KEY_VIEWS}), so every field with that change is
     * covered (LivingEntity.activeEffects: MobEffect to Holder; ModelBakery.topLevelModels: ResourceLocation to the ModelResourceLocation record, where a
     * mixin's put left a key of the wrong class and baking failed). A change without a converter is noted as a loss.
     */
    static final java.util.Map<String, String> KEY_VIEWS = java.util.Map.of(
            "Lnet/minecraft/world/effect/MobEffect; Lnet/minecraft/core/Holder<Lnet/minecraft/world/effect/MobEffect;>;",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/EffectMapView1201",
            "Lnet/minecraft/resources/ResourceLocation; Lnet/minecraft/client/resources/model/ModelResourceLocation;",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/ModelMapView1201",
            // a 1.20.1 ModelResourceLocation is the layer's legacy subclass of ResourceLocation in translated code
            "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyModelResourceLocation; Lnet/minecraft/client/resources/model/ModelResourceLocation;",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/ModelMapView1201",
            // the player renderers by the skin model's name
            "Ljava/lang/String; Lnet/minecraft/client/resources/PlayerSkin$Model;",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/SkinMapView1201");

    private static volatile java.util.Map<String, String> mapKeys;

    /** owner.field to the 1.21.1 key type signature of every Map field of Minecraft and NeoForge. */
    static java.util.Map<String, String> mapKeys() {
        java.util.Map<String, String> m = mapKeys;
        if (m != null) return m;
        java.util.Map<String, String> map = new java.util.HashMap<>();
        try (java.io.InputStream raw = ForwardStage.D_1201.open("mc-map-keys.tsv.gz")) {
            if (raw != null) {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(raw), java.nio.charset.StandardCharsets.UTF_8));
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    String[] t = l.split("\t");
                    if (t.length == 3) map.put(t[0] + "." + t[1], t[2]);
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Corrupt mc-map-keys.tsv.gz", e);
        }
        return mapKeys = java.util.Map.copyOf(map);
    }

    /** The first type argument of a generic signature ({@code Ljava/util/Map<TK;TV;>;}), or null. */
    static String firstTypeArgument(String sig) {
        if (sig == null) return null;
        int lt = sig.indexOf('<');
        if (lt < 0) return null;
        int depth = 0;
        for (int k = lt + 1; k < sig.length(); k++) {
            char c = sig.charAt(k);
            if (c == '<') depth++;
            else if (c == '>') {
                if (depth == 0) return null;
                depth--;
            } else if (c == ';' && depth == 0) return sig.substring(lt + 1, k + 1);
        }
        return null;
    }

    static void wrapShadowMapViews(ClassNode node, List<String> targets, Mc1201Hierarchy h, List<String> notes) {
        if (targets.size() != 1) return;
        String target = targets.get(0);
        if (!ofTheGame(target) && !target.startsWith("net/neoforged/")) return;
        java.util.Map<String, String> index = mapKeys();
        List<String> owners = new ArrayList<>();
        owners.add(target);
        owners.addAll(h.supers(target));
        for (FieldNode f : node.fields) {
            if (!f.desc.equals("Ljava/util/Map;") || !(hasShadow(f.invisibleAnnotations) || hasShadow(f.visibleAnnotations))) continue;
            String oldKey = firstTypeArgument(f.signature);
            if (oldKey == null || oldKey.charAt(0) != 'L') continue;   // no signature, or a type variable: nothing to compare
            String newKey = null;
            for (String o : owners) {
                newKey = index.get(o + "." + f.name);
                if (newKey != null) break;
            }
            if (newKey == null || newKey.equals(oldKey)) continue;
            String view = KEY_VIEWS.get(oldKey + " " + newKey);
            if (view == null) {
                if (notes != null) notes.add("Mixin " + node.name + ": @Shadow " + f.name + " is keyed by " + oldKey + " but 1.21.1 keys it by " + newKey
                        + "; no key converter, reads see the 1.21.1 keys (loss)");
                continue;
            }
            for (MethodNode m : node.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.getOpcode() == org.objectweb.asm.Opcodes.GETFIELD && fi.owner.equals(node.name)
                            && fi.name.equals(f.name) && fi.desc.equals("Ljava/util/Map;")) {
                        m.instructions.insert(fi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, view, "of", "(Ljava/util/Map;)Ljava/util/Map;", false));
                    }
                }
            }
        }
    }

    /**
     * An abstract {@code @Shadow} method the 1.21.1 target no longer declares itself but inherits from a Minecraft superclass (AbstractMinecart.getHurtTime moved
     * to VehicleEntity): Mixin does not find it in the target class and refuses the whole mixin. The shadow is removed and the mixin's calls go to the declaring class.
     * The same for a bridge javac made for a covariant {@code @Shadow} (it copies the annotation): 1.19.2 {@code ServerLevel getLevel()} came with a bridge
     * {@code Level getLevel()} that ServerPlayer itself declared then; in 1.21.1 ServerPlayer declares only {@code serverLevel()} and inherits
     * {@code Entity.level()}, which already answers with the server level.
     */
    static int retargetInheritedShadowMethods(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        if (targets.size() != 1) return 0;
        String target = targets.get(0);
        if (!ofTheGame(target) || McMembers1201.get(target) == null) return 0;
        McMembers1201.Members own = McMembers1201.get(target);
        java.util.Map<String, String> owners = new java.util.HashMap<>(); // name+desc -> declaring superclass
        for (MethodNode m : node.methods) {
            if (!abstractOrBridge(m)) continue;
            if (!hasShadow(m.invisibleAnnotations) && !hasShadow(m.visibleAnnotations)) continue;
            if (shadowHasPrefix(m.invisibleAnnotations) || shadowHasPrefix(m.visibleAnnotations)) continue;
            String key = m.name + m.desc;
            if (own.methods().contains(key)) continue;
            String declaring = null;
            for (String s : h.supers(target)) {
                declaring = declaringClass(s, key, h, new java.util.HashSet<>(), true);
                if (declaring != null) break;
            }
            if (declaring != null && ofTheGame(declaring)) owners.put(key, declaring);
        }
        if (owners.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof org.objectweb.asm.tree.MethodInsnNode mi) || !mi.owner.equals(node.name)) continue;
                String declaring = owners.get(mi.name + mi.desc);
                if (declaring != null) mi.owner = declaring;
            }
        }
        node.methods.removeIf(m -> abstractOrBridge(m) && owners.containsKey(m.name + m.desc)
                && (hasShadow(m.invisibleAnnotations) || hasShadow(m.visibleAnnotations)));
        return owners.size();
    }

    private static boolean abstractOrBridge(MethodNode m) {
        int bridge = org.objectweb.asm.Opcodes.ACC_BRIDGE | org.objectweb.asm.Opcodes.ACC_SYNTHETIC;
        return (m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0 || (m.access & bridge) == bridge;
    }

    /** The game class that declares a member ({@code name:desc} or {@code name(desc}) for {@code owner}: itself or a super type; null when unknown. */
    static String declaringClass(String owner, String key, Mc1201Hierarchy h, boolean method) {
        return declaringClass(owner, key, h, new java.util.HashSet<>(), method);
    }

    private static String declaringClass(String owner, String fieldKey, Mc1201Hierarchy h, java.util.Set<String> seen) {
        return declaringClass(owner, fieldKey, h, seen, false);
    }

    private static String declaringClass(String owner, String fieldKey, Mc1201Hierarchy h, java.util.Set<String> seen, boolean method) {
        if (owner.startsWith("java/") || !seen.add(owner)) return null;
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) return null;
        if ((method ? mm.methods() : mm.fields()).contains(fieldKey)) return owner;
        // a method the layer puts back on a class (mixin-targets.tsv E row, LivingEntity.getMobType) is declared there for a subclass's shadow too
        if (method && org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(owner, fieldKey.substring(0, fieldKey.indexOf('(')))
                .contains(fieldKey.substring(fieldKey.indexOf('(')))) return owner;
        for (String s : h.supers(owner)) {
            String r = declaringClass(s, fieldKey, h, seen, method);
            if (r != null) return r;
        }
        return null;
    }

    private static boolean hasShadow(List<AnnotationNode> list) {
        return find(list, SHADOW) != null;
    }

    private static boolean shadowHasPrefix(List<AnnotationNode> list) {
        AnnotationNode a = find(list, SHADOW);
        return a != null && a.values != null && a.values.contains("prefix");
    }

    /** True/false for a method of a JDK class or interface ({@code name(desc)ret}), null when the class cannot be loaded. */
    private static Boolean jdkHasMethod(String owner, String key) {
        try {
            Class<?> k = Class.forName(owner.replace('/', '.'), false, ClassLoader.getPlatformClassLoader());
            for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                if ((m.getName() + Type.getMethodDescriptor(m)).equals(key)) return true;
            }
            return false;
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /**
     * Whether a library class the index does not hold (netty, Guava, ...) or one above it declares the method, by reflection without initializing it;
     * null when the loader cannot see the class (then nothing is claimed).
     */
    static Boolean libraryHasMethod(String owner, String key) {
        int paren = key.indexOf('(');
        if (paren <= 0) return null;
        List<String> descs = libraryMethodsNamed(owner, key.substring(0, paren));
        return descs == null ? null : descs.contains(key.substring(paren));
    }

    /**
     * The descriptors of the methods called {@code name} on a library class the index does not hold or on any class above it, by reflection without
     * initializing anything; null when the loader cannot see the class.
     */
    static List<String> libraryMethodsNamed(String owner, String name) {
        Class<?> k = null;
        for (ClassLoader loader : new ClassLoader[] {Mixin1201.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
            if (loader == null) continue;
            try {
                k = Class.forName(owner.replace('/', '.'), false, loader);
                break;
            } catch (ClassNotFoundException | LinkageError e) {
                // try the next loader
            }
        }
        if (k == null) return null;
        try {
            List<String> out = new java.util.ArrayList<>();
            java.util.ArrayDeque<Class<?>> todo = new java.util.ArrayDeque<>(java.util.List.of(k));
            java.util.Set<Class<?>> seen = new java.util.HashSet<>();
            while (!todo.isEmpty()) {
                Class<?> c = todo.pop();
                if (!seen.add(c)) continue;
                for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                    String d = Type.getMethodDescriptor(m);
                    if (m.getName().equals(name) && !out.contains(d)) out.add(d);
                }
                if (c.getSuperclass() != null) todo.push(c.getSuperclass());
                for (Class<?> i : c.getInterfaces()) todo.push(i);
            }
            return out;
        } catch (LinkageError | SecurityException e) {
            return null;
        }
    }

    /** {@link #hasMember(String, String, boolean, Mc1201Hierarchy, java.util.Set)} from {@code owner} up: true/false when known, null when unknown. */
    static Boolean targetChainHas(String owner, String key, boolean method, Mc1201Hierarchy h) {
        return hasMember(owner, key, method, h, new java.util.HashSet<>());
    }

    /** True/false when the class chain is known, null when it leaves into classes the index does not know (then nothing is claimed). */
    /** Fields 1.21.1 dropped that a mixin of the layer adds to the class again under their old name. */
    static final java.util.Set<String> PUT_BACK_FIELDS = java.util.Set.of("net/minecraft/world/effect/MobEffectInstance.factorData:Ljava/util/Optional;",
            "net/minecraft/client/gui/Gui.chatListeners:Ljava/util/Map;");

    private static Boolean hasMember(String owner, String key, boolean method, Mc1201Hierarchy h, java.util.Set<String> seen) {
        // Record declares nothing else: without it every member a record lacks (MapDecoration.getType) was "unknown" and the shadow stayed
        if (owner.equals("java/lang/Object") || owner.equals("java/lang/Record")) return method && java.util.Set.of("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;").contains(key);
        if (!seen.add(owner)) return false;
        if (!method && owner.startsWith("java/")) return false; // a shadowed field is never one of the JDK's (an interface above the target, BiFunction, made the answer unknown)
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) {
            // a JDK interface above the target (MobEffectInstance implements Comparable): its methods are known by reflection, so the answer stays definite
            if (method && owner.startsWith("java/")) return jdkHasMethod(owner, key);
            // a library class above the target (FriendlyByteBuf extends netty's ByteBuf): known by reflection when the loader sees the library
            if (method) return libraryHasMethod(owner, key);
            return null;
        }
        if ((method ? mm.methods() : mm.fields()).contains(key)) return true;
        if (!method && PUT_BACK_FIELDS.contains(owner + "." + key)) return true;
        // a method the layer puts back on the class (mixin-targets.tsv E row) is there when legacy mixins apply, so a shadow of it holds
        if (method && key.indexOf('(') > 0
                && org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(owner, key.substring(0, key.indexOf('('))).contains(key.substring(key.indexOf('('))))
            return true;
        Boolean result = false;
        for (String s : h.supers(owner)) {
            Boolean r = hasMember(s, key, method, h, seen);
            if (r == null) result = null;
            else if (r) return true;
        }
        return result;
    }

    /** True when the class (or one above it) declares a field of this name, whatever its type; null when the chain leaves the index. */
    private static Boolean hasFieldNamed(String owner, String name, Mc1201Hierarchy h, java.util.Set<String> seen) {
        if (owner.startsWith("java/") || !seen.add(owner)) return false;
        McMembers1201.Members mm = McMembers1201.get(owner);
        if (mm == null) return null;
        for (String f : mm.fields()) if (f.startsWith(name + ":")) return true;
        Boolean result = false;
        for (String s : h.supers(owner)) {
            Boolean r = hasFieldNamed(s, name, h, seen);
            if (r == null) result = null;
            else if (r) return true;
        }
        return result;
    }

    private static final String BUILDER ="Lnet/minecraft/network/syncher/SynchedEntityData$Builder;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    /**
     * An {@code @Inject} into {@code Entity.defineSynchedData()} (the place a mod defines its own entity data): the method takes the data builder in 1.21.1, so the
     * target gets the new descriptor and the handler {@code (CallbackInfo)} becomes {@code (Builder, CallbackInfo)}; its locals move up by one and the builder is
     * remembered for {@code SynchedEntityData.define}, which the call table redirects to it. Without this the injection silently matches nothing, the entity data
     * the mod's static {@code defineId} reserved is never defined, and every entity of that class fails in its constructor.
     */
    static void defineSynchedDataHandler(MethodNode m) {
        if (!m.desc.equals("(" + CALLBACK + ")V")) return;
        AnnotationNode inject = null;
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list != null) for (AnnotationNode a : list) if (a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) inject = a;
        }
        if (inject == null || inject.values == null) return;
        boolean changed = false;
        for (int i = 0; i + 1 < inject.values.size(); i += 2) {
            if (!"method".equals(inject.values.get(i)) || !(inject.values.get(i + 1) instanceof List<?> l)) continue;
            @SuppressWarnings("unchecked") List<Object> list = (List<Object>) l;
            for (int k = 0; k < list.size(); k++) {
                if (list.get(k) instanceof String s && s.matches("(L[^;]+;)?defineSynchedData(\\(\\)V)?")) {
                    // an owner-qualified selector keeps its owner
                    int semi = s.indexOf(';');
                    list.set(k, (semi >= 0 ? s.substring(0, semi + 1) : "") + "defineSynchedData(" + BUILDER + ")V");
                    changed = true;
                }
            }
        }
        if (!changed) return;
        int slot = (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.var >= slot) v.var++;
            else if (in instanceof org.objectweb.asm.tree.IincInsnNode v && v.var >= slot) v.var++;
        }
        if (m.localVariables != null) for (org.objectweb.asm.tree.LocalVariableNode lv : m.localVariables) if (lv.index >= slot) lv.index++;
        org.kylebeep.legacyconnector.loader.transform.mixin1201.FrameLocals.insert(m, slot, org.objectweb.asm.Type.getType(BUILDER).getInternalName());
        m.desc = "(" + BUILDER + CALLBACK + ")V";
        m.signature = null;
        org.objectweb.asm.tree.InsnList head = new org.objectweb.asm.tree.InsnList();
        head.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, slot));
        head.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/MigrateContext",
                "remember", "(Ljava/lang/Object;)V", false));
        m.instructions.insert(head);
        m.maxLocals++;
        m.maxStack = Math.max(m.maxStack, 1);
    }

    /**
     * An {@code @Accessor}/{@code @Invoker} without a value takes its target name from the method name ({@code callPutOption} to {@code putOption}), and the
     * refmap (dropped from the config: 1.21.1 runs with Mojang names) is what turned that implied name into the SRG one. Multi-loader mods (Pehkui) write the
     * Yarn-style name there, so without the refmap it names nothing in the target: the invoker is written into the annotation as the Mojang name.
     * Also an explicit value that names nothing in the target, through its refmap entry (see the body).
     */
    private static void nameImpliedAccessor(MethodNode m, Map<String, String> names, Ctx ctx, Mc1201Hierarchy h) {
        if (names == null || names.isEmpty()) return;
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.invisibleAnnotations, m.visibleAnnotations)) {
            if (list == null) continue;
            for (AnnotationNode a : list) {
                boolean invoker = "Lorg/spongepowered/asm/mixin/gen/Invoker;".equals(a.desc);
                if (!invoker && !"Lorg/spongepowered/asm/mixin/gen/Accessor;".equals(a.desc)) continue;
                int valueAt = -1;
                if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i))) valueAt = i + 1;
                if (valueAt >= 0) {
                    // an explicit value that names nothing in the 1.21.1 target: a 1.16.5 jar's MCP name (Forge 36 ran with SRG names, and MCP names are not
                    // Mojang's: setFireInfo is setFlammable), which only the refmap tied to the member. Written as the refmap's name (its SRG id, or the
                    // Mojang name Mcp1165Names already put there) after the stages' renames; a value the target has is left alone
                    if (!(a.values.get(valueAt) instanceof String value) || ctx.targets.size() != 1) continue;
                    String ref = names.get(value);
                    if (ref == null || namesMember(gameClassOf(ctx.targets.get(0), h), value)) continue;
                    String mapped = mapMember(ref, ctx);
                    int p = mapped.indexOf('('), c = mapped.indexOf(':');
                    int e = p >= 0 ? p : c >= 0 ? c : mapped.length();
                    int sc = mapped.startsWith("L") ? mapped.indexOf(';') : -1;
                    String name = mapped.substring(sc >= 0 && sc < e ? sc + 1 : 0, e);
                    if (name.isEmpty() || name.equals(value) || name.startsWith("func_") || name.startsWith("field_")) continue;
                    a.values.set(valueAt, name);
                    ctx.st.membersRenamed++;
                    continue;
                }
                String implied = impliedName(m.name, invoker);
                String ref = implied == null ? null : names.get(implied);
                // a method named after a 1.16 SRG id ({@code setField_238438_l_}: Mixin implies the field {@code field_238438_l_}): the refmap entry for that
                // id was renamed with the rest of the jar's 1.16 names (Mcp1165Names renames the keys too), so the id itself is the reference
                if (ref == null && implied != null && Mcp1165Names.SRG_ID.matcher(implied).matches()) ref = implied;
                if (ref == null) continue;
                String mapped = mapMember(ref, ctx);
                int paren = mapped.indexOf('(');
                int colon = mapped.indexOf(':');
                int end = paren >= 0 ? paren : colon >= 0 ? colon : mapped.length();
                int semi = mapped.startsWith("L") ? mapped.indexOf(';') : -1;
                String name = mapped.substring(semi >= 0 && semi < end ? semi + 1 : 0, end);
                if (name.isEmpty() || name.equals(implied)) continue;
                if (a.values == null) a.values = new ArrayList<>();
                a.values.add("value");
                a.values.add(name);
                ctx.st.membersRenamed++;
            }
        }
    }

    /** The Minecraft class a stand-in of the layer extends ({@code LegacyMeleeAttackGoal}: {@code MeleeAttackGoal}); any other class itself. */
    private static String gameClassOf(String target, Mc1201Hierarchy h) {
        String c = target;
        for (int i = 0; i < 8 && c.startsWith("org/kylebeep/legacyconnector/"); i++) {
            List<String> sup = h.supers(c);
            if (sup.isEmpty()) return target;
            c = sup.get(0);
        }
        return ofTheGame(c) ? c : target;
    }

    /**
     * For an accessor interface whose target the class table moved to a stand-in that extends the 1.21.1 class (a mod's accessor of
     * {@code MeleeAttackGoal}'s attack cooldown): Mixin finds only what the target itself declares, and the stand-in inherits the member. The 1.21.1 class,
     * when it declares every member the interface reaches; the stand-in's objects are of that class too. Null when it does not apply.
     */
    static String accessedGameClass(ClassNode node, String target, Mc1201Hierarchy h) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0 || !target.startsWith("org/kylebeep/legacyconnector/")) return null;
        if (takesMixins(target) || enchantmentStandIn(target)) return null;
        if (StandInTargets1201.listed(target) && StandInTargets1201.unmet(node, target, h) == null) return null;
        String game = gameClassOf(target, h);
        McMembers1201.Members host = game.equals(target) ? null : McMembers1201.get(game);
        if (host == null) return null;
        boolean any = false;
        for (MethodNode m : node.methods) {
            boolean invoker = false;
            AnnotationNode a = null;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null || a != null) continue;
                a = find(list, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
                if (a != null) continue;
                a = find(list, "Lorg/spongepowered/asm/mixin/gen/Invoker;");
                invoker = a != null;
            }
            if (a == null) {
                if ((m.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) != 0 || hasMixinAnnotation(m)) return null;
                continue;
            }
            String name = null;
            if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String v) name = v;
            if (name == null) name = impliedName(m.name, invoker);
            if (name == null || name.startsWith("<")) return null;
            Type[] args = Type.getArgumentTypes(m.desc);
            String field = (args.length == 1 ? args[0] : Type.getReturnType(m.desc)).getDescriptor();
            if (!(invoker ? host.methods().contains(name + m.desc) : host.fields().contains(name + ":" + field))) return null;
            any = true;
        }
        return any ? game : null;
    }

    /** Whether the 1.21.1 class declares a method or field of that name (unknown classes count as having it: nothing is rewritten). */
    private static boolean namesMember(String owner, String name) {
        McMembers1201.Members host = McMembers1201.get(owner);
        if (host == null) return true;
        for (String m : host.methods()) if (m.startsWith(name + "(")) return true;
        for (String f : host.fields()) if (f.startsWith(name + ":")) return true;
        return false;
    }

    static String impliedName(String method, boolean invoker) {
        String[] prefixes = invoker ? new String[] {"call", "invoke"} : new String[] {"get", "set", "is"};
        for (String p : prefixes) {
            if (method.startsWith(p) && method.length() > p.length() && Character.isUpperCase(method.charAt(p.length()))) {
                String rest = method.substring(p.length());
                return inflect(rest);
            }
        }
        // an invoker named as its target (Mixin's rule for a name without call/invoke): the refmap keys it by that name
        return invoker && !method.startsWith("<") ? method : null;
    }

    /**
     * The first target of a class mixin whose 1.21.1 super class chain is fully known and does not contain the mixin's super class, or null (every
     * target keeps it, the mixin extends Object, or a chain leaves the classes the hierarchy knows, so nothing is proven).
     */
    static String lostSuperClass(ClassNode node, List<String> targets, Mc1201Hierarchy h) {
        return lostSuperClass(node, targets, h, n -> null);
    }

    /**
     * As {@link #lostSuperClass(ClassNode, List, Mc1201Hierarchy)}; {@code parentMixin} answers the (1.21.1) targets of a mixin class of the same jar, null
     * for another class. A mixin may extend a mixin of one of its target's super classes (KubeJS's BlockMixin extends its BlockBehaviourMixin): the parent
     * then stands for those targets.
     */
    static String lostSuperClass(ClassNode node, List<String> targets, Mc1201Hierarchy h, java.util.function.Function<String, List<String>> parentMixin) {
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 || node.superName == null || node.superName.equals("java/lang/Object") || targets.isEmpty()) return null;
        for (String target : targets) {
            if (!h.isMinecraft(target) && !takesMixins(target)) return null;
        }
        List<String> parentTargets = parentMixin.apply(node.superName);
        List<String> wanted = parentTargets != null ? parentTargets : List.of(node.superName);
        for (String target : targets) {
            if (target.equals(node.superName)) return target;   // Mixin asks for a parent of the target, not the target itself
            for (String w : wanted) {
                Boolean keeps = superClassChainHas(target, w, h);
                if (keeps == null || keeps) return null;
            }
        }
        return targets.get(0);
    }

    /** Whether {@code wanted} is on the super class chain of {@code type} (true/false when the chain is known to its end, null when it leaves the index). */
    private static Boolean superClassChainHas(String type, String wanted, Mc1201Hierarchy h) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String c = type; c != null && seen.add(c); ) {
            if (c.equals(wanted)) return true;
            if (c.equals("java/lang/Object") || c.equals("java/lang/Record") || c.equals("java/lang/Enum")) return false;
            // the layer's mixin target stand-ins extend Object
            if (takesMixins(c)) {
                c = "java/lang/Object";
                continue;
            }
            if (!h.isMinecraft(c)) return null;
            List<String> supers = h.supers(c);
            if (supers.isEmpty()) return null;
            c = supers.get(0);
        }
        return null;
    }

    /**
     * Stand-ins that keep the 1.20.1 members mods mix into, so a mixin of the removed class applies to them: the loot data manager keeps its
     * {@code elements}/{@code typeKeys} maps and its {@code apply} step, run at each 1.21.1 loot load (a library adding loot tables it built in code).
     * The classes rows move mixins into (the advancement reader, an atlas's sprite names, Forge's step height) are known from the table ({@link #takesMixins}).
     */
    private static final java.util.Set<String> MIXIN_TARGET_STAND_INS = java.util.Set.of("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData");

    /** Whether mixins apply to this class of the layer: a stand-in with the old members, or a class a row of mixin-targets.tsv moves them into. */
    static boolean takesMixins(String target) {
        return MIXIN_TARGET_STAND_INS.contains(target) || target.startsWith("org/kylebeep/legacyconnector/v1_20_1/migrate/")
                && org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movesInto(target);
    }

    /**
     * The enchantment stand-ins ({@code Enchantment}, {@code DamageEnchantment}...: data in 1.21.1). A mixin into one applies to the stand-in, whose objects
     * are the legacy views of the 1.21.1 entries; the engine asks a changed view at its work points (runtime {@code LegacyEnchantmentViews}).
     */
    static boolean enchantmentStandIn(String target) {
        String simple = target.substring(target.lastIndexOf('/') + 1);
        return simple.startsWith("Legacy") && simple.endsWith("Enchantment") && simple.indexOf('$') < 0;
    }

    /**
     * A {@code @Shadow} of a target member that 1.21.1 renamed (mc-members.tsv: {@code MapItemSavedData.x} is {@code centerX}): the class remapper renames
     * references by their owner, and a shadow's owner is the mixin, so the declaration and the mixin's own references keep the 1.20.1 name and the shadow
     * would be missing. They follow the rename of the target's member. Returns the number renamed.
     */
    static int renameShadowMembers(ClassNode node, List<String> targets, Mc1201Tables t) {
        if (t == null || targets.isEmpty()) return 0;
        Map<String, String> fields = new java.util.HashMap<>();   // old name + desc -> new name
        Map<String, String> methods = new java.util.HashMap<>();
        for (org.objectweb.asm.tree.FieldNode f : node.fields) {
            // names with '$' are skipped, except a local an anonymous class captured
            if (!hasAnnotation(f.visibleAnnotations, f.invisibleAnnotations, SHADOW_DESC) || f.name.indexOf('$') >= 0 && !f.name.startsWith("val$")) continue;
            for (String target : targets) {
                String r = t.renamedMember(target, f.name, ":" + f.desc);
                if (!r.equals(f.name)) {
                    fields.put(f.name + ":" + f.desc, r);
                    f.name = r;
                    break;
                }
            }
        }
        for (MethodNode m : node.methods) {
            if (!hasAnnotation(m.visibleAnnotations, m.invisibleAnnotations, SHADOW_DESC) || m.name.indexOf('$') >= 0 || m.name.startsWith("<")) continue;
            for (String target : targets) {
                String r = t.renamedMember(target, m.name, m.desc);
                // a call row that renames the method in place, keeping its descriptor (1.19.2 ServerPlayer.getLevel, named level() by the 1.20.1 names, is
                // serverLevel()): the shadow is that method under its new name, as each call of it is
                if (r.equals(m.name) && (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0) {
                    String row = MixinCallRenames1201.rowName(t, target, m.name, m.desc);
                    if (row != null) r = row;
                }
                if (!r.equals(m.name)) {
                    methods.put(m.name + m.desc, r);
                    m.name = r;
                    break;
                }
            }
        }
        if (fields.isEmpty() && methods.isEmpty()) return 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (in instanceof org.objectweb.asm.tree.FieldInsnNode fi && fi.owner.equals(node.name)) {
                    String r = fields.get(fi.name + ":" + fi.desc);
                    if (r != null) fi.name = r;
                } else if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name)) {
                    String r = methods.get(mi.name + mi.desc);
                    if (r != null) mi.name = r;
                }
            }
        }
        return fields.size() + methods.size();
    }

    /**
     * A mixin of another mod's class that overrides a method now final in 1.21.1 ({@code mc-overrides.tsv}: Aether's {@code Swet.getDimensions}, which
     * the mod migration renames to {@code getDefaultDimensions}): the mixin's shadow, overwrite, own calls and injector selectors follow the new name.
     * Only targets outside {@code net/minecraft} that declare the method themselves. Returns the number of names changed.
     */
    static int renameModTargetOverrides(ClassNode node, List<String> targets, Mc1201Hierarchy h, Mc1201Tables t) {
        if (h == null || t == null) return 0;
        int n = 0;
        for (String[] row : t.overrides) {
            if (row[3].equals("-")) continue;
            boolean renamed = false;
            for (String target : targets) {
                renamed |= !target.startsWith("net/minecraft/") && h.isSubclassOf(target, row[0])
                        && (h.declaredIn(target, row[1], row[2]) == Mc1201Hierarchy.Origin.MOD || h.declaredIn(target, row[3], row[2]) == Mc1201Hierarchy.Origin.MOD);
            }
            if (!renamed) continue;
            for (MethodNode m : node.methods) {
                for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                    if (list == null) continue;
                    for (AnnotationNode a : list) {
                        if (!org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) continue;
                        List<String> selectors = org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.selectors(a), names = new ArrayList<>();
                        for (String s : selectors) names.add(s.equals(row[1]) || s.equals(row[1] + row[2]) ? row[3] + s.substring(row[1].length()) : s);
                        if (names.equals(selectors)) continue;
                        for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, new ArrayList<Object>(names));
                        n++;
                    }
                }
                if (!m.name.equals(row[1]) || !m.desc.equals(row[2])) continue;
                if (!hasAnnotation(m.visibleAnnotations, m.invisibleAnnotations, SHADOW_DESC)
                        && !hasAnnotation(m.visibleAnnotations, m.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Overwrite;")) continue;
                for (MethodNode user : node.methods) {
                    if (user.instructions == null) continue;
                    for (org.objectweb.asm.tree.AbstractInsnNode in : user.instructions) {
                        if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(row[1]) && mi.desc.equals(row[2])) mi.name = row[3];
                    }
                }
                m.name = row[3];
                n++;
            }
        }
        return n;
    }

    private static final String SHADOW_DESC = "Lorg/spongepowered/asm/mixin/Shadow;";

    private static boolean hasAnnotation(List<AnnotationNode> visible, List<AnnotationNode> invisible, String desc) {
        if (visible != null) for (AnnotationNode a : visible) if (a.desc.equals(desc)) return true;
        if (invisible != null) for (AnnotationNode a : invisible) if (a.desc.equals(desc)) return true;
        return false;
    }

    /**
     * A string target may name a nested class with a dot ({@code "...SkyLightSectionStorage.SkyDataLayerStorageMap"}), which Mixin resolves through the
     * jar's refmap to the binary name ({@code ...$SkyDataLayerStorageMap}); read as a package path it is a class 1.21.1 lacks and the mixin was dropped.
     * When the dotted name is not a Minecraft class but a nested reading of it is, the string becomes the binary name. Returns how many were rewritten.
     */
    static int nestedStringTargets(AnnotationNode mixin, Mc1201Hierarchy h) {
        if (mixin.values == null) return 0;
        int n = 0;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if (!"targets".equals(mixin.values.get(i)) || !(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            List<Object> out = new ArrayList<>(list.size());
            for (Object o : list) {
                String nestedName = o instanceof String str ? nestedReading(str.replace('.', '/'), h) : null;
                if (nestedName != null) n++;
                out.add(nestedName != null ? nestedName.replace('/', '.') : o);
            }
            mixin.values.set(i + 1, out);
        }
        return n;
    }

    /**
     * A Forge class named as text (a hidden one, {@code net.minecraftforge.registries.GameData$BlockCallbacks}) moves to NeoForge's as a class literal does.
     * Returns how many were rewritten; one whose place a facade of the layer takes stays, there is no game code in it to hook.
     */
    static int forgeStringTargets(AnnotationNode mixin, java.util.function.UnaryOperator<String> forge) {
        if (mixin.values == null) return 0;
        int n = 0;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if (!"targets".equals(mixin.values.get(i)) || !(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            List<Object> out = new ArrayList<>(list.size());
            for (Object o : list) {
                String name = o instanceof String str ? str.replace('.', '/') : "";
                String now = name.startsWith("net/minecraftforge/") ? forge.apply(name) : name;
                boolean moves = !now.equals(name) && now.startsWith("net/neoforged/");
                if (moves) n++;
                out.add(moves ? now.replace('/', '.') : o);
            }
            mixin.values.set(i + 1, out);
        }
        return n;
    }

    private static String nestedReading(String internal, Mc1201Hierarchy h) {
        if (!(internal.startsWith("net/minecraft/") || internal.startsWith("com/mojang/")) || h.isMinecraft(internal)) return null;
        String candidate = internal;
        for (int slash = candidate.lastIndexOf('/'); slash > 0; slash = candidate.lastIndexOf('/', slash - 1)) {
            // only a segment that reads as a class (upper case) can be an outer class
            int prev = candidate.lastIndexOf('/', slash - 1);
            if (prev < 0 || !Character.isUpperCase(candidate.charAt(prev + 1))) return null;
            candidate = candidate.substring(0, slash) + '$' + candidate.substring(slash + 1);
            if (h.isMinecraft(candidate)) return candidate;
        }
        return null;
    }

    /** A class of the game: its window, buffers, matrices and render system are Minecraft's own classes too, only in other packages. */
    static boolean ofTheGame(String target) {
        return target.startsWith("net/minecraft/") || target.startsWith("com/mojang/blaze3d/") || target.startsWith("com/mojang/math/");
    }

    static boolean isMissing(String target, Mc1201Hierarchy h) {
        // a Minecraft class 1.21.1 removed that the class table already points at the layer's own stand-in (PotionUtils -> LegacyPotionUtils): nothing to mix into; class stand-ins that
        // keep the members a mixin reaches are let through by the caller (StandInTargets1201)
        if (target.startsWith("org/kylebeep/legacyconnector/v1_20_1/migrate/")) return !takesMixins(target) && !enchantmentStandIn(target);
        if (target.startsWith("net/minecraftforge/")) return true; // mapClass would have moved it to NeoForge or a facade
        if (ofTheGame(target) || target.startsWith("net/neoforged/neoforge/")) return !h.isMinecraft(target);
        return false;
    }

    /**
     * Before a class with C rows moves ({@link #retargetMovedMethod}): its static {@code @Invoker}s and {@code @Accessor}s of the old target's removed members
     * call the call table's helpers ({@link #standInRemovedStaticMember}: the rows are keyed by the old target, which the class no longer names afterwards)
     * and become private, plain methods its handlers call (1.16 AE2's {@code DimensionTypeMixin} builds its dimension type through a constructor invoker).
     * They get a name of their own (calls inside the class follow): the new target may have a method of the same name and descriptor (the stand-in's own
     * {@code create}), which Mixin takes for an overwrite of it (server run: "cannot reduce visibility of PUBLIC target method"; {@code @Unique} did not
     * prevent it).
     */
    static void standInBeforeMove(ClassNode node, String target, Stats st, Mc1201Tables t) {
        java.util.Map<String, String> renamed = new java.util.HashMap<>();
        for (MethodNode m : node.methods) {
            if (standInRemovedStaticMember(m, target, node.name, st, t)) {
                m.access = (m.access & ~(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PROTECTED)) | org.objectweb.asm.Opcodes.ACC_PRIVATE;
                String old = m.name + m.desc;
                m.name = "lc$standIn$" + m.name;
                renamed.put(old, m.name);
            }
        }
        if (renamed.isEmpty()) return;
        for (MethodNode m : node.methods) {
            for (var in : m.instructions) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals(node.name) && renamed.containsKey(c.name + c.desc)) {
                    c.name = renamed.get(c.name + c.desc);
                }
            }
        }
    }

    private static boolean hasInjector(ClassNode node) {
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (AnnotationNode a : list) if (org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy.isInjector(a)) return true;
            }
        }
        return false;
    }

    /** {@link #retargetMovedMethod}: the class now targets the new owner. */
    static final String RETARGETED = "retargeted";

    static String retargetMovedMethod(ClassNode node, AnnotationNode mixin, String target) {
        return retargetMovedMethod(node, mixin, target, null, null);
    }

    /**
     * A mixin of a method that moved to another class (C rows of mixin-targets.tsv: 1.19 moved the server's resource loading from WorldStem.load to
     * WorldLoader.load; KubeJS 1.18.2 creates its server script manager from the resource manager stored there): when every injector of the class selects
     * a moved method and the class has no shadow, accessor, invoker or overwrite (a split-off copy, {@link #splitMoved}, may keep shadows), the class
     * targets the new owner; descriptors of the selectors are dropped unless the row names one overload (the method's parameters changed with the move).
     * A handler that takes the mixin for the old class ({@code (OldOwner) this}) gets the row's {@code this=} helper applied to the new instance
     * instead; without one the class moves only when the new owner extends the old one ({@code h} null: not checked). Answers {@link #RETARGETED},
     * null (not a moved method) or why the class is left out.
     */
    static String retargetMovedMethod(ClassNode node, AnnotationNode mixin, String target, Stats st, Mc1201Hierarchy h) {
        return retargetMovedMethod(node, mixin, target, st, h, Map.of());
    }

    /** {@code srg}: SRG method names to Mojang ones (a 1.17-1.20.1 jar's selectors may name the method by its SRG name). */
    static String retargetMovedMethod(ClassNode node, AnnotationNode mixin, String target, Stats st, Mc1201Hierarchy h, Map<String, String> srg) {
        List<String[]> rows = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movedMethods(target);
        if (rows == null || rows.isEmpty()) return null;
        String[] receiver = null;
        // a split-off copy keeps the shadows its handlers use until it has moved (ShadowsToSuper rewrites them then)
        boolean copy = st != null && st.splitCopies.contains(node.name);
        boolean sameBody = false;
        String newOwner = null;
        // each injector with the rows its selectors name (every row of one class must move to the same new owner)
        java.util.Map<AnnotationNode, List<String>> newNames = new java.util.LinkedHashMap<>();
        java.util.Map<AnnotationNode, MethodNode> handlerOf = new java.util.HashMap<>();
        List<AnnotationNode> injectors = new ArrayList<>();
        if (!copy) for (FieldNode f : node.fields) if (hasMemberAnnotation(f.visibleAnnotations) || hasMemberAnnotation(f.invisibleAnnotations)) return null;
        boolean overwrites = false;
        for (MethodNode m : node.methods) {
            // the row's "overwrite": the new owner's method is the old one, name, descriptor and meaning, so a body that replaces it goes along
            String[] whole = copy || find(m.visibleAnnotations, OVERWRITE) == null && find(m.invisibleAnnotations, OVERWRITE) == null ? null
                    : rows.stream().filter(r -> r.length > 4 && List.of(r[4].split(",")).contains("overwrite") && r[0].equals(srgName(m.name, srg))).findFirst().orElse(null);
            if (whole != null) {
                if (newOwner != null && !newOwner.equals(whole[1])) return null;
                newOwner = whole[1];
                overwrites = true;
                continue;
            }
            // the old method such a body asks through a shadow is the new owner's too when an "overwrite" row names it
            if (!copy && (find(m.visibleAnnotations, SHADOW) != null || find(m.invisibleAnnotations, SHADOW) != null)) {
                String[] asked = rows.stream().filter(r -> r.length > 4 && List.of(r[4].split(",")).contains("overwrite") && r[0].equals(srgName(m.name, srg))).findFirst().orElse(null);
                if (asked == null || newOwner != null && !newOwner.equals(asked[1])) return null;
                newOwner = asked[1];
                continue;
            }
            if (!copy && (hasMemberAnnotation(m.visibleAnnotations) || hasMemberAnnotation(m.invisibleAnnotations))) return null;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (!ours(a.desc) || !(a.desc.contains("/injection/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/"))) continue;
                    List<?> methods = null;
                    for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i)) && a.values.get(i + 1) instanceof List<?> l) methods = l;
                    if (methods == null || methods.isEmpty()) return null;
                    List<String> names = new ArrayList<>();
                    for (Object sel : methods) {
                        String n = String.valueOf(sel);
                        if (n.startsWith("L" + target + ";")) n = n.substring(target.length() + 2); // a refmap writes the owner into the selector
                        int paren = n.indexOf('(');
                        String selected = srgName(paren < 0 ? n : n.substring(0, paren), srg);
                        String[] row = movedRow(rowsAt(rows, a), selected, paren < 0 ? null : n.substring(paren), m.desc);
                        if (row == null || newOwner != null && !newOwner.equals(row[1])) return null;
                        newOwner = row[1];
                        // a stand-in has the overloads the table names; a hook of another shape would be an invalid handler, which ends the game
                        if (row[1].startsWith("org/kylebeep/") && noOverloadFor(rowsAt(rows, a), selected, newOwner, a, m.desc)) {
                            return target + "." + selected + " moved to " + newOwner + "; the handler takes arguments no overload there has, so the mixin is left out";
                        }
                        String[] helper = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.receiverHelper(row);
                        if (helper != null) {
                            if (receiver != null && !java.util.Arrays.equals(receiver, helper)) return null;
                            receiver = helper;
                        }
                        // a local the injector reaches must be the one local of its type the new method stores once (the row's type); anything else
                        // (another type, an ordinal, index or name of the old body, captured locals) could silently hook another local of the new body
                        // "=": the method's body moved unchanged, so its locals and points are the old ones
                        // "locals": the layer's method holds the old locals in the old order; its points are named as they were (the owners do not move)
                        String unsafe = "=".equals(row[2]) || "locals".equals(row[2]) ? null : localReach(a, m, row[2]);
                        sameBody |= "=".equals(row[2]);
                        if (unsafe != null) return target + "." + selected + " moved to " + newOwner + "; " + unsafe + ", so the mixin is left out";
                        // a row of one overload keeps its descriptor: the new owner has the method under several (1.18.2's defaultDimensions)
                        int rowParen = row[0].indexOf('(');
                        String newName = row.length > 3 && row[3].indexOf('(') > 0 ? row[3]
                                : (row.length > 3 ? row[3] : row[0]) + (rowParen < 0 ? "" : row[0].substring(rowParen));
                        if (!names.contains(newName)) names.add(newName);
                    }
                    newNames.put(a, names);
                    handlerOf.put(a, m);
                    injectors.add(a);
                }
            }
        }
        if (injectors.isEmpty() && !overwrites) return null;
        List<org.objectweb.asm.tree.TypeInsnNode> selfCasts = selfCasts(node, target);
        if (!selfCasts.isEmpty() && receiver == null && h != null && !h.isSubclassOf(newOwner, target)) {
            return target + " moved to " + newOwner + "; a handler takes the mixin for a " + target.substring(target.lastIndexOf('/') + 1)
                    + ", which the new target is not, so the mixin is left out";
        }
        if (receiver != null) {
            for (org.objectweb.asm.tree.TypeInsnNode cast : selfCasts) {
                for (MethodNode m : node.methods) {
                    if (!m.instructions.contains(cast)) continue;
                    m.instructions.set(cast, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, receiver[0], receiver[1],
                            "(Ljava/lang/Object;)L" + target + ";", false));
                    break;
                }
            }
            if (st != null && !selfCasts.isEmpty()) {
                st.repair.notes.add("Mixin " + node.name + ": " + selfCasts.size() + " use(s) of the mixin as " + target + " now take "
                        + receiver[0].substring(receiver[0].lastIndexOf('/') + 1) + "." + receiver[1] + " of the " + newOwner + " instance");
            }
        }
        for (AnnotationNode a : injectors) {
            for (int i = 0; i + 1 < a.values.size(); i += 2) if ("method".equals(a.values.get(i))) a.values.set(i + 1, new ArrayList<>(newNames.get(a)));
        }
        if (h != null && h.isSubclassOf(newOwner, target)) {
            int n = narrowRedirectReceivers(node, target, newOwner);
            if (n > 0 && st != null) st.repair.notes.add("Mixin " + node.name + ": " + n + " @Redirect handler(s) take the receiver as " + newOwner
                    + " (the moved method's calls on this name the new owner)");
        }
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if (!(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            List<Object> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Type ty && ty.getInternalName().equals(target)) out.add(Type.getObjectType(newOwner));
                else if (o instanceof String str && str.replace('.', '/').equals(target)) out.add(newOwner.replace('/', '.'));
                else out.add(o);
            }
            mixin.values.set(i + 1, out);
        }
        if (sameBody && st != null) st.sameBodyMoves.put(node.name, new String[] {target, newOwner});
        if (h != null) {
            int params = shadowsToStaticParams(node, newOwner, injectors, newNames, handlerOf, new McHostIndex1201(h));
            if (params > 0 && st != null) st.repair.notes.add("Mixin " + node.name + ": " + params + " handler(s) read the old owner's shadow fields through the"
                    + " parameter of that type of the static " + newOwner + " method they moved to (@Local argsOnly)");
        }
        return RETARGETED;
    }

    /**
     * The handlers whose new targets ({@link #retargetMovedMethod}) are all static methods of {@code newOwner} in 1.21.1, with those methods'
     * descriptors, given to {@link org.kylebeep.legacyconnector.loader.transform.mixin1201.ShadowsToStaticParams}. Answers the handlers rewritten.
     */
    static int shadowsToStaticParams(ClassNode node, String newOwner, List<AnnotationNode> injectors, java.util.Map<AnnotationNode, List<String>> newNames,
            java.util.Map<AnnotationNode, MethodNode> handlerOf, org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex idx) {
        if (!idx.hasClass(newOwner)) return 0;
        java.util.Map<MethodNode, List<String>> statics = new java.util.LinkedHashMap<>();
        java.util.Set<MethodNode> notStatic = new java.util.HashSet<>();
        for (AnnotationNode a : injectors) {
            MethodNode m = handlerOf.get(a);
            if (m == null) continue;
            for (String nn : newNames.get(a)) {
                int p = nn.indexOf('(');
                String name = p < 0 ? nn : nn.substring(0, p);
                org.kylebeep.legacyconnector.loader.transform.mixin1201.HostIndex.Lookup lk = idx.methods(newOwner, name);
                List<String> cands = lk == null ? List.of() : p < 0 ? lk.declared() : lk.declared().contains(nn.substring(p)) ? List.of(nn.substring(p)) : List.of();
                if (cands.size() != 1 || !Boolean.TRUE.equals(idx.isStatic(newOwner, name, cands.get(0)))) notStatic.add(m);
                else statics.computeIfAbsent(m, k -> new ArrayList<>()).add(cands.get(0));
            }
        }
        for (MethodNode m : notStatic) statics.remove(m);
        return statics.isEmpty() ? 0 : org.kylebeep.legacyconnector.loader.transform.mixin1201.ShadowsToStaticParams.rewrite(node, statics);
    }

    /**
     * A mixin moving to a subclass of its old target ({@link #retargetMovedMethod}): a {@code @Redirect} of an INVOKE of the old target's method takes the
     * call's receiver as its first parameter, and Mixin wants exactly the call's owner. In the moved method javac named the new owner for calls on
     * {@code this} (ExpandAbility's redirect of Player.isInWater in checkMovementStatistics, which 1.21.1 declares on ServerPlayer), so the handler's
     * receiver parameter becomes the new owner: narrower, so the handler's body still verifies. Not when anything in the class calls the handler itself.
     * Answers the handlers changed.
     */
    static int narrowRedirectReceivers(ClassNode node, String target, String newOwner) {
        String oldDesc = "L" + target + ";";
        int n = 0;
        for (MethodNode m : node.methods) {
            AnnotationNode redirect = null;
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (AnnotationNode a : list) if ("Lorg/spongepowered/asm/mixin/injection/Redirect;".equals(a.desc)) redirect = a;
            }
            if (redirect == null) continue;
            Type[] args = Type.getArgumentTypes(m.desc);
            if (args.length == 0 || !args[0].getDescriptor().equals(oldDesc)) continue;
            AnnotationNode at = null;
            for (int i = 0; redirect.values != null && i + 1 < redirect.values.size(); i += 2) {
                if ("at".equals(redirect.values.get(i)) && redirect.values.get(i + 1) instanceof AnnotationNode x) at = x;
            }
            String value = null;
            String point = null;
            for (int i = 0; at != null && at.values != null && i + 1 < at.values.size(); i += 2) {
                if ("value".equals(at.values.get(i))) value = String.valueOf(at.values.get(i + 1));
                if ("target".equals(at.values.get(i))) point = String.valueOf(at.values.get(i + 1));
            }
            if (!"INVOKE".equals(value) || point == null || !point.startsWith(oldDesc)) continue;
            boolean called = false;
            for (MethodNode o : node.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode in : o.instructions) {
                    if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.owner.equals(node.name) && mi.name.equals(m.name) && mi.desc.equals(m.desc)) called = true;
                }
            }
            if (called) continue;
            args[0] = Type.getObjectType(newOwner);
            m.desc = Type.getMethodDescriptor(Type.getReturnType(m.desc), args);
            m.signature = null;
            int slot = (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0 ? 0 : 1;
            if (m.localVariables != null) for (org.objectweb.asm.tree.LocalVariableNode lv : m.localVariables) {
                if (lv.index == slot && lv.desc.equals(oldDesc)) {
                    lv.desc = "L" + newOwner + ";";
                    lv.signature = null;
                }
            }
            n++;
        }
        return n;
    }

    /** The casts of the mixin instance to {@code type} in its instance methods ({@code (Type) (Object) this}: ALOAD 0 then CHECKCAST). */
    static List<org.objectweb.asm.tree.TypeInsnNode> selfCasts(ClassNode node, String type) {
        List<org.objectweb.asm.tree.TypeInsnNode> out = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_STATIC) != 0) continue;
            for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions) {
                if (!(in instanceof org.objectweb.asm.tree.VarInsnNode v) || v.getOpcode() != org.objectweb.asm.Opcodes.ALOAD || v.var != 0) continue;
                org.objectweb.asm.tree.AbstractInsnNode next = in.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                if (next instanceof org.objectweb.asm.tree.TypeInsnNode c && c.getOpcode() == org.objectweb.asm.Opcodes.CHECKCAST && c.desc.equals(type)) out.add(c);
            }
        }
        return out;
    }

    /** The @At targets of the mixin's injectors that name {@code from} as their owner name {@code to} (a body that moved from one class to the other). */
    static int moveAtOwners(ClassNode node, String from, String to) {
        int[] n = {0};
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (AnnotationNode a : list) moveAtOwners(a, "L" + from + ";", "L" + to + ";", n);
            }
        }
        return n[0];
    }

    private static void moveAtOwners(Object v, String from, String to, int[] n) {
        if (v instanceof List<?> list) {
            for (Object o : list) moveAtOwners(o, from, to, n);
        } else if (v instanceof AnnotationNode a && a.values != null) {
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                Object value = a.values.get(i + 1);
                if (a.desc.endsWith("/injection/At;") && "target".equals(a.values.get(i)) && value instanceof String s && s.startsWith(from)) {
                    a.values.set(i + 1, to + s.substring(from.length()));
                    n[0]++;
                } else {
                    moveAtOwners(value, from, to, n);
                }
            }
        }
    }

    /**
     * The C row an injector's selector names, or null. A row may name one overload ({@code name(desc)}): it takes a selector of that descriptor, or a
     * selector without one whose handler starts with that overload's parameters (Mixin binds such a selector the same way). Two versions removed
     * methods of one name in different shapes (1.16 and 1.18.2 {@code DimensionType.registerBuiltin}), each with its own stand-in. A row of one overload
     * wins over a row of the name alone.
     */
    /** The selector without the {@code Lowner;} a Fabric refmap writes in front of it, when that owner is the mixin's target. */
    static String unowned(String selector, List<String> targets) {
        for (String target : targets) if (selector.startsWith("L" + target + ";")) return selector.substring(target.length() + 2);
        return selector;
    }

    /** The Mojang name of an SRG method name ({@code m_123_}, 1.16's {@code func_123_a}), else the name. */
    static String srgName(String name, Map<String, String> srg) {
        if (srg == null || name.length() <= 3 || !(name.charAt(1) == '_' || name.startsWith("func_"))) return name;
        String mojang = srg.get(name);
        return mojang != null ? mojang : name;
    }

    /**
     * The C rows that hold for the injector: a row with the flag {@code at=text} is only for hooks whose {@code @At} targets contain the text (a method that
     * stayed, of which one call moved to another class), one with {@code not=text+text} is not for hooks whose targets contain one of the texts (a method
     * that moved, of which the layer puts some calls back at the old place). A text {@code @NAME} is the point's kind instead ({@code @STORE}).
     */
    static List<String[]> rowsAt(List<String[]> rows, AnnotationNode injector) {
        List<String[]> out = new ArrayList<>();
        for (String[] r : rows) {
            boolean stays = false;
            for (String text : org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.notMovedCalls(r)) stays |= aimsAt(injector, text);
            if (stays) continue;
            String at = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.movedCall(r);
            if (at == null || aimsAt(injector, at)) out.add(r);
        }
        return out;
    }

    private static boolean aimsAt(AnnotationNode injector, String text) {
        for (int i = 0; injector.values != null && i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            List<?> ats = v instanceof List<?> l ? l : List.of(v);
            for (Object o : ats) {
                boolean hit = false;
                if (o instanceof AnnotationNode at && at.values != null) {
                    for (int j = 0; j + 1 < at.values.size(); j += 2) hit |= text.startsWith("@") ? "value".equals(at.values.get(j)) && String.valueOf(at.values.get(j + 1)).equals(text.substring(1))
                                : "target".equals(at.values.get(j)) && String.valueOf(at.values.get(j + 1)).contains(text);
                }
                if (!hit) return false;
            }
            return !ats.isEmpty();
        }
        return false;
    }

    static String[] movedRow(List<String[]> rows, String name, String selectorDesc, String handlerDesc) {
        String[] byName = null;
        List<String[]> byDesc = new ArrayList<>();
        for (String[] r : rows) {
            int paren = r[0].indexOf('(');
            if (paren < 0) {
                if (r[0].equals(name)) byName = r;
                continue;
            }
            if (!r[0].substring(0, paren).equals(name)) continue;
            String desc = r[0].substring(paren);
            if (selectorDesc != null ? selectorDesc.equals(desc) : handlerTakes(handlerDesc, desc)) return r;
            byDesc.add(r);
        }
        // a handler that takes its callback alone says nothing of the method's parameters: it goes with the one row of the name
        return byName == null && selectorDesc == null && byDesc.size() == 1 && callbackAlone(handlerDesc) ? byDesc.get(0) : byName;
    }

    private static boolean callbackAlone(String handlerDesc) {
        Type[] args = Type.getArgumentTypes(handlerDesc);
        return args.length == 1 && args[0].getInternalName().startsWith("org/spongepowered/asm/mixin/injection/callback/CallbackInfo");
    }

    /** The number of parameters before the handler's callback, or -1 when it takes none. */
    private static int beforeCallback(Type[] handler) {
        for (int i = 0; i < handler.length; i++) {
            if (handler[i].getSort() == Type.OBJECT && handler[i].getInternalName().startsWith("org/spongepowered/asm/mixin/injection/callback/CallbackInfo")) return i;
        }
        return -1;
    }

    /**
     * An @Inject handler takes arguments, and the new owner's overloads of the method, known to be all of them (the rows' flag {@code overloads}),
     * have none with that many: Mixin refuses such a handler. Any other stand-in may have methods no row names, and its mixin moves as before.
     */
    private static boolean noOverloadFor(List<String[]> rows, String name, String newOwner, AnnotationNode injector, String handlerDesc) {
        if (!injector.desc.endsWith("/Inject;")) return false;
        int before = beforeCallback(Type.getArgumentTypes(handlerDesc));
        if (before <= 0) return false;
        boolean all = false;
        for (String[] r : rows) {
            int paren = r[0].indexOf('(');
            if (paren < 0 || !r[1].equals(newOwner) || !r[0].substring(0, paren).equals(name)) continue;
            if (Type.getArgumentTypes(r[0].substring(paren)).length == before) return false;
            all |= r.length > 4 && List.of(r[4].split(",")).contains("overloads");
        }
        return all;
    }

    /** True when the handler's parameters begin with the target method's (an injector handler's own parameters follow them). */
    private static boolean handlerTakes(String handlerDesc, String targetDesc) {
        Type[] handler = Type.getArgumentTypes(handlerDesc);
        Type[] target = Type.getArgumentTypes(targetDesc);
        // an @Inject handler takes all of the target's arguments before its callback: the first two of three are another overload's
        int before = beforeCallback(handler);
        if (handler.length < target.length || before >= 0 && before != target.length) return false;
        for (int i = 0; i < target.length; i++) if (!handler[i].equals(target[i])) return false;
        return true;
    }

    /** Why an injector's reach into the locals of a moved method is not certain, or null when it is. */
    private static String localReach(AnnotationNode a, MethodNode handler, String storedOnce) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) {
            String key = (String) a.values.get(i);
            if (key.equals("locals")) return "its injector captures locals";
            if (a.desc.endsWith("/ModifyVariable;") && (key.equals("ordinal") || key.equals("index") || key.equals("name")))
                return "its @ModifyVariable selects a local by " + key;
        }
        // the row's column may list several types, each stored once by the new method (Type+Type)
        List<String> once = List.of(storedOnce.split("\\+"));
        if (a.desc.endsWith("/ModifyVariable;")) {
            String type = Type.getReturnType(handler.desc).getDescriptor();
            if (!once.contains(type)) return "its @ModifyVariable modifies a " + type + ", not the " + storedOnce + " the new method stores once";
        }
        // a MixinExtras @Local chosen among the body's locals reaches the new body the same way
        Type[] args = Type.getArgumentTypes(handler.desc);
        for (int p = 0; p < args.length; p++) {
            for (List<AnnotationNode>[] all : java.util.Arrays.asList(handler.invisibleParameterAnnotations, handler.visibleParameterAnnotations)) {
                if (all == null || p >= all.length || all[p] == null) continue;
                for (AnnotationNode l : all[p]) {
                    if (!l.desc.equals("Lcom/llamalad7/mixinextras/sugar/Local;")) continue;
                    boolean argsOnly = false;
                    for (int i = 0; l.values != null && i + 1 < l.values.size(); i += 2) {
                        Object key = l.values.get(i);
                        if ("argsOnly".equals(key)) argsOnly = Boolean.TRUE.equals(l.values.get(i + 1));
                        else if ("ordinal".equals(key) || "index".equals(key) || "name".equals(key)) return "its @Local selects a local by " + key;
                    }
                    if (argsOnly) return "its @Local reads a parameter of the old method";
                    if (!once.contains(args[p].getDescriptor())) return "its @Local takes a " + args[p].getClassName() + ", not a local the new method stores once";
                }
            }
        }
        return null;
    }

    /** A shadow, accessor, invoker or overwrite: a member that needs the old target class. */
    private static boolean hasMemberAnnotation(List<AnnotationNode> list) {
        if (list == null) return false;
        for (AnnotationNode a : list) {
            if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;") || a.desc.equals("Lorg/spongepowered/asm/mixin/Overwrite;")
                    || a.desc.endsWith("/gen/Accessor;") || a.desc.endsWith("/gen/Invoker;")) return true;
        }
        return false;
    }

    /** Targets of a mixin class (internal names), empty when it is none. */
    static List<String> targetsOf(ClassNode node) {
        AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) mixin = find(node.visibleAnnotations, MIXIN);
        return mixin == null ? List.of() : targets(mixin);
    }

    /** Targets of a {@code @Mixin}: class values and string targets (internal names). */
    /** Makes {@code @Mixin}'s single target {@code host}; false when the annotation names more than one. */
    private static boolean retargetMixin(AnnotationNode mixin, String host) {
        if (mixin.values == null) return false;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            String key = (String) mixin.values.get(i);
            if (!(mixin.values.get(i + 1) instanceof List<?> list) || list.size() != 1) continue;
            if (key.equals("value")) {
                mixin.values.set(i + 1, new ArrayList<>(List.of(Type.getObjectType(host))));
                return true;
            }
            if (key.equals("targets")) {
                mixin.values.set(i + 1, new ArrayList<>(List.of(host.replace('/', '.'))));
                return true;
            }
        }
        return false;
    }

    /** Whether a mixin target is an interface on the host: by the stages of the jar's version, or by the game's class itself. */
    /**
     * Turns a mixin class into the interface mixin a target that became an interface needs (1.18's Registry). Only a class with nothing but static methods can
     * be one: what it injects into or shadows is static, so nothing of an instance is lost.
     */
    static boolean asInterfaceMixin(ClassNode node) {
        if (!"java/lang/Object".equals(node.superName) || node.interfaces != null && !node.interfaces.isEmpty() || !node.fields.isEmpty()) return false;
        if ((node.version & 0xFFFF) < org.objectweb.asm.Opcodes.V1_8) return false;
        for (MethodNode m : node.methods) if (!m.name.equals("<init>") && (m.name.equals("<clinit>") || (m.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0)) return false;
        node.methods.removeIf(m -> m.name.equals("<init>"));
        node.access = node.access & org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_INTERFACE | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        for (MethodNode m : node.methods) {
            if ((m.access & org.objectweb.asm.Opcodes.ACC_PUBLIC) == 0) m.access = m.access & ~org.objectweb.asm.Opcodes.ACC_PROTECTED | org.objectweb.asm.Opcodes.ACC_PRIVATE;
            for (var in : m.instructions) {
                if (in instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals(node.name)) call.itf = true;
                if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (indy.bsmArgs[i] instanceof org.objectweb.asm.Handle h && h.getOwner().equals(node.name)) {
                            indy.bsmArgs[i] = new org.objectweb.asm.Handle(h.getTag(), h.getOwner(), h.getName(), h.getDesc(), true);
                        }
                    }
                }
            }
        }
        return true;
    }

    private static boolean interfaceNow(String target, Mc1201Hierarchy h, Stats st) {
        return st.source != null && StageInterfaces.of(st.source).contains(target) || h.isMinecraft(target) && Boolean.TRUE.equals(h.exactInterface(target));
    }

    /** Takes targets (internal names) out of {@code @Mixin}, whichever way it names them. */
    private static void removeTargets(AnnotationNode mixin, List<String> gone) {
        for (int i = 0; mixin.values != null && i + 1 < mixin.values.size(); i += 2) {
            if (!(mixin.values.get(i + 1) instanceof List<?> list) || !List.of("value", "targets").contains(mixin.values.get(i))) continue;
            List<Object> kept = new ArrayList<>(list);
            kept.removeIf(o -> gone.contains(o instanceof Type t ? t.getInternalName() : String.valueOf(o).replace('.', '/')));
            mixin.values.set(i + 1, kept);
        }
    }

    static List<String> targets(AnnotationNode mixin) {
        List<String> out = new ArrayList<>();
        if (mixin.values == null) return out;
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            String key = (String) mixin.values.get(i);
            if (!(mixin.values.get(i + 1) instanceof List<?> list)) continue;
            for (Object o : list) {
                if (o instanceof Type ty) out.add(ty.getInternalName());
                else if (key.equals("targets")) out.add(String.valueOf(o).replace('.', '/'));
            }
        }
        return out;
    }

    /** {@code refmap}: the jar's refmap of this mixin class (annotation string to SRG member text), or null. */
    private record Ctx(Map<String, String> srg, Mc1201Tables t, List<String> targets, Stats st, java.util.function.UnaryOperator<String> forge, Map<String, String> refmap) {}

    private static void fixAll(List<AnnotationNode> list, Ctx ctx) {
        if (list == null) return;
        for (AnnotationNode a : list) fixAnnotation(a, ctx);
    }

    private static boolean ours(String desc) {
        return desc.startsWith("Lorg/spongepowered/asm/mixin/") || desc.startsWith("Lcom/llamalad7/mixinextras/");
    }

    private static void fixAnnotation(AnnotationNode a, Ctx ctx) {
        if (!ours(a.desc) || a.values == null) return;
        boolean injector = a.desc.contains("/injection/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/injector/") || a.desc.startsWith("Lcom/llamalad7/mixinextras/expression/");
        boolean accessor = a.desc.endsWith("/gen/Accessor;") || a.desc.endsWith("/gen/Invoker;");
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            String key = (String) a.values.get(i);
            Object v = a.values.get(i + 1);
            boolean isAt = a.desc.endsWith("/injection/At;");
            if (a.desc.equals(MIXIN) && key.equals("targets") && v instanceof List<?> l) {
                a.values.set(i + 1, mapEach(l, s -> mapClassName(s, ctx)));
            } else if ((key.equals("method") || key.equals("value") && accessor) && v instanceof List<?> l) {
                a.values.set(i + 1, mapEach(l, s -> mapMember(accessor ? s : refmapSpelling(s, ctx), ctx)));
            } else if (key.equals("value") && accessor && v instanceof String s) {
                a.values.set(i + 1, mapMember(s, ctx));
            } else if (key.equals("target") && isAt && v instanceof String s) {
                a.values.set(i + 1, mapAtTarget(refmapSpelling(s, ctx), ctx));
            } else if (v instanceof AnnotationNode nested) {
                fixAnnotation(nested, ctx);
            } else if (v instanceof List<?> l) {
                for (Object o : l) if (o instanceof AnnotationNode nested) fixAnnotation(nested, ctx);
            }
        }
        if (injector) {
            // @Inject(locals = CAPTURE_FAILHARD/FAILEXCEPTION/PRINT) throws when the 1.21.1 locals differ (not covered by require): FAILSOFT skips the injection
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("locals".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] e && e.length == 2 && LOCAL_CAPTURE.equals(e[0])
                        && !"CAPTURE_FAILSOFT".equals(e[1]) && !"NO_CAPTURE".equals(e[1])) {
                    a.values.set(i + 1, new String[] {LOCAL_CAPTURE, "CAPTURE_FAILSOFT"});
                    ctx.st.localsRelaxed++;
                }
            }
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("require".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer n && n > 0) {
                    a.values.set(i + 1, 0);
                    ctx.st.requireRemoved++;
                }
            }
            // allow = N (at most N injection points) throws when 1.21.1 offers more of the same shape. The value is removed, not set to -1: Mixin reads
            // a present allow as max(max(require, 1), allow), so -1 means one; only an absent allow is unlimited
            for (int i = 0; i + 1 < a.values.size(); ) {
                if ("allow".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer) {
                    a.values.remove(i + 1);
                    a.values.remove(i);
                    ctx.st.requireRemoved++;
                } else {
                    i += 2;
                }
            }
        }
    }

    /**
     * A selector spelled in other names than Mojang's: Forge jars built from an Architectury common module keep that module's Yarn names in the annotations
     * ({@code renderLeftText(Lnet/minecraft/client/util/math/MatrixStack;)V}) and resolve them through the refmap, which the layer removes. When the refmap
     * value of the exact annotation string names an SRG member whose Mojang name is not the annotation's, the value (owner, SRG name, descriptor in Mojang
     * class names) replaces it, and the usual SRG and table rules take it from there; so does one whose owner or descriptor names other classes than the
     * value's (same member name, Yarn class names), also for a member without an SRG id (Forge's own, or an override of a Java method). A Mojang-named annotation (the refmap value is its own SRG id) stays.
     * Injector selectors and {@code @At} targets only: accessor and invoker names go through {@link #nameImpliedAccessor}, which asks the target first.
     */
    private static final String RANDOM_1182 = "Ljava/util/Random;";
    /** A member or class id the names table does not know: SRG's, or Fabric's intermediary. */
    private static final Pattern UNKNOWN_ID = Pattern.compile("(?:^|[;/$])(?:[mf]_\\d+_|func_\\d+_|field_\\d+|method_\\d+|comp_\\d+|class_\\d+)");

    static String refmapSpelling(String spec, Ctx ctx) {
        if (ctx.refmap == null || spec.isEmpty()) return spec;
        String v = ctx.refmap.get(spec);
        if (v == null) return spec;
        Matcher own = MEMBER.matcher(spec.replaceAll("\\s", ""));
        Matcher mapped = MEMBER.matcher(v);
        if (!own.matches() || !mapped.matches()) return spec;
        String mojang = ctx.srg.get(mapped.group(2));
        // a member without an SRG id: one Forge added (TooltipRenderUtil.renderTooltipBackground with colours) or one that overrides a Java method
        // (NonNullList.get) has its own name in the refmap; an id of another mapping (a Fabric refmap in a jar for both loaders) says nothing here
        if (mojang == null) {
            if (UNKNOWN_ID.matcher(v).find()) return spec;
            mojang = mapped.group(2);
        }
        // the member keeps its name but the annotation spells its owner or descriptor in Yarn classes (Neruina's
        // Lnet/minecraft/block/BlockState;randomTick(...)): the refmap's owner and descriptor are the Mojang ones. Parts the annotation leaves out stay out
        boolean otherClasses = own.group(1) != null && !own.group(1).equals(mapped.group(1)) || own.group(3) != null && !own.group(3).equals(mapped.group(3));
        if (mojang.equals(own.group(2)) && !otherClasses) return spec;
        ctx.st.refmapSpellings++;
        // a 1.18.2 refmap names the vanilla Random parameters of the time; 1.19 made every one of them a RandomSource (Random1182Pass does the same for
        // the annotations it can read, which a refmap value is not yet then)
        if (v.startsWith("Lnet/minecraft/") && v.contains(RANDOM_1182)) v = v.replace(RANDOM_1182, "Lnet/minecraft/util/RandomSource;");
        return v;
    }

    private static List<Object> mapEach(List<?> in, java.util.function.UnaryOperator<String> f) {
        List<Object> out = new ArrayList<>(in.size());
        for (Object o : in) out.add(o instanceof String s ? f.apply(s) : o);
        return out;
    }

    private static String mapClassName(String name, Ctx ctx) {
        String internal = name.replace('.', '/');
        String r = ctx.t.classes.get(internal);
        if (r == null && ctx.st.library != null) {
            String moved = ctx.st.library.apply(internal);
            if (!moved.equals(internal)) r = moved;
        }
        if (r != null && !r.startsWith("org/kylebeep/")) {
            ctx.st.stringsMoved++;
            return name.indexOf('/') >= 0 ? r : r.replace('/', '.');
        }
        return name;
    }

    private static final Pattern DOTTED_TARGET = Pattern.compile("^([A-Za-z0-9_$]+(?:/[A-Za-z0-9_$]+)+)\\.([A-Za-z0-9_$<>]+)((?:\\(|:).*)?$");

    /**
     * An @At target: {@code Lowner;name(desc)} like every member spec, or the unreferenced dev form {@code pkg/Owner.name(desc)}. In the second form a Forge
     * owner moves like Forge classes do ({@code net/minecraftforge/registries/GameData} to NeoForge's package), then the member rules apply. Mixin drops all
     * whitespace of a member spec before parsing it, and mods rely on that ({@code "net/minecraftforge/registries/GameData. vanillaSnapshot()V"}, AE2's
     * early start-up hook): the spec is read the same way, else the owner kept the Forge package and the injection silently matched nothing.
     */
    static String mapAtTarget(String spec, Ctx ctx) {
        if (spec.chars().anyMatch(Character::isWhitespace)) spec = spec.replaceAll("\\s", "");
        Matcher d = DOTTED_TARGET.matcher(spec);
        if (!d.matches()) return mapMember(spec, ctx);
        String owner = d.group(1);
        String moved = owner;
        if (owner.startsWith("net/minecraftforge/")) {
            if (owner.startsWith("net/minecraftforge/fml/")) moved = "net/neoforged/fml/" + owner.substring("net/minecraftforge/fml/".length());
            else if (owner.startsWith("net/minecraftforge/eventbus/")) moved = "net/neoforged/bus/" + owner.substring("net/minecraftforge/eventbus/".length());
            else moved = "net/neoforged/neoforge/" + owner.substring("net/minecraftforge/".length());
        }
        String r = mapMember("L" + moved + ";" + d.group(2) + (d.group(3) == null ? "" : d.group(3)), ctx);
        int semi = r.indexOf(';');
        if (!r.startsWith("L") || semi < 0) return spec;
        return r.substring(1, semi) + "." + r.substring(semi + 1);
    }

    /** {@code name}, {@code name(desc)ret}, {@code Lowner;name(desc)ret} or {@code Lowner;field:Ldesc;} with Mojang names. */
    private static String mapMember(String spec, Ctx ctx) {
        Matcher m = MEMBER.matcher(spec);
        if (!m.matches()) return spec;
        String ownerPart = m.group(1);
        String name = m.group(2);
        String rest = m.group(3) == null ? "" : m.group(3);
        String owner = ownerPart == null ? null : ownerPart.substring(1, ownerPart.length() - 1);
        String origName = name;
        // SRG names: 1.17+ m_123_ / f_123_, and 1.16's func_123_a / field_123_a (a 1.16.5 jar's refmap)
        if (name.length() > 3 && (name.charAt(1) == '_' || name.startsWith("func_") || name.startsWith("field_"))) {
            String mojang = ctx.srg.get(name);
            if (mojang != null) name = mojang;
        }
        String desc = rest;
        // a member a later Forge renamed, by the owner the string or the mixin names (forge-members.tsv)
        if (ctx.st.forgeMembers != null) {
            for (String o : owner != null ? List.of(owner) : ctx.targets) {
                String r = ctx.st.forgeMembers.rename(o, name, desc);
                if (r == null || r.equals(name)) continue;
                name = r;
                ctx.st.membersRenamed++;
                break;
            }
        }
        // member renames: the owner is the 1.20.1 class (annotation owner, or a mixin target)
        List<String> owners = new ArrayList<>();
        if (owner != null) owners.add(owner);
        else owners.addAll(ctx.targets);
        String renamed = null;
        for (String o : owners) {
            String d = descForLookup(desc);
            String r = ctx.t.renamedMember(o, name, d);
            if (!r.equals(name)) {
                renamed = r;
                break;
            }
            // targets were already moved by the class table: look for the old owner too
        }
        if (renamed == null) {
            for (String o : owners) {
                for (var e : ctx.t.classes.entrySet()) {
                    if (e.getValue().equals(o)) {
                        String r = ctx.t.renamedMember(e.getKey(), name, descForLookup(desc));
                        if (!r.equals(name)) renamed = r;
                    }
                }
                if (renamed != null) break;
            }
        }
        if (renamed != null) {
            name = renamed;
            ctx.st.membersRenamed++;
        }
        // a mixin of a class the layer stands in for whose target the class table already moved to the stand-in (1.16's HillsLayer is the layer's
        // RegionHillsLayer): the stand-in's code takes and calls stand-ins, so every class of its selectors and points is mapped, stand-ins included
        boolean standInTarget = !ctx.targets.isEmpty() && ctx.targets.stream().allMatch(c -> c.startsWith("org/kylebeep/"));
        String newOwner = owner;
        if (owner != null && standInTarget) {
            String c = ctx.t.classes.get(owner);
            if (c != null) newOwner = c;
            else if (owner.startsWith("net/minecraftforge/")) newOwner = ctx.forge.apply(owner);
        } else if (owner != null) {
            String c = ctx.t.classes.get(owner);
            // a class the layer stands in for keeps its name in strings, unless the stand-in is this mixin's target (1.19.2 LootTables is LegacyLootData):
            // Mixin rejects a selector naming another class than the target, which fails the whole mixin
            if (c != null && (!c.startsWith("org/kylebeep/") || ctx.targets.contains(c))) newOwner = c;
            else if (owner.startsWith("net/minecraftforge/")) newOwner = ctx.forge.apply(owner); // Mixin rejects a selector naming another class than the target
            else if (c == null && ctx.st.library != null) newOwner = ctx.st.library.apply(owner);
        }
        String newDesc = desc.isEmpty() ? desc : mapDescriptor(standInTarget ? mapAllClasses(desc, ctx.t) : desc, ctx.t, ctx.forge, ctx.st.library);
        String emulated = desc.startsWith("(") ? emulatedDescriptor(newOwner == null ? ctx.targets : List.of(newOwner), name, desc, ctx.t) : null;
        if (emulated != null) newDesc = emulated;
        String known = newDesc.startsWith("(") && newDesc.contains("Lnet/minecraftforge/") ? facadeDescriptor(newOwner == null ? ctx.targets : List.of(newOwner), name, newDesc, ctx.forge) : null;
        if (known != null) newDesc = known;
        if (newOwner != null && newOwner.equals(owner) && name.equals(origName) && newDesc.equals(desc)) return spec;
        ctx.st.stringsMoved++;
        return (newOwner == null ? "" : "L" + newOwner + ";") + name + newDesc;
    }

    /**
     * {@code desc} with the layer's facades of the Forge classes 1.21.1 lacks, when a row of {@code mixin-targets.tsv} knows the old method by it (the
     * registry and its manager that Forge's block callbacks were handed); null otherwise: a selector keeps those classes' own names.
     */
    private static String facadeDescriptor(java.util.Collection<String> owners, String name, String desc, java.util.function.UnaryOperator<String> forge) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < desc.length(); i++) {
            int semi = desc.charAt(i) == 'L' ? desc.indexOf(';', i) : -1;
            if (semi < 0) {
                out.append(desc.charAt(i));
                continue;
            }
            String cls = desc.substring(i + 1, semi);
            out.append('L').append(cls.startsWith("net/minecraftforge/") ? forge.apply(cls) : cls).append(';');
            i = semi;
        }
        String facades = out.toString();
        if (facades.equals(desc)) return null;
        for (String o : owners) if (org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.method(o, name, facades, List.of()) != null) return facades;
        return null;
    }

    /**
     * The descriptor of a method the layer puts back on a 1.21.1 class ({@code E} rows of {@code mixin-targets.tsv}) that {@code desc} names with every
     * class mapped, stand-ins included; null when there is none. A selector keeps a stand-in class's old name in its descriptor because no 1.21.1 method
     * takes the stand-in ({@link #mapDescriptor}); a method the layer adds takes it (1.16.5's per-sprite atlas step takes the layer's 1.16 sprite info),
     * and the selector with the old name matched nothing.
     */
    private static String emulatedDescriptor(java.util.Collection<String> owners, String name, String desc, Mc1201Tables t) {
        String all = null;
        for (String o : owners) {
            List<String> descs = org.kylebeep.legacyconnector.loader.transform.mixin1201.TargetRemap.emulated(o, name);
            if (descs.isEmpty()) continue;
            if (all == null) all = mapAllClasses(desc, t);
            for (String d : descs) if (d.equals(all)) return d;
            // a selector without the return type (name(args)) matches the emulated method's arguments
            int close = all.indexOf(')');
            if (close == all.length() - 1) for (String d : descs) if (d.startsWith(all)) return all;
        }
        return null;
    }

    /** {@code desc} with every class the class table maps renamed, stand-ins included. */
    private static String mapAllClasses(String desc, Mc1201Tables t) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            int semi = c == 'L' ? desc.indexOf(';', i) : -1;
            if (semi < 0) {
                out.append(c);
                i++;
                continue;
            }
            String cls = desc.substring(i + 1, semi);
            String r = t.classes.get(cls);
            out.append('L').append(r != null ? r : cls).append(';');
            i = semi + 1;
        }
        return out.toString();
    }

    private static String descForLookup(String rest) {
        if (rest.startsWith(":")) return rest.length() > 1 ? rest : ":*";
        int close = rest.indexOf(')');
        return rest.startsWith("(") && close > 0 ? rest : "*";
    }

    /**
     * Class names inside a descriptor that changed in Minecraft (not the compatibility classes that stand in for them in mod code), and Forge classes that
     * NeoForge carries under its own package (a selector of {@code tesselateBlock(..., Lnet/minecraftforge/client/model/data/ModelData;...)} names the
     * NeoForge class in 1.21.1's overload; a Forge class the layer stands in for keeps its name, no 1.21.1 method takes the stand-in).
     */
    private static String mapDescriptor(String desc, Mc1201Tables t, java.util.function.UnaryOperator<String> forge,
            java.util.function.UnaryOperator<String> library) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c == 'L') {
                int semi = desc.indexOf(';', i);
                if (semi < 0) {
                    out.append(desc, i, desc.length());
                    break;
                }
                String cls = desc.substring(i + 1, semi);
                String r = t.classes.get(cls);
                if (r == null && forge != null && cls.startsWith("net/minecraftforge/")) {
                    String n = forge.apply(cls);
                    if (n != null && n.startsWith("net/neoforged/")) r = n;
                }
                if (r == null && library != null) r = library.apply(cls);
                out.append('L').append(r != null && !r.startsWith("org/kylebeep/") ? r : cls).append(';');
                i = semi + 1;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    // ---- config -------------------------------------------------------------------------------------------------------------

    /**
     * A mixin config made harmless: no refmap (the annotations are Mojang-named), not required, injectors default to no requirement, and the mixin classes
     * in {@code dropped} (internal names) removed from its lists. Returns the original text when it is not a mixin config.
     */
    static String config(String json, Set<String> dropped, List<String> notes) {
        return config(json, dropped, Map.of(), notes);
    }

    /** {@link #config(String, Set, List)}, with the classes the layer made beside a listed mixin ({@code added}: original to copies) listed after it. */
    static String config(String json, Set<String> dropped, Map<String, List<String>> added, List<String> notes) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return json;
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("package") || !root.has("mixins") && !root.has("client") && !root.has("server")) return json;
            String pkg = root.get("package").getAsString().replace('.', '/') + "/";
            root.remove("refmap");
            root.addProperty("required", false);
            JsonObject injectors = root.has("injectors") && root.get("injectors").isJsonObject() ? root.getAsJsonObject("injectors") : new JsonObject();
            injectors.addProperty("defaultRequire", 0);
            root.add("injectors", injectors);
            for (String section : new String[] {"mixins", "client", "server"}) {
                if (!root.has(section) || !root.get(section).isJsonArray()) continue;
                JsonArray out = new JsonArray();
                for (JsonElement e : root.getAsJsonArray(section)) {
                    String internal = pkg + e.getAsString().replace('.', '/');
                    if (dropped.contains(internal)) {
                        if (notes != null) notes.add("Mixin " + internal + " dropped: its target class does not exist in Minecraft 1.21.1");
                        continue;
                    }
                    out.add(e);
                    for (String copy : added.getOrDefault(internal, List.of())) {
                        if (copy.startsWith(pkg)) out.add(copy.substring(pkg.length()).replace('/', '.'));
                    }
                }
                root.add(section, out);
            }
            return root.toString();
        } catch (RuntimeException e) {
            return json;
        }
    }

    /** A caught error goes through a local of its own, as javac does: Sinytra Connector's adapter needs an instruction behind every argument of a call. */
    static void throughLocal(MethodNode m) {
        int local = Math.max(m.maxLocals, Type.getArgumentsAndReturnSizes(m.desc) >> 2);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ASTORE, local));
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, local));
        m.maxLocals = local + 1;
    }
}
