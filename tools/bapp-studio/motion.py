"""Small, data-only motion preview helpers for the Studio viewport."""
from math import cos, radians, sin, isfinite
from hashlib import sha256


def _value(track, time, default):
    if not track:
        return default
    if time < track[0]["time"]:
        return default
    if time == track[0]["time"]:
        return track[0]["value"]
    for left, right in zip(track, track[1:]):
        if time <= right["time"]:
            span = right["time"] - left["time"]
            ratio = 0 if not span else (time - left["time"]) / span
            return {key: left["value"][key] + (right["value"][key] - left["value"][key]) * ratio
                    for key in ("x", "y", "z")}
    return track[-1]["value"]


def track_transform(root, time):
    return {
        "pivot": root.get("pivot", {"x": 8, "y": 8, "z": 8}),
        "position": _value(root.get("position", []), time, {"x": 0, "y": 0, "z": 0}),
        "rotation": _value(root.get("rotation", []), time, {"x": 0, "y": 0, "z": 0}),
        "scale": _value(root.get("scale", []), time, {"x": 1, "y": 1, "z": 1}),
    }


def root_transform(action, time):
    return track_transform(action.get("clip", {}).get("root", {}), time)


def sample(action, time):
    clip = action["clip"]
    return root_transform(action, time), [
        (p["first"], p["end"], track_transform(p["track"], time))
        for p in clip.get("parts", [])]


def validate(action, doll, expected=None, model_bytes=None):
    """Validate preview inputs and explicit element binding without changing resources."""
    def number(value):
        return type(value) in (int, float) and isfinite(value)

    def vector(value, positive=False):
        return (isinstance(value, dict) and all(number(value.get(k))
                and abs(value[k]) <= 4096 and (not positive or value[k] > 0)
                for k in ("x", "y", "z")))

    if not isinstance(action, dict) or not isinstance(action.get("clip"), dict):
        raise ValueError("Invalid motion clip")
    targets = action.get("targets")
    if (not isinstance(targets, list) or not targets
            or any(not isinstance(t, str) for t in targets) or len(set(targets)) != len(targets)
            or ("*" in targets and targets != ["*"])
            or (doll.id not in targets and targets != ["*"])):
        raise ValueError("Invalid motion targets")
    if action.get("playback", "ONCE") not in ("ONCE", "MUSIC_LOOP"):
        raise ValueError("Invalid playback mode")
    clip = action["clip"]
    seconds = clip.get("seconds")
    if not number(seconds) or not 0 < seconds <= 120:
        raise ValueError("Invalid motion duration")
    parts = clip.get("parts", [])
    if not isinstance(parts, list) or len(parts) > 1024:
        raise ValueError("Invalid motion parts")
    tracks = [clip.get("root")]
    previous = 0
    for part in parts:
        if (not isinstance(part, dict) or type(part.get("first")) is not int
                or type(part.get("end")) is not int
                or not previous <= part["first"] < part["end"] <= doll.elements):
            raise ValueError("Invalid motion element range")
        previous = part["end"]
        tracks.append(part.get("track"))
    count = 0
    for track in tracks:
        if not isinstance(track, dict) or not vector(track.get("pivot")):
            raise ValueError("Invalid motion pivot")
        for channel in ("position", "rotation", "scale"):
            keys = track.get(channel)
            if not isinstance(keys, list):
                raise ValueError("Invalid motion channel")
            count += len(keys)
            if count > 10000:
                raise ValueError("Motion key budget exceeded")
            previous_time = -1
            for key in keys:
                if (not isinstance(key, dict) or not number(key.get("time"))
                        or not 0 <= key["time"] <= seconds or key["time"] <= previous_time
                        or not vector(key.get("value"), channel == "scale")):
                    raise ValueError("Invalid motion keyframe")
                previous_time = key["time"]
    if parts:
        if targets == ["*"] or set(doll.layers) != {"cutout"}:
            raise ValueError("Part motions require an explicit target and a single cutout model")
        if (model_bytes is None or not isinstance(expected, str)
                or sha256(model_bytes.replace(b"\r\n", b"\n")).hexdigest() != expected):
            raise ValueError("Motion model fingerprint mismatch. Review the element binding")


def transform_point(point, transform):
    pivot = transform["pivot"]
    position = transform["position"]
    rotation = transform["rotation"]
    scale = transform["scale"]
    x = (point[0] - pivot["x"]) * scale["x"]
    y = (point[1] - pivot["y"]) * scale["y"]
    z = (point[2] - pivot["z"]) * scale["z"]
    rx, ry, rz = map(lambda value: radians(value), (rotation["x"], rotation["y"], rotation["z"]))
    y, z = y * cos(rx) - z * sin(rx), y * sin(rx) + z * cos(rx)
    x, z = x * cos(ry) + z * sin(ry), -x * sin(ry) + z * cos(ry)
    x, y = x * cos(rz) - y * sin(rz), x * sin(rz) + y * cos(rz)
    return (x + pivot["x"] + position["x"],
            y + pivot["y"] + position["y"],
            z + pivot["z"] + position["z"])
