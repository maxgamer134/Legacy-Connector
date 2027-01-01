#!/usr/bin/env python3
"""Builds the test mod of scenario seatpart1710: a Minecraft 1.7.10 mod of our own (SRG names) with a multi-part entity whose one part is a seat
(a right click mounts it), which registers the part with the client world under the part's number and overrides setEntityId, and which puts a
network handler of its own after Forge's ``fml:packet_handler`` when the client connects (KyleBeep/Legacy-Connector#787).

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
    "net/minecraft/network/Packet": "package net.minecraft.network; public abstract class Packet {}",
    "net/minecraft/network/NetworkManager": "package net.minecraft.network; public class NetworkManager { public io.netty.channel.Channel channel() { return null; } }",
    "net/minecraft/nbt/NBTTagCompound": "package net.minecraft.nbt; public class NBTTagCompound {}",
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
                                   "public double field_70165_t, field_70163_u, field_70161_v; public Entity(net.minecraft.world.World w) {} "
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

@Mod(modid = "lctestseat", name = "LcTestSeat", version = "1.0")
public class SeatMod {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(EntityLcSeat.class, "seat", 1, this, 80, 3, false);
        FMLCommonHandler.instance().bus().register(this);
    }

    @SubscribeEvent
    public void connected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        event.manager.channel().pipeline().addAfter("fml:packet_handler", "lctestseat", new SeatPackets());
        System.out.println("lctestseat handler added");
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
