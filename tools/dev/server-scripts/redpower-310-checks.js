// RedPower 2 (1.4.7, #310) on a headless server: pick block per Basalt state, the Blulectric Furnace as a smelting catalyst, the Stone -> Stone Wafer
// smelting recipe displacing Stone -> Smooth Stone, and vanilla copper in the Alloy Furnace (CraftLib.getAlloyResult).
// jars: redpower*.jar in <subTestDir>/mods/1.4.7 (may be run together with the Erebus script; cat both). Run: -PserverTickScript=<this file> -PserverTickScriptFrom=100 -PautostopTicks=200 (prints "RP310:" lines).
if (tick == 10) {
    function T(n) { return Java.type(n); }
    var out = "";
    function say(s) { out += "RP310: " + s + "\n"; }
    function PA(label, fn) { try { fn(); } catch (e) { say(label + " FAILED " + e); } }
    var BR = T("net.minecraft.core.registries.BuiltInRegistries"), BP = T("net.minecraft.core.BlockPos");
    var level = server.overworld();
    var IT = T("net.minecraft.world.item.ItemStack");
    function key(stack) { return "" + BR.ITEM.getKey(stack.getItem()) + (stack.isEmpty() ? " (empty)" : ""); }

    // 1. pick block: every state of every redpowerworld stone block, placed in the world, asked for its clone stack
    PA("pick", function () {
        level.getChunk(new BP(8, 100, 8));
        var pos = new BP(8, 100, 8), n = 0;
        BR.BLOCK.keySet().forEach(function (k) {
            var id = "" + k;
            if (id.indexOf("redpowerworld:stone") != 0) return;
            var b = BR.BLOCK.get(k);
            var states = b.getStateDefinition().getPossibleStates();
            for (var i = 0; i < states.size(); i++) {
                var st = states.get(i);
                level.setBlock(pos, st, 3);
                var picked = level.getBlockState(pos).getBlock().getCloneItemStack(level, pos, level.getBlockState(pos));
                say("pick " + id + " " + st + " -> " + key(picked) + " meta=" + (picked.getDamageValue ? picked.getDamageValue() : "?"));
                n++;
            }
        });
        say("pick: " + n + " states checked");
        level.setBlock(pos, T("net.minecraft.world.level.block.Blocks").AIR.defaultBlockState(), 3);
    });

    // 2. smelting catalysts: the machines whose tile entity asks the furnace list
    PA("smelters", function () {
        var CS = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.CraftingStations").class;
        var m = CS.getDeclaredMethod("smelts", java.lang.String.class, java.lang.ClassLoader.class);
        m.setAccessible(true);
        var loader = java.lang.Thread.currentThread().getContextClassLoader();
        ["com.eloraam.redpower.machine.TileBlueFurnace", "com.eloraam.redpower.machine.TileAlloyFurnace", "com.eloraam.redpower.machine.TileBatteryBox"].forEach(function (n) {
            try { var c = java.lang.Class.forName(n, false, loader); say("smelts(" + n + ") = " + m.invoke(null, n, c.getClassLoader())); }
            catch (e) { say("smelts(" + n + "): " + e); }
        });
    });

    // 3. smelting recipes of Stone
    PA("smelting", function () {
        var RT = T("net.minecraft.world.item.crafting.RecipeType");
        var all = server.getRecipeManager().getAllRecipesFor(RT.SMELTING);
        var stone = new IT(T("net.minecraft.world.item.Items").STONE, 1);
        var n = 0;
        for (var i = 0; i < all.size(); i++) {
            var h = all.get(i), r = h.value();
            var ing = r.getIngredients();
            var hit = false;
            for (var j = 0; j < ing.size(); j++) if (ing.get(j).test(stone)) hit = true;
            if (hit) { say("smelting of stone: " + h.id() + " -> " + key(r.getResultItem(server.registryAccess()))); n++; }
        }
        say("smelting recipes total " + all.size() + ", taking stone " + n);
    });

    // 4. vanilla copper in the alloy grid
    PA("alloy", function () {
        var loader = java.lang.Thread.currentThread().getContextClassLoader();
        function cls(nm) { return java.lang.Class.forName(nm, true, loader); }
        var LStack = cls("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
        var Ore = cls("legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary");
        var ores = Ore.getMethod("getOres", java.lang.String.class);
        var list = ores.invoke(null, "ingotCopper"), tin = ores.invoke(null, "ingotTin");
        say("ingotCopper entries " + list.size() + ", ingotTin " + tin.size());
        for (var i = 0; i < list.size(); i++) say("  copper " + list.get(i) + " modern=" + LStack.getMethod("mcc$modern").invoke(list.get(i)));
        var wrap = LStack.getMethod("mcc$wrap", IT.class);
        function vstack(item, n) { return wrap.invoke(null, new IT(item, n)); }
        var Craft = cls("com.eloraam.redpower.core.CraftLib");
        function grid(label, copper, tinStack) {
            var g = java.lang.reflect.Array.newInstance(LStack, 9);
            java.lang.reflect.Array.set(g, 0, copper);
            java.lang.reflect.Array.set(g, 1, vstack(copper.mcc$modern().getItem(), 1));
            java.lang.reflect.Array.set(g, 2, vstack(copper.mcc$modern().getItem(), 1));
            java.lang.reflect.Array.set(g, 3, tinStack);
            var m = Craft.getMethod("getAlloyResult", g.getClass(), java.lang.Integer.TYPE, java.lang.Integer.TYPE, java.lang.Boolean.TYPE);
            say(label + ": " + m.invoke(null, g, 0, 8, false));
        }
        var t = tin.get(0);
        for (var i = 0; i < list.size(); i++)
            if (("" + list.get(i).getItem().getClass().getName()).indexOf("redpower") >= 0) grid("RedPower copper + tin", list.get(i), t);
        grid("vanilla copper + tin", vstack(T("net.minecraft.world.item.Items").COPPER_INGOT, 1), t);
    });
    log.info("SERVERSCRIPT:\n" + out);
}
