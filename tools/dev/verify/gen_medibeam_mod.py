#!/usr/bin/env python3
"""Builds the test mod of scenario medibeam1122-sound: a Forge 1.12.2 mod of our own (SRG names) whose healing sound travels the way a weapon mod's does
(KyleBeep/Legacy-Connector#178). A capability of the player holds an EntityDataManager of its own; the server changes a value in it, writes the dirty
entries into a SimpleNetworkWrapper message, and the client reads them with setEntryValues, compares before and after, and on a change starts a repeating
MovingSound (category NEUTRAL, one play, at 0,0,0 until its first update) at the player through Minecraft's SoundHandler. Every step adds a line to the system property ``lcmedi`` (``S:`` server,
``C:`` client). Setting the property ``lcmedi.heal`` to a number is the server's order to set the target.

The class files are compiled against stand-ins of the game's, Forge's and Netty's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_medibeam_mod.py <out dir>      (writes <out dir>/lctestmedibeam-1.0.jar; needs JDK 21's javac)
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

FML = "net/minecraftforge/fml/common/"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"
EVENT = "net.minecraftforge.fml.common.eventhandler.Event"
ENTRY = "net.minecraftforge.registries.IForgeRegistryEntry"
RL = "net.minecraft.util.ResourceLocation"
DM = "net.minecraft.network.datasync.EntityDataManager"
KEY = "net.minecraft.network.datasync.DataParameter"
NET = FML + "network/"
IMSG = "net.minecraftforge.fml.common.network.simpleimpl.IMessage"


def annotation(name, body, extra=""):
    package, simple = name.rsplit("/", 1)
    return name + ".java", "package %s;\n%s %s\npublic @interface %s { %s }\n" % (package.replace("/", "."), RUNTIME, extra, simple, body)


STUBS = [
    stub("io/netty/buffer/ByteBuf", "public abstract int readInt(); public abstract ByteBuf writeInt(int v);", kind="abstract class"),
    stub("com/google/common/util/concurrent/ListenableFuture", kind="interface", generics="<V>"),
    stub("net/minecraft/util/ResourceLocation", "public ResourceLocation(String s) {}"),
    stub("net/minecraft/util/ITickable", "void func_73660_a();", kind="interface"),
    stub("net/minecraft/util/SoundCategory", "NEUTRAL;", kind="enum"),
    stub("net/minecraft/util/EnumFacing", "UP;", kind="enum"),
    stub("net/minecraft/util/EnumHand", "MAIN_HAND;", kind="enum"),
    stub("net/minecraft/util/SoundEvent", "public SoundEvent(%s n) {}" % RL, extends=ENTRY + ".Impl<SoundEvent>"),
    stub("net/minecraft/nbt/NBTBase"),
    stub("net/minecraft/item/Item"),
    stub("net/minecraft/item/ItemStack", "public net.minecraft.item.Item func_77973_b() { return null; }"),
    stub("net/minecraft/world/World", "public boolean field_72995_K; public net.minecraft.entity.Entity func_73045_a(int id) { return null; }"),
    stub("net/minecraft/client/multiplayer/WorldClient", extends="net.minecraft.world.World"),
    stub("net/minecraft/entity/Entity",
         "public net.minecraft.world.World field_70170_p; public double field_70165_t, field_70163_u, field_70161_v; public boolean field_70128_L;"
         " public int func_145782_y() { return 0; }"
         " public boolean hasCapability(net.minecraftforge.common.capabilities.Capability<?> c, net.minecraft.util.EnumFacing f) { return false; }"
         " public <T> T getCapability(net.minecraftforge.common.capabilities.Capability<T> c, net.minecraft.util.EnumFacing f) { return null; }"),
    stub("net/minecraft/entity/EntityLivingBase",
         "public net.minecraft.item.ItemStack func_184586_b(net.minecraft.util.EnumHand h) { return null; }", extends="net.minecraft.entity.Entity"),
    stub("net/minecraft/entity/player/EntityPlayer", extends="net.minecraft.entity.EntityLivingBase"),
    stub("net/minecraft/entity/player/EntityPlayerMP", extends="net.minecraft.entity.player.EntityPlayer"),
    stub("net/minecraft/client/entity/EntityPlayerSP", extends="net.minecraft.entity.player.EntityPlayer"),
    stub("net/minecraft/client/Minecraft",
         "public net.minecraft.client.multiplayer.WorldClient field_71441_e;"
         " public static Minecraft func_71410_x() { return null; }"
         " public net.minecraft.client.audio.SoundHandler func_147118_V() { return null; }"
         " public com.google.common.util.concurrent.ListenableFuture<Object> func_152344_a(Runnable r) { return null; }"),
    stub("net/minecraft/client/audio/ISound", kind="interface"),
    stub("net/minecraft/client/audio/ITickableSound", kind="interface", extends="net.minecraft.client.audio.ISound, net.minecraft.util.ITickable"),
    stub("net/minecraft/client/audio/PositionedSound",
         "protected float field_147662_b, field_147660_d, field_147661_e, field_147658_f; protected boolean field_147659_g; protected int field_147665_h;"
         " protected PositionedSound(net.minecraft.util.SoundEvent e, net.minecraft.util.SoundCategory c) {}",
         kind="abstract class", implements="net.minecraft.client.audio.ISound"),
    stub("net/minecraft/client/audio/MovingSound",
         "protected boolean field_147668_j; protected MovingSound(net.minecraft.util.SoundEvent e, net.minecraft.util.SoundCategory c) { super(e, c); }",
         kind="abstract class", extends="net.minecraft.client.audio.PositionedSound", implements="net.minecraft.client.audio.ITickableSound"),
    stub("net/minecraft/client/audio/PositionedSoundRecord",
         "public PositionedSoundRecord(net.minecraft.util.SoundEvent e, net.minecraft.util.SoundCategory c, float volume, float pitch, float x, float y, float z)"
         " { super(e, c); }", extends="net.minecraft.client.audio.PositionedSound"),
    stub("net/minecraft/client/audio/SoundHandler",
         "public void func_147682_a(net.minecraft.client.audio.ISound s) {} public boolean func_147692_c(net.minecraft.client.audio.ISound s) { return false; }"),
    stub("net/minecraft/network/PacketBuffer", "public PacketBuffer(io.netty.buffer.ByteBuf b) {} public int readInt() { return 0; }"
         " public io.netty.buffer.ByteBuf writeInt(int v) { return this; }", extends="io.netty.buffer.ByteBuf"),
    stub("net/minecraft/network/datasync/DataSerializer", kind="interface", generics="<T>"),
    stub("net/minecraft/network/datasync/DataSerializers", "public static final net.minecraft.network.datasync.DataSerializer<Integer> field_187192_b = null;"),
    stub("net/minecraft/network/datasync/DataParameter",
         "public DataParameter(int id, net.minecraft.network.datasync.DataSerializer<T> s) {} public int func_187155_a() { return 0; }", generics="<T>"),
    stub("net/minecraft/network/datasync/EntityDataManager",
         "public EntityDataManager(net.minecraft.entity.Entity e) {}"
         " public <T> void func_187214_a(%(k)s<T> k, T v) {} public <T> T func_187225_a(%(k)s<T> k) { return null; }"
         " public <T> void func_187227_b(%(k)s<T> k, T v) {} public boolean func_187223_a() { return false; }"
         " public java.util.List<DataEntry<?>> func_187221_b() { return null; }"
         " public static void func_187229_a(java.util.List<DataEntry<?>> l, net.minecraft.network.PacketBuffer b) throws java.io.IOException {}"
         " public static java.util.List<DataEntry<?>> func_187215_b(net.minecraft.network.PacketBuffer b) throws java.io.IOException { return null; }"
         " public void func_187218_a(java.util.List<DataEntry<?>> l) {}"
         " public static class DataEntry<T> { public %(k)s<T> func_187205_a() { return null; } public T func_187206_b() { return null; } }" % {"k": KEY}),
    stub("net/minecraftforge/common/MinecraftForge", "public static final %s.EventBus EVENT_BUS = null;" % EVENT.rsplit(".", 1)[0]),
    stub(FML + "eventhandler/Event"),
    stub(FML + "eventhandler/EventBus", "public void register(Object o) {}"),
    annotation(FML + "eventhandler/SubscribeEvent", ""),
    (FML + "Mod.java", "package net.minecraftforge.fml.common;\n%s\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  %s @interface EventHandler {}\n}\n" % (RUNTIME, RUNTIME)),
    stub(FML + "event/FMLPreInitializationEvent"),
    stub(FML + "gameevent/TickEvent",
         "public enum Phase { START, END } public Phase phase;"
         " public static class PlayerTickEvent extends TickEvent { public net.minecraft.entity.player.EntityPlayer player; }", extends=EVENT),
    stub("net/minecraftforge/registries/IForgeRegistryEntry",
         "public static class Impl<V extends %s<V>> implements %s<V> { public final V setRegistryName(%s n) { return null; } }" % (ENTRY, ENTRY, RL),
         kind="interface", generics="<V>"),
    stub("net/minecraftforge/registries/IForgeRegistry", "void register(V v); V getValue(%s n);" % RL, kind="interface", generics="<V extends %s<V>>" % ENTRY),
    stub(FML + "registry/ForgeRegistries",
         "public static final net.minecraftforge.registries.IForgeRegistry<net.minecraft.util.SoundEvent> SOUND_EVENTS = null;"),
    stub("net/minecraftforge/event/RegistryEvent",
         "public static class Register<T extends %s<T>> extends RegistryEvent<T> { public net.minecraftforge.registries.IForgeRegistry<T> getRegistry() { return null; } }"
         % ENTRY, extends=EVENT, generics="<T extends %s<T>>" % ENTRY),
    stub("net/minecraftforge/event/AttachCapabilitiesEvent",
         "public T getObject() { return null; } public void addCapability(%s n, net.minecraftforge.common.capabilities.ICapabilityProvider p) {}" % RL,
         extends=EVENT, generics="<T>"),
    stub("net/minecraftforge/common/capabilities/Capability",
         "public interface IStorage<T> { net.minecraft.nbt.NBTBase writeNBT(Capability<T> c, T i, net.minecraft.util.EnumFacing f);"
         " void readNBT(Capability<T> c, T i, net.minecraft.util.EnumFacing f, net.minecraft.nbt.NBTBase n); }", generics="<T>"),
    stub("net/minecraftforge/common/capabilities/CapabilityManager",
         "INSTANCE; public <T> void register(Class<T> c, net.minecraftforge.common.capabilities.Capability.IStorage<T> s, java.util.concurrent.Callable<? extends T> f) {}",
         kind="enum"),
    annotation("net/minecraftforge/common/capabilities/CapabilityInject", "Class<?> value();"),
    stub("net/minecraftforge/common/capabilities/ICapabilityProvider",
         "boolean hasCapability(Capability<?> c, net.minecraft.util.EnumFacing f); <T> T getCapability(Capability<T> c, net.minecraft.util.EnumFacing f);",
         kind="interface"),
    stub("net/minecraftforge/fml/relauncher/Side", "CLIENT, SERVER;", kind="enum"),
    stub(NET + "simpleimpl/IMessage", "void fromBytes(io.netty.buffer.ByteBuf b); void toBytes(io.netty.buffer.ByteBuf b);", kind="interface"),
    stub(NET + "simpleimpl/MessageContext"),
    stub(NET + "simpleimpl/IMessageHandler", "REPLY onMessage(REQ m, MessageContext c);", kind="interface", generics="<REQ extends IMessage, REPLY extends IMessage>"),
    stub(NET + "simpleimpl/SimpleNetworkWrapper",
         "public <REQ extends IMessage, REPLY extends IMessage> void registerMessage(Class<? extends IMessageHandler<REQ, REPLY>> h, Class<REQ> m, int id,"
         " net.minecraftforge.fml.relauncher.Side s) {} public void sendTo(IMessage m, net.minecraft.entity.player.EntityPlayerMP p) {}"),
    stub(NET + "NetworkRegistry",
         "INSTANCE; public net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper newSimpleChannel(String n) { return null; }", kind="enum"),
]

MOD = {
    "Trace": """
