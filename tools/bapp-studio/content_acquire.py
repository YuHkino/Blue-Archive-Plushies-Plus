"""How a design is obtained: variant unlock rules and sewing costs."""
from content_rules import TRIGGERS, cost_error, parents, unlock_error
from content_store import check


def identifier(text):
    """Accept a bare vanilla name, as in the game's own commands."""
    text = text.strip().removeprefix("#")
    return text if ":" in text or not text else "minecraft:" + text


def default_rule(buffs, key):
    return dict(trigger="paper" if key in buffs else "dance")


def set_rule(draft, key, rule):
    """rule None returns to the protocol default. An explicit rule equal to the default is kept as written."""
    buffs = draft.json("catalog/buffs.json")
    check(key in parents(buffs), "只有变体和独立款式可设解锁条件 / Only variants have unlock rules")
    rules = draft.json("catalog/variant_unlocks.json")["rules"]
    if rule is None:
        if key in rules:
            draft.edit("catalog/variant_unlocks.json", lambda d: d["rules"].pop(key))
        return
    check(not unlock_error(rule), unlock_error(rule))
    if rule["trigger"] == "press" and draft.json("catalog/variant_unlocks.json")["version"] == 1:
        draft.edit("catalog/variant_unlocks.json", lambda d: d.update(version=2))
        draft.edit("content.json", lambda d: d["requires"].update(variant_unlocks=2))
    if rules.get(key) != rule:
        draft.edit("catalog/variant_unlocks.json", lambda d: d["rules"].update({key: rule}))


def set_cost(draft, key, cost):
    """key None edits the default for every design without its own cost. cost None removes an override."""
    data = draft.json("catalog/sewing.json")
    if cost is None:
        check(key is not None, "默认材料不能为空 / The default cost is required")
        if key in data["overrides"]:
            draft.edit("catalog/sewing.json", lambda d: d["overrides"].pop(key))
        return
    problem = cost_error(cost, draft.json("catalog/lifecycle.json")["roles"])
    check(not problem, problem)
    if key is None:
        if data["default"] != cost:
            draft.edit("catalog/sewing.json", lambda d: d.update(default=cost))
        return
    check(key in draft.json("catalog/plushies.json"), f"未知款式 / Unknown design: {key}")
    if data["overrides"].get(key) != cost:
        draft.edit("catalog/sewing.json", lambda d: d["overrides"].update({key: cost}))


def conditions(t):
    return dict(music=t("音乐", "Music"), snow=t("细雪", "Powder snow"), rain=t("雨天", "Rain"),
                night=t("夜晚", "Night"), offhand=t("副手", "Offhand"))


def describe_rule(rule, t):
    trigger = rule["trigger"]
    if trigger == "press":
        names = conditions(t)
        parts = [names[k] for k in rule["conditions"]]
        mode = t("全部", "All") if rule["match"] == "all" else t("任一", "Any")
        return t("按压", "Press") + " · " + mode + ": " + ", ".join(parts) + " " + rule.get("item", "")
    text = dict(
        paper=t("消耗一张空白纸样", "Uses one blank pattern"),
        dance=t("音乐响起时，空手按压已放置的本体", "Press the placed base while music plays, empty-handed"),
        snow=t("站在细雪中，空手按压本体", "Press the base while standing in powder snow, empty-handed"),
        minecart=t("手持本体乘坐矿车", "Ride a minecart holding the base"),
        offhand=t("副手持 {} 按压本体，不消耗", "Press the base with {} in the off hand, not consumed"),
        biomes=t("手持本体到访 {} 种不同群系", "Visit {} different biomes holding the base"),
        explosion=t("手持本体，处于爆炸中心 {} 格内", "Hold the base within {} blocks of an explosion"))[trigger]
    return text.format(rule.get(TRIGGERS[trigger], ""))


def describe_cost(cost):
    return "  +  ".join(f"{'#' + n['tag'] if 'tag' in n else n['item']} × {n['count']}" for n in cost)


def default_users(draft):
    overrides = draft.json("catalog/sewing.json")["overrides"]
    return [k for k in draft.json("catalog/plushies.json") if k not in overrides]
