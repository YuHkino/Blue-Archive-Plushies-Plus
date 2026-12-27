import unittest
from quality_gate import check_log, MIN_TESTS


class GateTests(unittest.TestCase):
    log = f'Blue Archive Plushies Plus test (blue_archive_plushies_plus)\nAll {MIN_TESTS} required tests passed :)'

    def test_mods(self):
        self.assertEqual(check_log(self.log, 'test', False), MIN_TESTS)
        self.assertEqual(check_log(self.log+'\nJust Enough Items (jei)', 'test', True), MIN_TESTS)
        with self.assertRaises(ValueError):
            check_log(self.log, 'test', True)
        with self.assertRaises(ValueError):
            check_log(self.log, 'old', False)

    def test_incomplete(self):
        with self.assertRaises(ValueError):
            check_log(self.log.replace(str(MIN_TESTS),str(MIN_TESTS-1)), 'test', False)
        for log in ('', self.log*2, self.log+'\nfailed at pos', self.log.replace(str(MIN_TESTS),'1')):
            with self.assertRaises(ValueError):
                check_log(log, 'test', False)
