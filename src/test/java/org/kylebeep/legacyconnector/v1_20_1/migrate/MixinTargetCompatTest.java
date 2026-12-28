package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** Every helper the rows of {@code mixin-targets.tsv} name exists in its class of the migrate package with the descriptor the wrapper will call. */
class MixinTargetCompatTest {
    @Test
    void helpersNamedByTheTableExist() throws Exception {
        List<String> lines = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"));
        java.util.Map<String, String> standIns = standIns();
        int helpers = 0;
        for (String line : lines) {
            if (!line.startsWith("M\t")) continue;
            String[] f = line.split("\t", -1);
            Type[] oldArgs = Type.getArgumentTypes(f[4 - 1]);
            Type[] newArgs = Type.getArgumentTypes(f[4]);
            String[] tokens = f[5].split(",");
            for (int p = 0; p < tokens.length; p++) {
                int at = tokens[p].indexOf('@');
                if (at < 0) continue;
                String method = tokens[p].substring(tokens[p].lastIndexOf('.') + 1, at);
                String arg = tokens[p].substring(at + 1);
                String desc = arg.isEmpty() ? "()" + oldArgs[p].getDescriptor()
                        // the target instance, or a value whose type is a library's
                        : arg.equals("this") || arg.endsWith(":object") ? "(Ljava/lang/Object;)" + oldArgs[p].getDescriptor()
                        : "(" + newArgsOf(newArgs, arg) + ")" + oldArgs[p].getDescriptor();
                // a selector keeps an old class the layer replaces by a stand-in; the wrapper then calls the helper with the stand-in
                String standIn = desc.substring(0, desc.indexOf(')') + 1) + standIn(standIns, oldArgs[p]);
                assertTrue(exists(helperClass(tokens[p]), method, desc) || exists(helperClass(tokens[p]), method, standIn),
                        "helper " + method + desc + " of row " + f[2] + f[3]);
                helpers++;
            }
            if (f.length > 7) {
                for (String flag : f[7].split(",")) {
                    if (!flag.startsWith("cancel=")) continue;
                    String tok = flag.substring(7);
                    int at = tok.indexOf('@');
                    String method = tok.substring(tok.lastIndexOf('.', at) + 1, at);
                    String desc = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;" + newArgs[Integer.parseInt(tok.substring(at + 1))].getDescriptor() + ")V";
                    assertTrue(exists(helperClass(tok), method, desc), "cancel hook " + method + desc + " of row " + f[2] + f[3]);
                }
            }
        }
        assertTrue(helpers > 10, "helpers checked: " + helpers);
        assertEquals(0.0F, MixinTargetCompat.colorRed(0xFF00FFFF), 0.0F);
        assertEquals(1.0F, MixinTargetCompat.colorAlpha(0xFF000000), 0.0F);
    }

    @Test
    void helpersOfTheCapturedLocalsRowsExist() throws Exception {
        int helpers = 0;
        for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"))) {
            if (!line.startsWith("Y\t")) continue;
            String[] f = line.split("\t", -1);
            Type[] params = Type.getArgumentTypes(f[3]), olds = Type.getArgumentTypes(f[4]), news = Type.getArgumentTypes(f[5]);
            String[] sources = f[6].split(",");
            assertEquals(olds.length, sources.length, line);
            for (int i = 0; i < sources.length; i++) {
                int at = sources[i].indexOf('@');
                if (at < 0) {
                    assertEquals(olds[i], news[Integer.parseInt(sources[i])], line);
                    continue;
                }
                StringBuilder d = new StringBuilder("(");
                if (at < sources[i].length() - 1) {
                    for (String n : sources[i].substring(at + 1).split("\\+")) d.append(n.startsWith("p") ? params[Integer.parseInt(n.substring(1))] : news[Integer.parseInt(n)]);
                }
                String method = sources[i].substring(sources[i].lastIndexOf('.', at) + 1, at);
                assertTrue(exists(helperClass(sources[i]), method, d.append(')').append(olds[i].getDescriptor()).toString()), method + d + " of " + line);
                helpers++;
            }
        }
        assertTrue(helpers >= 5, "helpers checked: " + helpers);
    }

    /** Old classes the forward class tables replace by a layer class (a stand-in), old name to stand-in. */
    private static java.util.Map<String, String> standIns() throws java.io.IOException {
        java.util.Map<String, String> out = new java.util.HashMap<>();
        try (var dirs = Files.list(Path.of("loader/src/main/resources/legacyconnector/forward"))) {
            for (Path dir : (Iterable<Path>) dirs::iterator) {
                Path table = dir.resolve("mc-classes.tsv");
                if (!Files.isRegularFile(table)) continue;
                for (String row : Files.readAllLines(table)) {
                    String[] c = row.split("\t");
                    if (c.length >= 2 && !row.startsWith("#") && c[1].startsWith("org/kylebeep/")) out.putIfAbsent(c[0], c[1]);
                }
            }
        }
        return out;
    }

    private static String standIn(java.util.Map<String, String> standIns, Type type) {
        if (type.getSort() == Type.ARRAY) return "[".repeat(type.getDimensions()) + standIn(standIns, type.getElementType());
        if (type.getSort() != Type.OBJECT) return type.getDescriptor();
        String to = standIns.get(type.getInternalName());
        return to == null ? type.getDescriptor() : "L" + to + ";";
    }

    /** The descriptors of the new parameters a helper takes: {@code N}, or {@code N+M+...} for several. */
    private static String newArgsOf(Type[] newArgs, String arg) {
        StringBuilder d = new StringBuilder();
        for (String n : arg.split("\\+")) d.append(newArgs[Integer.parseInt(n.trim())].getDescriptor());
        return d.toString();
    }

    private static Class<?> helperClass(String token) throws ClassNotFoundException {
        int at = token.indexOf('@');
        String cls = token.substring(0, token.lastIndexOf('.', at));
        return Class.forName(cls.contains("/") ? cls.replace('/', '.') : MixinTargetCompat.class.getPackageName() + "." + cls, false,
                MixinTargetCompat.class.getClassLoader());   // only its methods are read: no static setup, which needs the game's registries
    }

    private static boolean exists(Class<?> owner, String name, String desc) {
        for (var m : owner.getDeclaredMethods()) if (m.getName().equals(name) && Type.getMethodDescriptor(m).equals(desc)) return true;
        return false;
    }

    @Test
    void aHookedRarityCountsOnlyWhenAHookChangedIt() {
        var common = net.minecraft.world.item.Rarity.COMMON;
        var rare = net.minecraft.world.item.Rarity.RARE;
        var epic = net.minecraft.world.item.Rarity.EPIC;
        assertEquals(common, OverrideHooks1201.enchantedRarity(common, false));
        assertEquals(rare, OverrideHooks1201.enchantedRarity(common, true));
        assertEquals(epic, OverrideHooks1201.enchantedRarity(rare, true));
        assertEquals(epic, OverrideHooks1201.changed(epic, common, common), "what a 1.21.1 mod answered stays");
        assertEquals(rare, OverrideHooks1201.changed(epic, common, rare));
        assertEquals(epic, OverrideHooks1201.changed(epic, common, null));
    }

    @Test
    void anArmourTextureTextThatNamesNoLocationKeepsTheOriginal() {
        Object original = net.minecraft.resources.Identifier.parse("minecraft:textures/models/armor/iron_layer_1.png");
        assertEquals("minecraft:textures/models/armor/iron_layer_1.png", MixinTargetCompat.locationText(original));
        assertEquals(net.minecraft.resources.Identifier.parse("m:a.png"), MixinTargetCompat.textLocation("m:a.png", original));
        assertEquals(original, MixinTargetCompat.textLocation("Not A Path", original));
        assertEquals(original, MixinTargetCompat.textLocation(null, original));
    }

    @Test
    void aCancelledCallbackAnswersTheStateOnlyWithoutAnAnswerOfItsOwn() {
        var open = new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object>("t", true);
        MixinTargetCompat.stateUnchanged(open, null);
        assertTrue(!open.isCancelled(), "a handler that did not cancel changes nothing");
        open.cancel();
        MixinTargetCompat.stateUnchanged(open, null);
        assertTrue(open.isCancelled());
    }

    @Test
    void aWrappedModelDrawKeepsTheColourOfEveryChannelTheHandlerLeavesAlone() {
        Object[] drawn = new Object[6];
        com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> game = args -> {
            System.arraycopy(args, 0, drawn, 0, 6);
            assertEquals(6, args.length);
            return null;
        };
        for (int v = 0; v < 256; v++) {
            int argb = v << 24 | (255 - v) << 16 | v << 8 | (v ^ 0x55);
            float r = MixinTargetCompat.colorRed(argb), g = MixinTargetCompat.colorGreen(argb), b = MixinTargetCompat.colorBlue(argb), a = MixinTargetCompat.colorAlpha(argb);
            MixinTargetCompat.modelDraw(game, argb).call("model", "pose", "buffer", 15, 10, r, g, b, a);
            assertEquals(argb, drawn[5]);
        }
        MixinTargetCompat.modelDraw(game, -1).call("model", "pose", "buffer", 15, 10, 1f, 1f, 1f, 0.4f);
        assertEquals(java.util.List.of("model", "pose", "buffer", 15, 10, 0x66FFFFFF), java.util.List.of(drawn));
    }
}
