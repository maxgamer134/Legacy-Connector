#!/usr/bin/env python3
"""Builds the test mods of the scenarios events1165-counting and events1201-counting: Forge jars of our own code, in their version's class names, that
note every event their subscribers get in the system property ``lcev`` (``S:Name;`` from the server thread, ``C:Name;`` from any other).

The property ``lcexp``, when set, is the experience a BreakEvent subscriber leaves on the event; with ``lcallow`` set the bone meal subscriber answers
ALLOW. ``lcspeed``, ``lcharvest``, ``lccancel`` (a placed block) and ``lcfuel`` steer the
other subscribers, ``lchide`` names a HUD element the overlay subscriber cancels; ``lcloot`` says whether the dungeon chest table had a pool "main" when it loaded. Ticks, and the living tick of a rider, are noted once until the property is cleared.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_events_mod.py <out dir>      (writes lctestevents1165-1.0.jar and lctestevents1201-1.0.jar; needs JDK 21's javac)
"""
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

F = "net/minecraftforge/"
PE = F + "event/entity/player/"
LE = F + "event/entity/living/"

ERAS = {
    "1165": dict(entity="net/minecraft/entity/Entity", living="net/minecraft/entity/LivingEntity", player="net/minecraft/entity/player/PlayerEntity",
                 passenger="func_184218_aH", living_of="getEntityLiving", tick="LivingUpdateEvent", world="world", join="EntityJoinWorldEvent",
                 location="net/minecraft/util/ResourceLocation", loot="net/minecraft/loot", screen="net/minecraft/client/gui/screen/Screen",
                 level_tick="WorldTickEvent", release="8", loader="[36,)", minecraft="[1.16.5,1.17)", pack=6),
    "1201": dict(entity="net/minecraft/world/entity/Entity", living="net/minecraft/world/entity/LivingEntity",
                 player="net/minecraft/world/entity/player/Player", passenger="m_20159_", living_of="getEntity", tick="LivingTickEvent", world="level",
                 join="EntityJoinLevelEvent", location="net/minecraft/resources/ResourceLocation",
                 loot="net/minecraft/world/level/storage/loot", screen="net/minecraft/client/gui/screens/Screen", level_tick="LevelTickEvent", release="17", loader="[47,)", minecraft="[1.20.1,1.21)", pack=15),
}


def source(name, body):
    package, simple = name.rsplit("/", 1)
    return name + ".java", "package %s;\n%s\n" % (package.replace("/", "."), body % {"name": simple})


