#!/usr/bin/env python3
"""Builds the test mod of scenario named-entities1122: a Forge 1.12.2 jar, in SRG names, of our own code that registers its entities as GVCLib does (#785).

- in FMLInitializationEvent, EntityRegistry.registerModEntity(new ResourceLocation("LcNamedMob"), ...): a name without the mod's id, which is
  minecraft:lcnamedmob. LcNamedMob is a zombie, LcNamedBullet a throwable. LcUnregistered, a zombie too, is not registered at all.
- ``lctestnamed:gun`` shoots a bullet, ``lctestnamed:spawner`` puts a mob three blocks in front of the player, ``lctestnamed:stray`` the unregistered one.
- LcNamedMob answers getTeam() with the team LCBLU, if there is one, and never joins it: TF2 Stuff's mercenaries do that (#184, scenario named-team1122).

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_named_entities_mod.py <out dir>      (writes <out dir>/lctestnamed-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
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
javac, png, stub = _throw.javac, _throw.png, _throw.stub

N = "net.minecraft."
WORLD, ENTITY, PLAYER, STACK, HAND = N + "world.World", N + "entity.Entity", N + "entity.player.EntityPlayer", N + "item.ItemStack", N + "util.EnumHand"
FML = "net/minecraftforge/fml/common/"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"

STUBS = dict([
    stub("net/minecraft/world/World", "public boolean field_72995_K; public boolean func_72838_d(%s e) { return false; }"
         " public %sscoreboard.Scoreboard func_96441_U() { return null; }" % (ENTITY, N)),
    stub("net/minecraft/entity/Entity", "public double field_70165_t, field_70163_u, field_70161_v; public float field_70177_z, field_70125_A;"
         " public Entity(%s w) {} public void func_70107_b(double x, double y, double z) {} public void func_70106_y() {}"
         " public %sscoreboard.Team func_96124_cp() { return null; }" % (WORLD, N), "abstract class"),
    stub("net/minecraft/entity/EntityLivingBase", "public EntityLivingBase(%s w) { super(w); } public %s func_184586_b(%s h) { return null; }" % (WORLD, STACK, HAND),
         "abstract class", ENTITY),
    stub("net/minecraft/entity/player/EntityPlayer", "public EntityPlayer(%s w) { super(w); }" % WORLD, "abstract class", N + "entity.EntityLivingBase"),
    stub("net/minecraft/entity/monster/EntityZombie", "public EntityZombie(%s w) { super(w); }" % WORLD, "class", N + "entity.EntityLivingBase"),
    stub("net/minecraft/entity/projectile/EntityThrowable", "public EntityThrowable(%s w) { super(w); } public EntityThrowable(%s w, %sentity.EntityLivingBase e) { super(w); }"
         " public void func_184538_a(%s e, float pitch, float yaw, float offset, float speed, float spread) {}"
         " protected abstract void func_70184_a(%sutil.math.RayTraceResult hit);" % (WORLD, WORLD, N, ENTITY, N), "abstract class", ENTITY),
    stub("net/minecraft/util/math/RayTraceResult"),
    stub("net/minecraft/scoreboard/Team", "", "abstract class"),
    stub("net/minecraft/scoreboard/ScorePlayerTeam", "", "class", N + "scoreboard.Team"),
    stub("net/minecraft/scoreboard/Scoreboard", "public ScorePlayerTeam func_96508_e(String name) { return null; }"),
    stub("net/minecraft/util/EnumHand", "MAIN_HAND, OFF_HAND", "enum"),
    stub("net/minecraft/util/EnumActionResult", "SUCCESS, PASS, FAIL", "enum"),
    stub("net/minecraft/util/ActionResult", "public ActionResult(EnumActionResult r, T t) {}", generics="<T>"),
    stub("net/minecraft/util/ResourceLocation", "public ResourceLocation(String s) {}"),
    stub("net/minecraft/item/ItemStack"),
    stub("net/minecraft/item/Item", "public %sutil.ActionResult<ItemStack> func_77659_a(%s w, %s p, %s h) { return null; }" % (N, WORLD, PLAYER, HAND), "class",
         "net.minecraftforge.registries.IForgeRegistryEntry.Impl<Item>"),
    ("net/minecraftforge/registries/IForgeRegistryEntry.java", "package net.minecraftforge.registries;\npublic interface IForgeRegistryEntry<V> {\n"
     "  class Impl<T extends IForgeRegistryEntry<T>> implements IForgeRegistryEntry<T> { public final T setRegistryName(String name) { return null; } }\n}\n"),
    stub("net/minecraftforge/registries/IForgeRegistry", "void register(V value);", "interface", generics="<V extends IForgeRegistryEntry<V>>"),
    stub(FML + "registry/ForgeRegistries", "public static final net.minecraftforge.registries.IForgeRegistry<%sitem.Item> ITEMS = null;" % N),
    stub(FML + "registry/EntityRegistry", "public static void registerModEntity(%sutil.ResourceLocation name, Class<? extends %s> c, String s, int id, Object mod,"
         " int range, int every, boolean speed) {}" % (N, ENTITY)),
    stub(FML + "event/FMLPreInitializationEvent"),
    stub(FML + "event/FMLInitializationEvent"),
    (FML + "Mod.java", "package net.minecraftforge.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
])

SOURCES = {
    "lctest/named/LcNamedMob.java": """package lctest.named;
