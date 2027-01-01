package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Type;

/**
 * The graded policy of the soft link ({@link SoftLink1201}) for a call of a member 1.21.1 lacks, decided from the member's SHAPE (name, descriptor,
 * receiver) and where it is called from, never from the mod. Documented in docs/wiki/Legacy-1.20.1-Estimate.md ("Soft link policy").
 *
 * <ul>
 *   <li>{@link Treatment#FLUENT}: a builder-style method (non-static, answers the receiver's class): the receiver is returned, one note.</li>
 *   <li>{@link Treatment#NOOP}: a void method (notification, listener registration, setter), unless its name says it moves or destroys data.</li>
 *   <li>{@link Treatment#DEFAULT}: a pure query (getter-like name, at most three simple arguments) returning boolean, a number, a String, a
 *       collection, map, Optional, stream, iterator or a nullable reference: the empty/zero/null answer.</li>
 *   <li>{@link Treatment#THROW}: everything else (constructors, factories, state-changing calls that return a value, calls of a class that does
 *       not exist): a {@code SoftLinkException} naming the mod and the member, caught at the load boundary.</li>
 * </ul>
 */
public final class SoftShape1201 {
    public enum Treatment { FLUENT, NOOP, DEFAULT, THROW }

    /** What a DEFAULT answer is made of (the instructions are emitted by the soft link). */
    public enum Answer { ZERO, NULL, EMPTY_STRING, LIST, SET, MAP, OPTIONAL, STREAM, ITERATOR, VOID }

    public record Decision(Treatment treatment, Answer answer) {}

    /** Name prefixes of a query (the call reads, it changes nothing). */
    private static final List<String> QUERY = List.of("get", "is", "has", "can", "should", "contains", "find", "count", "size", "test", "matches",
            "query", "list", "peek", "lookup", "supports", "allows", "will", "was", "needs", "uses", "values",
            "keys", "entries", "iterator", "stream", "to", "as", "name", "id", "type", "state", "level", "world", "pos", "position", "size", "length");
    /** Name prefixes of a call whose omission loses or duplicates data: it is not given a quiet answer. */
    private static final List<String> DATA = List.of("write", "save", "store", "insert", "extract", "transfer", "shrink", "consume", "split",
            "grow", "give", "take", "drain", "fill", "commit", "flush", "serialize", "encode", "dump");
    /** Name prefixes of a factory: its non-null result is used by the caller. */
    private static final List<String> FACTORY = List.of("create", "new", "make", "build", "of", "from", "copy", "parse", "register", "wrap",
            "instance", "builder", "with", "decode", "load", "open", "supply", "generate", "produce", "spawn");
    private static final Set<String> SIMPLE_ARG = Set.of("java/lang/String", "net/minecraft/resources/ResourceLocation", "net/minecraft/core/BlockPos",
            "java/lang/Integer", "java/lang/Boolean", "java/lang/Long", "java/lang/Float", "java/lang/Double", "net/minecraft/core/Direction");

    private SoftShape1201() {}

    /**
     * @param name method name, {@code desc} its descriptor
     * @param fluent the call is non-static, the class exists and the result is a supertype of the receiver (the caller worked that out)
     * @param construction the caller is a constructor, static initializer or their lambdas
     * @param classExists the owner class exists (a call on a class 1.21.1 lacks always throws)
     */
    public static Decision decide(String name, String desc, boolean fluent, boolean construction, boolean classExists) {
        Type r = Type.getReturnType(desc);
        name = withoutModPrefix(name);
        if (fluent) return new Decision(Treatment.FLUENT, Answer.VOID);
        if (!classExists || name.equals("<init>") || name.equals("<clinit>")) return new Decision(Treatment.THROW, Answer.VOID);
        boolean data = startsWithAny(name, DATA);
        if (r.getSort() == Type.VOID) return data ? new Decision(Treatment.THROW, Answer.VOID) : new Decision(Treatment.NOOP, Answer.VOID);
        if (data || startsWithAny(name, FACTORY)) return new Decision(Treatment.THROW, Answer.VOID);
        boolean query = startsWithAny(name, QUERY) && simpleArgs(desc);
        boolean primitive = r.getSort() != Type.OBJECT && r.getSort() != Type.ARRAY;
        // the one quiet case that does not depend on the name: a primitive answer while the mod constructs itself (as before)
        if (primitive) return query || construction ? new Decision(Treatment.DEFAULT, Answer.ZERO) : new Decision(Treatment.THROW, Answer.VOID);
        if (!query) return new Decision(Treatment.THROW, Answer.VOID);
        if (r.getSort() == Type.ARRAY) return new Decision(Treatment.DEFAULT, Answer.NULL);
        return new Decision(Treatment.DEFAULT, answerOf(r.getInternalName()));
    }

    /**
     * The name without the mod prefix that mixin accessor and invoker interfaces put in front ({@code byg_getReplaceableBlocks},
     * {@code modid$getFoo}): the rest is what the member does. A name without such a prefix, or whose rest is not a known verb, stays as it is.
     */
    static String withoutModPrefix(String name) {
        int cut = -1;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '_' || c == '$') {
                cut = i;
                break;
            }
            if (!(Character.isLowerCase(c) || Character.isDigit(c))) return name;
        }
        if (cut <= 0 || cut == name.length() - 1) return name;
        String rest = name.substring(cut + 1);
        return startsWithAny(rest, QUERY) || startsWithAny(rest, DATA) || startsWithAny(rest, FACTORY) ? rest : name;
    }

    static Answer answerOf(String internalName) {
        return switch (internalName) {
            case "java/lang/String", "java/lang/CharSequence" -> Answer.EMPTY_STRING;
            case "java/util/Collection", "java/util/List", "java/lang/Iterable", "java/util/SequencedCollection" -> Answer.LIST;
            case "java/util/Set" -> Answer.SET;
            case "java/util/Map" -> Answer.MAP;
            case "java/util/Optional" -> Answer.OPTIONAL;
            case "java/util/stream/Stream" -> Answer.STREAM;
            case "java/util/Iterator" -> Answer.ITERATOR;
            default -> Answer.NULL;
        };
    }

    static boolean startsWithAny(String name, List<String> prefixes) {
        for (String p : prefixes) {
            if (name.startsWith(p) && (name.length() == p.length() || !Character.isLowerCase(name.charAt(p.length())))) return true;
        }
        return false;
    }

    /** At most three arguments, each primitive or a simple value type. */
    static boolean simpleArgs(String desc) {
        Type[] args = Type.getArgumentTypes(desc);
        if (args.length > 3) return false;
        for (Type a : args) {
            if (a.getSort() == Type.OBJECT && !SIMPLE_ARG.contains(a.getInternalName())) return false;
            if (a.getSort() == Type.ARRAY) return false;
        }
        return true;
    }
}
