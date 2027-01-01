// helpers of zen-client-forms.txt (loaded with js load(...)); mc, server and log are the control bindings
var BP = Java.type("net.minecraft.core.BlockPos");
var R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var RL = Java.type("net.minecraft.resources.ResourceLocation");
var IS = Java.type("net.minecraft.world.item.ItemStack");

// on the server thread: Level.getBlockEntity answers null on any other thread, and legacy block code expects the server's
function zenOnServer(f) {
    var Supplier = Java.type("java.util.function.Supplier");
    return String(server.submit(new Supplier({ get: function () { try { return String(f()); } catch (e) { return "error: " + e; } } })).join());
}

function zenBucketTooltip() {
    var fluid = Java.type("legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry").getFluid("iron");
    var bucket = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122").modernBucket(fluid);
    if (bucket == null || bucket.isEmpty()) return "no bucket of iron";
    var lines = bucket.getTooltipLines(Java.type("net.minecraft.world.item.Item$TooltipContext").of(mc.level), mc.player,
        Java.type("net.minecraft.world.item.TooltipFlag").NORMAL);
    var out = [];
    for (var i = 0; i < lines.size(); i++) out.push(lines.get(i).getString());
    return R.ITEM.getKey(bucket.getItem()) + ": " + out.join(" | ");
}

function zenSearedName() {
    var item = R.ITEM.get(RL.parse("tconstruct:seared"));
    var stack = new IS(item);
    return stack.getDescriptionId() + " = " + stack.getHoverName().getString();
}

function zenFurnace() { return zenOnServer(zenFurnaceHere); }

function zenFurnaceHere() {
    var level = server.overworld();
    var pos = new BP(3, 149, 0);
    var be = level.getBlockEntity(pos);
    if (be == null) return "no furnace";
    var lit = level.getBlockState(pos).getValue(Java.type("net.minecraft.world.level.block.AbstractFurnaceBlock").LIT);
    return "lit=" + lit + " fuel slot=" + be.getItem(1) + " burn(dirt)=" + new IS(R.ITEM.get(RL.parse("minecraft:dirt"))).getBurnTime(null);
}

function zenHardness() { return zenOnServer(zenHardnessHere); }

function zenHardnessHere() {
    var level = server.overworld();
    var pos = new BP(-3, 149, 0);
    var state = level.getBlockState(pos);
    var player = server.getPlayerList().getPlayers().get(0);
    var progress = state.getDestroyProgress(player, level, pos);
    var built = state.getDestroySpeed(level, pos);
    var legacy = state.getBlock().mcc$core().legacy();
    var hardness = legacy.getBlockHardness(legacy.getDefaultState(), null, null);
    // the modern state keeps the destroy time it was built with; a script-hardened block digs at the legacy hardness. What the
    // built destroy time would give (vanilla's formula), to compare with:
    var built_progress = player.getDigSpeed(state, pos) / built / (player.hasCorrectToolForDrops(state, level, pos) ? 30 : 100);
    return R.BLOCK.getKey(state.getBlock()) + " built=" + built + " legacy=" + hardness + " progress=" + progress + " built progress=" + built_progress
        + (progress > 0 && progress * 4 < built_progress ? " slower" : " not slower");
}
