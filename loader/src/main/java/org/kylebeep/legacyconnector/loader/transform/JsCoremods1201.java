package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Forge 1.20.1 JavaScript coremods ({@code META-INF/coremods.json} and the scripts it lists) on NeoForge 1.21.1's coremod engine. The engine
 * and the script format are the same; the names are not:
 *
 * <ul>
 *   <li>{@code net.minecraftforge.coremod.api.ASMAPI} is {@code net.neoforged.coremod.api.ASMAPI} (the script's first line failed with
 *       ClassNotFoundException before anything else ran);</li>
 *   <li>other Forge classes the script names (target classes, descriptors, {@code Java.type}) follow the bytecode's class renames, dotted
 *       or slashed;</li>
 *   <li>SRG member names ({@code m_46859_}, {@code f_46441_}) are Mojang names, the names the 1.21.1 runtime uses;</li>
 *   <li>{@code mapMethod}/{@code mapField} (SRG to runtime names) are gone with SRG: the name, now Mojang already, is used as is.</li>
 * </ul>
 */
final class JsCoremods1201 {
    /** A Minecraft class inside a descriptor ({@code (Lnet/minecraft/world/item/enchantment/Enchantment;)I}). */
    /** The value of a target's {@code methodDesc} ({@code 'methodDesc': '(I)V'}). */
    private static final Pattern TARGET_DESC = Pattern.compile("methodDesc['\"]?\\s*:\\s*['\"]([^'\"]*)");
    private static final Pattern MC_DESC = Pattern.compile("L(net/minecraft/[A-Za-z0-9_$/]+);");
    private static final Pattern FORGE_CLASS = Pattern.compile("net([./])minecraftforge\\1[A-Za-z0-9_$./]*[A-Za-z0-9_$]");
    private static final Pattern SRG = Pattern.compile("\\b(?:m_\\d+_|f_\\d+_|func_\\d+_[A-Za-z]+_?|field_\\d+_[A-Za-z]+_?)\\b");
    // the whole qualifier: TypeScript-compiled scripts call coremods_1.ASMAPI.mapMethod(...), and replacing only ASMAPI.mapMethod left
    // "coremods_1.(function ...)" behind, a syntax error that stopped the script (and every transformer in it) from loading
    private static final Pattern MAP_CALL = Pattern.compile("(?<![\\w$.])[A-Za-z_$][\\w$]*(?:\\s*\\.\\s*[A-Za-z_$][\\w$]*)*\\s*\\.\\s*map(?:Method|Field)\\s*\\(");

    private JsCoremods1201() {}

