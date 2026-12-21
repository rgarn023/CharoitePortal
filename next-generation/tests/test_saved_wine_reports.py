"""Verify the active System UI separately from archived template contracts."""
import ast
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SOURCE = (ROOT / 'prepare_next.py').read_text()
TREE = ast.parse(SOURCE)
FILTER = next(n for n in TREE.body if isinstance(n, ast.FunctionDef) and n.name == 'omit_retired_controls')
SCOPE = {}
exec(compile(ast.Module(body=[FILTER], type_ignores=[]), 'prepare_next.py', 'exec'), SCOPE)
TEMPLATE = next(n.value for n in ast.walk(TREE) if isinstance(n, ast.Constant)
                and isinstance(n.value, str) and 'savedWineReports.setText' in n.value)


class SavedReports(unittest.TestCase):
    def test_active_screen(self):
        active = SCOPE['omit_retired_controls'](TEMPLATE)
        self.assertEqual(active.count('WineActivity.showSavedReports(this)'), 1)
        for retired in ('runV35', 'runX64', 'windowTest.setText', 'directDrawTest', 'wine29V28Action', 'launchCheck('):
            self.assertNotIn(retired, active)
        for keep in ('Open-source licenses', 'Open current project handoff', 'Check for updates', 'Manage Charoite Core modules'):
            self.assertIn(keep, active)

    def test_completed_tests_retired(self):
        active=SCOPE['omit_retired_controls'](TEMPLATE)
        for old in ('openRecoveryTest(', 'openStreamTest(', 'openWaveOutTest(', 'openAudioTest(',
                    'offerV79(', 'offerV80(', 'offerV81(', 'offerV82(', 'offerV83(', 'offerV84(', 'offerV85('):
            self.assertNotIn(old, active)
        self.assertIn('if (!org.winehq.wine.WineActivity.available89(this))',active)
        self.assertIn('if (!com.charoitegames.core.CharoiteWine29V28FocusedInfProbe.hasV92(this))',active)
        self.assertIn('driftSetup.setVisibility(android.view.View.GONE)',active)
        java=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        archive=java.split('public static void savedDiagnostics(',1)[1].split('public static String label92',1)[0]
        for ver in (80,81,82,83,84,85,92):
            self.assertIn('(v%d)'%ver,archive)
        self.assertNotIn('offerV',archive)

    def test_reject_lost_boundary_and_new_launch_route(self):
        for source in (TEMPLATE * 2, TEMPLATE.replace('END RETIRED', 'LOST'),
                       TEMPLATE + 'WineActivity.launchDirectDrawV54(this);'):
            with self.assertRaises(ValueError):
                SCOPE['omit_retired_controls'](source)

    def test_picker_has_no_execution_route(self):
        java = (ROOT / 'WineActivity.java').read_text()
        body = java.split('public static void showSavedReports(', 1)[1].split('public static void showLastWindowSummary(', 1)[0]
        for version in range(49, 55):
            self.assertIn(f'showDirectDrawV{version}(portal)', body)
        for forbidden in ('launch', 'startActivity(', 'verifyFreshPrefix(', 'verifyX64Smoke(', '.delete(', 'wine_init('):
            self.assertNotIn(forbidden, body)
