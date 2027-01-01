import gzip
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rename_package as r


class RenameTest(unittest.TestCase):
    def test_every_spelling(self):
        self.assertEqual(b"org.b.x org/b/x Lorg/b/X; $org$b$ org\\.b", r.rewrite(b"org.aa.x org/aa/x Lorg/aa/X; $org$aa$ org\\.aa", b"aa", b"b"))

    def test_packed_lists(self):
        packed = r.rewrite(gzip.compress(b"org/aa/X"), b"aa", b"b")
        self.assertEqual(b"org/b/X", gzip.decompress(packed))
        self.assertFalse(r.holds(packed, b"aa"))

    def test_classes_are_left_alone(self):
        data = b"\xca\xfe\xba\xbe org/aa/X"
        self.assertEqual(data, r.rewrite(data, b"aa", b"b"))
        self.assertTrue(r.holds(data, b"aa"))


if __name__ == "__main__":
    unittest.main()