    /**
     * Appended to every translated coremod script: a METHOD transformer aimed at a Minecraft class first runs on a copy of the method, and is skipped
     * (logged) when the copy shows the classic break of a coremod written against older vanilla bytecode: a local slot it loads by number and hands
     * straight to its own call holds another type in this version (Twilight Forest 1.19.2's book title hook loaded the book's CompoundTag from slot 2,
     * where 1.21.1 keeps a WrittenBookContent: the VerifyError stopped the vanilla bootstrap of the whole pack). Only a mismatch the method itself
     * proves (every store to the slot has a known, different type) skips a transformer; so does a static call the patch adds right after an original
     * instruction whose value it takes, when the call wants a final JDK class and the instruction yields another type (Apotheosis 1.16.5's UUID hook in
     * {@code AttributeModifier.load}, where 1.21.1 has a DataResult), and an original instruction replaced by one whose value cannot be what the code after it
     * takes (Endergetic Expansion 1.14.4 puts its Feature in the place of the first static field {@code EndDragonFight.spawnNewGateway} reads, a
     * ResourceKey now), or a replaced {@code NEW} and constructor call that do not belong together. Anything else, or a failing check, runs it as before. The
     * coremod sandbox has no ASM analysis package, hence this narrow check in the script itself.
     */
    static final String GUARD = """

            ;(function () {
              if (typeof initializeCoreMod !== 'function') return;
              var lcOriginal = initializeCoreMod;
              var lcMethodNode = Java.type('org.objectweb.asm.tree.MethodNode');
              var lcArrayList = Java.type('java.util.ArrayList');
              var lcType = Java.type('org.objectweb.asm.Type');
              var lcIdentity = Java.type('java.util.IdentityHashMap');
              var lcInsn = Java.type('org.objectweb.asm.tree.InsnNode');
              var lcCall = Java.type('org.objectweb.asm.tree.MethodInsnNode');
              var lcVar = Java.type('org.objectweb.asm.tree.VarInsnNode');
              function lcLog(text, level) {
                try { Java.type('net.neoforged.coremod.api.ASMAPI').log(level || 'WARN', text); } catch (e) { print(text); }
              }
              function lcIsCall(op) { return op >= 182 && op <= 185; }
              function lcReal(insns, i, step) { while (i >= 0 && i < insns.length && insns[i].getOpcode() < 0) i += step; return i; }
              function lcStored(insns, before, slot) {
                var out = [];
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (!before.containsKey(n) || n.getOpcode() !== 58 || n['var'] !== slot) continue;
                  var j = lcReal(insns, i - 1, -1);
                  if (j < 0) return [];
                  var p = insns[j], t = null, op = p.getOpcode();
                  if (op === 192) t = p.desc;
                  else if (lcIsCall(op)) { var r = lcType.getReturnType(p.desc); if (r.getSort() === lcType.OBJECT) t = r.getInternalName(); }
                  else if (op === 180 || op === 178) { var f = lcType.getType(p.desc); if (f.getSort() === lcType.OBJECT) t = f.getInternalName(); }
                  if (t === null) return [];
                  if (out.indexOf(t) < 0) out.push(t);
                }
                return out;
              }
              // the type an original instruction leaves on the stack (a call's return, a cast, a field read), or null when it is not that simple
              function lcProduced(p) {
                var op = p.getOpcode();
                if (op === 192) return String(p.desc);
                if (lcIsCall(op)) { var r = lcType.getReturnType(p.desc); return r.getSort() === lcType.OBJECT ? r.getInternalName() : null; }
                if (op === 180 || op === 178) { var f = lcType.getType(p.desc); return f.getSort() === lcType.OBJECT ? f.getInternalName() : null; }
                return null;
              }
              // final JDK classes: no other type can stand for them, so a different value type proves the mismatch
              var lcFinal = ['java/util/UUID', 'java/lang/String', 'java/lang/Integer', 'java/lang/Long', 'java/lang/Float', 'java/lang/Double',
                             'java/lang/Boolean', 'java/lang/Short', 'java/lang/Byte', 'java/lang/Character'];
              // a call the patch added right after an original instruction, taking that instruction's value as its only argument: in 1.21.1 the value
              // is another type (Apotheosis 1.16.5 wraps the UUID AttributeModifier.load read from the tag; 1.21.1 stores a DataResult there)
              function lcStackMismatch(m, before) {
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || !lcIsCall(n.getOpcode()) || n.getOpcode() !== 184) continue;
                  var args = lcType.getArgumentTypes(n.desc);
                  if (args.length !== 1 || args[0].getSort() !== lcType.OBJECT) continue;
                  var want = args[0].getInternalName();
                  if (lcFinal.indexOf(want) < 0) continue;
                  var j = lcReal(insns, i - 1, -1);
                  if (j < 0 || !before.containsKey(insns[j])) continue;
                  var got = lcProduced(insns[j]);
                  if (got !== null && got !== want) return 'the value it passes to ' + n.owner + '.' + n.name + ' is a ' + got + ' here, not a ' + want;
                }
                return null;
              }
              function lcMismatch(m, before) {
                var params = (lcType.getArgumentsAndReturnSizes(m.desc) >> 2) - ((m.access & 8) !== 0 ? 1 : 0);
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || n.getOpcode() !== 25 || n['var'] < params) continue;
                  var j = lcReal(insns, i + 1, 1);
                  if (j >= insns.length || before.containsKey(insns[j]) || !lcIsCall(insns[j].getOpcode())) continue;
                  var args = lcType.getArgumentTypes(insns[j].desc);
                  if (args.length === 0 || args[args.length - 1].getSort() !== lcType.OBJECT) continue;
                  var want = args[args.length - 1].getInternalName();
                  if (want === 'java/lang/Object') continue;
                  var stored = lcStored(insns, before, n['var']);
                  // a subclass of the type the hook takes is that type (ClientLevel for Level); the slot-type guard's table lists them
                  var subs = typeof lcSubtypeTable !== 'undefined' ? lcSubtypeTable[want] : null;
                  var fits = stored.length > 0 && subs != null;
                  for (var s = 0; fits && s < stored.length; s++) if (subs.indexOf(stored[s]) < 0) fits = false;
                  if (fits) continue;
                  if (stored.length > 0 && stored.indexOf(want) < 0) return 'local slot ' + n['var'] + ' holds ' + stored.join('/') + ' here, the patch passes it as ' + want;
                }
                return null;
              }
              // the layer types a hook may name that have a conversion from the vanilla value (CoremodHookBridges1201.CONVERSIONS): a static hook
              // call with only these gets the vanilla-typed overload the loader added to the hook class
              var lcLayerTypes = [['Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;', 'Lnet/minecraft/world/item/enchantment/Enchantment;']];
              function lcVanillaDesc(desc) {
                var d = String(desc);
                for (var i = 0; i < lcLayerTypes.length; i++) {
                  if (d.indexOf('[' + lcLayerTypes[i][0]) >= 0) return null;
                  d = d.split(lcLayerTypes[i][0]).join(lcLayerTypes[i][1]);
                }
                return d.indexOf('Lorg/kylebeep/legacyconnector/') >= 0 ? null : d;
              }
              function lcRedirectable(n) {
                return n.getOpcode() === 184 && String(n.owner).indexOf('org/kylebeep/legacyconnector/') !== 0 && lcVanillaDesc(n.desc) !== null;
              }
              // a call the patch added that takes or returns one of the layer's own types and cannot be pointed at a vanilla-typed overload: vanilla
              // code never holds those types, so on a Minecraft class the patch cannot be right
              function lcLayerCall(m, before) {
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || !lcIsCall(n.getOpcode())) continue;
                  if (String(n.desc).indexOf('Lorg/kylebeep/legacyconnector/') >= 0 && !lcRedirectable(n)) return n.owner + '.' + n.name + n.desc;
                }
                return null;
              }
              // the static hook calls the patch added: to the hook's vanilla-typed overload (it converts to the layer types and calls the hook)
              function lcRedirect(m, before) {
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || !lcIsCall(n.getOpcode())) continue;
                  if (String(n.desc).indexOf('Lorg/kylebeep/legacyconnector/') >= 0 && lcRedirectable(n)) n.desc = lcVanillaDesc(n.desc);
                }
              }
              // EntityModel.renderToBuffer took the colour as four floats in 1.20.1 and takes one packed ARGB int in 1.21.1; the converter points a
              // patch's anchor at the 1.21.1 call. A static hook the patch put right before the call took the alpha float and answered a new one
              // (fading an entity): it gets the packed colour's alpha and puts its answer back. Any other code the patch put there was written for
              // the floats and cannot run on the int: the patch is undone (returns the reason).
              var lcPackedRender = '(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V';
              var lcPackedColor = 'org/kylebeep/legacyconnector/v1_20_1/migrate/PackedColor1201';
              function lcPackedAlpha(m, before, fix) {
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var c = insns[i];
                  if (!before.containsKey(c) || !lcIsCall(c.getOpcode()) || String(c.name) !== 'renderToBuffer' || String(c.desc) !== lcPackedRender) continue;
                  var j = lcReal(insns, i - 1, -1);
                  if (j < 0 || before.containsKey(insns[j])) continue;
                  var h = insns[j];
                  if (h.getOpcode() !== 184 || !(String(h.desc).indexOf('(F') === 0 && String(h.desc).slice(-2) === ')F')) {
                    return 'it changes the colour floats renderToBuffer took in 1.20.1; 1.21.1 passes one packed int';
                  }
                  if (!fix) continue;
                  var s = j;
                  while (s - 1 >= 0 && !before.containsKey(insns[s - 1])) s--;
                  m.instructions.insertBefore(insns[s], new lcInsn(89)); // DUP: the colour stays below for the repack
                  m.instructions.insertBefore(insns[s], new lcCall(184, lcPackedColor, 'alpha', '(I)F', false));
                  m.instructions.insert(h, new lcCall(184, lcPackedColor, 'withAlpha', '(IF)I', false));
                }
                return null;
              }
              // ---- an original instruction the patch replaced one for one (instr.set(old, new)): the new value has to fit where the old one went.
              // lcValueTypes (JsCoremods1201.valueTypes) lists for the types the script names every type a value of them can also be.
              function lcTypeName(t) {
                var sort = t.getSort();
                return sort === lcType.OBJECT ? String(t.getInternalName()) : sort === lcType.ARRAY ? String(t.getDescriptor()) : sort === lcType.VOID ? null : '#' + t.getDescriptor();
              }
              // what an instruction leaves on the stack: a class name, an array descriptor, '#I' for a primitive; null when it is not that simple
              function lcLeaves(n) {
                var op = n.getOpcode();
                if (op === 187 || op === 192) return String(n.desc);
                if (op === 178 || op === 180) return lcTypeName(lcType.getType(n.desc));
                if (lcIsCall(op)) return String(n.name) === '<init>' ? null : lcTypeName(lcType.getReturnType(n.desc));
                if (op === 18 && typeof n.cst === 'string') return 'java/lang/String';
                if (op >= 2 && op <= 8 || op === 16 || op === 17) return '#I';
                return null;
              }
              function lcHostType(t) { return /^(?:net\\/minecraft|net\\/neoforged|com\\/mojang|java)\\//.test(t); }
              // true when no value can be both: proven by the table or a final JDK class; an unknown type (a mod's own class) proves nothing
              function lcApart(a, b) {
                if (a === b || a === 'java/lang/Object' || b === 'java/lang/Object') return false;
                if (a.charAt(0) === '#' || b.charAt(0) === '#') return true;
                if (a.charAt(0) === '[' || b.charAt(0) === '[') {
                  var other = a.charAt(0) === '[' ? b : a;
                  return other.charAt(0) !== '[' && other !== 'java/lang/Cloneable' && other !== 'java/io/Serializable';
                }
                var table = typeof lcValueTypes !== 'undefined' ? lcValueTypes : {};
                if (table[a] && lcHostType(b)) return table[a].indexOf(b) < 0;
                if (table[b] && lcHostType(a)) return table[b].indexOf(a) < 0;
                // a final class: a mod's class is never one of it, and two of them are never the same
                return lcFinal.indexOf(a) >= 0 && lcFinal.indexOf(b) >= 0 || lcFinal.indexOf(a) >= 0 && !lcHostType(b) || lcFinal.indexOf(b) >= 0 && !lcHostType(a);
              }
              // [slots popped, slots pushed] of an instruction that goes on to the next one; null when it is not followed further
              function lcEffect(n) {
                var op = n.getOpcode(), t;
                if (op === 0 || op === 132) return [0, 0];
                if (op <= 8 || op >= 11 && op <= 13 || op === 16 || op === 17 || op === 21 || op === 23 || op === 25 || op === 187) return [0, 1];
                if (op === 9 || op === 10 || op === 14 || op === 15 || op === 22 || op === 24) return [0, 2];
                if (op === 18) return typeof n.cst === 'string' ? [0, 1] : null;
                if (op >= 46 && op <= 53) return [2, op === 47 || op === 49 ? 2 : 1];
                if (op >= 54 && op <= 58) return [op === 55 || op === 57 ? 2 : 1, 0];
                if (op >= 79 && op <= 86) return [op === 80 || op === 82 ? 4 : 3, 0];
                if (op === 87) return [1, 0];
                if (op === 88) return [2, 0];
                if (op >= 89 && op <= 95) return [[1, 2], [2, 3], [3, 4], [2, 4], [3, 5], [4, 6], [2, 2]][op - 89];
                if (op >= 96 && op <= 115) return op % 2 === 0 ? [2, 1] : [4, 2];
                if (op >= 116 && op <= 119) return op % 2 === 0 ? [1, 1] : [2, 2];
                if (op >= 120 && op <= 125) return op % 2 === 0 ? [2, 1] : [3, 2];
                if (op >= 126 && op <= 131) return op % 2 === 0 ? [2, 1] : [4, 2];
                if (op >= 133 && op <= 147) return [[1, 2], [1, 1], [1, 2], [2, 1], [2, 1], [2, 2], [1, 1], [1, 2], [1, 2], [2, 1], [2, 2], [2, 1], [1, 1], [1, 1], [1, 1]][op - 133];
                if (op === 148 || op === 151 || op === 152) return [4, 1];
                if (op === 149 || op === 150) return [2, 1];
                if (op >= 153 && op <= 158 || op === 198 || op === 199 || op === 194 || op === 195) return [1, 0];
                if (op >= 159 && op <= 166) return [2, 0];
                if (op === 167) return [0, 0];
                if (op === 176 || op === 191) return [1, 0];
                if (op >= 178 && op <= 181) {
                  t = lcType.getType(n.desc).getSize();
                  return op === 178 ? [0, t] : op === 179 ? [t, 0] : op === 180 ? [1, t] : [t + 1, 0];
                }
                if (op >= 182 && op <= 186) {
                  t = lcType.getArgumentsAndReturnSizes(n.desc);
                  return [(t >> 2) - (op === 184 || op === 186 ? 1 : 0), t & 3];
                }
                if (op >= 188 && op <= 190 || op === 192 || op === 193) return [1, 1];
                return null;
              }
              // the type the instruction that takes the value left by insns[i] needs: a name as of lcLeaves, 'java/lang/Object' when any object will do, null
              // when the value goes somewhere this does not follow (a local, a copy, a loop)
              function lcConsumer(m, insns, i) {
                var depth = 0;
                for (var steps = 0, k = i + 1; k < insns.length && steps < 400; k++, steps++) {
                  var n = insns[k], op = n.getOpcode();
                  if (op < 0) continue;
                  var e = lcEffect(n);
                  if (e === null) return null;
                  if (e[0] <= depth) {
                    depth += e[1] - e[0];
                    if (op === 167) { k = insns.indexOf(n.label); if (k < 0) return null; }
                    continue;
                  }
                  if (op === 87 || op === 88 || op === 193 || op === 198 || op === 199 || op === 165 || op === 166 || op === 194 || op === 195) return 'java/lang/Object';
                  if (op === 192) return String(n.desc);
                  if (op === 176) return lcTypeName(lcType.getReturnType(m.desc));
                  if (op === 191) return 'java/lang/Throwable';
                  if (op === 179) return lcTypeName(lcType.getType(n.desc));
                  if (op === 180) return String(n.owner);
                  if (op === 181) return depth === 0 ? lcTypeName(lcType.getType(n.desc)) : String(n.owner);
                  if (op >= 182 && op <= 186) {
                    var args = lcType.getArgumentTypes(n.desc), at = 0;
                    for (var a = args.length - 1; a >= 0; a--) {
                      if (at === depth) return lcTypeName(args[a]);
                      at += args[a].getSize();
                    }
                    return op === 184 || op === 186 || at !== depth ? null : String(n.owner);
                  }
                  return null;
                }
                return null;
              }
              // the constructor call that ends the object insns[i] (a NEW) starts, or the NEW a constructor call ends (step -1); -1 when there is none
              function lcPartner(insns, i, step) {
                var depth = 0;
                for (var k = i; k >= 0 && k < insns.length; k += step) {
                  var op = insns[k].getOpcode();
                  if (op === 187) depth++;
                  else if (op === 183 && String(insns[k].name) === '<init>') depth--;
                  if (depth === 0) return k;
                }
                return -1;
              }
              function lcOrder(m) {
                var out = [], list = m.instructions.toArray();
                for (var i = 0; i < list.length; i++) out.push(list[i]);
                return out;
              }
              // original: the method's instructions before the patch, in order (lcOrder)
              function lcReplaced(m, original, before) {
                var insns = lcOrder(m), at = new lcIdentity(), pairs = [];
                for (var i = 0; i < insns.length; i++) at.put(insns[i], i);
                for (var i = 0, last = -1, gone = []; i <= original.length; i++) {
                  if (i < original.length && !at.containsKey(original[i])) { if (original[i].getOpcode() >= 0) gone.push(original[i]); continue; }
                  var here = i < original.length ? at.get(original[i]) : insns.length, put = [];
                  for (var k = last + 1; gone.length > 0 && k < here; k++) if (insns[k].getOpcode() >= 0) put.push(k);
                  if (gone.length > 0 && put.length === gone.length) for (var k = 0; k < put.length; k++) if (!before.containsKey(insns[put[k]])) pairs.push([gone[k], put[k]]);
                  last = here;
                  gone = [];
                }
                for (var i = 0; i < pairs.length; i++) {
                  var old = pairs[i][0], where = pairs[i][1], now = insns[where], op = old.getOpcode(), from = where;
                  var isInit = op === 183 && String(old.name) === '<init>', nowInit = now.getOpcode() === 183 && String(now.name) === '<init>';
                  if (isInit && nowInit) {
                    var made = lcPartner(insns, where, -1);
                    if (made < 0) continue;
                    if (String(insns[made].desc) !== String(now.owner)) return 'it calls the constructor of ' + now.owner + ' on a new ' + insns[made].desc;
                    var own = false;
                    for (var k = made + 1; k < where; k++) if (insns[k].getOpcode() >= 0 && !before.containsKey(insns[k])) own = true;
                    if (own) continue;
                    var had = lcType.getArgumentTypes(old.desc), wants = lcType.getArgumentTypes(now.desc), differ = had.length !== wants.length;
                    for (var k = 0; !differ && k < had.length; k++) {
                      var h = lcTypeName(had[k]), w = lcTypeName(wants[k]);
                      differ = (h.charAt(0) === '#' || w.charAt(0) === '#') ? h !== w : lcApart(w, h);
                    }
                    if (differ) return 'the constructor of ' + now.owner + ' it calls takes ' + now.desc + ', the values here are ' + old.desc;
                    continue;
                  }
                  if (op !== 178 && op !== 180 && op !== 187 && !lcIsCall(op) || isInit) continue;
                  if (now.getOpcode() === 187) {
                    from = lcPartner(insns, where, 1);
                    if (from < 0) continue;
                    if (String(insns[from].owner) !== String(now.desc)) return 'it makes a new ' + now.desc + ' where the constructor called is that of ' + insns[from].owner;
                  } else if (op === 187) continue;
                  var had = lcLeaves(old), gives = lcLeaves(now);
                  if (had === null || gives === null || had.charAt(0) === '#' || had === gives) continue;
                  var wants = lcConsumer(m, insns, from);
                  if (wants !== null ? lcApart(gives, wants) : lcApart(gives, had)) {
                    return 'it puts a ' + gives.replace('#', 'primitive ') + ' in the place of a ' + had + (wants !== null ? ', used as a ' + wants : '');
                  }
                }
                return null;
              }
              function lcMark(methods) {
                var before = new lcIdentity();
                for (var k = 0; k < methods.size(); k++) {
                  var list = methods.get(k).instructions.toArray();
                  for (var i = 0; i < list.length; i++) before.put(list[i], true);
                }
                return before;
              }
              // NeoForge's coremod sandbox has no ClassNode: the class guard keeps a snapshot of what a class transformer may change (method copies,
              // the field and interface lists, the access flags), runs the transformer on the class itself and puts the snapshot back when the patch
              // added a call vanilla code cannot make
              function lcRestore(classNode, saved) {
                classNode.access = saved.access;
                classNode.interfaces.clear(); classNode.interfaces.addAll(saved.interfaces);
                classNode.fields.clear(); classNode.fields.addAll(saved.fields);
                classNode.methods.clear(); classNode.methods.addAll(saved.methods);
              }
              function lcClassGuard(key, target, transformer) {
                return function (classNode) {
                  var saved;
                  try {
                    saved = {access: classNode.access, interfaces: new lcArrayList(classNode.interfaces), fields: new lcArrayList(classNode.fields),
                             methods: new lcArrayList()};
                    for (var k = 0; k < classNode.methods.size(); k++) {
                      var m = classNode.methods.get(k);
                      var copy = new lcMethodNode(m.access, m.name, m.desc, m.signature, null);
                      m.accept(copy);
                      saved.methods.add(copy);
                    }
                  } catch (e) {
                    // the snapshot could not be taken: the transformer runs as it is
                    return transformer(classNode);
                  }
                  var before = lcMark(classNode.methods);
                  var orders = new lcIdentity();
                  for (var k = 0; k < classNode.methods.size(); k++) orders.put(classNode.methods.get(k), lcOrder(classNode.methods.get(k)));
                  var out;
                  try {
                    out = transformer(classNode);
                  } catch (e) {
                    // the patch failed half way on 1.21.1 code (an anchor it looks for is gone): the class goes back to its snapshot, unpatched
                    lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + classNode.name + ': it fails on the 1.21.1 class (' + e
                        + '); the code it patches has changed since 1.20.1');
                    lcRestore(classNode, saved);
                    return classNode;
                  }
                  var done = out ? out : classNode;
                  for (var k = 0; k < done.methods.size(); k++) {
                    var why = lcLayerCall(done.methods.get(k), before);
                    if (why !== null) {
                      lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + classNode.name + ': it adds a call to ' + why
                          + ', which this vanilla class cannot pass (its signature names a type the layer migrates in mod code)');
                      lcRestore(classNode, saved);
                      return classNode;
                    }
                    var unfit = null;
                    try {
                      if (orders.containsKey(done.methods.get(k))) unfit = lcReplaced(done.methods.get(k), orders.get(done.methods.get(k)), before);
                    } catch (e) {
                      // the check could not run: the patch stays
                    }
                    if (unfit !== null) {
                      lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + classNode.name + '.' + done.methods.get(k).name
                          + ': it was written for older vanilla bytecode (' + unfit + ')');
                      lcRestore(classNode, saved);
                      return classNode;
                    }
                  }
                  for (var k = 0; k < done.methods.size(); k++) lcRedirect(done.methods.get(k), before);
                  return out;
                };
              }
              // WorldLoader.load in 1.19-1.19.2: WorldDataSupplier.get(resources, packs) answered a pair of the world data and the registries the data
              // packs filled, and the server's resources were loaded with those. 1.21.1 loads the registries itself and get answers a DataLoadOutput; the
              // same two values are at hand once the dimensions are put in. A patch that hands the pair to a hook of its own right after that call
              // (DUP, static call; the hook adds to the registries) gets the old call there as an anchor, then a pair of those values in its place.
              // Any other patch is not touched: false, and nothing is changed for good (first run on a copy).
              var lcOldWorldData = '(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/world/level/DataPackConfig;)Lcom/mojang/datafixers/util/Pair;';
              function lcWorldData(target, m, transformer) {
                if (String(target['class']) !== 'net.minecraft.server.WorldLoader' || String(m.name) !== 'load') return false;
                var insns = m.instructions.toArray(), output = -1, layers = -1, at = null;
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i], j = lcReal(insns, i + 1, 1);
                  if (!lcIsCall(n.getOpcode()) || j >= insns.length || insns[j].getOpcode() !== 58) continue;
                  if (String(n.owner) === 'net/minecraft/server/WorldLoader$WorldDataSupplier' && String(n.name) === 'get') {
                    if (output >= 0) return false;
                    output = insns[j]['var'];
                  } else if (String(n.owner) === 'net/minecraft/core/LayeredRegistryAccess' && String(n.name) === 'replaceFrom') {
                    if (layers >= 0) return false;
                    layers = insns[j]['var'];
                    at = insns[j];
                  }
                }
                if (output < 0 || layers < 0) return false;
                var anchor = new lcCall(185, 'net/minecraft/server/WorldLoader$WorldDataSupplier', 'get', lcOldWorldData, true), end = new lcInsn(87);
                m.instructions.insert(at, end);
                m.instructions.insert(at, anchor);
                m.instructions.insert(at, new lcVar(25, layers));
                m.instructions.insert(at, new lcVar(25, output));
                var before = m.instructions.size();
                var out = transformer(m);
                if (out && out !== m || m.instructions.size() !== before + 2) return false;
                var dup = anchor.getNext(), hook = dup === null ? null : dup.getNext();
                if (dup === null || dup.getOpcode() !== 89 || hook === null || hook.getOpcode() !== 184 || hook.getNext() !== end) return false;
                if (String(hook.desc) !== '(Lcom/mojang/datafixers/util/Pair;)V') return false;
                m.instructions.set(anchor, new lcCall(184, 'org/kylebeep/legacyconnector/v1_19_2/migrate/WorldData1192', 'loaded',
                    '(Lnet/minecraft/server/WorldLoader$DataLoadOutput;Lnet/minecraft/core/LayeredRegistryAccess;)Lcom/mojang/datafixers/util/Pair;', false));
                return true;
              }
              function lcCopy(method) {
                var copy = new lcMethodNode(method.access, method.name, method.desc, method.signature, null);
                method.accept(copy);
                return copy;
              }
              function lcGuard(key, target, transformer) {
                return function (method) {
                  var copy, before, order;
                  try {
                    copy = new lcMethodNode(method.access, method.name, method.desc, method.signature, null);
                    method.accept(copy);
                    before = new lcIdentity();
                    order = lcOrder(copy);
                    for (var i = 0; i < order.length; i++) before.put(order[i], true);
                  } catch (e) {
                    // the copy could not be made: the transformer runs as it is
                    return transformer(method);
                  }
                  try {
                    transformer(copy);
                  } catch (e) {
                    var carried = false;
                    try { carried = lcWorldData(target, lcCopy(method), transformer); } catch (other) { /* the patch looks for something else too */ }
                    if (carried) {
                      lcWorldData(target, method, transformer);
                      lcLog('Legacy Connector: legacy coremod patch ' + key + ' of ' + target['class'] + '.' + method.name
                          + ' gets the world data and registries the 1.19.2 method had there', 'INFO');
                      return method;
                    }
                    // the patch fails on the 1.21.1 method, mostly because an instruction it anchors on is gone (a call whose signature changed:
                    // findFirstMethodCall returns null and insertBefore(null, ...) throws). The real method is untouched: it stays unpatched, and the
                    // failure is a warning naming the patch instead of a coremod error with a stack trace
                    lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + target['class'] + '.' + method.name
                        + ': it fails on the 1.21.1 method (' + e + '); the code it patches has changed since 1.20.1');
                    return method;
                  }
                  try {
                    var why = lcMismatch(copy, before);
                    if (why === null) why = lcStackMismatch(copy, before);
                    if (why === null) { var call = lcLayerCall(copy, before); if (call !== null) why = 'it adds a call to ' + call + ', a type vanilla code does not hold'; }
                    if (why === null) why = lcPackedAlpha(copy, before, false);
                    if (why === null) why = lcReplaced(copy, order, before);
                    if (why !== null) {
                      lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + target['class'] + '.' + method.name
                          + ': it was written for older vanilla bytecode (' + why + ')');
                      return method;
                    }
                  } catch (e) {
                    // the check could not run: the transformer runs as it is
                    return transformer(method);
                  }
                  var realBefore = new lcIdentity();
                  var real = method.instructions.toArray();
                  for (var i = 0; i < real.length; i++) realBefore.put(real[i], true);
                  var out = transformer(method);
                  lcRedirect(out ? out : method, realBefore);
                  lcPackedAlpha(out ? out : method, realBefore, true);
                  return out;
                };
              }
              initializeCoreMod = function () {
                var map = lcOriginal.apply(this, arguments);
                for (var key in map) {
                  var e = map[key];
                  // a vanilla method the patch targets that 1.21.1 lacks, moved to the 1.21.1 method with the same slots (coremod-targets.tsv)
                  if (e && e.target && e.target.type === 'METHOD' && typeof lcRetargets !== 'undefined') {
                    var moved = lcRetargets[String(e.target['class']).split('.').join('/') + '.' + e.target.methodName + e.target.methodDesc];
                    if (moved && moved.length > 3 && typeof e.transformer === 'function') {
                      // the 1.21.1 method keeps other slots there: the adapter runs the patch on the old code it was written for and carries over what it added
                      e.transformer = lcAdapters[moved[3]](key, moved, e.transformer, lcLog, lcGuard(key, e.target, e.transformer));
                      e.target = {type: 'METHOD', 'class': moved[0].split('/').join('.'), methodName: moved[1], methodDesc: moved[2]};
                      continue;
                    }
                    if (moved) {
                      lcLog('Legacy Connector: legacy coremod patch ' + key + ' of ' + e.target['class'] + '.' + e.target.methodName
                          + ' moved to ' + moved[0] + '.' + moved[1] + moved[2] + ' (the 1.21.1 method with the same slots)');
                      e.target['class'] = moved[0].split('/').join('.');
                      e.target.methodName = moved[1];
                      e.target.methodDesc = moved[2];
                    }
                  }
                  if (e && e.target && e.target.type === 'METHOD' && typeof e.transformer === 'function'
                      && String(e.target['class']).indexOf('net.minecraft.') === 0) {
                    e.transformer = lcGuard(key, e.target, e.transformer);
                  } else if (e && e.target && e.target.type === 'CLASS' && typeof e.transformer === 'function') {
                    // a class transformer may list mod and vanilla classes at once: only the vanilla ones are checked
                    e.transformer = (function (k, t, tf) {
                      var guarded = lcClassGuard(k, t, tf);
                      return function (classNode) { return String(classNode.name).indexOf('net/minecraft/') === 0 ? guarded(classNode) : tf(classNode); };
                    })(key, e.target, e.transformer);
                  }
                }
                return map;
              };
            })();
            """;

