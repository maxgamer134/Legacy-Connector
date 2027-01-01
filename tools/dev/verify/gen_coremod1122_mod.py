"""Builds the test coremod of the scenario coremod1122-hooks: a Forge 1.12.2 jar of our own code whose class transformer puts hook calls into
Minecraft's own methods in the shapes real coremods use (first thing in an entity's tick, in front of the open container's check, last thing in
World.setBlockState). The game records them from the patched copies and replays them.

    py -3 tools/dev/verify/gen_coremod1122_mod.py <out dir>      (writes <out dir>/lctestcore1122-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import importlib.util
import os
import subprocess
import sys
import tempfile
import zipfile

# generators are run with python -I, which leaves this folder out of the import path: the one neighbour this needs is named
_spec = importlib.util.spec_from_file_location("gen_throw_mod", os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_throw_mod.py"))
_throw = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_throw)
javac, stub = _throw.javac, _throw.stub

N = "net.minecraft."
ENTITY, WORLD, POS = N + "entity.Entity", N + "world.World", N + "util.math.BlockPos"
FML = "net/minecraftforge/fml/"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"
TREE = "org/objectweb/asm/tree/"

# the ASM the game has at run time, as far as the transformer calls it (stand-ins to compile against, not packed)
ASM = dict([
    stub("org/objectweb/asm/ClassVisitor", "", "abstract class"),
    stub("org/objectweb/asm/ClassReader", "public ClassReader(byte[] b) {} public void accept(ClassVisitor v, int flags) {}"),
    stub("org/objectweb/asm/ClassWriter", "public ClassWriter(int flags) {} public byte[] toByteArray() { return null; }", "class", "ClassVisitor"),
    stub(TREE + "ClassNode", "public java.util.List<MethodNode> methods; public ClassNode() {} public void accept(org.objectweb.asm.ClassVisitor v) {}",
         "class", "org.objectweb.asm.ClassVisitor"),
    stub(TREE + "MethodNode", "public String name; public String desc; public InsnList instructions;"),
    stub(TREE + "AbstractInsnNode", "public int getOpcode() { return 0; }", "abstract class"),
    stub(TREE + "InsnList", "public AbstractInsnNode[] toArray() { return null; } public void add(AbstractInsnNode i) {}"
         " public void insert(AbstractInsnNode at, InsnList l) {} public void insertBefore(AbstractInsnNode at, InsnList l) {}"),
    stub(TREE + "VarInsnNode", "public int var; public VarInsnNode(int op, int var) {}", "class", "AbstractInsnNode"),
    stub(TREE + "MethodInsnNode", "public String owner; public String name; public MethodInsnNode(int op, String owner, String name, String desc, boolean itf) {}",
         "class", "AbstractInsnNode"),
    stub(TREE + "LabelNode", "", "class", "AbstractInsnNode"),
    stub(TREE + "JumpInsnNode", "public LabelNode label; public JumpInsnNode(int op, LabelNode label) {}", "class", "AbstractInsnNode"),
])

STUBS = dict([
    stub("net/minecraft/world/World"),
    stub("net/minecraft/util/math/BlockPos"),
    stub("net/minecraft/entity/Entity", "public double field_70181_x;", "abstract class"),
    stub("net/minecraft/entity/passive/EntityPig", "", "abstract class", ENTITY),
    stub("net/minecraft/entity/item/EntityTNTPrimed", "", "abstract class", ENTITY),
    stub("net/minecraft/launchwrapper/IClassTransformer", "byte[] transform(String name, String transformedName, byte[] bytes);", "interface"),
    stub(FML + "common/event/FMLPreInitializationEvent"),
    (FML + "common/Mod.java", "package net.minecraftforge.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
    (FML + "relauncher/IFMLLoadingPlugin.java", "package net.minecraftforge.fml.relauncher;\npublic interface IFMLLoadingPlugin {\n"
     "  " + RUNTIME + " @interface SortingIndex { int value() default 0; }\n"
     "  String[] getASMTransformerClass(); String getModContainerClass(); String getSetupClass(); void injectData(java.util.Map<String, Object> data);"
     " String getAccessTransformerClass();\n}\n"),
])

SOURCES = {
    "lctest/core/LcPlugin.java": """package lctest.core;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
// after the deobfuscation: the transformer sees SRG member names
@IFMLLoadingPlugin.SortingIndex(1001)
public class LcPlugin implements IFMLLoadingPlugin {
    public String[] getASMTransformerClass() { return new String[] {"lctest.core.LcTransformer"}; }
    public String getModContainerClass() { return null; }
    public String getSetupClass() { return null; }
    public void injectData(java.util.Map<String, Object> data) {}
    public String getAccessTransformerClass() { return null; }
}
""",
    "lctest/core/LcTransformer.java": """package lctest.core;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;
