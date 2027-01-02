"""Build reviewed content once per selected loader. Never publish or update a history lock."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import tempfile
from uuid import uuid4

from build_targets import FULL, REGISTRY, ROOT, VERSION, artifact
from content import check_ready, convert, decode, digest, encode, export, load, require, supported_modules
from build_evidence import failure_report, provenance
from content_build import build_converted
from local_bundle import assemble, sha
from voice_pack import check_selection


def describe():
    return dict(interfaceVersion=1, modVersion=VERSION, modules=supported_modules(),
                targets={key:dict(row, buildable=key in FULL, minecraft=key.split('-')[1],
                                  artifact=artifact(key) if key in FULL else None)
                         for key,row in REGISTRY.items()})


def run(targets, label, source=None, voices=None, online=False, gate=None, verified=False):
    require(__debug__ and not os.getenv('PYTHONOPTIMIZE'), 'Assertions required')
    require(not any(os.getenv(k) for k in ('BAPP_PRIVATE_MOTIONS','BAPP_SYNTHETIC_MOTIONS')),
            'Public motion profile required')
    require(targets and set(targets)<=set(FULL) and len(targets)==len(set(targets)), 'Invalid targets')
    require(re.fullmatch('[a-z0-9_-]{1,64}',label), 'Invalid build label')
    output = ROOT/'test-builds'/VERSION/label
    require(not output.exists(), 'Choose a fresh build label')
    summary = dict(interfaceVersion=1,modVersion=VERSION,label=label,localOnly=True,targets={},
                   environment=provenance(targets),verifiedDependencies=verified,gate=gate,stage='preflight')
    with failure_report(output,summary):
        return build_jobs(targets,output,source,voices,online,gate,summary)


def build_jobs(targets,output,source,voices,online,gate,summary):
    files = load(source) if source else export()
    resources = convert(files,release=True)
    if gate:
        check_ready(files)
    content_hash = digest(files)
    summary['contentSha256'] = content_hash
    if voices:
        check_selection(voices,resources)
    output.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        work = Path(tmp)
        result = work/'result'
        result.mkdir()
        for target in targets:
            summary['stage'] = target
            job = work/target
            build_converted(source,target,job,files,resources,offline=not online,gate=gate,verified=summary['verifiedDependencies'])
            report = decode((job/'report.json').read_bytes())
            require(report['target']==target and report['artifact']==artifact(target)
                    and report['contentSha256']==content_hash, 'Build mismatch')
            folder = result/target
            assemble(folder,job/artifact(target),voices,report,decode(files['content.json']))
            summary['targets'][target] = decode((folder/'manifest.json').read_bytes())
        summary.update(stage='complete',status='passed')
        (result/'build-report.json').write_bytes(encode(summary))
        sums = [sha(p)+'  '+p.relative_to(result).as_posix() for p in sorted(result.rglob('*')) if p.is_file()]
        (result/'SHA256SUMS.txt').write_text(chr(10).join(sums)+chr(10),encoding='utf8')
        require(not output.exists(), 'Build label already exists')
        result.rename(output)
    return output


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    choice = cli.add_mutually_exclusive_group(required=True)
    choice.add_argument('--targets',action='store_true')
    choice.add_argument('--target',choices=FULL)
    choice.add_argument('--all',action='store_true')
    cli.add_argument('--source',type=Path)
    cli.add_argument('--voices',type=Path)
    cli.add_argument('--online',action='store_true',help='allow Gradle dependency resolution')
    cli.add_argument('--gate',choices=('plain','full'),help='GameTests without JEI or both modes')
    cli.add_argument('--verified',action='store_true',help='require pinned Gradle dependencies')
    cli.add_argument('--label')
    args = cli.parse_args()
    if args.targets:
        print(json.dumps(describe()))
        return
    label = args.label if args.label is not None else datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S-')+uuid4().hex[:6]
    print(run(FULL if args.all else [args.target],label,args.source,args.voices,args.online,args.gate,args.verified))


if __name__=='__main__':
    main()
