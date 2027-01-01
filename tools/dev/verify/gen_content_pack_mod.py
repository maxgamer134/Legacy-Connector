#!/usr/bin/env python3
"""Builds the test mod of scenario contentpack1710 and its content packs: a Minecraft 1.7.10 mod of our own (SRG names) that loads content packs the way vehicle
mods do (KyleBeep/Legacy-Connector#793).

- The mod reads the archives in the folder ``LcCars`` beside ``mods``, adds each to the game's class loader (URLClassLoader.addURL by reflection), registers it as a
  resource container (FMLModContainer, ModCandidate, FMLClientHandler.addModAsResource) in the same try, and makes one item per car its ``cars.txt`` lists.
- The pack has the car's model class, which the mod finds by name, and textures, a language file and a sounds.json with capitals in their names.
- Using the item places the car. A right click enters it and opens a screen that reads every key binding with Keyboard.isKeyDown, forward drives, sneak leaves.
- Beside the pack lies a damaged archive, which must cost nothing but itself.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_content_pack_mod.py <out dir>      (writes lctestcars-1.0.jar and lc-carpacks.zip, the game folder's files; needs JDK 21's javac)
"""
import importlib.util
import io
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

N, FML = "net.minecraft.", "cpw.mods.fml."
ENTITY, PLAYER, WORLD, STACK, ITEM = N + "entity.Entity", N + "entity.player.EntityPlayer", N + "world.World", N + "item.ItemStack", N + "item.Item"
RESOURCE, TAG, KEY = N + "util.ResourceLocation", N + "nbt.NBTTagCompound", N + "client.settings.KeyBinding"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"

