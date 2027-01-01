#!/usr/bin/env python3
"""Tests of mixin_census_1201.py: what counts as one mod, one target and one loss."""
import unittest

import mixin_census_1201 as census

REPORT = """2 jars, 2 with mixin classes, 9 mixin classes (1 dropped as a whole)

alpha-1.20.1-2.0.jar: 6 mixins; exact 1, repaired 0, dropped 1, unproven 0
    Mixin a/B.c: injection into tick dropped
@DROP\talpha-1.20.1-2.0.jar\tmethod\tnet/minecraft/A.tick(I)V\tmethod tick does not exist\tInject;
@DROP\talpha-1.20.1-2.0.jar\tat\tnet/minecraft/B.call(F)V\tcall gone\tRedirect;
@CLASS\talpha-1.20.1-2.0.jar\ta/C (target net/minecraft/C, another word)
@CLASS\talpha-1.20.1-2.0.jar\ta/D (target net/minecraft/class_1309)
beta.jar: 3 mixins; exact 1, repaired 0, dropped 1, unproven 0
@DROP\tbeta.jar\tmethod\tnet/minecraft/A.tick\tno overload\tOverwrite;
"""


class CensusTest(unittest.TestCase):
    def test_a_mod_is_its_jar_name_up_to_the_version(self):
        for jar in ("curios-forge-1.19.2-5.1.6.4.jar", "curios-forge-5.14.1+1.20.1.jar", "Curios-1.16.5-4.1.0.0.jar"):
            self.assertEqual("curios", census.mod_of(jar))
        self.assertEqual("mowziesmobs", census.mod_of("1.20.1-mowziesmobs-1.8.2.jar"))
        self.assertEqual("lenderscataclysm", census.mod_of("L_Enders_Cataclysm-2.30.jar"))

    def test_overloads_are_one_target_and_a_mod_of_two_lanes_counts_once(self):
        jars, classes, drops = census.parse(REPORT)
        self.assertEqual(({"alpha-1.20.1-2.0.jar", "beta.jar"}, 9), (jars, classes))
        older = census.parse(REPORT.replace("alpha-1.20.1-2.0", "alpha-1.19.2-1.4").replace("beta.jar", "alpha-1.19.2-1.4.jar"))[2]
        rows = dict(census.rank({"1.20.1": drops, "1.19.2": older}))
        tick = rows[("method", "net/minecraft/A.tick")]
        self.assertEqual(2, len(tick["mods"]))
        self.assertEqual({"1.20.1": 2, "1.19.2": 1}, {k: len(v) for k, v in tick["jars"].items()})
        self.assertEqual({"Inject", "Overwrite"}, set(tick["injectors"]))

    def test_a_whole_mixin_counts_by_its_target_and_fabric_names_do_not(self):
        rows = [k for k, _ in census.rank({"1.20.1": census.parse(REPORT)[2]})]
        self.assertEqual([("class", "net/minecraft/C")], [k for k in rows if k[0] == "class"])

    def test_engine_mods_the_layer_never_loads_are_left_out(self):
        skip = census.engine_mods()
        self.assertTrue({"embeddium", "rubidium", "optifine"} <= skip, sorted(skip)[:20])
        jars, _, drops = census.parse(REPORT.replace("beta.jar", "rubidium-mc1.20.1-0.7.1a.jar"), skip)
        self.assertEqual({"alpha-1.20.1-2.0.jar"}, jars)
        self.assertEqual({"alpha-1.20.1-2.0.jar"}, {d[0] for d in drops})


if __name__ == "__main__":
    unittest.main()