def stubs(e):
    d = lambda n: n.replace("/", ".")
    event = d(F + "eventbus/api/Event")
    out = [
        source(e["entity"], "public class %(name)s { public boolean " + e["passenger"] + "() { return false; } }"),
        source(e["living"], "public class %(name)s extends " + d(e["entity"]) + " {}"),
        source(e["player"], "public class %(name)s extends " + d(e["living"]) + " {}"),
        source(F + "eventbus/api/Event", "public class %(name)s { public enum Result { DENY, DEFAULT, ALLOW } public void setResult(Result r) {} public void setCanceled(boolean c) {} }"),
        source(F + "eventbus/api/SubscribeEvent", "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface %(name)s {}"),
        source(F + "eventbus/api/IEventBus", "public interface %(name)s { void register(Object o); }"),
        source(F + "common/MinecraftForge", "public class %%(name)s { public static final %s EVENT_BUS = null; }" % d(F + "eventbus/api/IEventBus")),
        source(F + "fml/common/Mod", "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\npublic @interface %(name)s { String value(); }"),
    ]

    def events(name, inner, members=""):
        body = " ".join("public static class %s extends %s { %s }" % (i, event, members) for i in inner)
        out.append(source(name, "public class %%(name)s extends %s { %s }" % (event, body)))

    def one(name, members=""):
        out.append(source(name, "public class %%(name)s extends %s { %s }" % (event, members)))

    of_living = "public %s %s() { return null; }" % (d(e["living"]), e["living_of"])
    events(LE + "LivingEvent", [e["tick"]], of_living)
    for n in ("LivingAttackEvent", "LivingDeathEvent", "LivingDropsEvent"):
        one(LE + n)
    one(LE + "LivingHurtEvent", "public float getAmount() { return 0; }")
    events(F + "event/%s/BlockEvent" % e["world"], ["BreakEvent", "EntityPlaceEvent"], "public int getExpToDrop() { return 0; } public void setExpToDrop(int x) {}")
    one(F + "event/entity/" + e["join"], "public %s getEntity() { return null; }" % d(e["entity"]))
    events(PE + "PlayerInteractEvent", ["LeftClickBlock", "RightClickBlock", "RightClickItem", "RightClickEmpty"])
    events(PE + "PlayerEvent", ["ItemPickupEvent", "ItemCraftedEvent", "ItemSmeltedEvent", "PlayerRespawnEvent", "PlayerChangedDimensionEvent", "Clone", "BreakSpeed", "HarvestCheck"],
           "public void setNewSpeed(float f) {} public void setCanHarvest(boolean b) {}")
    out.append(source(e["location"], "public class %(name)s {}"))
    out.append(source(e["loot"] + "/LootPool", "public class %(name)s {}"))
    out.append(source(e["loot"] + "/LootTable", "public class %%(name)s { public %s getPool(String n) { return null; } }" % d(e["loot"] + "/LootPool")))
    one(F + "event/LootTableLoadEvent", "public %s getName() { return null; } public %s getTable() { return null; }" % (d(e["location"]), d(e["loot"] + "/LootTable")))
    one(F + "event/furnace/FurnaceFuelBurnTimeEvent", "public void setBurnTime(int t) {}")
    for n in ("EntityItemPickupEvent", "BonemealEvent", "FillBucketEvent"):
        one(PE + n)
    cl = F + "client/event/"
    out.append(source(e["screen"], "public class %(name)s {}"))
    scr = d(e["screen"])
    if e is ERAS["1165"]:
        element = d(cl + "RenderGameOverlayEvent") + ".ElementType"
        out.append(source(cl + "RenderGameOverlayEvent", "public class %%(name)s extends %s { public enum ElementType { ALL } public ElementType getType() { return null; } "
                          "public static class Pre extends RenderGameOverlayEvent {} public static class Post extends RenderGameOverlayEvent {} }" % event))
        one(cl + "GuiOpenEvent", "public %s getGui() { return null; }" % scr)
        out.append(source(cl + "GuiScreenEvent", "public class %%(name)s extends %s { "
                          "public static class InitGuiEvent extends GuiScreenEvent { public static class Post extends InitGuiEvent {} } "
                          "public static class DrawScreenEvent extends GuiScreenEvent { public static class Post extends DrawScreenEvent {} } }" % event))
        events(cl + "InputEvent", ["KeyInputEvent", "MouseInputEvent"], "public int getAction() { return 0; }")
        one(cl + "RenderWorldLastEvent")
    else:
        gui = F + "client/gui/overlay/NamedGuiOverlay"
        out.append(source(gui, "public class %%(name)s { public %s id() { return null; } }" % d(e["location"])))
        out.append(source(cl + "RenderGuiOverlayEvent", "public class %%(name)s extends %s { public %s getOverlay() { return null; } "
                          "public static class Pre extends RenderGuiOverlayEvent {} public static class Post extends RenderGuiOverlayEvent {} }" % (event, d(gui))))
        out.append(source(cl + "ScreenEvent", "public class %%(name)s extends %s { public %s getScreen() { return null; } "
                          "public static class Opening extends ScreenEvent {} "
                          "public static class Init extends ScreenEvent { public static class Post extends Init {} } "
                          "public static class Render extends ScreenEvent { public static class Post extends Render {} } }" % (event, scr)))
        out.append(source(cl + "InputEvent", "public class %%(name)s extends %s { "
                          "public static class Key extends InputEvent { public int getAction() { return 0; } } "
                          "public static class MouseButton extends InputEvent { public int getAction() { return 0; } public static class Post extends MouseButton {} } }" % event))
        out.append(source(cl + "RenderLevelStageEvent", "public class %%(name)s extends %s { public static class Stage {} public Stage getStage() { return null; } }" % event))
    tick = F + "event/TickEvent"
    kinds = ["PlayerTickEvent", e["level_tick"], "ServerTickEvent", "ClientTickEvent", "RenderTickEvent"]
    out.append(source(tick, "public class %%(name)s extends %s { public enum Phase { START, END } public final Phase phase = null; %s }"
                      % (event, " ".join("public static class %s extends TickEvent {}" % k for k in kinds))))
    return dict(out)


