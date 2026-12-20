"""Retarget an Ornithe Gen 2 Prism template using official version metadata."""

import argparse
import json
from pathlib import Path
from prism_legacyfix import bundle_legacyfix, configure_session_arguments
from zipfile import ZIP_DEFLATED, ZipFile


def pack(template, metadata, client, output, asset_index=None):
    version = metadata["id"]
    with ZipFile(template) as source, ZipFile(client) as mod, ZipFile(output, "w", ZIP_DEFLATED) as result:
        fabric = json.loads(mod.read("fabric.mod.json"))
        game_versions = fabric["depends"]["minecraft"]
        if isinstance(game_versions, str):
            game_versions = [game_versions]
        if metadata["normalizedVersion"] not in game_versions:
            raise ValueError("Client mod and game version differ")
        components = json.loads(source.read("mmc-pack.json"))["components"]
        old_version = next(c["version"] for c in components if c["uid"] == "net.minecraft")
        for name in source.namelist():
            if name.startswith(".minecraft/mods/") and any(
                item in name.lower() for item in ("indevmp-client-", "infdevmp-client-", "legacyfix")
            ):
                continue
            if name.startswith(".minecraft/licenses/") and "legacyfix" in name.lower():
                continue
            content = source.read(name)
            if name == "instance.cfg":
                lines = content.decode("utf-8").splitlines()
                content = ("\n".join(
                    f"name={fabric['name']} {fabric['version']} ({version})" if line.startswith("name=") else line
                    for line in lines
                ) + "\n").encode("utf-8")
            elif name in {"mmc-pack.json", "patches/net.minecraft.json", "patches/net.fabricmc.intermediary.json"}:
                data = json.loads(content.decode("utf-8").replace(old_version, version))
                if name == "patches/net.minecraft.json":
                    data["mainJar"]["downloads"]["artifact"] = metadata["downloads"]["client"]
                    data["releaseTime"] = metadata["releaseTime"]
                    if asset_index is not None:
                        data["assetIndex"] = asset_index
                    configure_session_arguments(data)
                content = json.dumps(data, indent=2).encode("utf-8")
            result.writestr(name, content)
        result.write(client, f".minecraft/mods/{client.name}")
        bundle_legacyfix(result)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("template", "metadata", "client", "output"):
        parser.add_argument(name, type=Path)
    parser.add_argument("--asset-index", type=Path)
    args = parser.parse_args()
    asset_index = json.loads(args.asset_index.read_text(encoding="utf-8")) if args.asset_index else None
    pack(args.template, json.loads(args.metadata.read_text(encoding="utf-8")), args.client, args.output, asset_index)
