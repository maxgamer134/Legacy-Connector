#!/usr/bin/env python3
"""Builds the test mod of scenario faults1201-named: a Forge 1.20.1 jar with one fault of each kind a report has to tell apart, and hooks in each state a
mixin can be in.

Faults (lctest.faults.Faults), each done once when a scenario calls it:
  missing()   calls Mth.lcGone(int), a member no Minecraft version has: what a mod sees that calls a method 1.21.1 dropped
  stub()      calls ListenerList.register(...) of Forge's event bus, which does nothing in the layer
  Handler     a handler of PlayerEvent.ItemPickupEvent, which does not come until the player picks something up
Hooks (package lctest.faults.mixin, none required):
  AppliedMixin   Entity.getMaxAirSupply: applies, and answers Faults.air when a scenario set it
  WaitingMixin   EditServerScreen.onClose: a class the game loads when that screen opens (only the server list names it; what the title screen
                 or the screen that makes a world names is loaded with those); until then the hook is neither applied nor lost
  LostMixin      two hooks into methods that Entity does not have: a plain name, and a compiler's lambda name
The mixin plugin writes every class a mixin was applied to into the system property lctestfaults.applied.

    py -3 tools/dev/verify/gen_three_faults_mod.py <out dir>      (writes <out dir>/lctestfaults-1.0.jar)

Needs what gen_dimension_swap_mod.py needs, and ASM's asm-tree from the Gradle cache. The jar is a test fixture: keep it in a gitignored test-mods-* folder,
never commit it.
"""
import glob
import json
import os
import shutil
import subprocess
import sys
import tempfile

from gen_dimension_swap_mod import MODS_TOML, ROOT, tool

ANNOTATION = """@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
public @interface """

SOURCES = {
    # stand-ins of Forge's own types and of the missing member, left out of the jar
    "net/minecraftforge/fml/common/Mod.java": "package net.minecraftforge.fml.common;\n" + ANNOTATION + "Mod { String value(); }\n",
    "net/minecraftforge/eventbus/api/SubscribeEvent.java": "package net.minecraftforge.eventbus.api;\n" + ANNOTATION + "SubscribeEvent {}\n",
    "net/minecraftforge/eventbus/api/Event.java": "package net.minecraftforge.eventbus.api;\npublic class Event {}\n",
    "net/minecraftforge/eventbus/api/EventPriority.java": "package net.minecraftforge.eventbus.api;\npublic enum EventPriority { HIGHEST, HIGH, NORMAL, LOW, LOWEST }\n",
    "net/minecraftforge/eventbus/api/IEventListener.java": "package net.minecraftforge.eventbus.api;\npublic interface IEventListener { void invoke(Event e); }\n",
    "net/minecraftforge/eventbus/api/IEventBus.java": "package net.minecraftforge.eventbus.api;\npublic interface IEventBus { void register(Object target); }\n",
    "net/minecraftforge/eventbus/ListenerList.java": """package net.minecraftforge.eventbus;
public class ListenerList {
    public void register(int id, net.minecraftforge.eventbus.api.EventPriority priority, net.minecraftforge.eventbus.api.IEventListener listener) {}
}
""",
    "net/minecraftforge/common/MinecraftForge.java": """package net.minecraftforge.common;
public class MinecraftForge { public static final net.minecraftforge.eventbus.api.IEventBus EVENT_BUS = null; }
""",
    "net/minecraftforge/event/entity/player/PlayerEvent.java": """package net.minecraftforge.event.entity.player;
public class PlayerEvent extends net.minecraftforge.eventbus.api.Event {
    public static class ItemPickupEvent extends PlayerEvent {}
}
""",
    "net/minecraft/util/Mth.java": "package net.minecraft.util;\npublic class Mth { public static int lcGone(int i) { return i; } }\n",
    # the mod
    "lctest/faults/LcTestFaults.java": """package lctest.faults;
@net.minecraftforge.fml.common.Mod("lctestfaults")
public class LcTestFaults {
    public LcTestFaults() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Handler());
    }
}
""",
    "lctest/faults/Handler.java": """package lctest.faults;
public class Handler {
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onPickup(net.minecraftforge.event.entity.player.PlayerEvent.ItemPickupEvent e) {
        Faults.pickups++;
    }
}
""",
    "lctest/faults/Faults.java": """package lctest.faults;
public final class Faults {
    public static volatile int pickups;
    public static volatile int airCalls;
    public static volatile int closed;
    public static volatile int lost;
    /** What getMaxAirSupply answers; 0: the game's own. */
    public static volatile int air;
    public static String missing() {
        try {
            return "answered " + net.minecraft.util.Mth.lcGone(1);
        } catch (Throwable t) {
            return "threw " + t.getClass().getSimpleName();
        }
    }
    public static String stub() {
        new net.minecraftforge.eventbus.ListenerList().register(0, net.minecraftforge.eventbus.api.EventPriority.NORMAL, null);
        return "called";
    }
}
""",
    "lctest/faults/mixin/AppliedMixin.java": """package lctest.faults.mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@org.spongepowered.asm.mixin.Mixin(net.minecraft.world.entity.Entity.class)
public abstract class AppliedMixin {
    @Inject(method = "getMaxAirSupply", at = @At("HEAD"), cancellable = true)
    private void lctestfaults$air(CallbackInfoReturnable<Integer> cir) {
        lctest.faults.Faults.airCalls++;
        if (lctest.faults.Faults.air > 0) cir.setReturnValue(lctest.faults.Faults.air);
    }
}
""",
    "lctest/faults/mixin/WaitingMixin.java": """package lctest.faults.mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@org.spongepowered.asm.mixin.Mixin(net.minecraft.client.gui.screens.EditServerScreen.class)
public abstract class WaitingMixin {
    @Inject(method = "onClose", at = @At("HEAD"))
    private void lctestfaults$close(CallbackInfo ci) {
        lctest.faults.Faults.closed++;
    }
}
""",
    "lctest/faults/mixin/LostMixin.java": """package lctest.faults.mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@org.spongepowered.asm.mixin.Mixin(net.minecraft.world.entity.Entity.class)
public abstract class LostMixin {
    @Inject(method = "lcGoneHook()V", at = @At("HEAD"), remap = false, require = 0)
    private void lctestfaults$plain(CallbackInfo ci) {
        lctest.faults.Faults.lost++;
    }
    @Inject(method = "lambda$lcGoneHook$77()V", at = @At("HEAD"), remap = false, require = 0)
    private void lctestfaults$lambda(CallbackInfo ci) {
        lctest.faults.Faults.lost++;
    }
}
""",
    "lctest/faults/FaultsPlugin.java": """package lctest.faults;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
public class FaultsPlugin implements org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin {
    public void onLoad(String mixinPackage) {}
    public String getRefMapperConfig() { return null; }
    public boolean shouldApplyMixin(String target, String mixin) { return true; }
    public void acceptTargets(Set<String> mine, Set<String> others) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        String m = mixin.substring(mixin.lastIndexOf('.') + 1);
        synchronized (FaultsPlugin.class) {
            System.setProperty("lctestfaults.applied", System.getProperty("lctestfaults.applied", "") + m + " ");
        }
    }
}
""",
}