public class Trace {
    public static synchronized void add(String line) { System.setProperty("lcmedi", System.getProperty("lcmedi", "") + line + ";"); }
}""",
    "Data": """
import net.minecraft.entity.Entity;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

public class Data implements ICapabilityProvider {
    public static final DataParameter<Integer> TARGET = new DataParameter<Integer>(0, DataSerializers.field_187192_b);
    @CapabilityInject(Data.class) public static Capability<Data> CAP;
    public final EntityDataManager manager;

    public Data(Entity owner) {
        manager = new EntityDataManager(owner);
        manager.func_187214_a(TARGET, Integer.valueOf(-1));
    }
    public int target() { return manager.func_187225_a(TARGET).intValue(); }
    public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CAP; }
    @SuppressWarnings("unchecked") public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CAP ? (T) this : null; }
}""",
    "Storage": """
import net.minecraft.nbt.NBTBase;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;

public class Storage implements Capability.IStorage<Data> {
    public NBTBase writeNBT(Capability<Data> c, Data i, EnumFacing f) { return null; }
    public void readNBT(Capability<Data> c, Data i, EnumFacing f, NBTBase n) {}
}""",
    "Factory": """
public class Factory implements java.util.concurrent.Callable<Data> {
    public Data call() { return null; }
}""",
    "TargetMessage": """
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

