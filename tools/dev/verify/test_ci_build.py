import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ci_build

AWAY = ("> Could not resolve com.google.code.gson:gson:2.10.1.\n   > Could not GET 'https://repo.maven.apache.org/maven2/x/gson-2.10.1.jar'. "
        "Received status code 429 from server: Too Many Requests\n")


class Build(unittest.TestCase):
    def run_build(self, *answers):
        left, pauses = list(answers), []
        return ci_build.build(["task"], lambda args: left.pop(0), pauses.append), len(answers) - len(left), pauses

    def test_a_repository_that_turns_the_runner_away_is_asked_again(self):
        self.assertEqual((0, 3, [60, 180]), self.run_build((1, AWAY), (1, AWAY), (0, "")))

    def test_it_gives_up_in_the_end(self):
        self.assertEqual((1, ci_build.TRIES, list(ci_build.PAUSES)), self.run_build(*[(1, AWAY)] * ci_build.TRIES))

    def test_a_real_failure_stands_at_once(self):
        for text in ("A.java:3: error: cannot find symbol\nCompilation failed; see the compiler error output\n",
                     "> Could not find com.example:gone:1.0.\n", "Received status code 404 from server: Not Found\n",
                     "FooTest > reads FAILED\n    java.net.SocketTimeoutException: Read timed out\nThere were failing tests.\n"):
            self.assertEqual((1, 1, []), self.run_build((1, text)), text)

    def test_connection_failures(self):
        for text in ("Received status code 503 from server\n", "   > Could not GET 'https://a/b.pom'.\n      > Read timed out\n",
                     "   > Could not HEAD 'https://a/b.pom'.\n      > Connect to a:443 failed: Connect timed out\n",
                     "Exception in thread \"main\" java.net.SocketException: Connection reset\n",
                     "java.io.IOException: Server returned HTTP response code: 502 for URL: https://a/gradle.zip\n"):
            self.assertTrue(ci_build.turned_away(text), text)

    def test_the_workflows_build_through_it_and_run_the_game_outside_it(self):
        for name, task, runner in (("suites.yml", "writeServerSubTestLaunch", "ci_suite.py"),
                                   ("client-scenario.yml", "writeScreenshotTestLaunch", "ci_client.py")):
            with open(os.path.join(ci_build.ROOT, ".github", "workflows", name), encoding="utf-8") as f:
                text = f.read()
            self.assertEqual(1, text.count("ci_build.py " + task), name)
            self.assertNotIn("./gradlew", text, name)
            self.assertFalse([l for l in text.splitlines() if "ci_build.py" in l and runner in l], name)


if __name__ == "__main__":
    unittest.main()
