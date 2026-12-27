"""Reviewed Studio asset only. Never load a provider from an opened project."""
from functools import lru_cache
from pathlib import Path
import re

from content_json import decode


@lru_cache(maxsize=1)
def catalog():
    data = decode((Path(__file__).parent / "assets/unlocks.json").read_bytes())
    if (data["module"] != "variant_unlocks" or type(data["version"]) is not int or data["version"] != 1
            or data["supported"] != [1, 2, 3] or data["eventRules"]["module"] != 3
            or data["eventRules"]["trigger"] != "event"):
        raise ValueError("不支持的内置解锁清单 / Unsupported bundled unlock catalog")
    return data


CAT = catalog()
EVENT = CAT["eventRules"]
SUPPORTED = tuple(CAT["supported"])


def allowed(action):
    return {k: v for k, v in EVENT["filters"].items() if action in v.get("actions", [action])}


def valid(spec, value):
    kind = spec["type"]
    if kind == "flag":
        return value is True
    if kind == "integer":
        return type(value) is int and spec["minimum"] <= value <= spec["maximum"]
    if not isinstance(value, str):
        return False
    if kind == "enum":
        return value in spec["values"]
    if kind in ("item", "entity", "block"):
        return value != "minecraft:air" and bool(re.fullmatch("minecraft:[a-z0-9_.-]+", value))
    return kind in ("biome", "biome_tag", "dimension") and bool(re.fullmatch("[a-z0-9_.-]+:[a-z0-9_./-]+", value))


def event_error(row, version):
    action = row.get("action")
    if version != EVENT["module"] or not isinstance(action, str) or action not in EVENT["actions"]:
        return "需要 v3 和有效行为 / Expected v3 and a supported action"
    spec = EVENT["actions"][action]
    fields = {"trigger", "action"}
    if "value" in spec:
        fields.add("value")
        if not valid(spec["value"], row.get("value")):
            return action + ": 参数无效 / Invalid " + spec["value"]["type"] + " · " + expected(spec["value"])
    if "conditions" in row:
        fields.update(("conditions", "match"))
        values = row["conditions"]
        if (row.get("match") not in EVENT["match"] or not isinstance(values, dict)
                or not 1 <= len(values) <= EVENT["maxConditions"]):
            return "检查匹配方式和条件数量 / Check match mode and condition count"
        specs = allowed(action)
        for name, value in values.items():
            if name not in specs or not valid(specs[name], value):
                detail = expected(specs[name]) if name in specs else "不支持 / Unsupported"
                return f"{action} · {name}: {detail}"
        for low, high in EVENT["ranges"]:
            if low in values and high in values and values[low] > values[high]:
                return f"{low} ≤ {high}"
    return "" if set(row) == fields else "缺少或多余字段 / Missing or extra fields"


def expected(spec):
    kind = spec["type"]
    if kind in ("item", "block", "entity"):
        return "minecraft:<id> · 不能是空气 / non-air"
    if kind in ("biome", "biome_tag", "dimension"):
        return "namespace:path · 不带 # / no #"
    if kind == "integer":
        return f"{spec['minimum']} … {spec['maximum']}"
    if kind == "enum":
        return ", ".join(spec["values"])
    return "true"


def hint(row, locale, base):
    labels = CAT["labels"][locale]
    trigger = row["trigger"]
    if trigger == "press":
        return labels["press_" + row["match"]].replace("%s", base) + (
            " + " if row["match"] == "all" else " / ").join(
            labels["condition." + k].replace("%s", row.get("item", "")) for k in sorted(row["conditions"]))
    if trigger != "event":
        text = labels[trigger].replace("%s", base, 1)
        for key in CAT["events"][trigger]["fields"]:
            text = text.replace("%s", str(row[key]), 1)
        return text

    def display(key, spec, value):
        text = labels[key]
        if spec and spec["type"] == "enum":
            value = labels["option." + value]
        return text.replace("%s", str(value))

    action = row["action"]
    spec = EVENT["actions"][action]
    parts = [base] if base else []
    if spec["source"] == "held" and action != "hold":
        parts.append(labels["held"])
    parts.append(display("action." + action, spec.get("value"), row.get("value")))
    if "conditions" in row:
        sep = " + " if row["match"] == "all" else " / "
        parts.append(labels[row["match"]] + sep.join(
            display("filter." + k, EVENT["filters"][k], v) for k, v in sorted(row["conditions"].items())))
    return " · ".join(parts)