public class TargetMessage implements IMessage {
    int entity;
    List<EntityDataManager.DataEntry<?>> entries;

    public TargetMessage() {}
    TargetMessage(int entity, List<EntityDataManager.DataEntry<?>> entries) { this.entity = entity; this.entries = entries; }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(entity);
        try { EntityDataManager.func_187229_a(entries, new PacketBuffer(buf)); } catch (java.io.IOException e) { Trace.add("S:write failed " + e); }
    }
    public void fromBytes(ByteBuf buf) {
        entity = buf.readInt();
        try { entries = EntityDataManager.func_187215_b(new PacketBuffer(buf)); } catch (java.io.IOException e) { Trace.add("C:read failed " + e); }
    }
}""",
    "TargetHandler": """
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

public class TargetHandler implements IMessageHandler<TargetMessage, IMessage> {
    public IMessage onMessage(final TargetMessage message, MessageContext context) {
        Minecraft.func_71410_x().func_152344_a(new Runnable() {
            public void run() {
                try { apply(message); } catch (RuntimeException e) { Trace.add("C:failed " + e); } catch (LinkageError e) { Trace.add("C:failed " + e); }
            }
        });
        return null;
    }

    static void apply(TargetMessage message) {
        if (message.entries == null) { Trace.add("C:received no entries"); return; }
        for (EntityDataManager.DataEntry<?> e : message.entries) Trace.add("C:received key " + e.func_187205_a().func_187155_a() + " value " + e.func_187206_b());
        Entity found = Minecraft.func_71410_x().field_71441_e.func_73045_a(message.entity);
        if (found == null || !found.hasCapability(Data.CAP, null)) { Trace.add("C:no entity or capability " + found); return; }
        Data data = found.getCapability(Data.CAP, null);
        int before = data.target();
        data.manager.func_187218_a(message.entries);
        int after = data.target();
        Trace.add("C:before " + before + " after " + after);
        if (before == after || after <= 0) return;
        SoundEvent event = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("lctestmedibeam:heal"));
        if (event == null) { Trace.add("C:no sound event"); return; }
        EntityLivingBase at = (EntityLivingBase) found;
        // a sound of the weapon's own in the same tick, replaced at once as a weapon mod replaces a player's sound: told to end, the next one played
        SoundEvent shot = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("lctestmedibeam:weapon"));
        WeaponShot weapon = new WeaponShot(shot, at);
        Minecraft.func_71410_x().func_147118_V().func_147682_a(weapon);
        weapon.setDone();
        // the control beside it: a plain 1.12.2 sound with the same event, category and place, by the same call
        Minecraft.func_71410_x().func_147118_V().func_147682_a(new PositionedSoundRecord(event, SoundCategory.NEUTRAL, 2.0F, 1.0F,
                (float) at.field_70165_t, (float) at.field_70163_u, (float) at.field_70161_v));
        Trace.add("C:play");
        Minecraft.func_71410_x().func_147118_V().func_147682_a(new HealSound(event, at));
    }
}""",
    "HealSound": """
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;

