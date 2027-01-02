// Steps of the scenario tool-saved-on-1710: one 1.12.2 tool in several places, and every key of its data that is another one after the world was opened again.
var TS = (function () {
    var J = Java.type, W7 = J("legacyconnector.v1_7_10.net.minecraft.world.World"), S7 = J("legacyconnector.v1_7_10.net.minecraft.item.ItemStack"), MS = J("net.minecraft.world.item.ItemStack");
    var ST = J("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122"), DC = J("net.minecraft.core.component.DataComponents"), ITEMS = J("net.minecraft.core.registries.BuiltInRegistries"), BP = J("net.minecraft.core.BlockPos"), META = J("org.kylebeep.legacyconnector.core.data.CompatComponents").legacyMeta();
    var API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.", KEPT = {setProperty:function(k,v){java.nio.file.Files.writeString(server.getServerDirectory().resolve(k+".txt"),String(v));},getProperty:function(k){var f=server.getServerDirectory().resolve(k+".txt");return java.nio.file.Files.exists(f)?String(java.nio.file.Files.readString(f)):null;}}; // a server that starts again is another process
    var Y = -60, Z = 8, AT = { forge: 8, chest: 11, ironchest: 13 };
    function onServer(f) { var out = ["not run"]; server.executeBlocking(function () { try { out[0] = f(); } catch (e) { out[0] = "ERR " + e + " " + (e.stack || "").slice(0, 400); } }); return String(out[0]); }
    function player() { return server.getPlayerList().getPlayers().get(0); }
    function old(level) { for (var m of W7.class.getMethods()) if (m.getName() == "mcc$wrap" && m.getParameterCount() == 1) return m.invoke(null, level); throw "no old world"; }
    // every key with its value, in one line each
    function flat(name, tag, into) {
        if (tag.getId() == 10) { for (var k of tag.getAllKeys()) flat(name + "." + k, tag.get(k), into); if (tag.isEmpty()) into[name] = "{}"; }
        else if (tag.getId() == 9) { for (var i = 0; i < tag.size(); i++) flat(name + "[" + i + "]", tag.get(i), into); if (tag.isEmpty()) into[name] = "[]"; }
        else into[name] = String(tag);
        return into;
    }
    function all(stack) {
        var into = {};
        for (var c of stack.getComponents()) { var n = String(ITEMS.DATA_COMPONENT_TYPE.getKey(c.type())); if (c.type() != DC.CUSTOM_DATA) into[n] = String(c.value()).replace(/@[0-9a-f]+/g, "@"); }
        into.count = String(stack.getCount());
        return flat("tag", stack.get(DC.CUSTOM_DATA).copyTag(), into);
    }
    function differ(a, b) {
        var out = [], names = {};
        Object.keys(a).concat(Object.keys(b)).forEach(function (k) { names[k] = 1; });
        Object.keys(names).sort().forEach(function (k) { if (a[k] !== b[k]) out.push(k + ": " + (k in a ? a[k] : "(none)") + " -> " + (k in b ? b[k] : "(none)")); });
        return out.length ? out.join("; ") : "nothing";
    }
    // what Tinkers' Construct 1.12.2 itself makes of this data when it reads a tool: ToolBuilder.rebuildTool, from TinkersItem.updateItemStackNBT
    function rebuilt(stack) {
        var v = ST.fromModern(stack.copy()), tag = v.getTagCompound();
        J(API + "library.utils.ToolBuilder").rebuildTool(tag, v.getItem());
        v.setTagCompound(tag);
        return ST.toModern(v).copy();
    }
    function slots() {
        var P = player(), L = P.serverLevel(), w = old(L), iron = w.getTileEntity(AT.ironchest, Y, Z), forge = w.getTileEntity(AT.forge, Y, Z), chest = L.getBlockEntity(new BP(AT.chest, Y, Z));
        return {
            forge: { get: function () { var s = forge.getStackInSlot(1); return s == null ? null : s.mcc$modern(); }, set: function (k) { forge.setInventorySlotContents(1, S7.mcc$wrap(k)); forge.markDirty(); } },
            chest: { get: function () { return chest.getItem(0); }, set: function (k) { chest.setItem(0, k); chest.setChanged(); } },
            ironchest: { get: function () { var s = iron.getStackInSlot(0); return s == null ? null : s.mcc$modern(); }, set: function (k) { iron.setInventorySlotContents(0, S7.mcc$wrap(k)); iron.markDirty(); } },
            player: { get: function () { return P.getInventory().getItem(5); }, set: function (k) { P.getInventory().setItem(5, k); } }
        };
    }
    function each(f) { var s = slots(); return ["forge", "chest", "ironchest", "player"].map(function (n) { return n + " " + f(s[n], n); }).join(" | "); }
    function one(stack) { return stack != null && !stack.isEmpty() && String(ITEMS.ITEM.getKey(stack.getItem())) == "plustic:katana" && stack.getCount() == 1; }
    return {
        put: function () {
            return onServer(function () {
                var P = player(), L = P.serverLevel(), w = old(L), k = P.getInventory().getItem(0).copy(), v = ST.fromModern(k), haste = J(API + "library.TinkerRegistry").getModifier("haste");
                haste.getClass().getMethod("apply", v.getClass()).invoke(haste, v);
                k = ST.toModern(v).copy();
                k.setDamageValue(37);
                k.set(DC.CUSTOM_NAME, J("net.minecraft.network.chat.Component").literal("Kept"));
                P.getInventory().clearContent();
                L.setBlockAndUpdate(new BP(AT.chest, Y, Z), J("net.minecraft.world.level.block.Blocks").CHEST.defaultBlockState());
                var iron = null;
                for (var b of ITEMS.BLOCK.keySet()) if (String(b) == "ironchest:blockironchest") iron = b;
                if (iron == null) throw "no iron chest: " + ITEMS.BLOCK.keySet().stream().filter(function (b) { return /ironchest/.test(String(b)); }).toList();
                L.setBlockAndUpdate(new BP(AT.ironchest, Y, Z), ITEMS.BLOCK.get(iron).defaultBlockState());
                KEPT.setProperty("lc.saved", JSON.stringify(all(k)));
                KEPT.setProperty("lc.rebuilt", JSON.stringify(all(rebuilt(k))));
                each(function (s) { s.set(k.copy()); return ""; });
                // a katana as earlier versions left it: its damage beside it as a number. And a stick that is a tool by its components alone, in the 1.7.10 chest.
                var left = k.copy(), stick = new MS(ITEMS.ITEM.get(J("net.minecraft.resources.ResourceLocation").parse("minecraft:stick"))), i = J("java.lang.Integer");
                left.remove(DC.DAMAGE); left.set(META, i.valueOf(37));
                P.getInventory().setItem(6, left);
                stick.set(DC.MAX_STACK_SIZE, i.valueOf(1)); stick.set(DC.MAX_DAMAGE, i.valueOf(50)); stick.set(DC.DAMAGE, i.valueOf(7));
                old(L).getTileEntity(AT.ironchest, Y, Z).setInventorySlotContents(1, S7.mcc$wrap(stick));
                return "PUT " + each(function (s) { return one(s.get()) ? "one" : "NOT ONE"; }) + " keys " + Object.keys(all(k)).length;
            });
        },
        others: function () {
            return onServer(function () {
                var P = player(), k = P.getInventory().getItem(6), s = old(P.serverLevel()).getTileEntity(AT.ironchest, Y, Z).getStackInSlot(1).mcc$modern();
                return "OTHERS left " + ITEMS.ITEM.getKey(k.getItem()) + " damage=" + k.get(DC.DAMAGE) + " number=" + k.get(META) + " of " + k.getMaxDamage() + " | stick damage=" + s.get(DC.DAMAGE) + " number=" + s.get(META) + " of " + s.get(DC.MAX_DAMAGE);
            });
        },
        original: function () { return "ORIGINAL reading makes of it: " + differ(JSON.parse(KEPT.getProperty("lc.saved")), JSON.parse(KEPT.getProperty("lc.rebuilt"))); },
        told: function () { return onServer(function () { var was = JSON.parse(KEPT.getProperty("lc.saved")); return "TOLD " + each(function (s) { return one(s.get()) ? differ(was, all(s.get())) : "NOT ONE: " + s.get(); }); }); },
        judged: function () {
            return onServer(function () {
                var want = JSON.parse(KEPT.getProperty("lc.rebuilt")), was = JSON.parse(KEPT.getProperty("lc.saved"));
                return "JUDGED " + each(function (s) { if (!one(s.get())) return "NOT ONE"; var now = all(s.get()); return differ(was, now) == "nothing" ? "as it was" : differ(want, now) == "nothing" ? "as the original reads it" : "OTHER"; });
            });
        }
    };
})();
