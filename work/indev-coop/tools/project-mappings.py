"""Project a build onto the 20100223 ABI using Calamus Gen 2 Tiny v1 inputs (CC0)."""

import sys
import re
from pathlib import Path


def members(path):
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        columns = line.split("\t")
        if columns[0] in {"CLASS", "FIELD", "METHOD"}:
            result[(columns[0], columns[-1])] = columns[1:-1]
    return result


def project(target, baseline):
    classes = {
        target[key][0]: baseline[key][0]
        for key in target.keys() & baseline.keys()
        if key[0] == "CLASS"
    }
    # Earlier-only classes can occupy an obfuscated name used by the baseline.
    destinations = set(classes.values())
    displaced = {
        key: "coop/nativeclasses/" + source[0]
        for key, source in target.items()
        if key[0] == "CLASS" and source[0] in destinations and source[0] not in classes
    }
    classes.update({target[key][0]: name for key, name in displaced.items()})
    names = dict(displaced)
    for key in sorted(target.keys() & baseline.keys()):
        source, destination = target[key], baseline[key]
        if key[0] != "CLASS":
            descriptor = re.sub(r"L([^;]+);", lambda m: "L" + classes.get(m[1], m[1]) + ";", source[1])
            # A shared intermediary ID can track a method whose signature changed.
            # The old world accepts an Entity in its player field. The adapter
            # puts a real player there on both layouts, so the name is safe to share.
            if descriptor != destination[1] and key != ("FIELD", "f_09723424"):
                continue
        if source[-1] != destination[-1]:
            names[key] = destination[-1]

    # The Java reflection adapter looks up fields by name and methods by parameter
    # types. The JVM also uses field types and return types, which can mask collisions.
    def lookup_key(kind, owner, descriptor, name):
        parameters = descriptor.partition(")")[0] if kind == "METHOD" else ""
        return kind, owner, name, parameters

    destinations = {lookup_key(key[0], *target[key][:-1], name) for key, name in names.items() if key[0] != "CLASS"}
    for key, source in target.items():
        if key[0] != "CLASS" and key not in names and lookup_key(key[0], *source) in destinations:
            names[key] = "indevmp$" + key[1]
    # The older player's integer helper can shadow the projected water check
    # on its superclass in Java reflection, which ignores return types.
    player_helper = ("METHOD", "m_54244469")
    if player_helper in target and target[player_helper][-1] == "l":
        names[player_helper] = "indevmp$m_54244469"
    # December's air counter is named k in a subclass of the projected velocity field k.
    air_counter = ("FIELD", "f_13777307")
    if air_counter in target and target[air_counter][1:] in (["I", "k"], ["I", "P"]):
        names[air_counter] = "indevmp$f_13777307"
    for key, name in sorted(names.items()):
        yield "\t".join((key[0], *target[key], name))


if __name__ == "__main__":
    target, baseline, output = map(Path, sys.argv[1:])
    lines = ["# Calamus Gen 2 projection onto in-20100223 (CC0)"]
    lines.extend(project(members(target), members(baseline)))
    output.write_text("\n".join(lines) + "\n", encoding="utf-8")