public class HealSound extends MovingSound {
    private final EntityLivingBase entity;
    private final Item held;
    private int ticks;

    public HealSound(SoundEvent event, EntityLivingBase entity) {
        super(event, SoundCategory.NEUTRAL);
        this.entity = entity;
        this.held = entity.func_184586_b(EnumHand.MAIN_HAND).func_77973_b();
        this.field_147662_b = 2.0F;
        this.field_147659_g = false; // one play, as a weapon mod's healing sound: it starts at 0,0,0 until the first update
    }

    public void func_73660_a() {
        field_147660_d = (float) entity.field_70165_t;
        field_147661_e = (float) entity.field_70163_u;
        field_147658_f = (float) entity.field_70161_v;
        if (ticks++ == 0) Trace.add("C:update");
        if (entity.func_184586_b(EnumHand.MAIN_HAND).func_77973_b() != held) { Trace.add("C:done held item changed"); field_147668_j = true; }
        if (entity.field_70128_L) { Trace.add("C:done entity dead"); field_147668_j = true; }
        if (ticks == 10) Trace.add("C:playing after 10 ticks " + Minecraft.func_71410_x().func_147118_V().func_147692_c(this)
                + " weapon updates " + WeaponShot.updates);
    }
}""",
    "WeaponShot": """
