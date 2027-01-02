#!/usr/bin/env python3
"""Builds the test mod of scenario seatpart1710: a Minecraft 1.7.10 mod of our own (SRG names) with a multi-part entity whose one part is a seat
(a right click mounts it), which registers the part with the client world under the part's number and overrides setEntityId, and which puts a
network handler of its own after Forge's ``fml:packet_handler`` when the client connects (KyleBeep/Legacy-Connector#787). From then on it also does what JointBlock does on the
client: a DrawBlockHighlightEvent handler draws its own outline (here red, so a picture can count it) with lines and cancels the game's, and an
overlay handler takes Minecraft.ingameGUI for a GuiIngameForge.

A second entity is built like that mod's vehicle: an EntityLivingBase that is no EntityLiving, with a part, which counts up a value of its own in data
watcher slot 11 on the server (scenario seatpart1710-craft).

The class files are compiled against stand-ins of the game's, Forge's and netty's classes written here (names and descriptors only; they stay out
of the jar).

    py -3 tools/dev/verify/gen_seatparts_mod.py <out dir>      (writes <out dir>/lctestseat-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import os
import subprocess
import sys
import tempfile
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # it is run with -I (suite_jars.download)
from gen_dimension_swap_mod import tool  # noqa: E402

STUBS = {
    "cpw/mods/fml/common/Mod": "package cpw.mods.fml.common; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface Mod { "
                               "String modid(); String name() default \"\"; String version() default \"\"; "
                               "@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) @interface EventHandler {} }",
    "cpw/mods/fml/common/event/FMLInitializationEvent": "package cpw.mods.fml.common.event; public class FMLInitializationEvent {}",
    "cpw/mods/fml/common/registry/EntityRegistry": "package cpw.mods.fml.common.registry; public class EntityRegistry { public static void registerModEntity("
                                                   "Class c, String name, int id, Object mod, int range, int frequency, boolean velocity) {} }",
    "cpw/mods/fml/common/FMLCommonHandler": "package cpw.mods.fml.common; public class FMLCommonHandler { public static FMLCommonHandler instance() { return null; } "
                                            "public cpw.mods.fml.common.eventhandler.EventBus bus() { return null; } }",
    "cpw/mods/fml/common/eventhandler/EventBus": "package cpw.mods.fml.common.eventhandler; public class EventBus { public void register(Object o) {} }",
    "cpw/mods/fml/common/eventhandler/SubscribeEvent": "package cpw.mods.fml.common.eventhandler; import java.lang.annotation.*; "
                                                       "@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface SubscribeEvent {}",
    "cpw/mods/fml/common/network/FMLNetworkEvent": "package cpw.mods.fml.common.network; public class FMLNetworkEvent { "
                                                   "public static class ClientConnectedToServerEvent { public net.minecraft.network.NetworkManager manager; } }",
    "io/netty/channel/ChannelHandler": "package io.netty.channel; public interface ChannelHandler {}",
    "io/netty/channel/ChannelHandlerContext": "package io.netty.channel; public interface ChannelHandlerContext { ChannelHandlerContext fireChannelRead(Object o); }",
    "io/netty/channel/ChannelPipeline": "package io.netty.channel; public interface ChannelPipeline { ChannelPipeline addAfter(String base, String name, ChannelHandler h); }",
    "io/netty/channel/Channel": "package io.netty.channel; public interface Channel { ChannelPipeline pipeline(); }",
    "io/netty/channel/SimpleChannelInboundHandler": "package io.netty.channel; public abstract class SimpleChannelInboundHandler<I> implements ChannelHandler { "
                                                    "protected abstract void channelRead0(ChannelHandlerContext c, I message) throws Exception; }",
    "cpw/mods/fml/common/eventhandler/Event": "package cpw.mods.fml.common.eventhandler; public class Event { public void setCanceled(boolean c) {} }",
    "net/minecraftforge/common/MinecraftForge": "package net.minecraftforge.common; public class MinecraftForge { "
                                                "public static final cpw.mods.fml.common.eventhandler.EventBus EVENT_BUS = null; }",
    "net/minecraftforge/client/event/DrawBlockHighlightEvent": "package net.minecraftforge.client.event; public class DrawBlockHighlightEvent "
                                                               "extends cpw.mods.fml.common.eventhandler.Event { public net.minecraft.entity.player.EntityPlayer player; "
                                                               "public net.minecraft.util.MovingObjectPosition target; public float partialTicks; }",
    "net/minecraftforge/client/event/RenderGameOverlayEvent": "package net.minecraftforge.client.event; public class RenderGameOverlayEvent "
                                                              "extends cpw.mods.fml.common.eventhandler.Event { public static class Post extends RenderGameOverlayEvent {} }",
    "net/minecraftforge/client/GuiIngameForge": "package net.minecraftforge.client; public class GuiIngameForge extends net.minecraft.client.gui.GuiIngame {}",
    "net/minecraft/client/gui/GuiIngame": "package net.minecraft.client.gui; public class GuiIngame {}",
    "net/minecraft/client/Minecraft": "package net.minecraft.client; public class Minecraft { public net.minecraft.client.gui.GuiIngame field_71456_v; "
                                      "public static Minecraft func_71410_x() { return null; } }",
    "net/minecraft/client/renderer/RenderGlobal": "package net.minecraft.client.renderer; public class RenderGlobal { "
                                                  "public static void func_147590_a(net.minecraft.util.AxisAlignedBB box, int color) {} }",
    "net/minecraft/util/MovingObjectPosition": "package net.minecraft.util; public class MovingObjectPosition { public int field_72311_b, field_72312_c, field_72309_d; public net.minecraft.entity.Entity field_72308_g; }",
    "net/minecraft/util/AxisAlignedBB": "package net.minecraft.util; public class AxisAlignedBB { "
                                        "public static AxisAlignedBB func_72330_a(double a, double b, double c, double d, double e, double f) { return null; } "
                                        "public AxisAlignedBB func_72314_b(double x, double y, double z) { return null; } "
                                        "public AxisAlignedBB func_72325_c(double x, double y, double z) { return null; } }",
    "org/lwjgl/opengl/GL11": "package org.lwjgl.opengl; public class GL11 { public static void glEnable(int c) {} public static void glDisable(int c) {} "
                             "public static void glColor4f(float r, float g, float b, float a) {} public static void glLineWidth(float w) {} "
                             "public static void glDepthMask(boolean b) {} }",
    "net/minecraft/network/Packet": "package net.minecraft.network; public abstract class Packet {}",
    "net/minecraft/network/NetworkManager": "package net.minecraft.network; public class NetworkManager { public io.netty.channel.Channel channel() { return null; } }",
    "net/minecraft/nbt/NBTTagCompound": "package net.minecraft.nbt; public class NBTTagCompound { public void func_74776_a(String k, float v) {} "
                                        "public float func_74760_g(String k) { return 0; } }",
    "net/minecraft/item/ItemStack": "package net.minecraft.item; public class ItemStack {}",
    "net/minecraft/entity/DataWatcher": "package net.minecraft.entity; public class DataWatcher { public void func_75682_a(int id, Object v) {} "
                                        "public void func_75692_b(int id, Object v) {} public float func_111145_d(int id) { return 0; } }",
    "net/minecraft/entity/EntityLivingBase": "package net.minecraft.entity; import net.minecraft.item.ItemStack; import net.minecraft.nbt.NBTTagCompound; "
                                             "public abstract class EntityLivingBase extends Entity { public EntityLivingBase(net.minecraft.world.World w) { super(w); } "
                                             "protected void func_70088_a() {} public void func_70037_a(NBTTagCompound t) {} "
                                             "public void func_70014_b(NBTTagCompound t) {} public void func_70636_d() {} public abstract ItemStack func_70694_bm(); "
                                             "public abstract ItemStack func_71124_b(int s); public abstract void func_70062_b(int s, ItemStack i); "
                                             "public abstract ItemStack[] func_70035_c(); "
                                             "protected int field_70716_bi; protected double field_70709_bj, field_70710_bk, field_110152_bk, "
                                             "field_70712_bm, field_70705_bn; "
                                             "public void func_70056_a(double x, double y, double z, float yaw, float pitch, int steps) {} }",
    "net/minecraft/util/DamageSource": "package net.minecraft.util; public class DamageSource {}",
    "net/minecraft/entity/boss/EntityDragonPart": "package net.minecraft.entity.boss; public class EntityDragonPart {}",
    "net/minecraft/entity/IEntityMultiPart": "package net.minecraft.entity; public interface IEntityMultiPart { net.minecraft.world.World func_82194_d(); "
                                             "boolean func_70965_a(net.minecraft.entity.boss.EntityDragonPart p, net.minecraft.util.DamageSource s, float a); }",
    "net/minecraft/world/World": "package net.minecraft.world; public class World { public boolean field_72995_K; }",
    "net/minecraft/client/multiplayer/WorldClient": "package net.minecraft.client.multiplayer; public class WorldClient extends net.minecraft.world.World { "
                                                    "public void func_73027_a(int id, net.minecraft.entity.Entity e) {} }",
    "net/minecraft/entity/player/EntityPlayer": "package net.minecraft.entity.player; public class EntityPlayer extends net.minecraft.entity.Entity { "
                                                "public EntityPlayer() { super(null); } protected void func_70088_a() {} "
                                                "protected void func_70037_a(net.minecraft.nbt.NBTTagCompound t) {} "
                                                "protected void func_70014_b(net.minecraft.nbt.NBTTagCompound t) {} }",
    "net/minecraft/entity/Entity": "package net.minecraft.entity; public abstract class Entity { public net.minecraft.world.World field_70170_p; "
                                   "public double field_70165_t, field_70163_u, field_70161_v, field_70142_S, field_70137_T, field_70136_U; "
                                   "protected DataWatcher field_70180_af; public int field_70173_aa; public float field_70129_M; public Entity(net.minecraft.world.World w) {} "
                                   "protected abstract void func_70088_a(); protected abstract void func_70037_a(net.minecraft.nbt.NBTTagCompound t); "
                                   "protected abstract void func_70014_b(net.minecraft.nbt.NBTTagCompound t); public void func_70107_b(double x, double y, double z) {} "
                                   "protected void func_70105_a(float w, float h) {} public boolean func_70067_L() { return false; } "
                                   "public boolean func_130002_c(net.minecraft.entity.player.EntityPlayer p) { return false; } "
                                   "public void func_70078_a(Entity e) {} public void func_70071_h_() {} public void func_145769_d(int id) {} "
                                   "public int func_145782_y() { return 0; } public Entity[] func_70021_al() { return null; } }",
}

MOD = {
    "lctest/seat/SeatMod": """package lctest.seat;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import net.minecraftforge.common.MinecraftForge;

