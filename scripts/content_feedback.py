"""Field diagnostics supplement the authoritative converter, never bypass it."""
from content import (LOCALES, UI_KEYS, check_png, convert, decode, digest, encode, load,
                     strings, missing_profiles)
from resource_rules import (SCHOOLS, validate_unlocks, academy_errors, academy_label,
                            ACADEMY_FILE, ACADEMY_PREFIX)

INVALID = (ValueError, KeyError, TypeError, IndexError, AttributeError, AssertionError,
           OSError, RecursionError, OverflowError)


def issue(code, file='', role='', field='', message=''):
    return dict(code=code,file=file,role=role,field=field,message=message or code)


def diagnose(files):
    tables = {}
    for name,data in sorted(files.items()):
        try:
            if name.endswith('.png'):
                check_png(data,name)
            else:
                tables[name] = decode(data)
                encode(tables[name])
        except INVALID as exc:
            yield issue('texture.invalid' if name.endswith('.png') else 'json.invalid',
                        name,message=str(exc))
    ids = tables.get('catalog/plushies.json',[])
    keys = UI_KEYS | strings(ids,tables.get('catalog/motions.json',{}).get('files',{}))
    defined = set(SCHOOLS)
    labels = set()
    modules = tables.get('content.json',{}).get('requires',{})
    if (('academies' in modules)!=(ACADEMY_FILE in files)
            or ('academies' in modules and (type(modules['academies'])!=int or modules['academies']!=1))):
        yield issue('academy.module','content.json',field='requires.academies')
    if ACADEMY_FILE in tables:
        errors = list(academy_errors(tables[ACADEMY_FILE]))
        for code,field in errors:
            yield issue(code,ACADEMY_FILE,field=field)
        if not errors:
            for row in tables[ACADEMY_FILE]['academies']:
                defined.add(row['id'])
                labels.add(row['name'])
    for loc in LOCALES:
        name = f'locales/{loc}.json'
        if name not in files:
            yield issue('file.missing',name)
        elif name in tables:
            for key in sorted(labels):
                if not academy_label(tables[name].get(key)):
                    yield issue('academy.translation',name,field=key)
            for key in sorted(tables[name]):
                if key.startswith(ACADEMY_PREFIX) and key not in labels:
                    yield issue('academy.orphan',name,field=key)
            for key in sorted(keys):
                value = tables[name].get(key)
                if not isinstance(value,str) or not value.strip():
                    role = key.split('.')[-1] if key.split('.')[-1] in ids else ''
                    yield issue('locale.required',name,role,key)
    name = 'catalog/schools.json'
    buffs = tables.get('catalog/buffs.json',{})
    for role,school in tables.get(name,{}).items():
        if role not in buffs or 'student' in buffs[role]:
            yield issue('school.base',name,role,role)
        elif not isinstance(school,str) or school not in defined:
            yield issue('school.invalid',name,role,role)
    name = 'catalog/lifecycle.json'
    roles = tables.get(name,{}).get('roles',{})
    for role,row in roles.items():
        if type(row.get('revision'))!=int or not 1<=row['revision']<=2147483647:
            yield issue('role.revision',name,role,'revision')
        if row.get('state') not in ('active','hidden','retired','legacy'):
            yield issue('role.state',name,role,'state')
    name = 'catalog/variant_unlocks.json'
    rules = tables.get(name,{})
    active = {k for k,v in roles.items() if v.get('state')=='active'}
    for key,rule in rules.get('rules',{}).items():
        try:
            validate_unlocks(dict(version=rules.get('version'),rules={key:rule}),
                             tables['catalog/buffs.json'],active)
        except INVALID as exc:
            yield issue('unlock.invalid',name,key,'rules.'+key,str(exc))


def check(folder,locked,voices,ready=False):
    files = {}
    code = 'snapshot.read'
    try:
        files = load(folder)
        code = 'content.invalid'
        resources = convert(files,release=locked)
        if ready:
            missing = missing_profiles(files)
            if missing:
                return dict(ok=False,errors=[issue('profile.required','profiles/'+key+'.json',
                                                   key,'fields') for key in missing[:100]])
        if voices:
            from voice_pack import check_selection
            code = 'voice.invalid'
            check_selection(voices,resources)
        return dict(ok=True,errors=[],contentSha256=digest(files))
    except INVALID as exc:
        errors = []
        try:
            if code=='content.invalid':
                for error in diagnose(files):
                    errors.append(error)
                    if len(errors)>=100:
                        break
        except INVALID:
            pass
        return dict(ok=False,errors=errors or [issue(code,message=str(exc))])
