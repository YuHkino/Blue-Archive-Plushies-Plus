"""Prepare the GitHub matrix or validate a regular-only job before artifact upload."""
import json
import os
from pathlib import Path
import sys

from build_targets import ROOT, FULL, VERSION, REGISTRY, artifact
from content import digest, load, require
from local_bundle import sha


def plan(selected):
    require(selected=='all' or selected in FULL,'Unknown CI target')
    return [dict(target=k,java=REGISTRY[k]['java']) for k in FULL if selected in ('all',k)]


def verify(target,expected,folder):
    name = artifact(target)
    report = json.loads((folder/'build-report.json').read_bytes())
    require(report['modVersion']==VERSION and report['contentSha256']==expected
            and list(report['targets'])==[target],'Wrong CI build')
    manifest = report['targets'][target]
    require(json.loads((folder/target/'manifest.json').read_bytes())==manifest,'Manifest mismatch')
    require(manifest['contentSha256']==expected and manifest['voices'] is None
            and manifest['gameTests'].get('plain',0)>0
            and manifest['artifacts']=={name:sha(folder/target/name)},'Unexpected CI payload')
    allowed = {'build-report.json','SHA256SUMS.txt',target+'/'+name,
               target+'/manifest.json',target+'/SHA256SUMS.txt'}
    require({p.relative_to(folder).as_posix() for p in folder.rglob('*') if p.is_file()}==allowed,
            'Expected regular JAR and reports only')


if __name__=='__main__':
    if sys.argv[1]=='--verify':
        verify(os.environ['TARGET'],os.environ['EXPECTED'],ROOT/'test-builds'/VERSION/'ci')
    else:
        matrix = plan(os.environ['SELECTED'])
        with open(os.environ['GITHUB_OUTPUT'],'a',encoding='utf8') as output:
            print('version='+VERSION,file=output)
            print('matrix='+json.dumps(matrix),file=output)
            print('digest='+digest(load(Path(sys.argv[1]))),file=output)
