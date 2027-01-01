"""python -m unittest test_original_world (in tools/dev/verify): the downloads of the original server, without a network."""
import os
import sys
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import original_world  # noqa: E402


class Downloads(unittest.TestCase):
    def test_a_download_that_comes_on_the_third_try(self):
        action = mock.Mock(side_effect=[OSError("refused"), OSError("refused"), "there"])
        with mock.patch.object(original_world.time, "sleep") as sleep:
            self.assertEqual("there", original_world.retry("Forge", action))
        self.assertEqual(2, sleep.call_count)

    def test_three_failures_say_what_could_not_be_downloaded(self):
        with mock.patch.object(original_world.time, "sleep"), self.assertRaises(original_world.Unavailable) as raised:
            original_world.retry("Forge 1.20.1", mock.Mock(side_effect=OSError("refused")))
        self.assertIn("original server could not be downloaded: Forge 1.20.1", str(raised.exception))

    def test_the_cache_key_holds_the_versions_and_the_installers(self):
        with mock.patch.object(original_world, "fetch", return_value=b"aaaa"):
            key, prefix = original_world.cache_key(["forge1122nbt", "forge1122data"])
        with mock.patch.object(original_world, "fetch", return_value=b"bbbb"):
            other, _ = original_world.cache_key(["forge1122data"])
        self.assertEqual("original-server-1.12.2-14.23.5.2860-", prefix)
        self.assertTrue(key.startswith(prefix))
        self.assertNotEqual(key, other)

    def test_without_the_hashes_what_was_saved_before_is_restored(self):
        with mock.patch.object(original_world, "fetch", side_effect=OSError("refused")), mock.patch.object(original_world.time, "sleep"):
            key, prefix = original_world.cache_key(["forge1201"])
        self.assertEqual(prefix + "unknown", key)


if __name__ == "__main__":
    unittest.main()