def mod(e, version):
    d = lambda n: n.replace("/", ".")
    handlers = []

    def on(cls, body):
        handlers.append("    @SubscribeEvent\n    public void h%d(%s e) { %s }" % (len(handlers), d(cls), body))

    def count(cls, name):
        on(cls, 'add("%s");' % name)

    living = d(e["living"])
    on(LE + "LivingEvent." + e["tick"], '%s l = e.%s(); if (l.%s()) once(l instanceof %s ? "PlayerRider" : "Rider");'
       % (living, e["living_of"], e["passenger"], d(e["player"])))
    count(LE + "LivingAttackEvent", "Attack")
    on(LE + "LivingHurtEvent", 'add("Hurt." + Math.round(e.getAmount()));')
    count(LE + "LivingDeathEvent", "Death")
    count(LE + "LivingDropsEvent", "Drops")
    on(F + "event/%s/BlockEvent.BreakEvent" % e["world"],
       'add("Break." + (e.getExpToDrop() > 0 ? "xp" : "none")); String x = System.getProperty("lcexp"); if (x != null) e.setExpToDrop(Integer.parseInt(x));')
    on(F + "event/entity/" + e["join"], 'add(e.getEntity() instanceof %s ? "JoinPlayer" : "Join");' % d(e["player"]))
    for cls, name in (("LeftClickBlock", "Left"), ("RightClickBlock", "RightBlock"), ("RightClickItem", "RightItem"), ("RightClickEmpty", "RightEmpty")):
        count(PE + "PlayerInteractEvent." + cls, name)
    for cls, name in (("ItemPickupEvent", "Pickup"), ("ItemCraftedEvent", "Crafted"), ("ItemSmeltedEvent", "Smelted"), ("PlayerRespawnEvent", "Respawn"),
                      ("PlayerChangedDimensionEvent", "Changed"), ("Clone", "Clone")):
        count(PE + "PlayerEvent." + cls, name)
    count(PE + "EntityItemPickupEvent", "AskPickup")
    on(PE + "BonemealEvent", 'add("Bonemeal"); if (System.getProperty("lcallow") != null) e.setResult(net.minecraftforge.eventbus.api.Event.Result.ALLOW);')
    count(PE + "FillBucketEvent", "Bucket")
    for kind, name in (("PlayerTickEvent", "PlayerTick"), (e["level_tick"], "LevelTick"), ("ServerTickEvent", "ServerTick"),
                       ("ClientTickEvent", "ClientTick"), ("RenderTickEvent", "RenderTick")):
        on(F + "event/TickEvent." + kind, 'once("%s." + e.phase);' % name)
    on(PE + "PlayerEvent.BreakSpeed", 'once("BreakSpeed"); String x = System.getProperty("lcspeed"); if (x != null) e.setNewSpeed(Float.parseFloat(x));')
    on(PE + "PlayerEvent.HarvestCheck", 'once("Harvest"); if (System.getProperty("lcharvest") != null) e.setCanHarvest(true);')
    on(F + "event/%s/BlockEvent.EntityPlaceEvent" % e["world"], 'add("Place"); if (System.getProperty("lccancel") != null) e.setCanceled(true);')
    on(F + "event/furnace/FurnaceFuelBurnTimeEvent", 'String x = System.getProperty("lcfuel"); if (x != null) e.setBurnTime(Integer.parseInt(x));')
    on(F + "event/LootTableLoadEvent", 'if (String.valueOf(e.getName()).equals("minecraft:chests/simple_dungeon")) '
       'System.setProperty("lcloot", e.getTable().getPool("main") != null ? "main" : "none");')
    cl = F + "client/event/"
    if e is ERAS["1165"]:
        for half in ("Pre", "Post"):
            on(cl + "RenderGameOverlayEvent." + half, 'once("Hud.%s." + e.getType());' % half
               + (' if (String.valueOf(e.getType()).equals(System.getProperty("lchide"))) e.setCanceled(true);' if half == "Pre" else ""))
        on(cl + "GuiOpenEvent", 'add(e.getGui() == null ? "Open.none" : "Open.screen");')
        on(cl + "GuiScreenEvent.InitGuiEvent.Post", 'once("Init");')
        on(cl + "GuiScreenEvent.DrawScreenEvent.Post", 'once("Draw");')
        on(cl + "InputEvent.KeyInputEvent", 'once("Key." + e.getAction());')
        on(cl + "InputEvent.MouseInputEvent", 'once("Mouse." + e.getAction());')
        on(cl + "RenderWorldLastEvent", 'once("WorldLast");')
    else:
        for half in ("Pre", "Post"):
            on(cl + "RenderGuiOverlayEvent." + half, 'String id = String.valueOf(e.getOverlay().id()); once("Hud.%s." + id);' % half
               + (' if (id.equals(System.getProperty("lchide"))) e.setCanceled(true);' if half == "Pre" else ""))
        on(cl + "ScreenEvent.Opening", 'add(e.getScreen() == null ? "Open.none" : "Open.screen");')
        on(cl + "ScreenEvent.Init.Post", 'once("Init");')
        on(cl + "ScreenEvent.Render.Post", 'once("Draw");')
        on(cl + "InputEvent.Key", 'once("Key." + e.getAction());')
        on(cl + "InputEvent.MouseButton.Post", 'once("Mouse." + e.getAction());')
        on(cl + "RenderLevelStageEvent", 'once("Stage." + e.getStage());')
    text = """package lctest.events%s;

import net.minecraftforge.eventbus.api.SubscribeEvent;

@net.minecraftforge.fml.common.Mod("lctestevents%s")
public class LcEvents {
    public LcEvents() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }

    private static String entry(String name) {
        return (Thread.currentThread().getName().startsWith("Server") ? "S:" : "C:") + name + ";";
    }

    private static synchronized void add(String name) {
        System.setProperty("lcev", System.getProperty("lcev", "") + entry(name));
    }

    private static synchronized void once(String name) {
        String all = System.getProperty("lcev", "");
        String one = entry(name);
        if (!all.contains(one)) System.setProperty("lcev", all + one);
    }

%s
}
""" % (version, version, "\n\n".join(handlers))
    return "lctest/events%s/LcEvents.java" % version, text


