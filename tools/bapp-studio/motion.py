"""Small, data-only motion preview helpers for the Studio viewport."""
from math import cos, radians, sin


def _value(track, time, default):
    if not track:
        return default
    if time <= track[0]["time"]:
        return track[0]["value"]
    for left, right in zip(track, track[1:]):
        if time <= right["time"]:
            span = right["time"] - left["time"]
            ratio = 0 if not span else (time - left["time"]) / span
            return {key: left["value"][key] + (right["value"][key] - left["value"][key]) * ratio
                    for key in ("x", "y", "z")}
    return track[-1]["value"]


def root_transform(action, time):
    clip = action.get("clip", {})
    root = clip.get("root", {})
    return {
        "pivot": root.get("pivot", {"x": 8, "y": 8, "z": 8}),
        "position": _value(root.get("position", []), time, {"x": 0, "y": 0, "z": 0}),
        "rotation": _value(root.get("rotation", []), time, {"x": 0, "y": 0, "z": 0}),
        "scale": _value(root.get("scale", []), time, {"x": 1, "y": 1, "z": 1}),
    }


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
