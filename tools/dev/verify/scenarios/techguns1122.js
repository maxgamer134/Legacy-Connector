// Shared steps of the scenarios techguns1122-*: what the player of Techguns (1.12.2) carries, shoots and hears, asked of the mod's own classes.
// Loaded after real1122.js (R), with: js load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/techguns1122.js")...
var T = (function () {
    var L = "legacyconnector.v1_12_2.";
    var S = Java.type(L + "net.minecraft.item.ItemStack"), Hand = Java.type(L + "net.minecraft.util.EnumHand");
    var Bridge = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
    var Stacks = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
    var Caps = { energy: "Capabilities$EnergyStorage", items: "Capabilities$ItemHandler", fluid: "Capabilities$FluidHandler" };
    function cap(kind, level, x, y, z) {
        var C = Java.type("net.neoforged.neoforge.capabilities." + Caps[kind]);
        return level.getCapability(C.BLOCK, new R.BP(x | 0, y | 0, z | 0), null);
    }
    function w(p) { return Bridge.wrap(p); }
    function guns(name) { return R.type("techguns.TGuns")[name]; }
    function item(name) { return R.type("techguns.TGItems")[name]; }
    function armor(name) { return R.type("techguns.TGArmors")[name]; }
    /** A legacy stack of a static field of TGItems (an ItemStack there), n of it. */
    function stack(name, n) { var s = item(name).copy(); s.setCount(n || 1); return s; }
    function modern(s) { return Stacks.toModern(s); }
    /** Puts the modern form of a legacy stack into the player's inventory, as /give would. */
    function give(p, s) { var m = modern(s); var n = m.getCount(); var ok = p.getInventory().add(m); return (ok ? "gave " : "not added ") + n + " " + R.id(modern(s)); }
    function gunStack(p) { return w(p).getHeldItemMainhand(); }
    function ammo(p) { var s = gunStack(p); return s.isEmpty() || !s.getItem().getCurrentAmmo ? -1 : s.getItem().getCurrentAmmo(s); }
    /** Leaves the held gun this many rounds. */
    function setAmmo(p, n) { var s = gunStack(p), g = s.getItem(); g.useAmmo(s, g.getCurrentAmmo(s) - n); return g.getCurrentAmmo(s); }
    /** How many of a legacy stack's item the player carries: the inventory (armour and off hand too) and the mod's own slots. */
    function count(p, s) {
        var m = modern(s), inv = p.getInventory(), n = 0;
        for (var i = 0; i < inv.getContainerSize(); i++) { var t = inv.getItem(i); if (!t.isEmpty() && t.getItem() === m.getItem()) n += t.getCount(); }
        var props = R.type("techguns.capabilities.TGExtendedPlayer").get(w(p)), own = props.tg_inventory.inventory;
        for (var j = 0; j < own.size(); j++) { var u = own.get(j); if (!u.isEmpty() && u.getItem() === s.getItem() && u.getItemDamage() === s.getItemDamage()) n += u.getCount(); }
        return n;
    }
    /** The ammo items a held gun loads, as the mod names them, and how many the player carries of the first. */
    function reloadItem(p) { var s = gunStack(p); return s.getItem().getReloadItem(s)[0]; }
    function giveAmmo(p, n) { var s = reloadItem(p).copy(); s.setCount(n); return give(p, s); }
    function spare(p) { return count(p, reloadItem(p)); }
    function mobs(p, test) {
        var out = [], it = p.serverLevel().getAllEntities().iterator();
        while (it.hasNext()) { var e = it.next(); if (test(e)) out.push(e); }
        return out;
    }
    function tagged(p, tag) { return mobs(p, function (e) { return e.getTags().contains(tag) && e.isAlive(); }); }
    function health(p, tag) { var m = tagged(p, tag); return m.length ? Number(m[0].getHealth()).toFixed(1) : "dead"; }
    /** Experience the player has plus the orbs lying or flying: above 0 only when a kill counted as the player's. */
    function experience(p) {
        var n = p.totalExperience;
        mobs(p, function (e) { return String(e.getType().getDescriptionId()) === "entity.minecraft.experience_orb"; }).forEach(function (o) { n += o.getValue(); });
        return n;
    }
    /** The registry name of an entity. */
    function kind(e) { return String(Java.type("net.minecraft.core.registries.BuiltInRegistries").ENTITY_TYPE.getKey(e.getType())); }
    function entities(p, re) {
        var all = {};
        mobs(p, function (e) { return e.isAlive() && new RegExp(re, "i").test(kind(e)); }).forEach(function (e) { all[kind(e)] = (all[kind(e)] || 0) + 1; });
        return Object.keys(all).sort().map(function (k) { return k + "=" + all[k]; }).join(",");
    }
    var heard = null;
    /** Collects the ids of the sounds the client is asked to play from now on. */
    function listen() {
        if (heard) { heard.clear(); return "listening"; }
        heard = new (Java.type("java.util.concurrent.CopyOnWriteArrayList"))();
        var Event = Java.type("net.neoforged.neoforge.client.event.sound.PlaySoundEvent");
        var Priority = Java.type("net.neoforged.bus.api.EventPriority"), Consumer = Java.type("java.util.function.Consumer");
        Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Priority.NORMAL, false, Event.class, new Consumer({ accept: function (e) {
            var s = e.getOriginalSound();
            if (s != null && String(s.getLocation()).indexOf("techguns") === 0) heard.add(String(s.getLocation()));
        } }));
        return "listening";
    }
    /** "yes" when a sound whose id holds the text was asked for, and its file is known to the game. */
    function sound(text) {
        for (var i = 0; heard && i < heard.size(); i++) {
            var id = String(heard.get(i));
            if (id.indexOf(text) >= 0) {
                var known = mc.getSoundManager().getSoundEvent(Java.type("net.minecraft.resources.ResourceLocation").parse(id));
                return known ? "yes " + id : "unknown " + id;
            }
        }
        return "no " + text + " in " + heard;
    }
    function clientPlayer() { return R.type("techguns.client.ClientProxy").get().getPlayerClient(); }
    function zoom() { return Number(R.type("techguns.client.ClientProxy").get().player_zoom).toFixed(2) + " fov " + Number(mc.player.getFieldOfViewModifier()).toFixed(2); }
    /** The age in ms of the last muzzle flash and recoil of the player's main hand ("none" when there never was one). */
    function flash() {
        var V = R.type("techguns.client.ShooterValues"), now = Java.type("java.lang.System").currentTimeMillis();
        var f = V.getMuzzleFlashTime(clientPlayer(), false), r = V.getRecoiltime(clientPlayer(), false);
        return "flash " + (f > 0 ? (now - f < 5000 ? "recent" : "old") : "none") + " recoil " + (r > 0 ? (now - r < 5000 ? "recent" : "old") : "none");
    }
    /** What both sides of the jetpack say: the jump flag and the toggle of the server's and the client's extended player, and the client's jump key. */
    function jet(p) {
        var P = R.type("techguns.capabilities.TGExtendedPlayer"), s = P.get(w(p)), c = P.get(clientPlayer());
        return "server jump " + s.isJumpkeyPressed() + " on " + R.field(s, "enableJetpack") + " client jump " + c.isJumpkeyPressed() + " on " + R.field(c, "enableJetpack") + " key " + mc.options.keyJump.isDown();
    }
    return { jet: jet, S: S, Hand: Hand, cap: cap, wrap: w, guns: guns, item: item, armor: armor, stack: stack, modern: modern, give: give, gunStack: gunStack,
        ammo: ammo, setAmmo: setAmmo, count: count, reloadItem: reloadItem, giveAmmo: giveAmmo, spare: spare, mobs: mobs, tagged: tagged, health: health,
        experience: experience, kind: kind, entities: entities, listen: listen, sound: sound, zoom: zoom, flash: flash, clientPlayer: clientPlayer };
})();
// machines and mobs: what a block offers to pipes and wires (NeoForge capabilities), and what stands around the player
(function () {
    /** Puts a modern stack into a machine as a pipe would; answers what did not fit. */
    T.insert = function (p, x, y, z, st) {
        var h = T.cap("items", p.serverLevel(), x, y, z);
        if (h == null) return "no item handler";
        for (var i = 0; i < h.getSlots() && !st.isEmpty(); i++) st = h.insertItem(i, st, false);
        return "left " + st.getCount();
    };
    /** As {@link T.insert}, into one slot: a machine that takes anything in its first slot would get both stacks there otherwise. */
    T.put = function (p, x, y, z, slot, st) {
        var h = T.cap("items", p.serverLevel(), x, y, z);
        return h == null ? "no item handler" : "left " + h.insertItem(slot, st, false).getCount();
    };
    /** Offers a machine this much energy, as a cable would; answers what it took. */
    T.power = function (p, x, y, z, fe) {
        var h = T.cap("energy", p.serverLevel(), x, y, z);
        return h == null ? "no energy storage" : "took " + h.receiveEnergy(fe | 0, false);
    };
    T.energy = function (p, x, y, z) { var h = T.cap("energy", p.serverLevel(), x, y, z); return h == null ? -1 : h.getEnergyStored(); };
    /** "slot:id*count" of every filled slot a pipe sees. */
    T.slots = function (p, x, y, z) {
        var h = T.cap("items", p.serverLevel(), x, y, z), out = [];
        if (h == null) return "no item handler";
        for (var i = 0; i < h.getSlots(); i++) { var s = h.getStackInSlot(i); if (!s.isEmpty()) out.push(i + ":" + R.id(s) + "*" + s.getCount()); }
        return out.join(" ");
    };
    /** How many of a legacy stack's item the machine holds. */
    T.holds = function (p, x, y, z, legacy) {
        var h = T.cap("items", p.serverLevel(), x, y, z), m = T.modern(legacy), n = 0;
        for (var i = 0; h != null && i < h.getSlots(); i++) { var s = h.getStackInSlot(i); if (!s.isEmpty() && s.getItem() === m.getItem()) n += s.getCount(); }
        return n;
    };
    T.vanilla = function (id, n) {
        var IS = Java.type("net.minecraft.world.item.ItemStack"), Items = Java.type("net.minecraft.world.item.Items");
        return new IS(Items[id], n);
    };
    T.water = function (p, x, y, z, mb) {
        var h = T.cap("fluid", p.serverLevel(), x, y, z);
        if (h == null) return "no fluid handler";
        var FS = Java.type("net.neoforged.neoforge.fluids.FluidStack"), Fluids = Java.type("net.minecraft.world.level.material.Fluids");
        var Action = Java.type("net.neoforged.neoforge.fluids.capability.IFluidHandler$FluidAction");
        return "filled " + h.fill(new FS(Fluids.WATER, mb | 0), Action.EXECUTE);
    };
    /** Presses the button of the open legacy screen that has this id. */
    T.button = function (id) {
        var list = R.field(R.gui(), "buttonList");
        for (var i = 0; i < list.size(); i++) { var b = list.get(i); if (b.id === id) return R.press(b.x + 3, b.y + 3); }
        return "no button " + id;
    };
    /** Stops the mobs of the mod where they stand and tags them; answers "kind main-hand-item" of each. */
    T.freeze = function (p, tag) {
        var out = [];
        T.mobs(p, function (e) { return T.kind(e).indexOf("techguns:") === 0 && e.isAlive() && e.setNoAi; }).forEach(function (e) {
            e.setNoAi(true); e.addTag(tag);
            out.push(T.kind(e).substring(9) + " " + (e.getMainHandItem().isEmpty() ? "-" : R.id(e.getMainHandItem())));
        });
        return out.sort().join("; ");
    };
    /** A blow of the player's that kills, for every living thing with the tag. */
    T.slay = function (p, tag) {
        var n = 0;
        T.tagged(p, tag).forEach(function (e) { e.invulnerableTime = 0; e.hurt(p.damageSources().playerAttack(p), 100000); n++; });
        return n;
    };
})();
// world: what the mod's generators left in newly generated chunks
(function () {
    var BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), Level = Java.type("net.minecraft.world.level.Level");
    function level(p, dim) { return dim === "nether" ? server.getLevel(Level.NETHER) : server.overworld(); }
    function ours(state) { return String(BIR.BLOCK.getKey(state.getBlock())).indexOf("techguns:") === 0; }
    T.found = { chests: [], spawners: [], netherBlocks: 0 };
    /** "meta=count" of the mod's ore in the chunks -r..r around 0 0, up to height 90. */
    T.ores = function (p, r) {
        var l = level(p);
        var at = new (Java.type("net.minecraft.core.BlockPos$MutableBlockPos"))(), out = {};
        for (var cx = -r; cx <= r; cx++) for (var cz = -r; cz <= r; cz++) {
            var c = l.getChunk(cx, cz);
            for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) for (var y = 0; y < 90; y++) {
                var s = c.getBlockState(at.set(cx * 16 + x, y, cz * 16 + z));
                // the layer gives each ore subtype its own block (basicore_1 ...) and each of those a deepslate variant
                var m = /^techguns:basicore(?:_(\d+))?(?:_deepslate)?$/.exec(String(BIR.BLOCK.getKey(s.getBlock())));
                if (m) { var k = "meta=" + (m[1] || 0); out[k] = (out[k] || 0) + 1; }
            }
        }
        return Object.keys(out).sort().map(function (k) { return k + "=" + out[k]; }).join(" ");
    };
    /** Generates the chunks 2 around chunk cx cz and notes the mod's blocks, its spawners and the chests with a loot table of the mod. */
    T.region = function (p, dim, cx, cz) {
        var l = level(p, dim), blocks = 0, tables = [], spawners = 0;
        for (var dx = -2; dx <= 2; dx++) for (var dz = -2; dz <= 2; dz++) {
            var c = l.getChunk(cx + dx, cz + dz);
            var sections = c.getSections();
            for (var i = 0; i < sections.length; i++) {
                var sec = sections[i];
                if (sec.hasOnlyAir() || !sec.maybeHas(ours)) continue;
                for (var x = 0; x < 16; x++) for (var y = 0; y < 16; y++) for (var z = 0; z < 16; z++) {
                    var s = sec.getBlockState(x, y, z);
                    if (ours(s) && String(s).indexOf("basicore") < 0) blocks++;
                }
            }
            c.getBlockEntities().entrySet().forEach(function (e) {
                var at = e.getKey(), be = e.getValue(), legacy = be.legacy ? be.legacy().getClass().getSimpleName() : "";
                if (legacy.indexOf("Spawner") >= 0) { spawners++; T.found.spawners.push([at.getX(), at.getY(), at.getZ(), dim]); }
                var key = be.getLootTable ? be.getLootTable() : null;
                if (key != null && String(key.location()).indexOf("techguns") === 0) {
                    tables.push(String(key.location()).substring(9));
                    T.found.chests.push([at.getX(), at.getY(), at.getZ(), dim, String(key.location())]);
                }
            });
        }
        if (dim === "nether") T.found.netherBlocks += blocks;
        return "REGION " + dim + " " + cx + " " + cz + " blocks=" + blocks + " spawners=" + spawners + " chests=" + tables.join(",");
    };
    /** Opens every noted chest's loot as a player would and answers how many gave at least one stack, with one sample. */
    T.loot = function (p) {
        var full = 0, sample = [];
        T.found.chests.forEach(function (c) {
            var be = level(p, c[3]).getBlockEntity(new R.BP(c[0], c[1], c[2])), got = [];
            if (be == null || !be.unpackLootTable) return;
            be.unpackLootTable(p);
            for (var i = 0; i < be.getContainerSize(); i++) { var s = be.getItem(i); if (!s.isEmpty()) got.push(R.id(s) + "*" + s.getCount()); }
            if (got.length) { full++; if (sample.length < 3) sample.push(c[4].substring(9) + ": " + got.join(" ")); }
        });
        return "LOOT " + full + " of " + T.found.chests.length + " | " + sample.join(" | ");
    };
})();
// multiblocks: whether a controller took its shape, the fabricator's recipe picture, and a player turning the reaction chamber's intensity
(function () {
    T.formed = function (p, x, y, z) { var t = R.tile(p.serverLevel(), x, y, z); return "FORMED " + t.isFormed(); };
    /** The place in the recipe selector of the recipe that makes this item of TGItems. */
    T.recipeIndex = function (list, name) {
        var want = T.item(name);
        for (var i = 0; i < list.size(); i++) {
            var o = R.field(list.get(i), "outputItem");
            if (o.getItem() === want.getItem() && o.getItemDamage() === want.getItemDamage()) return i;
        }
        return -1;
    };
    /** Clicks the recipe in the open selector screen. */
    T.pickRecipe = function (name) {
        var list = R.field(R.gui(), "recipes"), i = T.recipeIndex(list, name);
        if (i < 0) return "no recipe for " + name + " among " + list.size();
        if (i >= 40) return "recipe on a later page " + i;
        var s = mc.screen;
        return "picked " + i + " " + R.press(Math.floor((s.width - 176) / 2) + 7 + 18 * (i % 8) + 9, Math.floor((s.height - 132) / 2) + 17 + 18 * Math.floor(i / 8) + 9);
    };
    /** Keeps the intensity of the reaction chamber at x y z at what its running reaction asks for, as a watching player would with the buttons. */
    T.autopilot = function (x, y, z) {
        var Event = Java.type("net.neoforged.neoforge.event.tick.ServerTickEvent$Post"), Consumer = Java.type("java.util.function.Consumer");
        var Priority = Java.type("net.neoforged.bus.api.EventPriority");
        Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Priority.NORMAL, false, Event.class, new Consumer({ accept: function (e) {
            try {
                var t = R.tile(server.overworld(), x, y, z), op = t.getCurrentReaction();
                if (op != null) t.setIntensity(R.field(op, "required_intensity"));
            } catch (err) { /* the chamber is gone */ }
        } }));
        return "autopilot";
    };
})();
// recipes: a crafting recipe of the game by what it makes, its materials, and the clicks that craft it
(function () {
    function all(p) { return p.server.getRecipeManager().getRecipes().iterator(); }
    /** The id of a crafting recipe that makes the item with this id, or "none". */
    T.recipeFor = function (p, out) {
        var it = all(p), found = [];
        while (it.hasNext()) {
            var r = it.next();
            if (String(r.value().getType()).indexOf("crafting") < 0) continue;
            var s = r.value().getResultItem(p.server.registryAccess());
            if (!s.isEmpty() && R.id(s) === out) found.push(String(r.id()));
        }
        return found.sort()[0] || "none";
    };
    /** Gives the player one of each material of the recipe (the first item its ingredient accepts); answers how many, and how many ingredients nothing fits. */
    T.materials = function (p, id) {
        var r = p.server.getRecipeManager().byKey(Java.type("net.minecraft.resources.ResourceLocation").parse(id)).get().value();
        var it = r.getIngredients().iterator(), given = 0, empty = 0;
        while (it.hasNext()) {
            var ing = it.next();
            if (ing.isEmpty()) { if (ing !== Java.type("net.minecraft.world.item.crafting.Ingredient").EMPTY) empty++; continue; }
            var s = ing.getItems()[0].copy();
            s.setCount(1);
            p.getInventory().add(s);
            given++;
        }
        return "given " + given + " unfillable " + empty;
    };
    /** As the recipe book does on a click: the materials go from the inventory into the open grid. */
    T.place = function (id) {
        var holder = mc.level.getRecipeManager().byKey(Java.type("net.minecraft.resources.ResourceLocation").parse(id)).get();
        mc.gameMode.handlePlaceRecipe(mc.player.containerMenu.containerId, holder, false);
        return "placed " + id;
    };
    /** Shift-clicks a slot of the open container. */
    T.take = function (n) {
        var Click = Java.type("net.minecraft.world.inventory.ClickType");
        mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, n, 0, Click.QUICK_MOVE, mc.player);
        return "took " + n;
    };
    T.carried = function (p, id) {
        var inv = p.getInventory(), n = 0;
        for (var i = 0; i < inv.getContainerSize(); i++) { var s = inv.getItem(i); if (!s.isEmpty() && R.id(s) === id) n += s.getCount(); }
        return n;
    };
})();
// what is over before a step can ask (flash, recoil, a blow), clicks at the mod's own hit boxes, and the names subtypes have in the game
(function () {
    var NeoForge = "net.neoforged.neoforge.common.NeoForge", Priority = "net.neoforged.bus.api.EventPriority";
    function listenTo(event, f) {
        var Consumer = Java.type("java.util.function.Consumer");
        Java.type(NeoForge).EVENT_BUS.addListener(Java.type(Priority).NORMAL, false, Java.type(event).class, new Consumer({ accept: f }));
    }
    var seen = null;
    /** From now on notes every client tick whether a muzzle flash or a recoil of the main hand is running (the renderer clears both when they are over). */
    T.watchFlash = function () {
        if (seen) { seen.flash = false; seen.recoil = false; return "watching"; }
        seen = { flash: false, recoil: false };
        listenTo("net.neoforged.neoforge.client.event.RenderFrameEvent$Pre", function () {
            try {
                var V = R.type("techguns.client.ShooterValues"), who = T.clientPlayer();
                if (V.getMuzzleFlashTime(who, false) > 0) seen.flash = true;
                if (V.getRecoiltime(who, false) > 0) seen.recoil = true;
            } catch (e) { /* no player yet */ }
        });
        return "watching";
    };
    T.flashSeen = function () { return "flash " + (seen && seen.flash) + " recoil " + (seen && seen.recoil); };
    var blows = null;
    /** From now on notes what every blow takes from a player, and deaths. */
    T.watchHurt = function () {
        if (blows) { blows.length = 0; return "watching"; }
        blows = [];
        listenTo("net.neoforged.neoforge.event.entity.living.LivingDamageEvent$Post", function (e) {
            if (e.getEntity().getType().toString().indexOf("player") >= 0) blows.push(Number(e.getNewDamage()).toFixed(1) + " " + e.getSource().getMsgId());
        });
        listenTo("net.neoforged.neoforge.event.entity.living.LivingDeathEvent", function (e) {
            if (e.getEntity().getType().toString().indexOf("player") >= 0) blows.push("death " + e.getSource().getMsgId());
        });
        return "watching";
    };
    /** "count most | the first blows". */
    T.blows = function () {
        var most = 0;
        blows.forEach(function (b) { most = Math.max(most, parseFloat(b) || 0); });
        return blows.length + " most " + most.toFixed(1) + " | " + blows.slice(0, 12).join(", ");
    };
    /** Clicks at a point of the open legacy screen counted from its top left corner, as the mod's own isInRect does. */
    T.guiPress = function (x, y) {
        var g = R.gui(), s = mc.screen;
        return R.press(Math.floor((s.width - R.field(g, "xSize")) / 2) + x, Math.floor((s.height - R.field(g, "ySize")) / 2) + y);
    };
    /** The id in the game of a stack of TGItems, and of the item of a block of TGBlocks with this damage. */
    T.itemId = function (name) { return R.id(T.modern(T.stack(name, 1))); };
    T.blockId = function (field, damage) { return R.id(T.modern(new T.S(R.type("techguns.TGBlocks")[field], 1, damage))); };
})();
// gore: kills with the mod's damage source, and what the client then knows, draws and holds (scenario techguns1122-gore)
(function () {
    var drawn = null, ids = {};
    function proxy() { return R.type("techguns.client.ClientProxy").get(); }
    /** From now on notes, per entity id, whether the game's living renderer was cancelled the last time it was asked to draw it. */
    T.watchDraw = function () {
        if (drawn) return "watching";
        drawn = new (Java.type("java.util.concurrent.ConcurrentHashMap"))();
        var Event = Java.type("net.neoforged.neoforge.client.event.RenderLivingEvent$Pre");
        var Priority = Java.type("net.neoforged.bus.api.EventPriority"), Consumer = Java.type("java.util.function.Consumer");
        Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Priority.LOWEST, true, Event.class, new Consumer({ accept: function (e) {
            drawn.put("" + e.getEntity().getId(), e.isCanceled() ? "cancelled" : "drawn");
        } }));
        return "watching";
    };
    /** The mod's particle lists: without "gorefx_blood" the gore's spray has no type. */
    T.effects = function () {
        var list = R.type("techguns.client.particle.TGFX").FXList;
        return "FX " + list.size() + " blood " + list.containsKey("gorefx_blood") + " trail " + list.containsKey("goretrailfx_blood");
    };
    /** Kills every living thing with the tag as the mod's weapons do, with a death type and a gore chance of 1; remembers their ids under the tag. */
    T.goreKill = function (p, tag, type) {
        var Source = R.type("techguns.damagesystem.TGDamageSource"), Death = R.type("techguns.deatheffects.EntityDeathUtils$DeathType");
        ids[tag] = [];
        T.tagged(p, tag).forEach(function (e) {
            ids[tag].push([T.kind(e).split(":")[1], e.getId()]);
            var source = Source.causeBulletDamage(T.wrap(p), T.wrap(p), Death.valueOf(type));
            source.goreChance = 1.0;
            e.invulnerableTime = 0;
            T.wrap(e).attackEntityFrom(source, 1000);
        });
        return "KILLED " + ids[tag].length + " alive " + T.tagged(p, tag).length;
    };
    /** As {@link T.goreKill}, by the game's own kill command: nothing of the mod's is to happen. */
    T.plainKill = function (p, tag) {
        ids[tag] = T.tagged(p, tag).map(function (e) { return [T.kind(e).split(":")[1], e.getId()]; });
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "kill @e[tag=" + tag + "]");
        return "KILLED " + ids[tag].length;
    };
    function each(tag, say) {
        return (ids[tag] || []).map(function (a) { return a[0] + "=" + say(a[1]); }).sort().join(" ");
    }
    T.drawn = function (id) { var s = drawn == null ? null : drawn.get(id); return s == null ? "never" : String(s); };
    /** The death type the client holds for each of the tag's ("gone" once the entity left the client's world). */
    T.deathTypes = function (tag) {
        return "TYPES " + each(tag, function (id) {
            var e = mc.level.getEntity(id);
            return e == null ? "gone" : String(proxy().getEntityDeathType(T.wrap(e)));
        });
    };
    /** What the living renderer last did for each of the tag's ("never" for one it was not asked for; the mod's own mobs may be drawn by the mod's). */
    T.drawing = function (tag) {
        return "DRAW " + each(tag, function (id) { var s = drawn.get("" + id); return s == null ? "never" : s; });
    };
    var gibsSeen = {};
    /** How many pieces (FlyingGibs) the client's world holds that no earlier call counted. */
    T.newGibs = function () {
        var n = 0, it = mc.level.entitiesForRendering().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (gibsSeen[e.getId()] || String(T.wrap(e).getClass().getName()).indexOf("FlyingGibs") < 0) continue;
            gibsSeen[e.getId()] = true;
            n++;
        }
        return "GIBS " + n;
    };
})();
// gore, seen: the colours on screen, what the mod's particle lists hold, who died of what, mobs as the game spawns them (scenarios techguns1122-gore-*)
(function () {
    /** Pixels of the middle of the window (not the hand, not the toasts) that the test holds for (r, g, b). */
    function pixels(test) {
        var im = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget()), n = 0, W = im.getWidth(), H = im.getHeight();
        for (var y = Math.floor(H * 0.3); y < H * 0.75; y++) for (var x = Math.floor(W * 0.05); x < W * 0.7; x++) {
            var c = im.getPixelRGBA(x, y);
            if (test(c & 255, (c >> 8) & 255, (c >> 16) & 255)) n++;
        }
        im.close();
        return n;
    }
    var red = 0;
    function blood() { return pixels(function (r, g, b) { return r > 40 && g < r * 0.35 && b < r * 0.5; }); }
    /** Counts the red pixels there are before anything bled. */
    T.bloodBefore = function () { red = blood(); return "RED " + red; };
    /** Red pixels more than before. */
    T.blood = function () { return "BLOOD " + (blood() - red); };
    T.greens = function () { return "GREEN " + pixels(function (r, g, b) { return g > 120 && r < g * 0.75 && b < g * 0.75; }); };
    /** What the mod's particle lists hold: "texture r,g,b,a xN" of each kind, and the number of systems. */
    T.particles = function () {
        var manager = R.type("techguns.client.ClientProxy").get().particleManager, all = {}, systems = 0;
        var s = R.field(manager, "list_systems").iterator();
        while (s.hasNext()) { s.next(); systems++; }
        ["list", "list_nosort"].forEach(function (name) {
            var it = R.field(manager, name).iterator();
            while (it.hasNext()) {
                var q = it.next(), key;
                try {
                    var tex = String(R.field(R.field(q, "type"), "texture")).replace(/.*\//, "");
                    key = tex + " " + ["particleRed", "particleGreen", "particleBlue"].map(function (f) { return Number(R.field(q, f)).toFixed(2); }).join(",");
                } catch (e) { key = String(q.getClass().getSimpleName()) + " (" + e + ")"; }
                all[key] = (all[key] || 0) + 1;
            }
        });
        return "SYSTEMS " + systems + " PARTICLES " + Object.keys(all).sort().map(function (k) { return k + " x" + all[k]; }).join("; ");
    };

    var deaths = null, groups = {};
    /** From now on notes what every death of the server's was dealt by: the mod's damage source with its gore chance and death type, or another. */
    T.watchDeaths = function () {
        if (deaths) return "watching";
        deaths = new (Java.type("java.util.concurrent.ConcurrentHashMap"))();
        var Event = Java.type("net.neoforged.neoforge.event.entity.living.LivingDeathEvent");
        var Priority = Java.type("net.neoforged.bus.api.EventPriority"), Consumer = Java.type("java.util.function.Consumer");
        var Source = R.type("legacyconnector.v1_12_2.net.minecraft.util.DamageSource"), Ours = R.type("techguns.damagesystem.TGDamageSource");
        Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Priority.LOWEST, false, Event.class, new Consumer({ accept: function (e) {
            // the client's copy dies too (entity event 3, with the generic source), under the same id
            if (e.getEntity().level().isClientSide()) return;
            var how;
            try {
                var s = Source.mcc$of(e.getSource());
                how = Ours.class.isInstance(s) ? "TG " + Number(s.goreChance).toFixed(2) + " " + s.deathType : "other " + e.getSource().getMsgId();
            } catch (x) { how = "error " + x; }
            deaths.put("" + e.getEntity().getId(), how);
        } }));
        return "watching";
    };
    /** Adds the living things with the tag to a group of the tally. */
    T.note = function (p, group, tag) {
        var found = T.tagged(p, tag);
        found.forEach(function (e) { (groups[group] = groups[group] || []).push(e.getId()); });
        return "NOTED " + found.length;
    };
    /**
     * "deaths by source; how many of the group the client did not draw as a mob any more (a death type had arrived); and how many of those whose gore chance was 1
     * it went on drawing (missed)".
     */
    T.tally = function (group) {
        var how = {}, cancelled = 0, missed = 0, all = groups[group] || [];
        all.forEach(function (id) {
            var d = deaths.get("" + id), h = d == null ? "alive" : String(d);
            how[h] = (how[h] || 0) + 1;
            if (T.drawn("" + id) === "cancelled") cancelled++;
            else if (h === "TG 1.00 GORE") missed++;
        });
        return "TALLY " + group + " cancelled " + cancelled + "/" + all.length + " missed " + missed + " | " + Object.keys(how).sort().map(function (k) { return k + " x" + how[k]; }).join("; ");
    };
    /** A zombie as the game spawns one (its own gear and chances), on its feet and thinking; baby and armoured on request. */
    T.spawnNatural = function (p, tag, x, y, z, baby, armoured) {
        var Type = Java.type("net.minecraft.world.entity.EntityType"), How = Java.type("net.minecraft.world.entity.MobSpawnType");
        var e = Type.ZOMBIE.spawn(p.serverLevel(), new R.BP(x, y, z), How.NATURAL);
        if (e == null) return "not spawned";
        e.setBaby(!!baby);
        if (armoured) {
            var Slot = Java.type("net.minecraft.world.entity.EquipmentSlot");
            e.setItemSlot(Slot.HEAD, T.vanilla("IRON_HELMET", 1));
            e.setItemSlot(Slot.CHEST, T.vanilla("IRON_CHESTPLATE", 1));
        }
        e.addTag(tag);
        return "spawned baby " + e.isBaby() + " head " + R.id(e.getItemBySlot(Java.type("net.minecraft.world.entity.EquipmentSlot").HEAD));
    };
})();