def javac():
    home = os.environ.get("JAVA_HOME")
    if home:
        for name in ("javac.exe", "javac"):
            path = os.path.join(home, "bin", name)
            if os.path.isfile(path):
                return path
    path = shutil.which("javac")
    if not path:
        sys.exit("javac not found: set JAVA_HOME to JDK 21")
    return path


def build(version, out):
    e = ERAS[version]
    work = tempfile.mkdtemp(prefix="lctestevents-")
    try:
        src, classes = os.path.join(work, "src"), os.path.join(work, "classes")
        sources = stubs(e)
        sources.update([mod(e, version)])
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        subprocess.run([javac(), "--release", e["release"], "-proc:none", "-nowarn", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        mod_id = "lctestevents" + version
        toml = ('modLoader="javafml"\nloaderVersion="%s"\nlicense="MIT"\n[[mods]]\nmodId="%s"\nversion="1.0"\ndisplayName="LC test: event counts"\n'
                '[[dependencies.%s]]\nmodId="minecraft"\nmandatory=true\nversionRange="%s"\nordering="NONE"\nside="BOTH"\n') % (
            e["loader"], mod_id, mod_id, e["minecraft"])
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, mod_id + "-1.0.jar")
        with zipfile.ZipFile(jar, "w") as z:
            z.writestr("META-INF/mods.toml", toml)
            z.writestr("pack.mcmeta", '{"pack": {"pack_format": %d, "description": "%s"}}' % (e["pack"], mod_id))
            folder = os.path.join(classes, "lctest", "events" + version)
            for name in sorted(os.listdir(folder)):  # the stand-ins stay out: the game has these classes
                z.write(os.path.join(folder, name), "lctest/events%s/%s" % (version, name))
        print(jar)
    finally:
        shutil.rmtree(work, ignore_errors=True)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    for version in ERAS:
        build(version, os.path.abspath(sys.argv[1]))


if __name__ == "__main__":
    main()
