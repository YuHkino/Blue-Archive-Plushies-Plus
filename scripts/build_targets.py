"""Trusted build registry. Content snapshots cannot select an executable or Gradle task."""
from pathlib import Path
import json
import re

ROOT = Path(__file__).resolve().parents[1]
NEO = 'neoforge-1.21.1'
FABRIC = 'fabric-1.21.1'
SAMPLE_ID = 'fabric-1.21.1-hina-probe'
REGISTRY = json.loads((ROOT/'gradle/targets.json').read_bytes())
TARGETS = {key: row['scope'] for key,row in REGISTRY.items()}
FULL = tuple(key for key in (NEO,FABRIC) if TARGETS[key]=='full')
VERSION, = re.findall(r'(?m)^mod_version=([0-9A-Za-z][0-9A-Za-z.-]*)$',(ROOT/'gradle.properties').read_text('utf8'))


def artifact(target):
    if target not in FULL:
        raise ValueError('No full build adapter for '+target)
    row = REGISTRY[target]
    return row['archive']+'-'+VERSION+row['suffix']+'.jar'