STUBS = dict([
    stub("net/minecraft/nbt/NBTTagCompound"),
    stub("net/minecraft/util/ResourceLocation", "public ResourceLocation(String d, String p) {}"),
    stub("net/minecraft/world/World", "public boolean field_72995_K; public boolean func_72838_d(%s e) { return false; }" % ENTITY),
    stub("net/minecraft/entity/Entity", "public %s field_70170_p; public Entity field_70153_n, field_70154_o; public Entity(%s w) {}"
         " protected void func_70105_a(float w, float h) {} public void func_70107_b(double x, double y, double z) {} public boolean func_70067_L() { return false; }"
         " public boolean func_130002_c(%s p) { return false; } public void func_70078_a(Entity e) {} public void func_70071_h_() {}"
         " public void func_70091_d(double x, double y, double z) {} protected abstract void func_70088_a();"
         " protected abstract void func_70037_a(%s t); protected abstract void func_70014_b(%s t);" % (WORLD, WORLD, PLAYER, TAG, TAG), "abstract class"),
    stub("net/minecraft/entity/player/EntityPlayer", "public EntityPlayer() { super(null); }", "abstract class", ENTITY),
    stub("net/minecraft/item/ItemStack"),
    stub("net/minecraft/item/Item", "public Item func_77655_b(String n) { return this; } public Item func_111206_d(String n) { return this; }"
         " public boolean func_77648_a(%s s, %s p, %s w, int x, int y, int z, int side, float a, float b, float c) { return false; }" % (STACK, PLAYER, WORLD)),
    stub("net/minecraft/server/MinecraftServer"),
    stub("net/minecraft/client/model/ModelBase", kind="abstract class"),
    stub("net/minecraft/client/model/ModelRenderer", "public ModelRenderer(ModelBase m, int u, int v) {}"
         " public ModelRenderer func_78789_a(float x, float y, float z, int w, int h, int d) { return this; } public void func_78785_a(float s) {}"),
    stub("net/minecraft/client/renderer/entity/Render", "public abstract void func_76986_a(%s e, double x, double y, double z, float yaw, float t);"
         " protected abstract %s func_110775_a(%s e); protected void func_110776_a(%s r) {}" % (ENTITY, RESOURCE, ENTITY, RESOURCE), "abstract class"),
    stub("net/minecraft/client/settings/KeyBinding", "public int func_151463_i() { return 0; }"),
    stub("net/minecraft/client/settings/GameSettings", "public %s field_74351_w, field_74368_y, field_74311_E, field_74314_A, field_151445_Q, field_74323_J, field_151447_Z,"
         " field_151457_aa, field_151458_ab;" % KEY),
    stub("net/minecraft/client/entity/EntityClientPlayerMP", "protected void func_70088_a() {} protected void func_70037_a(%s t) {} protected void func_70014_b(%s t) {}"
         % (TAG, TAG), extends=PLAYER),
    stub("net/minecraft/client/gui/GuiScreen", "public %sclient.Minecraft field_146297_k; public void func_146269_k() {} public boolean func_73868_f() { return true; }" % N),
    stub("net/minecraft/client/Minecraft", "public static Minecraft func_71410_x() { return null; } public %sclient.entity.EntityClientPlayerMP field_71439_g;"
         " public %sclient.settings.GameSettings field_71474_y; public %sclient.gui.GuiScreen field_71462_r; public void func_147108_a(%sclient.gui.GuiScreen g) {}"
         % (N, N, N, N)),
    stub("org/lwjgl/input/Keyboard", "public static boolean isKeyDown(int k) { return false; }"),
    stub("org/lwjgl/opengl/GL11", "public static void glPushMatrix() {} public static void glPopMatrix() {} public static void glTranslated(double x, double y, double z) {}"),
    ("cpw/mods/fml/common/Mod.java", "package cpw.mods.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
    ("cpw/mods/fml/common/SidedProxy.java", "package cpw.mods.fml.common;\n" + RUNTIME + "\npublic @interface SidedProxy { String clientSide(); String serverSide(); }\n"),
    ("cpw/mods/fml/common/eventhandler/SubscribeEvent.java", "package cpw.mods.fml.common.eventhandler;\n" + RUNTIME + "\npublic @interface SubscribeEvent {}\n"),
    stub("cpw/mods/fml/common/event/FMLPreInitializationEvent", "public java.io.File getModConfigurationDirectory() { return null; }"),
    stub("cpw/mods/fml/common/registry/GameRegistry", "public static void registerItem(%s i, String n) {}" % ITEM),
    stub("cpw/mods/fml/common/registry/EntityRegistry",
         "public static void registerModEntity(Class<? extends %s> c, String n, int id, Object mod, int range, int every, boolean velocity) {}" % ENTITY),
    stub("cpw/mods/fml/common/eventhandler/EventBus", "public void register(Object o) {}"),
    stub("cpw/mods/fml/common/FMLCommonHandler", "public static FMLCommonHandler instance() { return null; } public cpw.mods.fml.common.eventhandler.EventBus bus() { return null; }"),
    stub("cpw/mods/fml/common/gameevent/TickEvent", "public static class ClientTickEvent extends TickEvent {}"),
    stub("cpw/mods/fml/common/ModContainer", kind="interface"),
    stub("cpw/mods/fml/common/MetadataCollection", "public static MetadataCollection from(java.io.InputStream i, String n) { return null; }"),
    stub("cpw/mods/fml/common/discovery/ContainerType", "JAR, DIR", "enum"),
    stub("cpw/mods/fml/common/discovery/ModCandidate", "public ModCandidate(java.io.File a, java.io.File b, ContainerType t) {}"),
    stub("cpw/mods/fml/common/FMLModContainer", "public FMLModContainer(String c, cpw.mods.fml.common.discovery.ModCandidate m, java.util.Map<String, Object> d) {}"
         " public void bindMetadata(MetadataCollection c) {}", implements=FML + "common.ModContainer"),
    stub("cpw/mods/fml/client/FMLClientHandler", "public static FMLClientHandler instance() { return null; } public void addModAsResource(cpw.mods.fml.common.ModContainer c) {}"),
    stub("cpw/mods/fml/client/registry/RenderingRegistry",
         "public static void registerEntityRenderingHandler(Class<? extends %s> c, %sclient.renderer.entity.Render r) {}" % (ENTITY, N)),
])

MOD = {
    "lctest/cars/LcCars.java": """package lctest.cars;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import java.io.*;
import java.lang.reflect.Method;
import java.net.*;
import java.util.*;
import java.util.zip.*;

@Mod(modid = "lctestcars", name = "LC content packs", version = "1.0")
public class LcCars {
    @SidedProxy(clientSide = "lctest.cars.LcClient", serverSide = "lctest.cars.LcProxy")
    public static LcProxy proxy;
    /** Name of a car to its model class. */
    public static final Map<String, String> CARS = new LinkedHashMap<String, String>();
    public static final List<String> FAILED = new ArrayList<String>();
    public static volatile boolean gas, leave;

    @Mod.EventHandler
    public void pre(FMLPreInitializationEvent event) throws Exception {
        File dir = new File(event.getModConfigurationDirectory().getParentFile(), "/LcCars/");
        if (!dir.exists()) dir.mkdirs();
        ClassLoader loader = net.minecraft.server.MinecraftServer.class.getClassLoader();
        Method add = URLClassLoader.class.getDeclaredMethod("addURL", URL.class);
        add.setAccessible(true);
        List<File> packs = new ArrayList<File>();
        for (File file : dir.listFiles()) if (file.getName().endsWith(".zip")) packs.add(file);
        Collections.sort(packs);
        for (File file : packs) {
            try {
                add.invoke(loader, file.toURI().toURL());
                proxy.resources(file);
            } catch (Exception e) {
                FAILED.add(file.getName());
                System.out.println("LCCARS images of " + file.getName() + " failed: " + e);
            }
            read(file);
        }
        EntityRegistry.registerModEntity(EntityLcCar.class, "car", 1, this, 80, 3, false);
        proxy.renderers();
    }

    private static void read(File file) {
        try {
            ZipFile zip = new ZipFile(file);
            BufferedReader in = new BufferedReader(new InputStreamReader(zip.getInputStream(zip.getEntry("cars.txt")), "UTF-8"));
            for (String line; (line = in.readLine()) != null; ) {
                String[] car = line.split(" ");
                CARS.put(car[0], car[1]);
                GameRegistry.registerItem(new ItemLcCar(car[0]).func_77655_b(car[0]).func_111206_d("lctestcars:" + car[2]), car[0]);
            }
            in.close();
            zip.close();
        } catch (IOException e) {
            System.out.println("LCCARS " + file.getName() + " is no pack: " + e);
        }
    }
}
""",
    "lctest/cars/LcProxy.java": """package lctest.cars;
public class LcProxy {
    public void resources(java.io.File pack) {}
    public void renderers() {}
}
""",
    "lctest/cars/LcClient.java": """package lctest.cars;
import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.*;
import cpw.mods.fml.common.discovery.*;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.util.HashMap;
import net.minecraft.client.Minecraft;

public class LcClient extends LcProxy {
    @Override public void resources(java.io.File pack) {
        HashMap<String, Object> map = new HashMap<String, Object>();
        map.put("modid", "lctestcars");
        map.put("name", "LC pack " + pack.getName());
        map.put("version", "1");
        FMLModContainer container = new FMLModContainer("lctest.cars.LcCars",
                new ModCandidate(pack, pack, pack.isDirectory() ? ContainerType.DIR : ContainerType.JAR), map);
        container.bindMetadata(MetadataCollection.from(null, ""));
        FMLClientHandler.instance().addModAsResource(container);
    }

    @Override public void renderers() {
        RenderingRegistry.registerEntityRenderingHandler(EntityLcCar.class, new RenderLcCar());
        FMLCommonHandler.instance().bus().register(this);
    }

    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.func_71410_x();
        if (mc.field_71439_g != null && mc.field_71439_g.field_70154_o instanceof EntityLcCar && mc.field_71462_r == null && !LcCars.leave) mc.func_147108_a(new GuiLcDrive());
    }
}
""",
    "lctest/cars/GuiLcDrive.java": """package lctest.cars;
import net.minecraft.client.settings.*;
import org.lwjgl.input.Keyboard;

public class GuiLcDrive extends net.minecraft.client.gui.GuiScreen {
    public static int ticks, others;

    @Override public void func_146269_k() {
        ticks++;
        GameSettings s = field_146297_k.field_71474_y;
        LcCars.gas = Keyboard.isKeyDown(s.field_74351_w.func_151463_i());
        for (KeyBinding key : new KeyBinding[] {s.field_74368_y, s.field_74314_A, s.field_151445_Q, s.field_74323_J, s.field_151447_Z, s.field_151457_aa, s.field_151458_ab}) {
            if (Keyboard.isKeyDown(key.func_151463_i())) others++;
        }
        if (Keyboard.isKeyDown(s.field_74311_E.func_151463_i()) || field_146297_k.field_71439_g.field_70154_o == null) {
            LcCars.gas = false;
            LcCars.leave = true;
            field_146297_k.func_147108_a(null);
        }
    }

    @Override public boolean func_73868_f() { return false; }
}
""",
    "lctest/cars/ItemLcCar.java": """package lctest.cars;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.world.World;

public class ItemLcCar extends Item {
    private final String car;
    public ItemLcCar(String car) { this.car = car; }

    @Override public boolean func_77648_a(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float a, float b, float c) {
        if (!world.field_72995_K) {
            EntityLcCar entity = new EntityLcCar(world);
            entity.func_70107_b(x + 0.5, y + 1, z + 0.5);
            world.func_72838_d(entity);
            System.out.println("LCCARS placed " + car);
        }
        return true;
    }
}
""",
    "lctest/cars/EntityLcCar.java": """package lctest.cars;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

public class EntityLcCar extends Entity {
    public EntityLcCar(World world) {
        super(world);
        func_70105_a(1.5F, 1.2F);
    }

    @Override public boolean func_70067_L() { return true; }

    @Override public boolean func_130002_c(EntityPlayer player) {
        if (!field_70170_p.field_72995_K) {
            LcCars.leave = false;
            player.func_70078_a(this);
        }
        return true;
    }

    @Override public void func_70071_h_() {
        super.func_70071_h_();
        if (field_70170_p.field_72995_K || field_70153_n == null) return;
        if (LcCars.leave) field_70153_n.func_70078_a(null);
        else if (LcCars.gas) func_70091_d(0, 0, 0.2);
    }

    @Override protected void func_70088_a() {}
    @Override protected void func_70037_a(NBTTagCompound tag) {}
    @Override protected void func_70014_b(NBTTagCompound tag) {}
}
""",
    "lctest/cars/LcModel.java": """package lctest.cars;
public abstract class LcModel extends net.minecraft.client.model.ModelBase {
    public abstract void draw();
}
""",
    "lctest/cars/RenderLcCar.java": """package lctest.cars;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

public class RenderLcCar extends net.minecraft.client.renderer.entity.Render {
    private static final ResourceLocation SKIN = new ResourceLocation("lctestcars", "skins/SkinCar.png");
    public static int drawn;
    public static String model = "none";
    private LcModel car;

    @Override public void func_76986_a(Entity entity, double x, double y, double z, float yaw, float partial) {
        if (car == null) {
            try {
                car = (LcModel) Class.forName("lctest.cars.model." + LcCars.CARS.values().iterator().next()).newInstance();
                model = car.getClass().getName();
            } catch (Throwable e) {
                model = e.toString();
                return;
            }
        }
        func_110776_a(SKIN);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        car.draw();
        GL11.glPopMatrix();
        drawn++;
    }

    @Override protected ResourceLocation func_110775_a(Entity entity) { return SKIN; }
}
""",
}

PACK = {
    "lctest/cars/model/ModelLcCar.java": """package lctest.cars.model;
import net.minecraft.client.model.ModelRenderer;

public class ModelLcCar extends lctest.cars.LcModel {
    private final ModelRenderer body = new ModelRenderer(this, 0, 0).func_78789_a(-10, 4, -16, 20, 8, 32);
    private final ModelRenderer wheels = new ModelRenderer(this, 0, 0).func_78789_a(-12, 0, -12, 24, 6, 6).func_78789_a(-12, 0, 6, 24, 6, 6);

    @Override public void draw() {
        body.func_78785_a(0.0625F);
        wheels.func_78785_a(0.0625F);
    }
}
""",
}

PACK_FILES = {
    "cars.txt": b"packcar ModelLcCar IconCar\n",
    "assets/lctestcars/textures/items/IconCar.png": png(255, 140, 0),
    "assets/lctestcars/skins/SkinCar.png": png(0, 170, 255),
    "assets/lctestcars/lang/en_US.lang": b"item.packcar.name=Car of the pack\n",
    "assets/lctestcars/sounds.json": b'{"Horn": {"category": "player", "sounds": ["minecraft:mob/cow/say1"]}}',
}


def archive(files):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in sorted(files.items()):
            z.writestr(name, data)
    return out.getvalue()


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    os.makedirs(sys.argv[1], exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = {**STUBS, **MOD, **PACK}
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        mod = {"mcmod.info": b'[{"modid": "lctestcars", "name": "LC content packs", "version": "1.0", "mcversion": "1.7.10"}]'}
        pack = dict(PACK_FILES)
        for rel, into in [(r, mod) for r in MOD] + [(r, pack) for r in PACK]:
            name = rel[:-5] + ".class"
            with open(os.path.join(classes, name), "rb") as f:
                into[name] = f.read()
    for name, files in (("lctestcars-1.0.jar", mod), ("lc-carpacks.zip", {"LcCars/Car Pack.zip": archive(pack), "LcCars/Damaged.zip": b"PK\x03\x04 cut off"})):
        with open(os.path.join(sys.argv[1], name), "wb") as f:
            f.write(archive(files))
        print(os.path.join(sys.argv[1], name))


if __name__ == "__main__":
    main()