@Mod(modid = "lctestseat", name = "LcTestSeat", version = "1.0")
public class SeatMod {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(EntityLcSeat.class, "seat", 1, this, 80, 3, false);
        EntityRegistry.registerModEntity(EntityLcCraft.class, "craft", 2, this, 64, 1, true);
        FMLCommonHandler.instance().bus().register(this);
    }

    @SubscribeEvent
    public void connected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        event.manager.channel().pipeline().addAfter("fml:packet_handler", "lctestseat", new SeatPackets());
        System.out.println("lctestseat handler added");
        if (hud == null) {
            hud = new SeatHud();
            MinecraftForge.EVENT_BUS.register(hud);
        }
    }

    private SeatHud hud;
}""",
    "lctest/seat/SeatHud": """package lctest.seat;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import org.lwjgl.opengl.GL11;

public class SeatHud {
    private boolean saidOutline, saidHud, saidEntity;

    @SubscribeEvent
    public void highlight(DrawBlockHighlightEvent event) {
        EntityPlayer p = event.player;
        MovingObjectPosition hit = event.target;
        if (hit.field_72308_g != null) {
            if (!saidEntity) {
                saidEntity = true;
                System.setProperty("lctest.seat.entity", hit.field_72308_g.getClass().getSimpleName());
                System.out.println("lctestseat highlight for an entity " + hit.field_72308_g.getClass().getSimpleName());
            }
            return;
        }
        double t = event.partialTicks;
        double x = p.field_70142_S + (p.field_70165_t - p.field_70142_S) * t;
        double y = p.field_70137_T + (p.field_70163_u - p.field_70137_T) * t;
        double z = p.field_70136_U + (p.field_70161_v - p.field_70136_U) * t;
        GL11.glEnable(3042);
        GL11.glColor4f(1.0F, 0.0F, 0.0F, 1.0F);
        GL11.glLineWidth(6.0F);
        GL11.glDisable(3553);
        GL11.glDepthMask(false);
        RenderGlobal.func_147590_a(AxisAlignedBB.func_72330_a(hit.field_72311_b, hit.field_72312_c, hit.field_72309_d,
                hit.field_72311_b + 1, hit.field_72312_c + 1, hit.field_72309_d + 1).func_72314_b(0.002, 0.002, 0.002).func_72325_c(-x, -y, -z), -1);
        GL11.glDepthMask(true);
        GL11.glEnable(3553);
        GL11.glDisable(3042);
        event.setCanceled(true);
        if (!saidOutline) {
            saidOutline = true;
            System.setProperty("lctest.seat.outline", hit.field_72311_b + "," + hit.field_72312_c + "," + hit.field_72309_d);
            System.out.println("lctestseat outline drawn at " + hit.field_72311_b + " " + hit.field_72312_c + " " + hit.field_72309_d);
        }
    }

    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Post event) {
        GuiIngameForge forge = (GuiIngameForge) Minecraft.func_71410_x().field_71456_v;
        if (!saidHud && forge != null) {
            saidHud = true;
            System.setProperty("lctest.seat.hud", forge.getClass().getName());
            System.out.println("lctestseat hud is a GuiIngameForge");
        }
    }
}""",
    "lctest/seat/SeatPackets": """package lctest.seat;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import net.minecraft.network.Packet;

