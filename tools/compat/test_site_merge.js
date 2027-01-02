// Test of the row-deciding rule of docs/assets/site.js (merge). usage: node tools/compat/test_site_merge.js   (exit 1 on a failure)
const fs = require("fs"), path = require("path"), vm = require("vm"), assert = require("assert");
const src = fs.readFileSync(path.join(__dirname, "..", "..", "docs", "assets", "site.js"), "utf8");
const win = { LC_TEST: {} };
const ctx = { window: win, document: { readyState: "loading", addEventListener() {}, getElementById() { return null; } }, location: { hash: "" }, history: {}, localStorage: {}, console };
win.window = win;
vm.createContext(ctx);
vm.runInContext(src, ctx);
const merge = win.LC_TEST.merge;
let n = 0;
function row(maint, rep, name) {
  const rows = merge(maint, rep);
  return rows.find((r) => r.name === (name || "Thaumcraft"));
}
function t(title, fn) { fn(); n++; }
const M = (source, status, date, extra) => Object.assign({ name: "Thaumcraft", mc: "1.7.10", source, status, date, version: "1" }, extra);
const R = (status, date, extra) => Object.assign({ issue: 1, mod: "Thaumcraft", mc: "1.7.10", status, details: "", date, lc: "0.5", open: true }, extra);

t("newest entry of a tier wins, not the most common", () => {
  const r = row([M("corpus", "fails", "2026-10-01"), M("corpus", "fails", "2026-10-02", { version: "2" }), M("corpus", "loads", "2026-11-20", { version: "3" })], []);
  assert.strictEqual(r.status, "loads"); assert.strictEqual(r.decider.date, "2026-11-20");
});
t("same date: the better status", () => {
  const r = row([M("client", "loads", "2026-11-20", { version: "a" }), M("client", "works", "2026-11-20", { version: "b" })], []);
  assert.strictEqual(r.status, "works");
});
t("a player report beats an older maintainer or in-game result", () => {
  const r = row([M("maintainer", "works", "2026-10-01")], [R("fails", "2026-11-01")]);
  assert.strictEqual(r.status, "fails"); assert.strictEqual(r.basis, "community");
});
t("a newer maintainer or in-game result beats the report (fix landed after it)", () => {
  const r = row([M("client", "works", "2026-12-01")], [R("fails", "2026-11-01", { awaiting_retest: true })]);
  assert.strictEqual(r.status, "works"); assert.strictEqual(r.basis, "client"); assert.strictEqual(r.awaitingRetest, false); assert.strictEqual(r.retestPending, true);
  const r2 = row([M("client", "loads", "2026-12-01"), M("maintainer", "works", "2026-12-02", { version: "m" })], [R("fails", "2026-11-01")]);
  assert.strictEqual(r2.basis, "maintainer"); assert.strictEqual(r2.status, "works");
});
t("a newer automated check never overrides a report", () => {
  const r = row([M("probe", "links", "2026-12-01"), M("corpus", "works", "2026-12-01")], [R("fails", "2026-11-01")]);
  assert.strictEqual(r.status, "fails");
});
t("the awaiting retest flag shows when the report decides", () => {
  const r = row([M("probe", "fails", "2026-10-01")], [R("fails", "2026-11-01", { awaiting_retest: true })]);
  assert.strictEqual(r.awaitingRetest, true); assert.strictEqual(r.decider.source, "community");
});
t("several reports of one mod are one row; the newest report decides", () => {
  const rows = merge([], [R("fails", "2026-11-01", { issue: 1 }), R("works", "2026-11-09", { issue: 2 }), R("partial", "2026-11-05", { issue: 3 })]);
  assert.strictEqual(rows.length, 1); assert.strictEqual(rows[0].status, "works"); assert.strictEqual(rows[0].entries.length, 3);
});
t("an undated maintainer entry never outranks a dated report", () => {
  const r = row([M("maintainer", "works", undefined)], [R("fails", "2026-11-01")]);
  assert.strictEqual(r.status, "fails");
});
t("a crash is shown by when it happens; without that it stays a plain crash", () => {
  const s = (crash) => row([], [R("crashes", "2026-11-01", crash ? { crash } : {})]).status;
  assert.deepStrictEqual([s("startup"), s("gameplay"), s()], ["crashes_start", "crashes_play", "crashes"]);
  assert.strictEqual(row([M("client", "crashes", "2026-11-01", { crash: "gameplay" })], []).status, "crashes_play");
});
t("the automated page shows the newest top-download run, no local or ATM 9 run", () => {
  const T = win.LC_TEST, run = (mc, source, date, links) => ({ mc, source, date, version: "1", counts: { links } });
  T.state.runs = T.withoutLocalRuns([run("1.20.1", "atm9", "2026-11-23", 494), run("1.20.1", undefined, "2026-12-08", 2), run("1.20.1", "modrinth", "2027-01-01", 477),
    run("b1.7.3", "mcarchive", "2026-11-16", 46), run("b1.7.3", "modrinth", "2027-01-01", 8), run("1.0", undefined, "2026-11-16", 9),
    run("1.7.10", "modrinth-1.7.2", "2027-01-02", 50), run("1.7.10", "modrinth", "2027-01-01", 555)]);
  const order = (mc) => Array.from(T.sourcesOf(mc)).join(",");
  assert.deepStrictEqual(["1.20.1", "b1.7.3", "1.0", "1.7.10"].map(order), ["modrinth", "modrinth,mcarchive", "local", "modrinth,modrinth-1.7.2"]);
});
t("1.20.1 results of the ATM 9 run are left out, in-game results are not", () => {
  const e = (source, date, mc) => ({ source, date, mc: mc || "1.20.1" });
  const left = win.LC_TEST.withoutPackResults([e("probe", "2026-11-23"), e("client", "2026-11-23"), e("probe", "2026-12-23"), e("probe", "2026-11-23", "1.4.7")]);
  assert.strictEqual(left.length, 3);
});
t("skipped jars and native builds are not in the automated results", () => {
  const r = win.LC_TEST.withoutSkipped([{ counts: { links: 2, obsolete: 149, native: 5, engine: 1 }, mods: [["A", "1", "links", ""], ["B", "1", "obsolete", ""], ["C", "1", "native", ""]] }])[0];
  assert.strictEqual(JSON.stringify(r.counts), JSON.stringify({ links: 2, engine: 1 })); assert.strictEqual(r.mods.length, 1);
});
console.log(n + " merge tests ok");