    /** The converted script with {@link #GUARD} appended. */
    static String guarded(String converted) {
        return converted + GUARD;
    }

    /**
     * The adapters a {@code coremod-targets.tsv} row can name (its seventh column), for a patch whose slot numbers and anchors are those of the old method.
     *
     * <p>{@code jigsaw-elements}: the loop over a pool's elements in the jigsaw assembler's {@code tryPlacingChildren}. Up to 1.15.2 a mod adds a static hook
     * {@code (List pieces, StructurePoolElement element)boolean} right after the loop takes its next element and goes on with the next one when the hook answers
     * true (an element that may stand once in a structure). The patch runs on that loop as 1.14.4 and 1.15.2 compiled it (the element in slot 27, a label
     * at the loop's head and after the store); the hook it added there is then called at the same place of the 1.21.1 loop, whatever slot holds the element
     * now. A patch that adds anything else is skipped and logged, and the method stays as it is.
     *
     * <p>{@code held-enchantment}: a method that takes the {@code Holder} of an enchantment where it took the enchantment. The value stands in the same
     * slot; each load of it the patch added is turned into the enchantment as translated code knows it, for the mod's hook it is passed to.
     * <p>{@code armor-absorb}: {@code Player.actuallyHurt}. Up to 1.20.1 {@code damage = getDamageAfterArmorAbsorb(source, damage)} stood there, and a mod
     * with an armour calculation of its own puts a static hook {@code (Player, DamageSource, float)float} in the call's place, with a return when no
     * damage is left. 1.21.1 subtracts the call's answer from the damage and notes the difference as the armour's reduction, so the hook takes the
     * call's place there, its answer not below 0. Any other patch of that method goes through the guard as before.
     */
    static final String ADAPTERS = """

            var lcAdapters = (function () {
              var N = 'org.objectweb.asm.tree.', Method = Java.type(N + 'MethodNode'), Insn = Java.type(N + 'InsnNode'), Var = Java.type(N + 'VarInsnNode');
              var Call = Java.type(N + 'MethodInsnNode'), Field = Java.type(N + 'FieldInsnNode'), TypeInsn = Java.type(N + 'TypeInsnNode');
              var Jump = Java.type(N + 'JumpInsnNode'), Label = Java.type(N + 'LabelNode'), Frame = Java.type(N + 'FrameNode'), List = Java.type(N + 'InsnList');
              var POOLS = 'net/minecraft/world/level/levelgen/structure/pools/', ELEMENT = POOLS + 'StructurePoolElement', PLACER = POOLS + 'JigsawPlacement$Placer';
              function oldElementLoop() {
                var m = new Method(1, 'tryPlacingChildren', '()V', null, null), c = m.instructions;
                var head = new Label(), body = new Label(), place = new Label(), end = new Label();
                var add = [new Var(25, 10), new Call(185, 'java/util/Iterator', 'hasNext', '()Z', true), new Jump(153, end),
                           new Var(25, 25), new Call(185, 'java/util/List', 'iterator', '()Ljava/util/Iterator;', true), new Var(58, 26),
                           head, new Frame(3, 0, null, 0, null), new Var(25, 26), new Call(185, 'java/util/Iterator', 'hasNext', '()Z', true), new Jump(153, end),
                           new Var(25, 26), new Call(185, 'java/util/Iterator', 'next', '()Ljava/lang/Object;', true), new TypeInsn(192, ELEMENT), new Var(58, 27),
                           body, new Var(25, 27), new Field(178, POOLS + 'EmptyPoolElement', 'INSTANCE', 'L' + POOLS + 'EmptyPoolElement;'), new Jump(166, place),
                           new Jump(167, end), place, new Frame(3, 0, null, 0, null), new Jump(167, head), end, new Frame(3, 0, null, 0, null), new Insn(177)];
                for (var i = 0; i < add.length; i++) c.add(add[i]);
                return {method: m, nodes: add, head: head, body: body, stored: add[14]};
              }
              // the hook call the patch added, or the reason it cannot be carried over
              function elementHook(old) {
                var list = old.method.instructions.toArray(), added = [], at = -1;
                for (var i = 0, kept = 0; i < list.length; i++) {
                  if (kept < old.nodes.length && list[i] === old.nodes[kept]) { kept++; continue; }
                  if (list[i].getOpcode() < 0) continue;
                  if (at < 0) at = kept;
                  if (at !== kept) return 'it adds code in more than one place';
                  added.push(list[i]);
                }
                if (kept < old.nodes.length) return 'it changes the loop itself';
                if (added.length === 0) return 'it adds nothing to the loop over the elements';
                // after the store (14), before or after the label that follows it (15)
                var ops = added.map(function (n) { return n.getOpcode(); }).join(' ');
                if (at !== 15 && at !== 16 || ops !== '25 180 25 184 153 167' && ops !== '25 180 25 184 154') return 'it adds other code than a check of the element';
                var hook = added[3], skip = added[added.length - 1];
                if (added[0]['var'] !== 0 || String(added[1].name) !== 'pieces' || added[2]['var'] !== 27) return 'its check takes other values';
                if (String(hook.desc) !== '(Ljava/util/List;L' + ELEMENT + ';)Z') return 'its check is ' + hook.owner + '.' + hook.name + hook.desc;
                if (skip.label !== old.head || added.length === 6 && added[4].label !== old.body) return 'its check does not go on with the next element';
                return hook;
              }
              var PLAYER = 'net/minecraft/world/entity/player/Player', SOURCE = 'net/minecraft/world/damagesource/DamageSource';
              function isArmorCall(n) {
                return n.getOpcode() === 182 && String(n.name) === 'getDamageAfterArmorAbsorb' && String(n.owner) === PLAYER && String(n.desc) === '(L' + SOURCE + ';F)F';
              }
              // the hook a patch put in the place of the armour call of the old method, or null when it does something else
              function armorHook(transformer) {
                var m = new Method(4, 'actuallyHurt', '(L' + SOURCE + ';F)V', null, null), load = [new Var(25, 0), new Var(25, 1), new Var(23, 2)];
                for (var i = 0; i < load.length; i++) m.instructions.add(load[i]);
                m.instructions.add(new Call(182, PLAYER, 'getDamageAfterArmorAbsorb', '(L' + SOURCE + ';F)F', false));
                m.instructions.add(new Var(56, 2));
                m.instructions.add(new Label());
                m.instructions.add(new Insn(177));
                var out = transformer(m);
                if (out && out !== m) return null;
                var code = Java.from(m.instructions.toArray()).filter(function (n) { return n.getOpcode() >= 0; });
                var ops = code.map(function (n) { return n.getOpcode(); }).join(' ');
                // the hook, stored; "if (damage <= 0) return" may follow
                if (ops !== '25 25 23 184 56 177' && ops !== '25 25 23 184 56 23 11 150 157 177 177') return null;
                for (var i = 0; i < load.length; i++) if (code[i] !== load[i]) return null;
                if (code[4]['var'] !== 2 || code.length > 6 && code[5]['var'] !== 2) return null;
                return String(code[3].desc) === '(L' + PLAYER + ';L' + SOURCE + ';F)F' ? code[3] : null;
              }
              function real(n, step) { do { n = step > 0 ? n.getNext() : n.getPrevious(); } while (n !== null && n.getOpcode() < 0); return n; }
              return {
                'held-enchantment': function (key, moved, transformer, log) {
                  var types = Java.type('org.objectweb.asm.Type').getArgumentTypes(moved[2]), slots = {}, slot = 1; // (as in an instance method; a static one's slots are one lower)
                  for (var i = 0; i < types.length; slot += types[i++].getSize()) if (String(types[i].getDescriptor()) === 'Lnet/minecraft/core/Holder;') slots[slot] = true;
                  return function (method) {
                    var shift = (method.access & 8) !== 0 ? 1 : 0, before = new (Java.type('java.util.IdentityHashMap'))(), list = method.instructions.toArray();
                    for (var i = 0; i < list.length; i++) before.put(list[i], true);
                    var out = transformer(method), now = out ? out : method;
                    list = now.instructions.toArray();
                    for (var i = 0; i < list.length; i++) {
                      if (before.containsKey(list[i]) || list[i].getOpcode() !== 25 || !slots[list[i]['var'] + shift]) continue;
                      now.instructions.insert(list[i], new Call(184, 'org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantments', 'legacy',
                          '(Lnet/minecraft/core/Holder;)Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;', false));
                    }
                    return out;
                  };
                },
                'armor-absorb': function (key, moved, transformer, log, guarded) {
                  return function (method) {
                    var hook = null, calls = Java.from(method.instructions.toArray()).filter(isArmorCall);
                    try { hook = calls.length === 1 ? armorHook(transformer) : null; } catch (e) { /* the patch looks for something else */ }
                    if (hook === null) return guarded(method);
                    var add = new List();
                    add.add(new Call(184, hook.owner, hook.name, hook.desc, hook.itf));
                    add.add(new Insn(11));
                    add.add(new Call(184, 'java/lang/Math', 'max', '(FF)F', false));
                    method.instructions.insert(calls[0], add);
                    method.instructions.remove(calls[0]);
                    log('Legacy Connector: legacy coremod patch ' + key + ': ' + hook.owner + '.' + hook.name + ' answers for the armour of a hurt player', 'INFO');
                    return method;
                  };
                },
                'jigsaw-elements': function (key, moved, transformer, log) {
                  function skipped(why) {
                    log('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + moved[0] + '.' + moved[1] + ': ' + why);
                  }
                  return function (method) {
                    var old = oldElementLoop(), hook;
                    try {
                      var out = transformer(old.method);
                      hook = out && out !== old.method ? 'it returns another method' : elementHook(old);
                    } catch (e) {
                      hook = 'it fails on the loop over the elements (' + e + ')';
                    }
                    if (typeof hook === 'string') { skipped(hook); return method; }
                    var list = method.instructions.toArray(), stored = null, head = null;
                    for (var i = 0; i < list.length; i++) {
                      if (list[i].getOpcode() !== 192 || String(list[i].desc) !== ELEMENT) continue;
                      var next = real(list[i], -1), store = real(list[i], 1);
                      if (next === null || String(next.name) !== 'next' || String(next.owner) !== 'java/util/Iterator' || store === null || store.getOpcode() !== 58) continue;
                      if (stored !== null) { skipped('the 1.21.1 method has more than one loop over elements'); return method; }
                      var test = real(real(real(next, -1), -1), -1), load = test === null ? null : real(test, -1);
                      if (load === null || String(test.name) !== 'hasNext' || load.getOpcode() !== 25) continue;
                      for (head = load.getPrevious(); head !== null && head.getOpcode() < 0 && head.getType() !== 8;) head = head.getPrevious();
                      if (head === null || head.getType() !== 8) { head = null; continue; }
                      stored = store;
                    }
                    if (stored === null) { skipped('the 1.21.1 method has no loop over the elements'); return method; }
                    var add = new List();
                    add.add(new Var(25, 0));
                    add.add(new Field(180, PLACER, 'pieces', 'Ljava/util/List;'));
                    add.add(new Var(25, stored['var']));
                    add.add(new Call(184, hook.owner, hook.name, hook.desc, hook.itf));
                    add.add(new Jump(154, head));
                    method.instructions.insert(stored, add);
                    log('Legacy Connector: legacy coremod patch ' + key + ': its check ' + hook.owner + '.' + hook.name
                        + ' is asked for every element of a jigsaw pool, as in the version it was written for', 'INFO');
                    return method;
                  };
                }
              };
            })();
            """;

