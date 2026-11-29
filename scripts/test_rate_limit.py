import os
import subprocess
import sys
import unittest

from rate_limit import failed_open, verdict

SCRIPTS = os.path.dirname(os.path.abspath(__file__))
SIGN_UP = "httproute/jaypay/web-open-membership/"

STATS = """# TYPE envoy_cluster_ratelimit_error counter
envoy_cluster_ratelimit_error{envoy_cluster_name="httproute/jaypay/web-open-membership/rule/0"} 2
# TYPE envoy_cluster_ratelimit_failure_mode_allowed counter
envoy_cluster_ratelimit_failure_mode_allowed{envoy_cluster_name="httproute/jaypay/web-open-membership/rule/0"} 2
envoy_cluster_ratelimit_failure_mode_allowed{envoy_cluster_name="httproute/jaypay/web-api-membership/rule/0"} 7
envoy_cluster_ratelimit_failure_mode_allowed{envoy_cluster_name="httproute/other/web-open-membership/rule/0"} 5
"""


class FailedOpenTest(unittest.TestCase):
    def test_counts_the_requests_of_the_sign_up_route_only(self):
        self.assertEqual(failed_open(STATS, SIGN_UP), 2)

    def test_adds_the_counts_of_every_proxy(self):
        self.assertEqual(failed_open(STATS + STATS, SIGN_UP), 4)

    def test_is_zero_before_the_first_failed_call(self):
        self.assertEqual(failed_open('envoy_cluster_upstream_rq_total{envoy_cluster_name="httproute/jaypay/web-open-membership/rule/0"} 31\n', SIGN_UP), 0)

    def test_reads_nothing_from_no_proxy(self):
        self.assertIsNone(failed_open("", SIGN_UP))


class VerdictTest(unittest.TestCase):
    def test_passes_a_limit_that_held(self):
        passed, message = verdict(30, 35, 30, 0, 0)
        self.assertTrue(passed)
        self.assertEqual(message, "the gateway let 30 sign-ups through and refused the next")

    def test_passes_a_limit_that_held_without_reading_the_counts(self):
        passed, _ = verdict(30, 35, 29, None, None)
        self.assertTrue(passed)

    def test_passes_requests_beyond_the_limit_that_failed_calls_let_through(self):
        passed, message = verdict(30, 35, 31, 4, 5)
        self.assertTrue(passed)
        self.assertEqual(message, "the gateway let 31 sign-ups through, 1 more than 30, because 1 call to the rate limit service failed and let its request through uncounted")

    def test_fails_requests_beyond_the_limit_that_no_failed_call_explains(self):
        passed, message = verdict(30, 35, 33, 0, 2)
        self.assertFalse(passed)
        self.assertEqual(message, "the gateway let 33 sign-ups through, 3 more than 30, and only 2 calls to the rate limit service failed")

    def test_fails_requests_beyond_the_limit_when_the_counts_cannot_be_read(self):
        for before, after in ((None, 3), (0, None)):
            passed, message = verdict(30, 35, 31, before, after)
            self.assertFalse(passed)
            self.assertEqual(message, "the gateway let 31 sign-ups through, more than 30, and the count of requests that failed calls let through could not be read")

    def test_fails_when_the_count_went_back(self):
        passed, message = verdict(30, 35, 31, 3, 0)
        self.assertFalse(passed)
        self.assertEqual(message, "the gateway let 31 sign-ups through, more than 30, and the count of requests that failed calls let through went from 3 to 0, so a proxy restarted")

    def test_fails_when_no_sign_up_was_refused(self):
        passed, message = verdict(30, 35, None, 0, 35)
        self.assertFalse(passed)
        self.assertEqual(message, "35 sign-ups in a row were all let through, 35 of them because a call to the rate limit service failed")


class CommandTest(unittest.TestCase):
    def run_script(self, *args, stdin=""):
        return subprocess.run([sys.executable, os.path.join(SCRIPTS, "rate_limit.py"), *args], input=stdin, capture_output=True, text=True)

    def test_prints_the_count_of_the_route(self):
        result = self.run_script("failed-open", SIGN_UP, stdin=STATS)
        self.assertEqual((result.returncode, result.stdout), (0, "2\n"))

    def test_exits_non_zero_without_stats(self):
        self.assertNotEqual(self.run_script("failed-open", SIGN_UP).returncode, 0)

    def test_takes_an_empty_argument_for_a_value_it_does_not_have(self):
        result = self.run_script("verdict", "30", "35", "31", "", "1")
        self.assertEqual(result.returncode, 1)
        self.assertIn("could not be read", result.stdout)

    def test_exits_zero_when_failed_calls_explain_the_excess(self):
        result = self.run_script("verdict", "30", "35", "31", "0", "1")
        self.assertEqual(result.returncode, 0)
        self.assertIn("uncounted", result.stdout)


if __name__ == "__main__":
    unittest.main()
