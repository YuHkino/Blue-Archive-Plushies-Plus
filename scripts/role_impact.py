"""Read-only lifecycle impact analysis on validated portable content, not player worlds."""
from collections import defaultdict

from content import (LOCALES, NS, candidate, check_profiles, convert, decode, digest,
                     family_parents, require, role_history, strings, extensions)

TARGET = {'hide':'hidden', 'restore':'active', 'retire':'retired', 'archive':'legacy'}
TRANSITIONS = {'active':('hide','retire','archive'), 'hidden':('restore','retire','archive'),
               'retired':('archive',), 'legacy':()}


def table(files, name):
    return decode(files['catalog/'+name+'.json'])


def textures(files, key):
    refs = set()
    for part in ('model','translucent','item'):
        path = f'designs/{key}/{part}.json'
        if path in files:
            for ref in decode(files[path]).get('textures',{}).values():
                if ref.startswith(NS+':block/plush/'):
                    refs.add('textures/'+ref.split('/')[-1]+'.png')
    return refs


class Index:
    def __init__(self, files):
        self.files = files
        self.resources = convert(files)
        self.rows = candidate(self.resources)
        self.history = decode(role_history.BASE.read_bytes())
        self.ids = table(files,'plushies')
        self.buffs = table(files,'buffs')
        self.parents = family_parents(self.buffs)
        self.rules = table(files,'variant_unlocks')['rules']
        self.overrides = table(files,'sewing')['overrides']
        self.speakers = table(files,'speakers')
        self.textures = defaultdict(set)
        self.direct = defaultdict(list)
        self.words = defaultdict(set)
        self.actions = defaultdict(list)
        self.profiles = check_profiles(files,self.ids,set())
        definitions = {row['id']:row for row in extensions(files)}
        schools = table(files,'schools')
        self.academies = {}
        self.academy_names = defaultdict(set)
        for key in self.ids:
            academy = definitions.get(schools.get(self.parents.get(key,key)))
            if academy:
                self.academies[key] = academy
                self.academy_names[academy['name']].add(key)
            for texture in textures(files,key):
                require(texture in files,'Missing texture: '+texture)
                self.textures[texture].add(key)
            path = 'profiles/'+key+'.json'
            if path in files:
                doc = decode(files[path])
                for section in ('fields','sections'):
                    for row in doc.get(section,[]):
                        if not row.get('remove'):
                            for field in ('label','value'):
                                self.direct[row[field]].append((key,section,row['id'],field))
            for section in self.profiles[key].values():
                for row in section.values():
                    for field in ('label','value'):
                        self.words[row[field]].add(key)
        for name in table(files,'motions')['files']:
            motion = decode(files['motions/'+name+'.json'])
            for target in sorted(set(motion['action']['targets']) | set(motion.get('models',{}))):
                self.actions[target].append(name)

    def needs_parent(self, key):
        return key not in self.buffs or self.rules.get(key,{}).get('trigger','paper')!='paper'

    def report(self, key):
        require(key in self.rows,'Unknown design: '+key)
        row = self.rows[key]
        children = sorted(k for k,p in self.parents.items() if p==key)
        linked = sorted(k for k,s in self.speakers.items() if s==key and k!=key)
        active = sorted(k for k in children if self.rows[k]['state']=='active' and self.needs_parent(k))
        def references(index):
            return {k:sorted(users-{key}) for k,users in sorted(index.items()) if key in users}
        blockers = []
        if key in self.history:
            blockers.append('historical-id')
        if row['state'] in ('legacy','retired'):
            blockers.append('terminal-state')
        if children:
            blockers.append('family')
        if linked:
            blockers.append('speaker')
        if self.actions[key]:
            blockers.append('motion')
        if row['state']=='active' and sum(r['state']=='active' for r in self.rows.values())==1:
            blockers.append('last-active')
        return dict(id=key,state=row['state'],revision=row['revision'],locked=key in self.history,
                    transitions=TRANSITIONS[row['state']],parent=self.parents.get(key),
                    children=children,activeDependents=active,speaker=self.speakers.get(key),
                    speakerUsers=linked,motions=self.actions[key],wildcardMotions=self.actions['*'],
                    textures=references(self.textures),profileKeys=references(self.words),
                    profileFile='profiles/'+key+'.json' in self.files,unlock=self.rules.get(key),
                    sewing=self.overrides.get(key),deleteBlockers=blockers,
                    eligibleForDeletion=not blockers,requiresUnpublishedConfirmation=not blockers,privateAudioChecked=False)