    /** As {@link #guarded(String)}, with the retargets of {@code coremod-targets.tsv} that the script names defined for the guard. */
    static String guarded(String converted, Map<String, String[]> retargets) {
        StringBuilder defs = new StringBuilder();
        boolean adapted = false;
        for (var e : retargets.entrySet()) {
            String key = e.getKey();
            String owner = key.substring(0, key.indexOf('.'));
            if (!converted.contains(owner.replace('/', '.')) && !converted.contains(owner)) continue;
            String[] v = e.getValue();
            defs.append(defs.isEmpty() ? "" : ",\n  ").append(js(key)).append(": [").append(js(v[0])).append(", ").append(js(v[1])).append(", ")
                    .append(js(v[2]));
            if (v.length > 3) defs.append(", ").append(js(v[3]));
            defs.append("]");
            adapted |= v.length > 3;
        }
        if (defs.isEmpty()) return guarded(converted);
        return converted + "\nvar lcRetargets = {\n  " + defs + "\n};\n" + (adapted ? ADAPTERS : "") + GUARD;
    }

    private static String js(String s) {
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    /** The script paths {@code coremods.json} lists (empty when the jar has none or the file does not parse). */
    static Set<String> scripts(byte[] coremodsJson) {
        Set<String> out = new LinkedHashSet<>();
        if (coremodsJson == null) return out;
        try {
            JsonElement root = JsonParser.parseString(new String(coremodsJson, StandardCharsets.UTF_8));
            if (root.isJsonObject()) {
                for (var e : ((JsonObject) root).entrySet()) {
                    if (e.getValue().isJsonPrimitive()) out.add(strip(e.getValue().getAsString()));
                }
            }
        } catch (RuntimeException ex) {
            // not a coremod list
        }
        return out;
    }

    /** {@code ASMAPI.loadFile('coremods/core_functions.js')}: a file of the jar a coremod script loads and runs in its own scope. */
    private static final Pattern LOAD_FILE = Pattern.compile("\\bloadFile\\s*\\(\\s*['\"]([^'\"]+)['\"]");

    /**
     * The files the listed scripts load with {@code ASMAPI.loadFile}, and the files those load, that the jar holds and {@code coremods.json} does not
     * list. They run inside the script that loads them and name the same Forge classes (ForgeEndertech's shared {@code core_functions.js} opens with
     * the old ASMAPI: its ClassNotFoundException stopped the coremod scan of the whole pack), so they take the same conversion; they get no guard,
     * which wraps a script's own {@code initializeCoreMod}.
     */
    static Set<String> loadedFiles(Set<String> scripts, java.util.function.Function<String, byte[]> read) {
        Set<String> out = new LinkedHashSet<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(scripts);
        Set<String> seen = new java.util.HashSet<>(scripts);
        while (!todo.isEmpty()) {
            byte[] data = read.apply(todo.poll());
            if (data == null) continue;
            Matcher m = LOAD_FILE.matcher(new String(data, StandardCharsets.UTF_8));
            while (m.find()) {
                String file = strip(m.group(1));
                if (seen.add(file) && read.apply(file) != null) {
                    out.add(file);
                    todo.add(file);
                }
            }
        }
        return out;
    }

    private static String strip(String path) {
        return path.startsWith("/") ? path.substring(1) : path;
    }

    /**
     * The script with 1.21.1 names.
     *
     * @param classes maps a slashed Forge 1.20.1 class name to its NeoForge 1.21.1 name (the transformer's renames, not its facades)
     * @param srg     SRG id to Mojang name
     */
    static String convert(String script, UnaryOperator<String> classes, Map<String, String> srg) {
        return convert(script, classes, srg, Map.of());
    }

    /**
     * As {@link #convert(String, UnaryOperator, Map)}, and a Minecraft class the translator migrates in mod code ({@code mcClasses}, the jar's
     * {@code mc-classes} chain: {@code Enchantment} to {@code LegacyEnchantment}) is renamed inside descriptor strings, where the script names the
     * signature of a hook in the mod's own (translated) classes. Bare class names are left: they name vanilla targets and owners, which keep their names.
     */
    static String convert(String script, UnaryOperator<String> classes, Map<String, String> srg, Map<String, String> mcClasses) {
        String s = script.replace("net.minecraftforge.coremod.api.ASMAPI", "net.neoforged.coremod.api.ASMAPI")
                .replace("net/minecraftforge/coremod/api/ASMAPI", "net/neoforged/coremod/api/ASMAPI");
        Matcher m = FORGE_CLASS.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String sep = m.group(1);
            String slashed = m.group().replace('.', '/');
            String mapped = classes.apply(slashed);
            String text = mapped == null ? m.group() : sep.equals(".") ? mapped.replace('/', '.') : mapped;
            m.appendReplacement(out, Matcher.quoteReplacement(text));
        }
        m.appendTail(out);
        s = out.toString();
        m = SRG.matcher(s);
        out = new StringBuilder();
        while (m.find()) {
            String named = srg.get(m.group());
            m.appendReplacement(out, Matcher.quoteReplacement(named != null ? named : m.group()));
        }
        m.appendTail(out);
        s = out.toString();
        if (!mcClasses.isEmpty()) {
            // a target's methodDesc names the vanilla method itself: it keeps the vanilla classes
            java.util.List<int[]> targets = new java.util.ArrayList<>();
            Matcher t = TARGET_DESC.matcher(s);
            while (t.find()) targets.add(new int[] {t.start(1), t.end(1)});
            m = MC_DESC.matcher(s);
            out = new StringBuilder();
            while (m.find()) {
                int at = m.start();
                boolean inTarget = targets.stream().anyMatch(r -> at >= r[0] && at < r[1]);
                String mapped = inTarget ? null : mcClasses.get(m.group(1));
                m.appendReplacement(out, Matcher.quoteReplacement(mapped != null ? "L" + mapped + ";" : m.group()));
            }
            m.appendTail(out);
            s = out.toString();
        }
        s = packedColour(s);
        s = callDescriptors(s);
        s = MAP_CALL.matcher(s).replaceAll(Matcher.quoteReplacement("(function (n) { return n; })("));
        return typeGuarded(s) + valueTypes(s);
    }

