"""Legacy NeoForge CLI and shared local assembly. No publication or access to player instances."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import tempfile
from zipfile import ZipFile

from content import ROOT, decode, digest, encode, export, load, require, write_new
from content_build import NEO, TARGETS, build
from build_targets import FULL, REGISTRY
import voice_pack
import verify_voice_library


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def assemble(folder, seed, selection, report, protocol):
    target = report['target']
    require(target in FULL and sha(seed)==report['sha256'] and report['scope']=='full',
            'Expected verified full artifact')
    spec = REGISTRY[target]
    version = voice_pack.test_build_dir(seed).name
    require(seed.name==spec['archive']+'-'+version+spec['suffix']+'.jar', 'Wrong loader or version')
    if selection is None:
        folder.mkdir()
        shutil.copyfile(seed,folder/seed.name)
    else:
        voice_pack.build(seed,selection,staging=folder)
        local = folder/(seed.stem+'-local-ja.jar')
        pack = folder/(seed.stem+'-voices-ja.zip')
        with ZipFile(seed) as original, ZipFile(local) as jar, ZipFile(pack) as zipfile:
            extra = set(zipfile.namelist())-{'pack.mcmeta'}
            require('VOICE_NOTICE.md' in extra and set(jar.namelist())==set(original.namelist()) | extra,
                    'Unexpected combined entries')
            require(all(jar.read(k)==zipfile.read(k) for k in extra) and
                    all(jar.read(k)==original.read(k) for k in original.namelist()),'Bundle mismatch')
            if any('/voice_library/' in k for k in extra):
                verify_voice_library.verify(local)
    hashes = {p.name:sha(p) for p in sorted(folder.iterdir())}
    require(hashes[seed.name]==report['sha256'],'Seed changed')
    manifest = dict(version=1,modVersion=version,target=target,java=spec['java'],storageSchema=spec['storageSchema'],
                    loaderVersion=spec['loaderVersion'],status=spec['status'],
                    content=protocol,contentSha256=report['contentSha256'],checks=report['checks'],
                    gameTests=report.get('gameTests',{}),localOnly=True,voices='ja' if selection else None,artifacts=hashes)
    path = folder/'manifest.json'
    path.write_bytes(encode(manifest))
    hashes[path.name] = sha(path)
    (folder/'SHA256SUMS.txt').write_bytes(''.join(f'{h}  {name}\n' for name,h in hashes.items()).encode())


def bundle(label, selection=None, source=None):
    require(re.fullmatch('[a-z0-9_-]+',label),'Invalid edition')
    require(not any(os.getenv(k) for k in ('BAPP_PRIVATE_MOTIONS','BAPP_SYNTHETIC_MOTIONS')),
            'Public motion profile required')
    version, = re.findall(r'(?m)^mod_version=([0-9A-Za-z][0-9A-Za-z.-]*)$',(ROOT/'gradle.properties').read_text('utf8'))
    output = ROOT/'test-builds'/version/label
    require(not output.exists(),'Choose a fresh edition')
    files = load(source) if source else export()
    output.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        work = Path(tmp)
        write_new(work/'content',files)
        build(work/'content',NEO,work/'verified',offline=True)
        report = decode((work/'verified/report.json').read_bytes())
        require(report['contentSha256']==digest(files) and
                report['artifact']==voice_pack.jar_prefix+version+'.jar','Wrong build or content')
        assemble(work/'result',work/'verified'/report['artifact'],selection,report,decode(files['content.json']))
        require(not output.exists(),'Edition already exists')
        (work/'result').rename(output)
    print(output.relative_to(ROOT))


if __name__=='__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('edition',nargs='?')
    cli.add_argument('--voices',type=Path,help='private selection.json; omit for ordinary build')
    cli.add_argument('--source',type=Path,help='reviewed Content snapshot; default: current source')
    cli.add_argument('--targets',action='store_true')
    args = cli.parse_args()
    if args.targets:
        print(json.dumps(TARGETS))
    elif not args.edition:
        cli.error('Specify a fresh edition or --targets')
    else:
        bundle(args.edition,args.voices,args.source)