public class SeatPackets extends SimpleChannelInboundHandler<Packet> {
    protected void channelRead0(ChannelHandlerContext context, Packet packet) throws Exception {
        context.fireChannelRead(packet);
    }
}""",
    "lctest/seat/EntityLcSeat": """package lctest.seat;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.IEntityMultiPart;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

public class EntityLcSeat extends Entity implements IEntityMultiPart {
    private final EntityLcSeatPart[] parts;
    private boolean onClient;

    public EntityLcSeat(World world) {
        super(world);
        func_70105_a(0.2F, 0.2F);
        parts = new EntityLcSeatPart[] {new EntityLcSeatPart(world)};
    }

    public Entity[] func_70021_al() { return parts; }
    public World func_82194_d() { return field_70170_p; }
    public boolean func_70965_a(EntityDragonPart part, DamageSource source, float amount) { return false; }

    public void func_70071_h_() {
        parts[0].func_70107_b(field_70165_t, field_70163_u + 1.0, field_70161_v);
        // the part joins the client world under its own number, as a seat mod does so the client can name it
        if (field_70170_p.field_72995_K && !onClient) {
            onClient = true;
            ((WorldClient) field_70170_p).func_73027_a(parts[0].func_145782_y(), parts[0]);
        }
    }

    protected void func_70088_a() {}
    protected void func_70037_a(NBTTagCompound tag) {}
    protected void func_70014_b(NBTTagCompound tag) {}
}""",
    "lctest/seat/EntityLcCraft": """package lctest.seat;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityMultiPart;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

