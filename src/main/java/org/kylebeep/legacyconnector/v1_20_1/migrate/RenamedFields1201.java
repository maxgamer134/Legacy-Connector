package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fields a later Minecraft renamed, looked up by the name the mod's version had: the field rows of the forward stages' {@code mc-members.tsv}, which the
 * loader applies to direct accesses and to mixin shadows, answer a lookup by name the same way. A 1.19.2 mod asks
 * {@code ServerStatusPinger$1} for the {@code ServerData} it captured ({@code val$p_105460_}, {@code val$data} now) in a static initializer
 * that throws when there is none. The name of a captured local is the compiler's: a recompiled development game has {@code val$serverData}, so where
 * the class lacks the row's name, the one captured local of the row's type is the field.
 */
public final class RenamedFields1201 {
    /** A field row: the old type's descriptor ({@code *} for any) and the new name. */
    private record Row(String type, String name) {}

    /** {@code owner.old name} (the owner as the host names it) to its rows, one list per stage. */
    private static volatile Map<String, List<Row>[]> rows;

    private RenamedFields1201() {}

    /** The field {@code owner} declares under a later name for {@code name}, or null when no row leads to one of a type that fits. */
    public static Field find(Class<?> owner, String name) {
        return find(owner, name, FieldAccessRows1201.callerStage());
    }

    static Field find(Class<?> owner, String name, int fromStage) {
        if (owner == null || name == null || !owner.getName().startsWith("net.minecraft.") && !owner.getName().startsWith("com.mojang.blaze3d.")) return null;
        String prefix = owner.getName().replace('.', '/') + ".";
        String now = name, type = "*";
        boolean listed = false;
        for (int stage = Math.max(0, fromStage); stage < FieldAccessRows1201.STAGES.size(); stage++) {
            List<Row>[] staged = rows().get(prefix + now);
            if (staged == null || staged[stage] == null) continue;
            if (staged[stage].stream().map(Row::name).distinct().count() != 1) return null;   // told apart by a type the lookup does not give
            Row row = staged[stage].get(0);
            listed = true;
            now = row.name();
            if (type.equals("*")) type = row.type();
        }
        // a row that keeps the name is for a captured local, which another compilation of the game names differently
        if (!listed || now.equals(name) && !now.startsWith("val$")) return null;
        try {
            Field field = declared(owner, now, type);
            if (!type.equals("*") && (type.length() == 1 || field.getType().isPrimitive() ? !type.equals(field.getType().descriptorString())
                    : !FieldAccessRows1201.fits(field.getType(), type))) return null;
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Field declared(Class<?> owner, String name, String type) throws NoSuchFieldException {
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            if (!name.startsWith("val$") || type.equals("*")) throw e;
            Field only = null;
            for (Field f : owner.getDeclaredFields()) {
                if (!f.isSynthetic() || !f.getName().startsWith("val$") || !f.getType().descriptorString().equals(type)) continue;
                if (only != null) throw e;   // two locals of the type: nothing tells which one is meant
                only = f;
            }
            if (only == null) throw e;
            return only;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, List<Row>[]> rows() {
        Map<String, List<Row>[]> r = rows;
        if (r != null) return r;
        int unread = FieldAccessRows1201.unread();
        Map<String, List<Row>[]> map = new HashMap<>();
        Map<String, String> classes = new HashMap<>();   // a class of the stage at hand to its host name
        int stages = FieldAccessRows1201.STAGES.size();
        for (int i = stages - 1; i >= 0; i--) {
            String dir = FieldAccessRows1201.STAGES.get(i)[0];
            Map<String, String> own = new HashMap<>();
            for (String[] p : FieldAccessRows1201.table(dir, "mc-classes.tsv")) {
                // as the loader reads the table: a hand row wins over a generated one
                if (p.length > 1 && !(p.length > 2 && p[2].equals("gen") && own.containsKey(p[0]))) own.put(p[0], classes.getOrDefault(p[1], p[1]));
            }
            classes.putAll(own);
            for (String[] p : FieldAccessRows1201.table(dir, "mc-members.tsv")) {
                if (p.length < 4 || !p[2].startsWith(":")) continue;
                List<Row>[] staged = map.computeIfAbsent(classes.getOrDefault(p[0], p[0]) + "." + p[1], k -> new List[stages]);
                if (staged[i] == null) staged[i] = new java.util.ArrayList<>();
                staged[i].add(new Row(hostType(p[2].substring(1), classes), p[3].trim()));
            }
        }
        if (unread == FieldAccessRows1201.unread()) rows = map;
        return map;
    }

    private static String hostType(String desc, Map<String, String> classes) {
        int at = desc.indexOf('L');
        if (at < 0 || !desc.endsWith(";")) return desc;
        String name = desc.substring(at + 1, desc.length() - 1);
        return desc.substring(0, at + 1) + classes.getOrDefault(name, name) + ";";
    }
}