import net.minecraft.client.audio.MovingSound;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;

public class WeaponShot extends MovingSound {
    static int updates;
    private final EntityLivingBase entity;

    public WeaponShot(SoundEvent event, EntityLivingBase entity) {
        super(event, SoundCategory.NEUTRAL);
        this.entity = entity;
        this.field_147662_b = 2.0F;
        this.field_147659_g = true; // a loop: nothing but setDone ends it
        updates = 0;
    }

    public void setDone() { field_147668_j = true; }

    public void func_73660_a() {
        updates++;
        field_147660_d = (float) entity.field_70165_t;
        field_147661_e = (float) entity.field_70163_u;
        field_147658_f = (float) entity.field_70161_v;
    }
}""",
    "MediMod": """
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

@Mod(modid = "lctestmedibeam", name = "LC medi beam sound", version = "1.0")
public class MediMod {
    private static SimpleNetworkWrapper network;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        CapabilityManager.INSTANCE.register(Data.class, new Storage(), new Factory());
        network = NetworkRegistry.INSTANCE.newSimpleChannel("lctestmedi");
        network.registerMessage(TargetHandler.class, TargetMessage.class, 0, Side.CLIENT);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void sounds(RegistryEvent.Register<SoundEvent> event) {
        for (String path : new String[] {"heal", "weapon"}) {
            ResourceLocation name = new ResourceLocation("lctestmedibeam:" + path);
            event.getRegistry().register(new SoundEvent(name).setRegistryName(name));
        }
    }

    @SubscribeEvent
    public void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer) {
            event.addCapability(new ResourceLocation("lctestmedibeam:data"), new Data(event.getObject()));
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (event.phase != TickEvent.Phase.END || player.field_70170_p.field_72995_K) return;
        Data data = player.getCapability(Data.CAP, null);
        String order = System.getProperty("lcmedi.heal");
        if (order != null) {
            System.clearProperty("lcmedi.heal");
            if (data == null) { Trace.add("S:no capability"); return; }
            int before = data.target();
            data.manager.func_187227_b(Data.TARGET, Integer.valueOf(Integer.parseInt(order)));
            Trace.add("S:set " + before + " to " + data.target() + " dirty " + data.manager.func_187223_a());
        }
        if (data != null && data.manager.func_187223_a()) {
            java.util.List<net.minecraft.network.datasync.EntityDataManager.DataEntry<?>> dirty = data.manager.func_187221_b();
            Trace.add("S:send " + (dirty == null ? 0 : dirty.size()) + " entries");
            network.sendTo(new TargetMessage(player.func_145782_y(), dirty), (EntityPlayerMP) player);
        }
    }
}""",
}

SOUNDS = ('{"heal": {"category": "neutral", "sounds": ["minecraft:random/orb"]},'
          ' "weapon": {"category": "neutral", "sounds": ["minecraft:random/orb"]}}')


def main(out):
    sources = dict(STUBS + [("lctest/medibeam/%s.java" % name, "package lctest.medibeam;\n" + body) for name, body in MOD.items()])
    os.makedirs(out, exist_ok=True)
    jar = os.path.join(out, "lctestmedibeam-1.0.jar")
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources],
                       check=True)
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("mcmod.info", '[{"modid": "lctestmedibeam", "name": "LC medi beam sound", "version": "1.0", "mcversion": "1.12.2"}]')
            z.writestr("assets/lctestmedibeam/sounds.json", SOUNDS)
            folder = os.path.join(classes, "lctest", "medibeam")
            for name in sorted(os.listdir(folder)):
                z.write(os.path.join(folder, name), "lctest/medibeam/" + name)
    print(jar)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
