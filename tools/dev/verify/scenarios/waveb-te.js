// Shared steps of the scenes waveb-te-* (KyleBeep/Legacy-Connector#293): Thermal Expansion 4.1.5 (1.7.10) as a player uses it.
load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/looks751.js").normalize().toAbsolutePath()));
var WB = (function () {
    var BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), IS = Java.type("net.minecraft.world.item.ItemStack");
    var Sup = Java.type("java.util.function.Supplier"), BP = Java.type("net.minecraft.core.BlockPos");
    var LS = Java.type("legacyconnector.v1_7_10.net.minecraft.item.ItemStack"), LW = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World");
    var NBT = Java.type("legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound");
    var FD = Java.type("legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection");
    var FS = Java.type("legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack"), FR = Java.type("legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry");
    var out = [];
    function say(line) { out.push(String(line)); log.info("WB " + line); }
    function srv(f) {
        return server.submit(new Sup({ get: function () { try { return f(server.getPlayerList().getPlayers().get(0)); } catch (e) { var m = "error " + e + " " + String(e.stack || "").slice(0, 300); log.info("WB " + m); return m; } } })).get();
    }
    function world() { return LW.mcc$wrap(server.overworld()); }
    function te(x, y, z) { return world().getTileEntity(x, y, z); }
    function cmd(c) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c); }
    function one(ns, name) {
        var f = L751.find(ns, new RegExp("\\|" + name + "$"));
        if (!f.length) f = L751.find(ns, new RegExp("\\|([A-Za-z]+ )?" + name + "( \\([^|]*\\))?$"));
        return f.length ? f[0] : null;
    }
    function mc_(id, n) { return new IS(BIR.ITEM.get(Java.type("net.minecraft.resources.ResourceLocation").parse(id)), n | 0); }
    function legacy(st) { return LS.mcc$wrap(st); }
    function nm(l) { return l == null ? "-" : String(l.getDisplayName()) + "x" + l.stackSize; }
    function inv(t) { var o = []; for (var i = 0; i < t.getSizeInventory(); i++) { var s = t.getStackInSlot(i); if (s != null) o.push(i + ":" + nm(s)); } return o.join(", "); }
    function dirs() { return Java.from(FD.VALID_DIRECTIONS); }
    function energy(t, n) { var got = 0; dirs().forEach(function (d) { try { for (var i = 0; i < 20; i++) got += t.receiveEnergy(d, n || 100000, false); } catch (e) {} }); return got; }
    function stored(t) { var best = 0; dirs().forEach(function (d) { try { best = Math.max(best, t.getEnergyStored(d)); } catch (e) {} }); return best; }
    function fluid(t, name, mb) {
        var f = FR.getFluid(name), done = 0;
        if (f == null) return "no fluid " + name;
        dirs().forEach(function (d) { if (done === 0) try { done = t.fill(d, new FS(f, mb | 0), true); } catch (e) {} });
        return done;
    }
    function tanks(t) {
        try { return Java.from(t.getTankInfo(FD.UP)).map(function (i) { return i.fluid == null ? "-" : String(i.fluid.getFluid().getName()) + " " + i.fluid.amount; }).join("/"); } catch (e) { return "no tanks"; }
    }
    /** Puts the stack into the first empty slot the mod's own isItemValidForSlot takes it in. */
    function insert(t, st) {
        var l = legacy(st);
        for (var i = 0; i < t.getSizeInventory(); i++) {
            if (t.getStackInSlot(i) == null && t.isItemValidForSlot(i, l)) { t.setInventorySlotContents(i, l); return i; }
        }
        return -1;
    }
    /** Places the block item of the namespace through the player's own right click; true when a block stands there afterwards. */
    function put(ns, name, x, y, z, yaw) {
        var st = one(ns, name);
        if (st === null) { say("NOITEM " + name); return false; }
        var r = L751.use(st, x, y, z, yaw || 0);
        if (/minecraft:air|^error/.test(r)) { say("NOPLACE " + name + " " + r); return false; }
        return true;
    }
    function shot(name) {
        var i = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget());
        i.writeToFile(mc.gameDirectory.toPath().resolve("screenshots").resolve(name + ".png"));
        i.close();
    }

    // ---- machines -----------------------------------------------------------------------------------------------------------------------
    var MACHINES = [
        ["Redstone Furnace", [["minecraft:sand", 1]]], ["Redstone Furnace", [["minecraft:raw_iron", 1]]], ["Redstone Furnace", [["minecraft:oak_log", 1]]],
        ["Redstone Furnace", [["minecraft:kelp", 1]]],
        ["Pulverizer", [["minecraft:iron_ore", 1]]], ["Sawmill", [["minecraft:oak_log", 1]]], ["Sawmill", [["minecraft:stripped_cherry_wood", 1]]],
        ["Induction Smelter", [["minecraft:iron_ore", 1], ["minecraft:sand", 1]]], ["Magma Crucible", [["minecraft:cobblestone", 8]]],
        ["Fluid Transposer", [["minecraft:bucket", 1]], [["water", 4000]]], ["Glacial Precipitator", [], [["water", 4000]]],
        ["Igneous Extruder", [], [["water", 4000], ["lava", 4000]]], ["Energetic Infuser", [["FLUXCAP", 1]]],
        ["Phytogenic Insolator", [["minecraft:wheat_seeds", 2], ["PHYTO", 4]], [["water", 4000]]]
    ];
    var at = [];
    function machinesBuild() {
            var ok = 0;
            MACHINES.forEach(function (m, i) {
                var x = -14 + 2 * i, z = 4;
                at[i] = [x, 149, z];
                if (put("thermalexpansion", m[0], x, 149, z, 0)) ok++;
            });
            return "BUILT " + ok + " OF " + MACHINES.length;
    }
    function machinesFeed() {
        return srv(function () {
            MACHINES.forEach(function (m, i) {
                var t = te(at[i][0], at[i][1], at[i][2]);
                if (t == null) { say("FEED " + i + " " + m[0] + " no tile"); return; }
                var e = energy(t), notes = ["energy " + e];
                (m[2] || []).forEach(function (f) { notes.push(f[0] + " filled " + fluid(t, f[0], f[1])); });
                m[1].forEach(function (s) {
                    var st = s[0] === "FLUXCAP" ? one("thermalexpansion", "Leadstone Flux Capacitor") : s[0] === "PHYTO" ? one("thermalexpansion", "Phyto-Gro") : mc_(s[0], s[1]);
                    if (st === null) { notes.push("no item " + s[0]); return; }
                    notes.push(s[0] + " slot " + insert(t, st.copy()));
                });
                say("FEED " + i + " " + m[0] + ": " + notes.join(", ") + " | inv " + inv(t));
            });
            return "FED";
        });
    }
    function machinesCheck() {
        return srv(function () {
            MACHINES.forEach(function (m, i) {
                var t = te(at[i][0], at[i][1], at[i][2]);
                if (t == null) return;
                say("OUT " + i + " " + m[0] + ": " + inv(t) + " | tanks " + tanks(t) + " | energy " + stored(t));
            });
            return "CHECKED";
        });
    }

    // ---- the furnace's and sawmill's own lists (the reporter's inputs) -----------------------------------------------------------------
    function smelts() {
        return srv(function () {
            var FM = Java.type("cofh.thermalexpansion.util.crafting.FurnaceManager"), SM = Java.type("cofh.thermalexpansion.util.crafting.SawmillManager");
            var ids = ["oak_log", "oak_wood", "stripped_oak_log", "stripped_oak_wood", "mangrove_log", "cherry_log", "raw_iron", "raw_gold", "raw_copper", "iron_pickaxe", "golden_sword",
                "white_terracotta", "ancient_debris", "wet_sponge", "stone", "cobbled_deepslate", "basalt", "nether_bricks", "polished_blackstone_bricks", "deepslate_bricks",
                "mutton", "rabbit", "chorus_fruit", "kelp", "sand", "cobblestone", "deepslate_iron_ore", "clay_ball", "cactus", "porkchop"];
            var miss = [], n = 0;
            ids.forEach(function (i) { var r = FM.getRecipe(legacy(mc_("minecraft:" + i, 1))); if (r == null) miss.push(i); else n++; });
            say("FURNACE " + n + " OF " + ids.length + " missing: " + miss.join(" "));
            var woods = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry"], logs = [], saw = [];
            woods.forEach(function (w) { logs.push(w + "_log", "stripped_" + w + "_log", w + "_wood", "stripped_" + w + "_wood"); });
            logs.push("crimson_stem", "warped_stem", "bamboo_block");
            var got = 0;
            logs.forEach(function (i) { var r = SM.getRecipe(legacy(mc_("minecraft:" + i, 1))); if (r == null) saw.push(i); else got++; });
            say("SAWMILL " + got + " OF " + logs.length + " missing: " + saw.join(" "));
            return "SMELTS " + n + "/" + ids.length + " SAW " + got + "/" + logs.length;
        });
    }

    // ---- dynamos, cells, tanks, caches, devices, tesseracts ------------------------------------------------------------------------------
    var DYN = [["Steam Dynamo", [["minecraft:coal", 16]], [["water", 4000]]], ["Magmatic Dynamo", [], [["lava", 4000]]], ["Compression Dynamo", [], [["coal", 4000], ["water", 4000]]],
        ["Reactant Dynamo", [["minecraft:sugar", 16]], [["redstone", 4000]]], ["Enervation Dynamo", [["minecraft:redstone", 16]]]];
    function dynamosBuild() {
            var n = 0;
            DYN.forEach(function (d, i) { if (put("thermalexpansion", d[0], -12 + 3 * i, 149, -4, 0)) n++; });
            return "DYNAMOS " + n + " OF " + DYN.length;
    }
    function dynamosFeed() {
        return srv(function () {
            DYN.forEach(function (d, i) {
                var t = te(-12 + 3 * i, 149, -4), notes = [];
                if (t == null) return;
                (d[2] || []).forEach(function (f) { notes.push(f[0] + " filled " + fluid(t, f[0], f[1])); });
                d[1].forEach(function (s) { notes.push(s[0] + " slot " + insert(t, mc_(s[0], s[1]))); });
                say("DFEED " + d[0] + ": " + notes.join(", "));
            });
            return "DFED";
        });
    }
    function dynamosCheck() {
        return srv(function () {
            var n = 0;
            DYN.forEach(function (d, i) {
                var t = te(-12 + 3 * i, 149, -4);
                if (t == null) return;
                var e = stored(t);
                if (e > 0) n++;
                say("DOUT " + d[0] + ": energy " + e + " inv " + inv(t) + " tanks " + tanks(t));
            });
            return "DYNAMOS MAKING " + n + " OF " + DYN.length;
        });
    }
    var TIERS = ["Leadstone", "Hardened", "Redstone", "Resonant"];
    function storageBuild() {
            var n = 0;
            TIERS.forEach(function (tr, i) { if (put("thermalexpansion", tr + " Energy Cell", -8 + 2 * i, 149, -8, 0)) n++; });
            if (put("thermalexpansion", "Portable Tank", 1, 149, -8, 0)) n++;
            if (put("thermalexpansion", "Cache", 3, 149, -8, 180)) n++;
            if (put("thermalexpansion", "Strongbox", 5, 149, -8, 180)) n++;
            if (put("thermalexpansion", "Satchel", 7, 149, -8, 0)) n++; else say("satchel is an item, not placed");
            if (put("thermalexpansion", "Tesseract", -10, 149, -12, 0)) n++;
            if (put("thermalexpansion", "Tesseract", 10, 149, -12, 0)) n++;
            if (put("thermalexpansion", "Leadstone Energy Cell", 11, 149, -12, 0)) n++;
            if (put("thermalexpansion", "Redstone Furnace", -6, 149, -12, 90)) n++;
            return "STORAGE " + n;
    }
    function storageFill() {
        return srv(function () {
            TIERS.forEach(function (tr, i) { var t = te(-8 + 2 * i, 149, -8); if (t != null) say("CELL " + tr + " took " + energy(t, 30000) + " stored " + stored(t)); });
            var tank = te(1, 149, -8); if (tank != null) say("TANK filled " + fluid(tank, "lava", 6000) + " holds " + tanks(tank));
            var cache = te(3, 149, -8); if (cache != null) say("CACHE slot " + insert(cache, mc_("minecraft:cobblestone", 64)) + " inv " + inv(cache));
            var box = te(5, 149, -8); if (box != null) { box.setInventorySlotContents(0, legacy(mc_("minecraft:diamond", 7))); box.setInventorySlotContents(5, legacy(mc_("minecraft:apple", 3))); say("BOX " + inv(box)); }
            var a = te(-10, 149, -12), b = te(10, 149, -12), f = te(-6, 149, -12);
            if (f != null) { energy(f); insert(f, mc_("minecraft:sand", 10)); say("FURN " + inv(f)); }
            if (a != null && b != null) {
                say("TESS freq " + a.setFrequency(7) + " " + b.setFrequency(7) + " -> " + a.getFrequency() + " " + b.getFrequency());
                var before = stored(te(11, 149, -12)), sent = energy(a, 1000);
                say("TESS sent " + sent + " cell beside the other " + before + " -> " + stored(te(11, 149, -12)));
            }
            return "FILLED";
        });
    }
    // ---- state over a restart -----------------------------------------------------------------------------------------------------------
    var KEPT = [[-8, -8], [-6, -8], [-4, -8], [-2, -8], [1, -8], [3, -8], [5, -8], [-10, -12], [10, -12], [11, -12], [-6, -12]];
    function dump() {
        return KEPT.map(function (p) {
            var t = te(p[0], 149, p[1]);
            if (t == null) return p + " NOTILE";
            var tag = new NBT(); t.writeToNBT(tag);
            // what goes on by itself is left out: the clock of the cells, and the furnace at work (its sand and glass stay ten together)
            var s = String(tag).replace(/,?Tracker:[^,}]*/g, "");
            if (p[0] === -6 && p[1] === -12) { var n = 0; for (var i = 0; i < t.getSizeInventory(); i++) { var st = t.getStackInSlot(i); if (st != null) n += st.stackSize; } s = "sand and glass " + n + " facing " + t.getFacing(); }
            return String(t.getClass().getSimpleName()) + " @" + p[0] + "," + p[1] + " " + s;
        });
    }
    function remember() {
        return srv(function () {
            var lines = dump();
            Java.type("java.nio.file.Files").writeString(mc.gameDirectory.toPath().resolve("wb-state.txt"), lines.join("\n"));
            lines.forEach(function (l) { say("BEFORE " + l.slice(0, 700)); });
            return "REMEMBERED " + lines.length;
        });
    }
    function compare() {
        return srv(function () {
            var old = String(Java.type("java.nio.file.Files").readString(mc.gameDirectory.toPath().resolve("wb-state.txt"))).split("\n"), now = dump(), same = 0;
            now.forEach(function (l, i) { if (l === old[i]) same++; else { say("CHANGED was " + old[i].slice(0, 700)); say("CHANGED is  " + l.slice(0, 700)); } });
            return "SAME " + same + " OF " + now.length;
        });
    }
    // ---- screens ------------------------------------------------------------------------------------------------------------------------
    /** Opens the block's screen through the player's right click on it (empty hand). */
    function open(x, y, z) {
        return srv(function (p) {
            var Hand = Java.type("net.minecraft.world.InteractionHand").MAIN_HAND;
            var Hit = Java.type("net.minecraft.world.phys.BlockHitResult"), Vec = Java.type("net.minecraft.world.phys.Vec3"), Dir = Java.type("net.minecraft.core.Direction");
            p.getInventory().clearContent();
            p.teleportTo(x + 0.5, y, z - 2.0);
            var r = p.gameMode.useItemOn(p, p.serverLevel(), p.getItemInHand(Hand), Hand, new Hit(new Vec(x + 0.5, y + 0.5, z), Dir.NORTH, new BP(x, y, z), false));
            return "OPEN " + r;
        });
    }
    function legacyScreen() { var s = mc.screen; if (s == null) return null; try { return s.legacy(); } catch (e) { return null; } }
    /** Opens fully the CoFH tab whose class name matches; lists the screen's tabs. */
    function tab(re) {
        var g = legacyScreen();
        if (g == null) return "NO SCREEN " + mc.screen;
        var all = [], hit = null;
        var it = g.tabs.iterator();
        while (it.hasNext()) { var t = it.next(); var n = String(t.getClass().getSimpleName()); all.push(n); if (re.test(n)) hit = t; }
        if (hit !== null) hit.setFullyOpen();
        return "TAB " + (hit === null ? "none" : hit.getClass().getSimpleName()) + " of " + all.join(",") + " on " + g.getClass().getSimpleName();
    }
    // ---- recipes -------------------------------------------------------------------------------------------------------------------------
    /** Every crafting recipe whose result is named `name`: its ingredients' first names. */
    function recipesFor(name) {
        return srv(function () {
            var ra = server.registryAccess(), all = server.getRecipeManager().getRecipes().iterator(), n = 0;
            while (all.hasNext()) {
                var h = all.next(), r = h.value(), res;
                try { res = r.getResultItem(ra); } catch (e) { continue; }
                if (res.isEmpty() || String(res.getHoverName().getString()) !== name) continue;
                n++;
                var ing = [], it = r.getIngredients().iterator();
                while (it.hasNext()) { var i = it.next(); var items = i.getItems(); ing.push(items.length ? String(items[0].getHoverName().getString()) + (items.length > 1 ? "+" + (items.length - 1) : "") : "_"); }
                say("RECIPE " + name + " " + h.id() + " [" + r.getClass().getSimpleName() + "]: " + ing.join(" | "));
            }
            return "RECIPES " + name + " " + n;
        });
    }
    function emptyRecipes() {
        return srv(function () {
            var ra = server.registryAccess(), all = server.getRecipeManager().getRecipes().iterator(), bad = [], n = 0;
            while (all.hasNext()) {
                var h = all.next(), id = String(h.id());
                if (!/thermal|cofh/i.test(id)) continue;
                n++;
                try { if (h.value().getResultItem(ra).isEmpty() && !h.value().isSpecial()) bad.push(id); } catch (e) { bad.push(id + " " + e); }
            }
            say("CRAFTING recipes of thermal/cofh " + n + ", without a result " + bad.length + ": " + bad.slice(0, 12).join(" "));
            return "EMPTY " + bad.length + " OF " + n;
        });
    }
    function jeiCategories() {
        var rt = Java.type("mezz.jei.common.Internal").getJeiRuntime();
        var cats = rt.getRecipeManager().createRecipeCategoryLookup().get().toList(), out_ = [];
        cats.forEach(function (c) {
            var id = String(c.getRecipeType().getUid());
            if (id.indexOf("minecraft:") === 0) return;
            out_.push(String(c.getTitle().getString()) + "=" + rt.getRecipeManager().createRecipeLookup(c.getRecipeType()).get().count());
        });
        say("JEICATS " + out_.join("; "));
        return "CATS " + out_.length;
    }
    function jeiShow(title) {
        var rt = Java.type("mezz.jei.common.Internal").getJeiRuntime();
        var cats = rt.getRecipeManager().createRecipeCategoryLookup().get().toList(), pick = null;
        cats.forEach(function (c) { if (String(c.getTitle().getString()).indexOf(title) >= 0) pick = c; });
        if (pick === null) return "NO CATEGORY " + title;
        rt.getRecipesGui().showTypes(java.util.Arrays.asList(pick.getRecipeType()));
        return "SHOWN " + pick.getTitle().getString();
    }
    function jeiFor(name, role) {
        var rt = Java.type("mezz.jei.common.Internal").getJeiRuntime();
        var st = L751.stacks("thermalexpansion").concat(L751.stacks("thermalfoundation")).concat(L751.stacks("thermaldynamics")).filter(function (s) { return String(s.getHoverName().getString()).replace(/§./g, "").indexOf(name) >= 0; })[0];
        if (!st) return "NOITEM " + name;
        var R = Java.type("mezz.jei.api.recipe.RecipeIngredientRole"), T = Java.type("mezz.jei.api.constants.VanillaTypes").ITEM_STACK;
        rt.getRecipesGui().show(rt.getJeiHelpers().getFocusFactory().createFocus(R[role], T, st));
        return "FOCUSED " + name + " " + role;
    }
    function tags(re) {
        return srv(function () {
            var list = L751.stacks("thermalfoundation").filter(function (s) { return re.test(String(s.getHoverName().getString())); });
            list.forEach(function (s) {
                var it = [], bl = [];
                s.getTags().forEach(function (t) { var n = String(t.location()); if (n.indexOf("c:") === 0) it.push(n); });
                var b = s.getItem() instanceof Java.type("net.minecraft.world.item.BlockItem") ? s.getItem().getBlock() : null;
                if (b !== null) b.builtInRegistryHolder().tags().forEach(function (t) { var n = String(t.location()); if (n.indexOf("c:") === 0) bl.push(n); });
                say("TAGS " + s.getHoverName().getString() + " " + BIR.ITEM.getKey(s.getItem()) + " item " + it.join(",") + " | block " + bl.join(","));
            });
            return "TAGGED " + list.length;
        });
    }
    function names() { L751.stacks("thermalexpansion").forEach(function (s, i) { if (i < 120) say("NAME " + L751.label(s)); }); return "NAMES"; }
    return { names: names, say: say, srv: srv, te: te, put: put, one: one, mc: mc_, inv: inv, legacy: legacy, energy: energy, stored: stored, fluid: fluid, tanks: tanks, insert: insert, shot: shot,
        machinesBuild: machinesBuild, machinesFeed: machinesFeed, machinesCheck: machinesCheck, smelts: smelts, dynamosBuild: dynamosBuild, dynamosFeed: dynamosFeed,
        dynamosCheck: dynamosCheck, storageBuild: storageBuild, storageFill: storageFill, remember: remember, compare: compare, open: open, tab: tab, legacyScreen: legacyScreen,
        recipesFor: recipesFor, emptyRecipes: emptyRecipes, jeiCategories: jeiCategories, jeiShow: jeiShow, jeiFor: jeiFor, tags: tags };
})();