    private static final Pattern VALUE_TYPE = Pattern.compile("L?((?:net/minecraft|net/neoforged|com/mojang)/[A-Za-z0-9_$/]+)");
    /** Above this many types a class' values can be, the guard treats it as unknown. */
    private static final int VALUE_CAP = 6000;

    /**
     * For a script that can replace instructions ({@code instructions.set} or {@code remove}): {@code lcValueTypes}, the game types it names with every
     * type a value of them can also be (their super types, their subclasses and those classes' super types). A type that is not listed is unknown.
     */
    static String valueTypes(String script) {
        if (!script.contains("initializeCoreMod") || !REPLACES.matcher(script).find()) return "";
        Set<String> types = new java.util.TreeSet<>();
        for (Matcher m = VALUE_TYPE.matcher(script); m.find();) types.add(m.group(1));
        StringBuilder out = new StringBuilder();
        for (String t : types) {
            Set<String> subs = Mc1201Hierarchy.minecraftSubtypes(t, VALUE_CAP);
            if (subs == null) continue;
            Set<String> all = new java.util.TreeSet<>(subs);
            for (String sub : subs) all.addAll(Mc1201Hierarchy.minecraftSupersOf(sub));
            if (!libraryTypes(all)) continue;
            out.append(out.isEmpty() ? "" : ",\n  ").append(js(t)).append(": [");
            int n = 0;
            for (String a : all) out.append(n++ == 0 ? "" : ",").append(js(a));
            out.append(']');
        }
        return out.isEmpty() ? "" : "\nvar lcValueTypes = {\n  " + out + "\n};\n";
    }

