"""Read-only audit of the local combined JAR; never extract the voice assets."""
from pathlib import Path
import json
import sys
import zipfile
from voice_library import actions, resolve, unique, pool_bytes, LIMIT

ASSETS = 'assets/blue_archive_plushies_plus/'


def verify(path):
    with zipfile.ZipFile(path) as jar:
        def read(name):
            file=name+'.json'
            if name.startswith((ASSETS+'voice_library/', ASSETS+'voices/')) and jar.getinfo(file).file_size > LIMIT:
                raise ValueError('Oversized manifest: '+file)
            return json.loads(jar.read(file), object_pairs_hook=unique)

        files = set(jar.namelist())
        if len(files) != len(jar.namelist()) or jar.testzip() is not None:
            raise ValueError('Duplicate or damaged file')
        sounds = read(ASSETS+'sounds')
        designs = read('bapp/plushies')
        family = read('bapp/buffs')
        parents = {x:k for k,v in family.items() for x in v.get('variants',[])}
        parents.update({k:v['student'] for k,v in family.items() if 'student' in v})
        books = {role:read(ASSETS+'voice_library/'+role) for role in designs
                 if ASSETS+'voice_library/'+role+'.json' in files}
        used, counts = set(), {}
        for role in designs:
            base = parents.get(role)
            inherited = resolve(books[base], {}, sounds) if base in books else {}
            lines = resolve(books[role], inherited, sounds) if role in books else inherited
            if ASSETS+'voices/'+role+'.json' in files:
                pool_bytes(read(ASSETS+'voices/'+role))
            if lines:
                counts[role] = len(lines)
            if books.get(role, {}).get('syncPools'):
                pools = read(ASSETS+'voices/'+role)
                expected = {}
                for line in lines.values():
                    for action in actions(line):
                        expected.setdefault(action, []).append(line['sound'])
                if expected != pools:
                    raise ValueError('Interaction mismatch: '+role)
            for entry in lines.values():
                key = entry['sound']
                used.add(key)
                if sounds[key]['sounds'] != ['blue_archive_plushies_plus:'+key]:
                    raise ValueError('Ambiguous event: '+key)
                if ASSETS+'sounds/'+key+'.ogg' not in files:
                    raise ValueError('Missing audio: '+key)
        print('Designs:', len(counts), 'lines per design:', sorted(set(counts.values())),
              'unique clips:', len(used), 'silent:', sorted(set(designs)-counts.keys()))
        if not books:
            raise ValueError('No voice library found')


if __name__ == '__main__':
    verify(Path(sys.argv[1]))
