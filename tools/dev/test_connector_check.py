#!/usr/bin/env python3
"""The table of tools/dev/connector_check.py."""
import unittest

import connector_check


class Table(unittest.TestCase):
    def test_fatal_stages_first_and_mixin_classes_not_counted(self):
        text = connector_check.table([
            ("b.jar", "apply-optional", "C", "x"),
            ("c.jar", "apply-optional", "C", "x"),
            ("a.jar", "transform", "-", "ClassCastException"),
            ("a.jar", "verify-mixin-input", "M", "x"),
        ])
        lines = text.splitlines()
        self.assertEqual(lines[1:3], ["transform\t1", "apply-optional\t2"])
        self.assertEqual(lines[3:], ["  a.jar: transform - ClassCastException"])


if __name__ == "__main__":
    unittest.main()