public class LcTransformer implements net.minecraft.launchwrapper.IClassTransformer {
    private static final String HOOKS = "lctest/core/Hooks";
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || transformedName == null) return bytes;
        boolean entity = transformedName.equals("net.minecraft.entity.Entity"), tnt = transformedName.equals("net.minecraft.entity.item.EntityTNTPrimed");
        boolean player = transformedName.equals("net.minecraft.entity.player.EntityPlayer"), mp = transformedName.equals("net.minecraft.entity.player.EntityPlayerMP");
        boolean world = transformedName.equals("net.minecraft.world.World");
        if (!entity && !tnt && !player && !mp && !world) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode m : node.methods) {
            if ((entity || tnt) && m.name.equals("func_70071_h_") && m.desc.equals("()V")) tick(m);
            if (player && m.name.equals("func_70071_h_") && m.desc.equals("()V")) container(m, 183, "func_70071_h_");
            if (mp && m.name.equals("func_70071_h_") && m.desc.equals("()V")) container(m, 182, "func_75142_b");
            if (world && m.name.equals("func_180501_a")) changed(m);
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    // behind the first "aload 0": hook(this)
    private static void tick(MethodNode m) {
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i.getOpcode() == 25 && ((VarInsnNode) i).var == 0) {
                InsnList l = new InsnList();
                l.add(new MethodInsnNode(184, HOOKS, "tick", "(Lnet/minecraft/entity/Entity;)V", false));
                l.add(new VarInsnNode(25, 0));
                m.instructions.insert(i, l);
                return;
            }
        }
    }

    // behind the call named, "if (!check(this)) skip the container's validity check": the jump goes where a container that is still valid goes
    private static void container(MethodNode m, int opcode, String after) {
        AbstractInsnNode at = null;
        LabelNode past = null;
        AbstractInsnNode[] all = m.instructions.toArray();
        for (int i = 0; i < all.length; i++) {
            if (at == null && all[i].getOpcode() == opcode && ((MethodInsnNode) all[i]).name.equals(after)) at = all[i];
            if (all[i] instanceof MethodInsnNode && ((MethodInsnNode) all[i]).name.equals("func_75145_c") && all[i + 1] instanceof JumpInsnNode)
                past = ((JumpInsnNode) all[i + 1]).label;
        }
        if (at == null || past == null) return;
        InsnList l = new InsnList();
        l.add(new VarInsnNode(25, 0));
        l.add(new MethodInsnNode(184, HOOKS, "checkContainer", "(Ljava/lang/Object;)Z", false));
        l.add(new JumpInsnNode(153, past));
        m.instructions.insert(at, l);
    }

    // in front of the last return: hook(world, position)
    private static void changed(MethodNode m) {
        AbstractInsnNode last = null;
        for (AbstractInsnNode i : m.instructions.toArray()) if (i.getOpcode() == 172) last = i;
        if (last == null) return;
        InsnList l = new InsnList();
        l.add(new VarInsnNode(25, 0));
        l.add(new VarInsnNode(25, 1));
        l.add(new MethodInsnNode(184, HOOKS, "blockChanged", "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)V", false));
        m.instructions.insertBefore(last, l);
    }
}
""",
    "lctest/core/Hooks.java": """package lctest.core;
public class Hooks {
    public static boolean keep;
    public static int checks, changes;

    public static void tick(net.minecraft.entity.Entity e) {
        if (e instanceof net.minecraft.entity.passive.EntityPig || e instanceof net.minecraft.entity.item.EntityTNTPrimed) e.field_70181_x = 0.3D;
    }

    public static boolean checkContainer(Object player) {
        checks++;
        return !keep;
    }

    public static void blockChanged(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
        changes++;
    }
}
""",
    "lctest/core/LcCore.java": """package lctest.core;
import net.minecraftforge.fml.common.Mod;
@Mod(modid = "lctestcore1122", name = "LC core hooks", version = "1.0")
public class LcCore {}
""",
}

RESOURCES = {
    "META-INF/MANIFEST.MF": b"Manifest-Version: 1.0\r\nFMLCorePlugin: lctest.core.LcPlugin\r\nFMLCorePluginContainsFMLMod: true\r\n\r\n",
    "mcmod.info": b'[{"modid": "lctestcore1122", "name": "LC core hooks", "version": "1.0", "mcversion": "1.12.2"}]',
    "pack.mcmeta": b'{"pack": {"pack_format": 3, "description": "lctestcore1122"}}',
}


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.join(sys.argv[1], "lctestcore1122-1.0.jar")
    os.makedirs(sys.argv[1], exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = dict(ASM)
        sources.update(STUBS)
        sources.update(SOURCES)
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for name, data in sorted(RESOURCES.items()):
                z.writestr(name, data)
            for name in sorted(os.listdir(os.path.join(classes, "lctest", "core"))):
                z.write(os.path.join(classes, "lctest", "core", name), "lctest/core/" + name)
    print(out)


if __name__ == "__main__":
    main()