    /** Adds the super types of the JDK and library types in {@code types}, which the Minecraft class tree names only; false when one cannot be read. */
    private static boolean libraryTypes(Set<String> types) {
        for (String t : java.util.List.copyOf(types)) {
            if (Mc1201Hierarchy.minecraftSubtypes(t, Integer.MAX_VALUE) != null || t.equals("java/lang/Object")) continue;
            try {
                java.util.ArrayDeque<Class<?>> todo = new java.util.ArrayDeque<>();
                todo.add(Class.forName(t.replace('/', '.'), false, JsCoremods1201.class.getClassLoader()));
                while (!todo.isEmpty()) {
                    Class<?> c = todo.poll();
                    types.add(c.getName().replace('.', '/'));
                    if (c.getSuperclass() != null) todo.add(c.getSuperclass());
                    todo.addAll(java.util.List.of(c.getInterfaces()));
                }
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        }
        return true;
    }

    private static final Pattern REPLACES = Pattern.compile("\\.(?:set|remove)\\s*\\(");

    /** {@code EntityModel.renderToBuffer} of 1.20.1 (four colour floats) and of 1.21.1 (one packed ARGB int). */
    static final String RENDER_FLOATS = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V";
    static final String RENDER_PACKED = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V";

    /**
     * A patch that finds the {@code renderToBuffer} call by its 1.20.1 descriptor looks for the 1.21.1 one: the guard ({@link #GUARD},
     * {@code lcPackedAlpha}) fits an alpha hook placed before it to the packed colour and undoes any other code placed there. A target's own
     * {@code methodDesc} is left: a model's renderToBuffer patched as a target has other parameters now, which the patch's slot numbers do not know.
     */
    static String packedColour(String s) {
        if (!s.contains(RENDER_FLOATS)) return s;
        java.util.List<int[]> targets = new java.util.ArrayList<>();
        for (Matcher t = TARGET_DESC.matcher(s); t.find();) targets.add(new int[] {t.start(1), t.end(1)});
        StringBuilder out = new StringBuilder();
        int from = 0;
        for (int at = s.indexOf(RENDER_FLOATS); at >= 0; at = s.indexOf(RENDER_FLOATS, at + 1)) {
            int here = at;
            if (targets.stream().anyMatch(r -> here >= r[0] && here < r[1])) continue;
            out.append(s, from, at).append(RENDER_PACKED);
            from = at + RENDER_FLOATS.length();
        }
        return out.append(s.substring(from)).toString();
    }

    /**
     * Vanilla calls whose descriptor changed in 1.21.1 while the value on top of the stack at the call stayed: owner, name, old descriptor (1.16.5
     * to 1.20.1), new descriptor. A patch placed before or after such a call keeps its stack effect.
     *
     * <ul>
     *   <li>{@code GameRenderer.render(float, long, boolean)} is {@code render(DeltaTracker, boolean)}: {@code Minecraft.runTick} still calls it
     *       once per frame with {@code renderLevel} on top, the value a hook placed before it takes and gives back.</li>
     * </ul>
     */
    static final String[][] CALL_DESCRIPTORS = {
        {"net/minecraft/client/renderer/GameRenderer", "render", "(FJZ)V", "(Lnet/minecraft/client/DeltaTracker;Z)V"},
    };

    /**
     * A patch that finds a call by owner, name and descriptor ({@code insertOnInvoke(node, list, true, 'net/minecraft/client/renderer/GameRenderer',
     * 'render', 'func_195458_a', '(FJZ)V')}) looks for the 1.21.1 descriptor of the calls in {@link #CALL_DESCRIPTORS}: the old descriptor is
     * replaced on a line that names the owner and the method as strings, never in a target's {@code methodDesc} (the method itself is patched there,
     * with the old parameters' slots). Without it the patch silently found no call and its hook never ran.
     */
    static String callDescriptors(String s) {
        String[] lines = s.split("\n", -1);
        boolean changed = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (TARGET_DESC.matcher(line).find()) continue;
            for (String[] row : CALL_DESCRIPTORS) {
                if (!line.contains(row[2]) || !line.contains(row[0]) || !(line.contains("'" + row[1] + "'") || line.contains("\"" + row[1] + "\"")))
                    continue;
                line = line.replace("'" + row[2] + "'", "'" + row[3] + "'").replace("\"" + row[2] + "\"", "\"" + row[3] + "\"");
            }
            if (!line.equals(lines[i])) {
                lines[i] = line;
                changed = true;
            }
        }
        return changed ? String.join("\n", lines) : s;
    }