public class EntityLcCraft extends EntityLivingBase implements IEntityMultiPart {
    private final EntityLcSeatPart[] parts;

    public EntityLcCraft(World world) {
        super(world);
        func_70105_a(4.0F, 1.0F);
        parts = new EntityLcSeatPart[] {new EntityLcSeatPart(world)};
    }

    protected void func_70088_a() {
        super.func_70088_a();
        field_70180_af.func_75682_a(11, Float.valueOf(1.0F));
    }

    // a position from the server, taken as a craft with its own walking does it: only the targets are stored, and the base
    // class's living update walks to them
    public void func_70056_a(double x, double y, double z, float yaw, float pitch, int steps) {
        field_70129_M = 0.0F;
        field_70709_bj = x;
        field_70710_bk = y;
        field_110152_bk = z;
        field_70712_bm = yaw;
        field_70705_bn = pitch;
        field_70716_bi = steps;
    }

    public void func_70636_d() {
        super.func_70636_d();
        parts[0].func_70107_b(field_70165_t, field_70163_u + 1.0, field_70161_v);
        if (!field_70170_p.field_72995_K && field_70173_aa % 10 == 0) {
            field_70180_af.func_75692_b(11, Float.valueOf(field_70180_af.func_111145_d(11) + 1.0F));
        }
    }

