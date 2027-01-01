#!/usr/bin/env python3
"""Builds the test mods of the scenarios journeymap1122-buttons and journeymap1710-buttons: a Forge 1.12.2 and a Forge 1.7.10 jar of our own code that listen
for GuiScreenEvent. ``LcButtons.inits`` counts the init events; once ``LcButtons.add`` is set the mod puts a button "Mod" (id 7777) on every screen that is
set up, and ``LcButtons.presses`` counts its presses.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_button_mod.py <out dir>      (writes lctestbuttons1122-1.0.jar and lctestbuttons1710-1.0.jar; needs JDK 21's javac)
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

RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"
MOD = """package lctest.%(pkg)s;
import net.minecraft.client.gui.GuiButton;
import net.minecraftforge.client.event.GuiScreenEvent;
@%(fml)s.Mod(modid = "lctest%(pkg)s", name = "LC buttons %(mc)s", version = "1.0")
public class LcButtons {
    public static volatile boolean add; public static volatile int inits, presses;
    @%(fml)s.Mod.EventHandler public void init(%(fml)s.event.FMLInitializationEvent e) {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }
    @SuppressWarnings("unchecked") @%(fml)s.eventhandler.SubscribeEvent public void screen(GuiScreenEvent.InitGuiEvent.Post e) {
        inits++;
        if (add) e.%(list)s.add(new GuiButton(7777, 4, 60, 60, 20, "Mod"));
    }
    @%(fml)s.eventhandler.SubscribeEvent public void press(GuiScreenEvent.ActionPerformedEvent.Post e) {
        if (e.%(button)s.field_146127_k == 7777) presses++;
    }
}
"""


def version(mc, pkg, fml, members_init, members_press, use_list, use_button):
    path = fml.replace(".", "/")
    stubs = [
        stub("net/minecraft/client/gui/GuiButton", "public int field_146127_k; public GuiButton(int id, int x, int y, int w, int h, String text) {}"),
        stub("net/minecraftforge/client/event/GuiScreenEvent",
             "public static class InitGuiEvent extends GuiScreenEvent { %s public static class Post extends InitGuiEvent {} }"
             " public static class ActionPerformedEvent extends GuiScreenEvent { %s public static class Post extends ActionPerformedEvent {} }"
             % (members_init, members_press), extends=fml + ".eventhandler.Event"),
        stub("net/minecraftforge/common/MinecraftForge", "public static final %s.eventhandler.EventBus EVENT_BUS = null;" % fml),
        stub(path + "/eventhandler/Event"),
        stub(path + "/eventhandler/EventBus", "public void register(Object o) {}"),
        stub(path + "/event/FMLInitializationEvent"),
        (path + "/eventhandler/SubscribeEvent.java", "package %s.eventhandler;\n%s\npublic @interface SubscribeEvent {}\n" % (fml, RUNTIME)),
        (path + "/Mod.java", "package %s;\n%s\npublic @interface Mod {\n  String modid(); String name(); String version();\n  %s @interface EventHandler {}\n}\n"
         % (fml, RUNTIME, RUNTIME)),
    ]
    source = MOD % {"pkg": pkg, "fml": fml, "mc": mc, "list": use_list, "button": use_button}
    return pkg, mc, dict(stubs + [("lctest/%s/LcButtons.java" % pkg, source)])


BUTTON = "net.minecraft.client.gui.GuiButton"
VERSIONS = [
    version("1.12.2", "buttons1122", "net.minecraftforge.fml.common", "public java.util.List<%s> getButtonList() { return null; }" % BUTTON,
            "public %s getButton() { return null; }" % BUTTON, "getButtonList()", "getButton()"),
    version("1.7.10", "buttons1710", "cpw.mods.fml.common", "public java.util.List buttonList;", "public %s button;" % BUTTON, "buttonList", "button"),
]


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    os.makedirs(sys.argv[1], exist_ok=True)
    for pkg, mc, sources in VERSIONS:
        out = os.path.join(sys.argv[1], "lctest%s-1.0.jar" % pkg)
        with tempfile.TemporaryDirectory() as tmp:
            src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
            for rel, text in sources.items():
                path = os.path.join(src, rel)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", encoding="utf-8") as f:
                    f.write(text)
            subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources],
                           check=True)
            with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
                z.writestr("mcmod.info", '[{"modid": "lctest%s", "name": "LC buttons %s", "version": "1.0", "mcversion": "%s"}]' % (pkg, mc, mc))
                for name in sorted(os.listdir(os.path.join(classes, "lctest", pkg))):
                    z.write(os.path.join(classes, "lctest", pkg, name), "lctest/%s/%s" % (pkg, name))
        print(out)


if __name__ == "__main__":
    main()
