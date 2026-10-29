import copy
import unittest

from check_release_safety import KOTLIN_PHASE, check_project


class ReleaseSafetyTest(unittest.TestCase):
    def setUp(self):
        self.project = {"objects": {
            "DAE2EF9C2708FB07121A2F49": {
                "isa": "PBXShellScriptBuildPhase",
                "name": "Compile Kotlin Framework",
                "shellPath": "/bin/sh",
                "shellScript": KOTLIN_PHASE,
            },
            "CONFIG": {"isa": "XCBuildConfiguration", "buildSettings": {}},
        }}

    def test_reviewed_phase_is_allowed(self):
        check_project(self.project)

    def test_renamed_extra_phase_is_rejected_without_execution(self):
        project = copy.deepcopy(self.project)
        project["objects"]["UNEXPECTED"] = {
            "isa": "PBXShellScriptBuildPhase", "name": "Provision Library Executable",
            "shellScript": "sh -c ${A870EE4}",
        }
        with self.assertRaises(ValueError):
            check_project(project)

    def test_changed_allowlisted_phase_is_rejected(self):
        self.project["objects"]["DAE2EF9C2708FB07121A2F49"]["shellScript"] += "unexpected-command\n"
        with self.assertRaises(ValueError):
            check_project(self.project)

    def test_payload_setting_is_rejected_even_when_unreferenced(self):
        self.project["objects"]["CONFIG"]["buildSettings"]["A870EE4"] = "encoded-placeholder"
        with self.assertRaises(ValueError):
            check_project(self.project)

    def test_custom_build_rule_is_rejected(self):
        self.project["objects"]["RULE"] = {"isa": "PBXBuildRule"}
        with self.assertRaises(ValueError):
            check_project(self.project)

    def test_secondary_project_without_hooks_is_allowed(self):
        check_project({"objects": {"CONFIG": {"isa": "XCBuildConfiguration", "buildSettings": {}}}}, allow_kotlin_phase=False)

    def test_secondary_project_cannot_include_even_the_documented_phase(self):
        with self.assertRaises(ValueError):
            check_project(self.project, allow_kotlin_phase=False)

    def test_secondary_project_rule_is_rejected(self):
        with self.assertRaises(ValueError):
            check_project({"objects": {"RULE": {"isa": "PBXBuildRule"}}}, allow_kotlin_phase=False)

    def test_secondary_project_payload_setting_is_rejected(self):
        project = {"objects": {"CONFIG": {"isa": "XCBuildConfiguration", "buildSettings": {"A870EE4": "unexecuted-placeholder"}}}}
        with self.assertRaises(ValueError):
            check_project(project, allow_kotlin_phase=False)

    def test_shell_and_encoded_settings_are_rejected(self):
        for payload in ("sh -c unexecuted-placeholder", "xxd unexecuted-placeholder"):
            with self.subTest(payload=payload), self.assertRaises(ValueError):
                check_project({"objects": {"CONFIG": {"isa": "XCBuildConfiguration", "buildSettings": {"OTHER": payload}}}}, allow_kotlin_phase=False)


if __name__ == "__main__":
    unittest.main()
