"""Generate compact keyboard groups from Unicode 17.0 emoji-test.txt."""
from pathlib import Path
import re
import sys

# Some mixed-tone sequences expand a single default glyph into two people.
aliases = {
    "🫱‍🫲": "🤝", "👩‍🤝‍👩": "👭", "👩‍🤝‍👨": "👫", "👨‍🤝‍👨": "👬",
    "🧑‍❤‍💋‍🧑": "💏", "🧑‍❤‍🧑": "💑",
}
for person, gender in (("🧑", ""), ("👩", "‍♀"), ("👨", "‍♂")):
    for symbol, base in (("🐰", "👯"), ("\U0001faef", "🤼")):
        aliases[f"{person}‍{symbol}‍{person}"] = base + gender


def generate(path):
    groups = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("# group: "):
            name = line[9:]
        if "; fully-qualified" not in line:
            continue
        emoji = "".join(chr(int(c, 16)) for c in line.split(";")[0].split())
        key = re.sub("[🏻-🏿️]", "", emoji)
        groups.setdefault(name, {}).setdefault(aliases.get(key, key), []).append(emoji)
    assert len(groups) == 9
    for name, entries in groups.items():
        assert all(key == values[0].replace("\ufe0f", "") for key, values in entries.items()), name
    return "\n".join(name + "\t" + "\t".join(" ".join(values) for values in entries.values())
                     for name, entries in groups.items()) + "\n"


if __name__ == "__main__":
    target = Path(__file__).resolve().parents[1] / "app/src/main/assets/keyboard/emoji.tsv"
    target.write_text(generate(Path(sys.argv[1])), encoding="utf-8")
