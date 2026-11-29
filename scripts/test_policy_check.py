import importlib.util
import os
import unittest

import network_policy

SCRIPTS = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(SCRIPTS)
spec = importlib.util.spec_from_file_location("policy_check", os.path.join(SCRIPTS, "policy-check.py"))
policy_check = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy_check)

TARGET = "banking-service.jaypay.svc.cluster.local:8080"
TARGETS = {TARGET: ("banking-service", "http")}
ALLOWED = {("banking-service", "http", "frontend-web"), ("banking-service", "http", network_policy.GATEWAY)}
REQUIRED = {"frontend-web", network_policy.GATEWAY}


def tested(name, outcome="closed"):
    return (name, name, False, {TARGET: outcome})


def untested(name):
    return (name, name, False, None)


class RequiredCallersTest(unittest.TestCase):
    def test_the_gateway_and_every_site_are_required(self):
        required = policy_check.required_callers(ROOT)

        self.assertLessEqual({network_policy.GATEWAY, "frontend-web", "frontend-admin", "frontend-partner"}, required)
        self.assertLessEqual({policy_check.PROBE, policy_check.STRANGER}, required)


class JudgeTest(unittest.TestCase):
    def test_every_required_caller_tested_and_matching_passes(self):
        results = [tested("frontend-web", "open"), tested(network_policy.GATEWAY, "open"), tested("money-service")]

        failures, opened, refused = policy_check.judge(results, TARGETS, ALLOWED, REQUIRED)

        self.assertEqual([], failures)
        self.assertEqual((2, 1), (opened, refused))

    def test_an_optional_caller_without_a_shell_is_skipped(self):
        results = [tested("frontend-web", "open"), tested(network_policy.GATEWAY, "open"), untested("money-service")]

        failures, _, _ = policy_check.judge(results, TARGETS, ALLOWED, REQUIRED)

        self.assertEqual([], failures)

    def test_a_required_caller_without_a_shell_fails(self):
        results = [tested("frontend-web", "open"), untested(network_policy.GATEWAY)]

        failures, _, _ = policy_check.judge(results, TARGETS, ALLOWED, REQUIRED)

        self.assertEqual([f"{network_policy.GATEWAY} has neither nc nor bash, so the check could not run from it"], failures)

    def test_a_required_caller_without_a_running_pod_fails(self):
        results = [tested(network_policy.GATEWAY, "open")]

        failures, _, _ = policy_check.judge(results, TARGETS, ALLOWED, REQUIRED)

        self.assertEqual(["frontend-web has no running pod, so the check could not run from it"], failures)

    def test_a_connection_that_differs_from_the_policies_fails(self):
        results = [tested("frontend-web", "open"), tested(network_policy.GATEWAY, "open"), tested("money-service", "open")]

        failures, _, _ = policy_check.judge(results, TARGETS, ALLOWED, REQUIRED)

        self.assertEqual([f"money-service -> {TARGET}: open, expected closed"], failures)

    def test_a_probe_that_cannot_reach_its_own_listener_fails(self):
        probe = (policy_check.PROBE, policy_check.PROBE, True, {TARGET: "closed", policy_check.CONTROL: "closed"})

        failures, _, _ = policy_check.judge([probe], TARGETS, ALLOWED, {policy_check.PROBE})

        self.assertEqual([f"{policy_check.PROBE} cannot open its own listener on {policy_check.CONTROL}, so its refused connections prove nothing"], failures)


if __name__ == "__main__":
    unittest.main()
