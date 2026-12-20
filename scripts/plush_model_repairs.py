"""Targeted rendering repairs for upstream plush models.

The importer and the packaged-JAR verifier both call this module. Keep it
dependency-free so normal builds can validate checked-in assets without the
original resource packs.
"""

MOTORS = 'yuuka-motors'
FROZEN_KOYUKI = 'koyuki-ice'

# The translucent shell sits just outside the opaque ice block. A visible gap
# also makes the draw order deterministic in the translucent render layer.
ICE_SHELL_OFFSET = 0.05
ICE_SHELL_OVERLAYS = (
    (247, 1, -0.5, -0.5 - ICE_SHELL_OFFSET),   # bottom: down
    (248, 1, 13, 13 + ICE_SHELL_OFFSET),       # top: up
    (249, 0, 15.25, 15.25 + ICE_SHELL_OFFSET), # east: right
    (250, 0, 0.75, 0.75 - ICE_SHELL_OFFSET),   # west: left
    (251, 2, 3, 3 - ICE_SHELL_OFFSET),         # south: front
    (252, 2, 12.75, 13 + ICE_SHELL_OFFSET),    # north: back, outside the block
)
# The source overlays point inward because they were drawn with culling off.
# Block translucency culls back faces, so keep only the matching outward face.
ICE_SHELL_FACE_FLIPS = (
    (247, 'up', 'down'),
    (248, 'down', 'up'),
    (249, 'west', 'east'),
    (250, 'east', 'west'),
    (251, 'south', 'north'),
    (252, 'north', 'south'),
)
MOTORS_DECAL_INDEX = 192
MOTORS_LABEL_Z = 5.2


def repair_model(name, model):
    """Repair upstream geometry before assigning individual faces to materials."""
    elements = model['elements']
    if name == MOTORS:
        if len(elements) != 206:
            raise ValueError('unexpected Motors model element count')
        decal = elements[MOTORS_DECAL_INDEX]
        # This upstream element has opaque fabric on its south face and the
        # HAYASE letters on its north face, both at the same z coordinate.
        if decal['from'] != [3.875, 10.349, 5.245] or decal['to'] != [11.875, 12.348, 5.245]:
            raise ValueError('unexpected Motors label geometry')
        if set(decal['faces']) != {'north', 'east', 'south', 'west', 'up', 'down'}:
            raise ValueError('unexpected Motors label faces')
        if decal['faces']['north'].get('texture') != '#2' or decal['faces']['south'].get('texture') != '#2':
            raise ValueError('unexpected Motors label texture')
        # Keep only the outward-facing lettering and move it clear of the cap.
        decal['from'][2] = MOTORS_LABEL_Z
        decal['to'][2] = MOTORS_LABEL_Z
        decal['faces'] = {'north': decal['faces']['north']}
        return
    if name == FROZEN_KOYUKI:
        if len(elements) != 253:
            raise ValueError('unexpected frozen Koyuki model element count')
        core = elements[246]
        if core['from'] != [0.75, -0.5, 3] or core['to'] != [15.25, 13, 13]:
            raise ValueError('unexpected frozen Koyuki ice block geometry')
        for index, axis, original, moved in ICE_SHELL_OVERLAYS:
            overlay = elements[index]
            if overlay['from'][axis] == overlay['to'][axis] == original:
                overlay['from'][axis] = moved
                overlay['to'][axis] = moved
            elif overlay['from'][axis] != moved or overlay['to'][axis] != moved:
                raise ValueError(f'unexpected frozen Koyuki overlay geometry: {index}/{axis}')
            if not overlay['faces'] or any(face.get('texture') != '#3' for face in overlay['faces'].values()):
                raise ValueError(f'unexpected frozen Koyuki overlay texture: {index}')
        for index, inward, outward in ICE_SHELL_FACE_FLIPS:
            overlay = elements[index]
            faces = overlay['faces']
            if set(faces) == {outward}:
                if faces[outward].get('texture') != '#3':
                    raise ValueError(f'unexpected frozen Koyuki outward texture: {index}')
                continue
            if inward not in faces or faces[inward].get('texture') != '#3':
                raise ValueError(f'unexpected frozen Koyuki overlay face: {index}/{inward}')
            overlay['faces'] = {outward: faces[inward]}


def split_materials(model, rules):
    """Unassigned faces stay on the cutout body. A cuboid can span passes."""
    targets = {}
    for layer, slots in rules.items():
        if layer not in ('translucent',) or not isinstance(slots, list) or not slots:
            raise ValueError(f'unsupported or empty material: {layer}')
        for slot in slots:
            if slot in targets or not slot.startswith('#') or slot[1:] not in model['textures']:
                raise ValueError(f'duplicate or unknown texture slot: {slot}')
            targets[slot] = layer
    parts = {'cutout': []}
    used = set()
    for element in model['elements']:
        groups = {}
        for side, face in element['faces'].items():
            slot = face['texture']
            used.add(slot)
            groups.setdefault(targets.get(slot, 'cutout'), {})[side] = face
        for layer, faces in groups.items():
            parts.setdefault(layer, []).append(dict(element, faces=faces))
    if not parts['cutout'] or targets.keys() - used:
        raise ValueError('missing body or unused material slot')
    return parts
