import json, pathlib, sys, tempfile, unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import copy_survey  # noqa: E402

SHIM = "legacyconnector/v1_12_2/"


class HandWrittenStubs(unittest.TestCase):
    def test_audit_findings_become_the_judges_keys(self):
        with tempfile.TemporaryDirectory() as d:
            live = pathlib.Path(d) / "live.txt"
            live.write_text("\n".join([
                "M L " + SHIM + "net/minecraft/a/A.live()V",
                "K E " + SHIM + "net/minecraft/a/A.empty(L" + SHIM + "net/minecraft/a/B;)V",
                "K C:1 " + SHIM + "net/minecraft/a/A.one()I",
                "K G:x " + SHIM + "net/minecraft/a/A.mcc$get$x(L" + SHIM + "net/minecraft/a/A;)I",
                "K E " + SHIM + "net/minecraftforge/F.forge()V",
                "K E legacyconnector/v1_7_10/net/minecraft/a/A.other()V"]) + "\n", encoding="utf-8")
            records = pathlib.Path(d) / "r.json"
            audit = {"kinds": {"call-to-stub": [{"member": "v1_12_2:net/minecraft/a/A.empty(Lnet/minecraft/a/B;)V  [empty body]"},
                                                {"member": "v1_12_2:net/minecraftforge/F.forge()V  [empty body]"}],
                               "call-to-constant-stub": [{"member": "v1_12_2:net/minecraft/a/A.one()I  [returns constant 1]"}]}}
            records.write_text(json.dumps([{"mc": "1.12.2", "mods": [{"id": "m", "name": "Mod"}], "stubbed": [], "audit": audit},
                                           {"mc": "1.12.2", "mods": [{"id": "n"}], "stubbed": []},
                                           {"mc": "1.7.10", "mods": [{"id": "o"}], "stubbed": [], "audit": audit}]), encoding="utf-8")
            mods, only = copy_survey.load_stubs([records], "1.12.2", live)
            empty, one = SHIM + "net/minecraft/a/A.empty(L" + SHIM + "net/minecraft/a/B;)V", SHIM + "net/minecraft/a/A.one()I"
            self.assertEqual({"mod": {empty, one}, "n": set()}, dict(mods))
            self.assertEqual({"=" + empty: False, "=" + one: False}, only)


if __name__ == "__main__":
    unittest.main()