MIXINS = {"required": True, "minVersion": "0.8", "package": "lctest.faults.mixin", "compatibilityLevel": "JAVA_17", "plugin": "lctest.faults.FaultsPlugin",
          "refmap": "lctestfaults.refmap.json", "mixins": ["AppliedMixin", "LostMixin"], "client": ["WaitingMixin"], "injectors": {"defaultRequire": 0}}
REFMAP = {"lctest/faults/mixin/AppliedMixin": {"getMaxAirSupply": "Lnet/minecraft/world/entity/Entity;m_6062_()I"},
          "lctest/faults/mixin/WaitingMixin": {"onClose": "Lnet/minecraft/client/gui/screens/EditServerScreen;m_7379_()V"}}


def cached(group, name):
    jars = glob.glob(os.path.join(os.path.expanduser("~"), ".gradle", "caches", "modules-2", "files-2.1", group, name, "*", "*", name + "-*.jar"))
    return sorted(j for j in jars if not j.endswith(("-sources.jar", "-javadoc.jar")))


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.abspath(sys.argv[1])
    merged = sorted(glob.glob(os.path.join(ROOT, "build", "moddev", "artifacts", "neoforge-*-merged.jar")))
    mixin = [j for j in cached("org.spongepowered", "mixin") if os.path.basename(j).startswith("mixin-0.8")] or cached("net.fabricmc", "sponge-mixin")
    tree, asm = cached("org.ow2.asm", "asm-tree"), cached("org.ow2.asm", "asm")
    if not (merged and mixin and tree and asm):
        sys.exit("needs a build's merged NeoForge jar, and Mixin 0.8, asm and asm-tree in the Gradle cache")
    work = tempfile.mkdtemp(prefix="lctestfaults-")
    try:
        src, classes = os.path.join(work, "src"), os.path.join(work, "classes")
        for rel, text in SOURCES.items():
            p = os.path.join(src, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            with open(p, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        subprocess.run([tool("javac"), "--release", "17", "-proc:none", "-nowarn", "-implicit:none", "-sourcepath", src, "-Xprefer:newer", "-cp",
                        os.pathsep.join([merged[-1], mixin[-1], tree[-1], asm[-1]]), "-d", classes] + [os.path.join(src, rel) for rel in SOURCES], check=True)
        shutil.rmtree(os.path.join(classes, "net"))
        os.makedirs(os.path.join(classes, "META-INF"), exist_ok=True)
        toml = MODS_TOML.replace("lctestdim", "lctestfaults").replace("changeDimension destination swap", "one fault of each kind")
        for rel, text in (("META-INF/mods.toml", toml), ("lctestfaults.mixins.json", json.dumps(MIXINS, indent=2)),
                          ("lctestfaults.refmap.json", json.dumps({"mappings": REFMAP, "data": {"searge": REFMAP}}, indent=2))):
            with open(os.path.join(classes, rel), "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        manifest = os.path.join(work, "MANIFEST.MF")
        with open(manifest, "w", encoding="utf-8", newline="\n") as f:
            f.write("Manifest-Version: 1.0\nMixinConfigs: lctestfaults.mixins.json\n")
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestfaults-1.0.jar")
        if os.path.exists(jar):
            os.remove(jar)
        subprocess.run([tool("jar"), "cfm", jar, manifest, "-C", classes, "."], check=True)
        print(jar)
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