    public void func_70037_a(NBTTagCompound tag) {
        super.func_70037_a(tag);
        field_70180_af.func_75692_b(11, Float.valueOf(tag.func_74760_g("lcEnergy")));
    }

    public void func_70014_b(NBTTagCompound tag) {
        super.func_70014_b(tag);
        tag.func_74776_a("lcEnergy", field_70180_af.func_111145_d(11));
    }

    public Entity[] func_70021_al() { return parts; }
    public World func_82194_d() { return field_70170_p; }
    public boolean func_70965_a(EntityDragonPart part, DamageSource source, float amount) { return false; }
    public ItemStack func_70694_bm() { return null; }
    public ItemStack func_71124_b(int slot) { return null; }
    public void func_70062_b(int slot, ItemStack stack) {}
    public ItemStack[] func_70035_c() { return new ItemStack[0]; }
}""",
    "lctest/seat/EntityLcSeatPart": """package lctest.seat;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

public class EntityLcSeatPart extends Entity {
    public EntityLcSeatPart(World world) {
        super(world);
        func_70105_a(1.0F, 1.0F);
    }

    public boolean func_70067_L() { return true; }

    public boolean func_130002_c(EntityPlayer player) {
        if (!field_70170_p.field_72995_K) player.func_70078_a(this);
        return true;
    }

    public void func_145769_d(int id) {
        super.func_145769_d(id);
    }

    public void func_70071_h_() {}
    protected void func_70088_a() {}
    protected void func_70037_a(NBTTagCompound tag) {}
    protected void func_70014_b(NBTTagCompound tag) {}
}""",
}


def write(folder, name, source):
    path = os.path.join(folder, name + ".java")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(source + "\n")
    return path


def main(out):
    with tempfile.TemporaryDirectory() as tmp:
        sources = [write(os.path.join(tmp, "src"), n, s) for n, s in list(STUBS.items()) + list(MOD.items())]
        classes = os.path.join(tmp, "classes")
        subprocess.run([tool("javac"), "-nowarn", "--release", "8", "-d", classes] + sources, check=True)
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestseat-1.0.jar")
        with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
            for name in MOD:
                z.write(os.path.join(classes, name + ".class"), name + ".class")
            z.writestr("mcmod.info", '[{"modid":"lctestseat","name":"LcTestSeat","version":"1.0","mcversion":"1.7.10"}]')
        print(jar)


if __name__ == "__main__":
    main(sys.argv[1])