public class LcNamedMob extends net.minecraft.entity.monster.EntityZombie {
    private final net.minecraft.world.World world;
    public LcNamedMob(net.minecraft.world.World w) { super(w); world = w; }
    @Override public net.minecraft.scoreboard.Team func_96124_cp() { return world.func_96441_U().func_96508_e("LCBLU"); }
}
""",
    "lctest/named/LcUnregistered.java": """package lctest.named;
public class LcUnregistered extends net.minecraft.entity.monster.EntityZombie {
    public LcUnregistered(net.minecraft.world.World w) { super(w); }
}
""",
    "lctest/named/LcNamedBullet.java": """package lctest.named;
public class LcNamedBullet extends net.minecraft.entity.projectile.EntityThrowable {
    public LcNamedBullet(net.minecraft.world.World w) { super(w); }
    public LcNamedBullet(net.minecraft.world.World w, net.minecraft.entity.EntityLivingBase e) { super(w, e); }
    @Override protected void func_70184_a(net.minecraft.util.math.RayTraceResult hit) { func_70106_y(); }
}
""",
    "lctest/named/LcItem.java": """package lctest.named;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.world.World;
public class LcItem extends net.minecraft.item.Item {
    private final int what;
    public LcItem(int what) { this.what = what; }
    @Override public ActionResult<ItemStack> func_77659_a(World w, EntityPlayer p, EnumHand h) {
        if (!w.field_72995_K) {
            Entity e;
            if (what == 0) {
                LcNamedBullet b = new LcNamedBullet(w, p);
                b.func_184538_a(p, p.field_70125_A, p.field_70177_z, 0.0F, 0.5F, 0.0F);
                e = b;
            } else {
                e = what == 1 ? new LcNamedMob(w) : new LcUnregistered(w);
                e.func_70107_b(p.field_70165_t + (what == 1 ? -1.5 : 1.5), p.field_70163_u, p.field_70161_v + 3.0);
            }
            System.out.println("LCNAMED " + e.getClass().getSimpleName() + " spawned " + w.func_72838_d(e));
        }
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, p.func_184586_b(h));
    }
}
""",
    "lctest/named/LcNamed.java": """package lctest.named;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.*;
import net.minecraftforge.fml.common.registry.*;
@Mod(modid = "lctestnamed", name = "LC named entities", version = "1.0")
public class LcNamed {
    @Mod.EventHandler public void pre(FMLPreInitializationEvent e) {
        ForgeRegistries.ITEMS.register(new LcItem(0).setRegistryName("gun"));
        ForgeRegistries.ITEMS.register(new LcItem(1).setRegistryName("spawner"));
        ForgeRegistries.ITEMS.register(new LcItem(2).setRegistryName("stray"));
    }
    @Mod.EventHandler public void init(FMLInitializationEvent e) {
        EntityRegistry.registerModEntity(new ResourceLocation("LcNamedMob"), LcNamedMob.class, "LcNamedMob", 0, this, 128, 5, true);
        EntityRegistry.registerModEntity(new ResourceLocation("LcNamedBullet"), LcNamedBullet.class, "LcNamedBullet", 1, this, 128, 5, true);
    }
}
""",
}

RESOURCES = {
    "mcmod.info": b'[{"modid": "lctestnamed", "name": "LC named entities", "version": "1.0", "mcversion": "1.12.2"}]',
    "pack.mcmeta": b'{"pack": {"pack_format": 3, "description": "lctestnamed"}}',
    "assets/lctestnamed/lang/en_us.lang": b"entity.LcNamedMob.name=Named Mob\nentity.LcNamedBullet.name=Named Bullet\n",
}
for item, colour in (("gun", (255, 0, 255)), ("spawner", (255, 255, 0)), ("stray", (0, 255, 255))):
    RESOURCES["assets/lctestnamed/models/item/%s.json" % item] = ('{"parent": "item/generated", "textures": {"layer0": "lctestnamed:items/%s"}}' % item).encode()
    RESOURCES["assets/lctestnamed/textures/items/%s.png" % item] = png(*colour)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.join(sys.argv[1], "lctestnamed-1.0.jar")
    os.makedirs(sys.argv[1], exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = dict(STUBS)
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
            for name in sorted(os.listdir(os.path.join(classes, "lctest", "named"))):
                z.write(os.path.join(classes, "lctest", "named", name), "lctest/named/" + name)
    print(out)


if __name__ == "__main__":
    main()
