// A class that asks as a mod does, put through the translator the game's mods went through (GameClassCompares), and loaded into the running game:
//   same(a, b): a.getClass() == b.getClass()      drop(set, o): set.remove(o.getClass())
// For scenes that show the answer no loaded mod asks for.
var Asks = (function () {
  var T = function (n) { return Java.type('org.objectweb.asm.tree.' + n); }, O = Java.type('org.objectweb.asm.Opcodes');
  var CN = T('ClassNode'), MN = T('MethodNode'), Call = T('MethodInsnNode'), Var = T('VarInsnNode'), Insn = T('InsnNode'), Jump = T('JumpInsnNode'), Label = T('LabelNode');
  var c = new CN(), getClass = function () { return new Call(O.INVOKEVIRTUAL, 'java/lang/Object', 'getClass', '()Ljava/lang/Class;', false); };
  c.version = 50; c.access = 1; c.name = 'lcscene/Asks'; c.superName = 'java/lang/Object';
  function method(name, desc, insns) {
    var m = new MN(9, name, desc, null, null);
    insns.forEach(function (i) { m.instructions.add(i); });
    m.maxStack = 4; m.maxLocals = 2;
    c.methods.add(m);
  }
  var no = new Label();
  method('same', '(Ljava/lang/Object;Ljava/lang/Object;)Z', [new Var(O.ALOAD, 0), getClass(), new Var(O.ALOAD, 1), getClass(), new Jump(O.IF_ACMPNE, no),
    new Insn(O.ICONST_1), new Insn(O.IRETURN), no, new Insn(O.ICONST_0), new Insn(O.IRETURN)]);
  method('drop', '(Ljava/util/Set;Ljava/lang/Object;)Z', [new Var(O.ALOAD, 0), new Var(O.ALOAD, 1), getClass(),
    new Call(O.INVOKEINTERFACE, 'java/util/Set', 'remove', '(Ljava/lang/Object;)Z', true), new Insn(O.IRETURN)]);
  var C = Java.type('java.lang.Class'), L = 'org.kylebeep.legacyconnector.loader.', cl = Java.type('org.kylebeep.legacyconnector.compat.jdk.GameClasses').class.getClassLoader();
  var version = C.forName(L + 'LegacyVersion', true, cl), pass = C.forName(L + 'transform.GameClassCompares', true, cl), apply = pass.getDeclaredMethod('apply', CN.class, version);
  apply.setAccessible(true);
  var changed = apply.invoke(null, c, version.getField('V1_7_10').get(null));
  var W = Java.type('org.objectweb.asm.ClassWriter'), w = new W(W.COMPUTE_MAXS), F = Java.type('java.nio.file.Files');
  c.accept(w);
  var dir = F.createTempDirectory('lcscene'), pack = dir.resolve('lcscene'), file = pack.resolve('Asks.class');
  F.createDirectory(pack); F.write(file, w.toByteArray());
  var made = new (Java.type('java.net.URLClassLoader'))(Java.to([dir.toUri().toURL()], 'java.net.URL[]'), cl).loadClass('lcscene.Asks');
  F.delete(file); F.delete(pack); F.delete(dir);
  function ask(name, a, type, b) { return made.getMethod(name, type, Java.type('java.lang.Object').class).invoke(null, a, b); }
  return {
    changed: changed,
    same: function (a, b) { return ask('same', a, Java.type('java.lang.Object').class, b); },
    drop: function (set, o) { return ask('drop', set, Java.type('java.util.Set').class, o); }
  };
})();
