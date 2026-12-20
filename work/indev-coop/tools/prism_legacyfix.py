"""Embed the pinned LegacyFix binary with its corresponding source distribution."""
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile

VERSION = "26.11.2"
DIGEST = "99a043abbb0c8d121ba467af059e6ceca3c5cc630633245a9a283782e14f8b7f"
WORK = Path(__file__).resolve().parents[2]
ROOT = WORK / "legacyfix-prism"


def bundle_legacyfix(target: ZipFile) -> None:
    binary = ROOT / f"legacyfix-{VERSION}.jar"
    sources = ROOT / f"legacyfix-{VERSION}-source.zip"
    if sha256(binary.read_bytes()).hexdigest() != DIGEST:
        raise ValueError(f"LegacyFix {VERSION} binary digest mismatch")
    with ZipFile(sources) as archive:
        license_name = next(entry for entry in archive.namelist()
                            if Path(entry).name.lower() in {"license", "license.txt"})
        target.writestr(".minecraft/licenses/LegacyFix-LICENSE.txt", archive.read(license_name))
    target.write(sources, f".minecraft/licenses/{sources.name}")
    target.write(binary, f".minecraft/mods/{binary.name}")


def configure_session_arguments(profile: dict) -> None:
    """Keep the archived launch arguments and provide Fabric with Prism's account fields."""
    args = profile.get("minecraftArguments", "")
    args += "".join(
        f" {option} {placeholder}"
        for option, placeholder in (
            ("--username", "${auth_player_name}"),
            ("--accessToken", "${auth_access_token}"),
            ("--uuid", "${auth_uuid}"),
        )
        if option not in args.split()
    )
    profile["minecraftArguments"] = args.strip()
    if "+traits" in profile:
        profile["+traits"] = [trait for trait in profile["+traits"] if trait != "FirstThreadOnMacOS"]
    if "+jvmArgs" in profile:
        profile["+jvmArgs"] = [flag for flag in profile["+jvmArgs"] if flag != "-XstartOnFirstThread"]
