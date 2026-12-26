"""Offline public-build gate. Never launches a client, publishes or accesses player worlds."""
import os
from pathlib import Path
import re
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]
PROFILE = ROOT/'.local/validation/current/public'
BUILD = PROFILE/'build'
MIN_TESTS = 134


def check_log(log, version, jei):
    counts = re.findall(r'All (\d+) required tests passed', log)
    if len(counts) != 1 or int(counts[0]) < MIN_TESTS or 'failed at ' in log:
        raise ValueError('Missing, incomplete or failed GameTest run')
    if f'Blue Archive Plushies Plus {version} (blue_archive_plushies_plus)' not in log:
        raise ValueError('Unexpected runtime version')
    if ('(jei)' in log) != jei:
        raise ValueError('Unexpected JEI environment')
    return int(counts[0])


def run(*args):
    print('Gate:', *args, flush=True)
    subprocess.run(args, cwd=ROOT, check=True)


def main():
    if not __debug__ or os.environ.get('PYTHONOPTIMIZE'):
        raise SystemExit('Python assertions must be enabled')
    if os.environ.get('BAPP_PRIVATE_MOTIONS') or os.environ.get('BAPP_SYNTHETIC_MOTIONS'):
        raise SystemExit('Unset motion overrides for the public gate')
    if not os.environ.get('GRADLE_USER_HOME') or not Path(os.environ['GRADLE_USER_HOME']).is_absolute():
        raise SystemExit('Set GRADLE_USER_HOME to an absolute offline cache path')
    version, = re.findall(r'(?m)^mod_version=(\S+)$', (ROOT/'gradle.properties').read_text('utf8'))
    suite = unittest.defaultTestLoader.discover(str(ROOT/'scripts'), pattern='test_*.py')
    result = unittest.TextTestRunner().run(suite)
    if not result.wasSuccessful() or result.skipped or result.testsRun < 58:
        raise SystemExit('Incomplete Python suite; check failures and optional fixtures')
    gradle = ['gradlew.bat'] if os.name=='nt' else ['sh','gradlew']
    gradle += ['--offline','--project-cache-dir',str(PROFILE/'cache'),'--init-script',
               'scripts/validation.init.gradle','-PvalidationProfile=public','build','runGameTestServer']
    counts = []
    for jei in (False, True):
        name = 'gametest-jei' if jei else 'gametest'
        log = BUILD/'schema3'/name/'logs/latest.log'
        previous = log.stat().st_mtime_ns if log.exists() else None
        run(*gradle, *(['-PtestWithJei'] if jei else []))
        if log.stat().st_mtime_ns == previous:
            raise SystemExit('Stale log: '+name)
        counts.append(check_log(log.read_text('utf8',errors='replace'), version, jei))
        run(sys.executable,'-B','scripts/verify_current.py','--build-dir',str(BUILD))
    if counts[0] != counts[1]:
        raise SystemExit('GameTest suites differ')
    run(sys.executable,'-B','scripts/upgrade_fixture.py')
    print(f'PASS {version}: Python {result.testsRun}, GameTests {counts}, JARs and catalogue restarts')


if __name__ == '__main__':
    main()