def compare(old, new, *, unpublished=None):
    """Compare against the immediate input as well as the trusted release lock."""
    a,b = old.rows,new.rows
    removed = a.keys()-b.keys()
    require(not removed or (removed=={unpublished} and not old.report(unpublished)['deleteBlockers']),
            'ID removal requires a confirmed unpublished draft')
    # Never allow an intermediate revision to be downgraded or a terminal ID reused.
    history = {k:v for k,v in a.items() if k not in removed}
    role_history.check(new.resources.get,table(new.files,'lifecycle'),new.ids,history,set(),artwork=True)
    role_history.check_layers(old.resources.__getitem__,new.resources.__getitem__,history,b)
    for key in b.keys()-a.keys():
        require(b[key]['revision']==1 and b[key]['state']=='active','New role must start active at revision 1: '+key)
    changed = sorted(k for k in old.files.keys() | new.files.keys() if old.files.get(k)!=new.files.get(k))
    impact = defaultdict(set)
    for key in a.keys() | b.keys():
        if a.get(key)!=b.get(key):
            impact[key].add('lifecycle')
        if old.parents.get(key)!=new.parents.get(key):
            impact[key].add('family')
        if old.profiles.get(key)!=new.profiles.get(key) or 'profiles/'+key+'.json' in changed:
            impact[key].add('profile')
        if old.rules.get(key)!=new.rules.get(key):
            impact[key].add('unlock')
        if old.overrides.get(key)!=new.overrides.get(key):
            impact[key].add('sewing')
        if old.academies.get(key)!=new.academies.get(key):
            impact[key].add('academy')
        if old.actions[key]!=new.actions[key]:
            impact[key].add('motion')
    for name in ('plushies','colors','buffs','materials','schools','speakers'):
        left,right = table(old.files,name),table(new.files,name)
        for key in left.keys() | right.keys():
            if left.get(key)!=right.get(key):
                impact[key].add(name)
                for parent in (old.parents,new.parents):
                    for child,base in parent.items():
                        if base==key:
                            impact[child].add('family')
    if table(old.files,'sewing')['default']!=table(new.files,'sewing')['default']:
        for key in new.ids.keys()-new.overrides.keys():
            impact[key].add('sewing')
    names = {word:key for key in a.keys() | b.keys() for word in strings([key],[])}
    for loc in LOCALES:
        path = f'locales/{loc}.json'
        if path not in changed:
            continue
        left,right = decode(old.files[path]),decode(new.files[path])
        for word in left.keys() | right.keys():
            if left.get(word)!=right.get(word):
                users = old.words[word] | new.words[word]
                users.update(old.academy_names.get(word,()))
                users.update(new.academy_names.get(word,()))
                if word in names:
                    users.add(names[word])
                for key in users:
                    impact[key].add(loc)
    for path in changed:
        if path.startswith('motions/'):
            for data in (old,new):
                if path in data.files:
                    motion = decode(data.files[path])
                    targets = set(motion['action']['targets']) | set(motion.get('models',{}))
                    for key in (data.ids if '*' in targets else targets):
                        impact[key].add('motion')
    return dict(version=1,source=digest(old.files),result=digest(new.files),changedFiles=changed,
                roles={k:sorted(v) for k,v in sorted(impact.items())},
                reviewRequired=sorted(k for k in b if b[k]!=new.history.get(k)))
