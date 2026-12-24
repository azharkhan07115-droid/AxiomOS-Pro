"""Generate offline keyboard assets from a local FlorisBoard v0.5.2 checkout.

Usage: python3 scripts/import_keyboard.py /path/to/florisboard
Source data copyright FlorisBoard contributors, Apache-2.0. See THIRD_PARTY_NOTICES.md.
"""
import json
from pathlib import Path
import sqlite3
import sys

EXTRA = {
    "bepo": "fr", "bone": "de", "bulgarian_bds": "bg", "catalan_accents": "ca",
    "diktor": "ru", "dvorak_de": "de", "dvorak_es": "es", "dvorak_se": "sv",
    "esperanto_with_hx": "eo", "estonian": "et", "german": "de", "german2": "de",
    "kurdish_standard": "ckb", "rusyn_us": "rue", "serbian_latin": "sr-Latn",
    "thai_manoonchai": "th", "turkish_f": "tr", "turkish_q": "tr",
    "udmurt_compact": "udm", "jcuken_interslavic": "isv",
}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def value(key):
    if "default" in key:
        return value(key["default"])
    if "codePoints" in key:
        return "".join(map(chr, key["codePoints"]))
    code = key.get("code", 0)
    if code == -255:
        return key["label"]
    if code > 0:
        return chr(code)
    return ""


def alternatives(popup):
    keys = [popup.get("main", {})] + popup.get("relevant", [])
    return list(dict.fromkeys(filter(None, (value(k) for k in keys))))


def layout_data(rows):
    base, shifted, popups = [], {}, {}
    for row in rows:
        line = []
        for key in row:
            low = key.get("lower", key.get("hira", key.get("default", key)))
            high = key.get("upper", key.get("kata", key.get("shiftedManual", {})))
            letter = value(low)
            assert letter, key
            line.append(letter)
            if high:
                shifted[letter] = value(high.get("full", high))
                assert shifted[letter], high
            for item in (low, high):
                if item.get("popup"):
                    popups[value(item)] = alternatives(item["popup"])
        base.append(line)
    return {"rows": base, "shift": shifted, "popup": popups}


def generate(root, out):
    src = root / "app/src/main/assets/ime"
    keyboard = src / "keyboard"
    loc = keyboard / "org.florisboard.localization"
    layouts = keyboard / "org.florisboard.layouts"
    out.mkdir(exist_ok=True, parents=True)
    records = read(loc / "extension.json")["subtypePresets"]
    labels = {item["id"]: item["label"] for item in read(layouts / "extension.json")["layouts"]["characters"]}
    presets = []
    for item in records:
        name = item["preferred"]["characters"].split(":")[-1]
        tag = item["languageTag"]
        tag = {"en-UK": "en-GB", "iw-IL": "he-IL", "fa-FA": "fa-IR", "th-kd": "th-TH",
               "IPA-IPA": "und-fonipa", "ja-JP-jis": "ja-JP"}.get(tag, tag)
        presets.append([tag, name, labels[name], item.get("popupMapping", "").split(":")[-1]])
    paths = sorted((layouts / "layouts/characters").glob("*.json"))
    for name in sorted({p.stem for p in paths} - {row[1] for row in presets}):
        tag = EXTRA.get(name, "en")
        presets.append([tag, name, labels[name], tag.split("-")[0]])
    write(out / "profiles.json", presets)
    write(out / "layouts.json", {p.stem: layout_data(read(p)) for p in paths})
    write(out / "popups.json", {p.stem: {k: alternatives(v) for k, v in read(p).get("all", {}).items()}
                               for p in sorted((loc / "popupMappings").glob("*.json"))})
    composers = read(keyboard / "org.florisboard.composers/extension.json")["composers"]
    write(out / "telex.json", next(c["rules"] for c in composers if c.get("id") == "telex"))
    # Split by first key so a single lookup never needs to parse the whole dictionary.
    db = src / "languagepack/org.florisboard.hanshapebasedbasicpack/han.sqlite3"
    table = {}
    with sqlite3.connect(db.as_uri() + "?mode=ro", uri=True) as conn:
        for code, text in conn.execute("SELECT code, text FROM zhengma ORDER BY code, weight DESC, rowid"):
            table.setdefault(code[0], {}).setdefault(code, []).append(text)
    for prefix, rows in table.items():
        assert prefix in "abcdefghijklmnopqrstuvwxyz"
        write(out / f"zh-{prefix}.json", rows)


if __name__ == "__main__":
    generate(Path(sys.argv[1]).resolve(), Path(__file__).resolve().parents[1] / "app/src/main/assets/keyboard")
