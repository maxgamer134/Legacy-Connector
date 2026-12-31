package org.kylebeep.legacyconnector.mixinplugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.injection.selectors.ElementNode;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelector;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorDynamic;
import org.spongepowered.asm.mixin.injection.selectors.MatchResult;
import org.spongepowered.asm.mixin.injection.selectors.TargetSelector;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;

/**
 * Mixin's selector {@code @legacyconnector:lambda(name|descriptor|print|rank|twins)}, which the loader writes for a translated hook into a lambda of a game
 * class ({@code LambdaPrints}): the lambda is found in the class that is really loaded by what it does. Its number is only the compiler's count and differs
 * between NeoForge builds, and between the development jar and a player's game. When no lambda can be told, the hook is refused and the log says so; it
 * never goes into another lambda that merely has the number.
 */
@ITargetSelectorDynamic.SelectorId(namespace = "legacyconnector", value = "lambda")
public final class LambdaSelector implements ITargetSelectorDynamic {
    /** Mixin config, mixin and lambda of every refused hook, for the problems report (recorded later: this runs inside a class transform). */
    static final Queue<String[]> REFUSED = new ConcurrentLinkedQueue<>();

    private static boolean registered;

    private final String text, desc;
    /** The method chosen; null when refused, or before there is a class to look at. */
    private final String chosen;

    private LambdaSelector(String text, String desc, String chosen) {
        this.text = text;
        this.desc = desc;
        this.chosen = chosen;
    }

    static synchronized void register() {
        if (registered) return;
        registered = true;
        TargetSelector.register(LambdaSelector.class, "legacyconnector");
    }

    /** Called by Mixin (reflection) once per hook, before any hook of the class is applied. */
    public static LambdaSelector parse(String input, ISelectorContext context) {
        String[] f = input.split("\\|");
        if (f.length != 5) return new LambdaSelector(input, "", null);
        ClassNode target = context != null && context.getMixin() instanceof MixinTargetContext c ? c.getTargetClassNode() : null;
        if (target == null) return new LambdaSelector(input, f[1], f[0]);
        String chosen = choose(target.methods, input);
        String where = "Mixin " + context.getMixin().getClassRef() + ": the lambda " + f[0] + " of " + target.name;
        if (chosen == null) {
            System.err.println("[LegacyConnector] " + where + " cannot be told from the others in this NeoForge build; the hook is not applied");
            REFUSED.add(new String[] {context.getMixin().getMixin().getConfig().getName(), context.getMixin().getClassRef(), target.name + "." + f[0] + f[1]});
            Object handler = context.getMethod();
            UnappliedHooks.TOLD.add(target.name + "." + (handler instanceof MethodNode m ? m.name : handler));
        } else if (!chosen.equals(f[0])) {
            System.out.println("[LegacyConnector] " + where + " is " + chosen + " in this NeoForge build; the hook follows it");
        }
        return new LambdaSelector(input, f[1], chosen);
    }

    /**
     * The lambda of {@code methods} that is the one the translation meant, or null. The only one of its method with the descriptor is it, whatever its body
     * (a build may have changed it). Of several, the one with the same print; of several with the same print, the one at the same place among as many.
     */
    static String choose(List<MethodNode> methods, String input) {
        String[] f = input.split("\\|");
        String stem = stem(f[0]), desc = f[1], print = f[2];
        int rank = Integer.parseInt(f[3]), twins = Integer.parseInt(f[4]);
        List<MethodNode> same = new ArrayList<>();
        for (MethodNode m : methods) if (m.desc.equals(desc) && stem != null && stem.equals(stem(m.name))) same.add(m);
        if (same.size() == 1) return same.get(0).name;
        same.removeIf(m -> !print(m).equals(print));
        if (same.size() == 1) return same.get(0).name;
        if (same.isEmpty() || same.size() != twins) return null;
        same.sort(Comparator.comparingInt(m -> Integer.parseInt(m.name.substring(stem.length()))));
        return same.get(rank).name;
    }

    private static String stem(String name) {
        if (!name.startsWith("lambda$")) return null;
        int end = name.length();
        while (end > 0 && Character.isDigit(name.charAt(end - 1))) end--;
        return end == name.length() || end < 2 || name.charAt(end - 1) != '$' ? null : name.substring(0, end);
    }

    private static String unnumbered(String name) {
        String stem = stem(name);
        return stem == null ? name : stem;
    }

    /** The same print as the loader's {@code LambdaPrints.print}: any change goes into both, and the index is written anew. */
    static String print(MethodNode m) {
        List<String> parts = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode c) parts.add(c.owner + "." + unnumbered(c.name) + c.desc);
            else if (i instanceof FieldInsnNode f) parts.add(f.owner + "." + f.name + ":" + f.desc);
            else if (i instanceof TypeInsnNode t) parts.add("t" + t.desc);
            else if (i instanceof LdcInsnNode l) parts.add("k" + l.cst);
            else if (i instanceof IntInsnNode n) parts.add("i" + n.operand);
            else if (i.getOpcode() >= Opcodes.ICONST_M1 && i.getOpcode() <= Opcodes.DCONST_1) parts.add("o" + i.getOpcode());
            else if (i instanceof InvokeDynamicInsnNode d) {
                parts.add(d.name + d.desc);
                for (Object arg : d.bsmArgs) {
                    if (arg instanceof Handle h) parts.add(h.getOwner() + "." + unnumbered(h.getName()) + h.getDesc());
                    else if (!(arg instanceof Type)) parts.add("k" + arg);
                }
            }
        }
        String[] sorted = parts.toArray(new String[0]);
        Arrays.sort(sorted);
        return Integer.toHexString(String.join("|", sorted).hashCode());
    }

    @Override
    public <TNode> MatchResult match(ElementNode<TNode> node) {
        return node != null && chosen != null && chosen.equals(node.getName()) && desc.equals(node.getDesc()) ? MatchResult.EXACT_MATCH : MatchResult.NONE;
    }

    @Override
    public ITargetSelector next() {
        return null;
    }

    @Override
    public ITargetSelector configure(Configure request, String... args) {
        return this;
    }

    @Override
    public ITargetSelector validate() {
        return this;
    }

    @Override
    public ITargetSelector attach(ISelectorContext context) {
        return this;
    }

    @Override
    public int getMinMatchCount() {
        return 0;
    }

    @Override
    public int getMaxMatchCount() {
        return 1;
    }

    @Override
    public String toString() {
        return "@legacyconnector:lambda(" + text + ")";
    }
}
