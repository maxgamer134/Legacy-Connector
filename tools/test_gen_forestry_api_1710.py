#!/usr/bin/env python3
"""Unit tests of gen_forestry_api_1710.default_body: python -m unittest tools/test_gen_forestry_api_1710.py (or from tools)."""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_forestry_api_1710 as g  # noqa: E402


def code(*ops):
    return ("code", bytes(ops))


class DefaultBody(unittest.TestCase):
    def test_constant_returns(self):
        self.assertEqual(g.default_body("x", code(0x03, 0xAC), "boolean"), "return false;")
        self.assertEqual(g.default_body("x", code(0x04, 0xAC), "boolean"), "return true;")
        self.assertEqual(g.default_body("x", code(0x04, 0xAC), "int"), "return 1;")
        self.assertEqual(g.default_body("x", code(0x0B, 0xAE), "float"), "return 0F;")
        self.assertEqual(g.default_body("x", code(0x01, 0xB0), "java.util.List"), "return null;")
        self.assertEqual(g.default_body("x", code(0xB1), "void"), "")

    def test_behaviour_must_be_hand_written(self):
        # aload_0 invokeinterface ... ireturn: a default that calls other methods (IFarmableBasic.isSaplingAt)
        with self.assertRaises(ValueError):
            g.default_body("x", code(0x2A, 0xB9, 0, 1, 1, 0, 0xAC), "boolean")

    def test_type_mismatch_is_refused(self):
        with self.assertRaises(ValueError):
            g.default_body("x", code(0x01, 0xB0), "int")      # null as a primitive
        with self.assertRaises(ValueError):
            g.default_body("x", code(0x0B, 0xAE), "boolean")  # a float constant as a boolean

    def test_missing_body_is_refused(self):
        with self.assertRaises(ValueError):
            g.default_body("x", None, "int")


if __name__ == "__main__":
    unittest.main()