    private static final Pattern GAME_DESC = Pattern.compile("L((?:net/minecraft|com/mojang)/[A-Za-z0-9_$/]+);");
    /** Above this many classes below a parameter type, the guard does not check it (a hook taking an Entity or an Item). */
    private static final int SUBTYPE_CAP = 400;
    private static volatile String guard;

    /**
     * A script that inserts local loads ({@code new VarInsnNode(...)}) or calls ({@code new MethodInsnNode(...)}) gets {@code coremod-guard.js} appended (the
     * slot-type guard; {@link #guarded(String)} adds the patch-snapshot guard on top): it undoes a patch whose loaded local no longer has the type the patch
     * hands it as (slot numbers are 1.20.1's), checked against the Minecraft class tree for the game types its descriptors name, and fits an inserted call
     * to a mod's hook to the layer's stand-in for a 1.20.1 game class (or undoes it when the value is the 1.21.1 class).
     */
    static String typeGuarded(String script) {
        if (!(script.contains("VarInsnNode") || script.contains("MethodInsnNode")) || !script.contains("initializeCoreMod")) return script;
        String g = guard;
        if (g == null) {
            try (java.io.InputStream in = ForwardStage.D_1201.open("coremod-guard.js")) {
                if (in == null) return script;
                guard = g = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (java.io.IOException e) {
                return script;
            }
        }
        StringBuilder table = new StringBuilder("{");
        Set<String> types = new java.util.TreeSet<>();
        for (Matcher m = GAME_DESC.matcher(script); m.find();) types.add(m.group(1));
        for (String t : types) {
            Set<String> subs = Mc1201Hierarchy.minecraftSubtypes(t, SUBTYPE_CAP);
            if (subs == null) continue;
            if (table.length() > 1) table.append(',');
            table.append('"').append(t).append("\":[");
            boolean first = true;
            for (String sub : subs) {
                if (!first) table.append(',');
                table.append('"').append(sub).append('"');
                first = false;
            }
            table.append(']');
        }
        table.append('}');
        // game classes the script names that translated code knows by a stand-in of the layer
        StringBuilder renames = new StringBuilder("{");
        Map<String, String> classes = Mc1201Tables.get().classes;
        for (String t : types) {
            String to = classes.get(t);
            if (to == null || !(to.startsWith("org/kylebeep/") || to.startsWith("legacyconnector/"))) continue;
            if (renames.length() > 1) renames.append(',');
            renames.append('"').append(t).append("\":\"").append(to).append('"');
        }
        renames.append('}');
        return script + "\n" + g.replace("__LC_SUBTYPES__", table).replace("__LC_RENAMES__", renames);
    }
}
