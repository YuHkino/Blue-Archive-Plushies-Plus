"""Keep failed jobs separate from complete artifacts. Never copy content or credentials."""
from contextlib import contextmanager
from pathlib import Path
import os
import re
import subprocess
from uuid import uuid4

from build_targets import REGISTRY, ROOT
from content import encode


def provenance(targets):
    def first(command):
        try:
            result = subprocess.run(command, cwd=ROOT, capture_output=True, timeout=15,
                                    text=True, errors='replace', check=True)
            return (result.stdout or result.stderr).splitlines()[0]
        except (OSError, subprocess.SubprocessError, IndexError):
            return None
    java = str(Path(os.environ['JAVA_HOME'])/'bin/java') if os.getenv('JAVA_HOME') else 'java'
    wrapper = (ROOT/'gradle/wrapper/gradle-wrapper.properties').read_text('utf8')
    return dict(commit=first(['git','rev-parse','HEAD']), java=first([java,'-version']),
                contentCommit=os.getenv('CONTENT_COMMIT') or None,
                gradle=re.search(r'gradle-([\d.]+)-bin.zip',wrapper)[1],
                loaders={key:REGISTRY[key]['loaderVersion'] for key in targets})


@contextmanager
def failure_report(output, summary):
    try:
        yield
    except Exception as exc:
        directory = output.parent/'failures'/(output.name+'-'+uuid4().hex[:10])
        directory.mkdir(parents=True)
        message = str(exc)[:4096]
        report = dict(summary,status='failed',error=type(exc).__name__,message=message)
        (directory/'build-report.json').write_bytes(encode(report))
        (directory/'failure.log').write_text(message+'\n',encoding='utf8')
        if hasattr(exc,'gradle_tail'):
            (directory/'gradle.log').write_bytes(exc.gradle_tail)
        print('Failure report:',directory)
        raise


def execute(command, cwd, env):
    """Spool output to the isolated job. Keep at most 1 MiB on failure."""
    with (cwd/'bapp-task.log').open('w+b') as log:
        try:
            subprocess.run(command,cwd=cwd,env=env,stdout=log,stderr=subprocess.STDOUT,check=True)
        except subprocess.CalledProcessError as exc:
            log.seek(max(0,log.tell()-(1<<20)))
            exc.gradle_tail = log.read()
            print(exc.gradle_tail[-3000:].decode('utf8','replace'))
            raise
