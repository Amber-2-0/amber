# Written by Alaabrine, with assistance from Grok Build.

"""Download the Android jars Robolectric unit tests need into the local Maven repo.

Robolectric fetches a missing jar from Maven Central while a test class starts, and
one failed fetch fails that whole class. CI caches ~/.m2, but an existing cache entry
is never updated, so an SDK requested only from @Config(sdk = [...]) is downloaded on
every run. This script fills any jar the cache did not restore, and retries the
download.
"""

import argparse
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

MAVEN_REPO = "https://repo1.maven.org/maven2"
MIN_JAR_BYTES = 50_000_000


def robolectric_version(versions_toml: Path) -> str:
    match = re.search(r'(?m)^robolectric = "([^"]+)"\s*$', versions_toml.read_text())
    if not match:
        raise SystemExit(f"No robolectric version in {versions_toml}")
    return match.group(1)


def javap(jar: Path, class_name: str) -> str:
    result = subprocess.run(
        ["javap", "-c", "-p", "-classpath", str(jar), class_name],
        check=False,
        capture_output=True,
        text=True,
    )
    if result.returncode != 0:
        raise SystemExit(result.stderr.strip() or f"javap failed for {class_name}")
    return result.stdout


def method_body(javap_text: str, method_name: str) -> str:
    lines = javap_text.splitlines()
    declaration = re.compile(
        rf"  (?:protected|public|private).*\b{re.escape(method_name)}\("
    )
    start = next((index for index, line in enumerate(lines) if declaration.match(line)), None)
    if start is None:
        raise SystemExit(f"javap output has no {method_name} method")
    code = next(
        (index for index in range(start, len(lines)) if lines[index].strip() == "Code:"),
        None,
    )
    if code is None:
        raise SystemExit(f"javap output has no bytecode for {method_name}")
    next_method = re.compile(r"  (?:protected|public|private|static)\b")
    body = []
    for line in lines[code + 1 :]:
        if next_method.match(line):
            break
        body.append(line)
    return "\n".join(body)


def sdk_builds(provider_javap: str) -> dict[int, tuple[str, str]]:
    """API level -> (Android version, Robolectric build id) from DefaultSdkProvider."""
    events: list[tuple[str, object]] = []
    for line in method_body(provider_javap, "populateSdks").splitlines():
        bipush = re.search(r"\bbipush\s+(\d+)", line)
        if bipush:
            events.append(("b", int(bipush.group(1))))
            continue
        string = re.search(r"// String (.+)$", line)
        if string:
            events.append(("s", string.group(1).strip()))

    builds: dict[int, tuple[str, str]] = {}
    index = 0
    while index + 4 < len(events):
        first, second, version, build, _code_name = events[index : index + 5]
        if (
            first[0] == "b"
            and second == first
            and version[0] == "s"
            and build[0] == "s"
        ):
            builds[int(first[1])] = (str(version[1]), str(build[1]))
            index += 5
        else:
            index += 1
    if not builds:
        raise SystemExit("Could not read Robolectric SDK builds from javap output")
    return builds


def preinstrumented_suffix(sdk_javap: str) -> str:
    suffixes = re.findall(r"// String (i\d+)\s*$", sdk_javap, re.M)
    if len(set(suffixes)) != 1:
        raise SystemExit(f"Expected one preinstrumented suffix, found {suffixes}")
    return suffixes[0]


def artifact_version(android_version: str, build: str, suffix: str) -> str:
    return f"{android_version}-robolectric-{build}-{suffix}"


def jar_path(repo: Path, version: str) -> Path:
    filename = f"android-all-instrumented-{version}.jar"
    return repo / "org/robolectric/android-all-instrumented" / version / filename


def jar_is_complete(path: Path) -> bool:
    if not path.is_file() or path.stat().st_size < MIN_JAR_BYTES:
        return False
    try:
        with zipfile.ZipFile(path) as archive:
            return len(archive.namelist()) > 0
    except zipfile.BadZipFile:
        return False


def download(url: str, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=destination.parent, delete=False) as temporary:
        temporary_path = Path(temporary.name)
    try:
        subprocess.run(
            [
                "curl",
                "--fail",
                "--location",
                "--retry",
                "5",
                "--retry-all-errors",
                "--retry-delay",
                "2",
                "--output",
                str(temporary_path),
                url,
            ],
            check=True,
        )
        if not jar_is_complete(temporary_path):
            temporary_path.unlink(missing_ok=True)
            raise SystemExit(f"Downloaded jar is incomplete: {url}")
        temporary_path.replace(destination)
    except Exception:
        temporary_path.unlink(missing_ok=True)
        raise


def prefetch(sdks: list[int], robolectric_jar: Path, repo: Path, dry_run: bool) -> None:
    provider = javap(robolectric_jar, "org.robolectric.plugins.DefaultSdkProvider")
    sdk_class = javap(robolectric_jar, "org.robolectric.plugins.DefaultSdkProvider$DefaultSdk")
    builds = sdk_builds(provider)
    suffix = preinstrumented_suffix(sdk_class)
    for sdk in sdks:
        if sdk not in builds:
            raise SystemExit(f"Robolectric {robolectric_jar} has no SDK {sdk}")
        version = artifact_version(*builds[sdk], suffix)
        destination = jar_path(repo, version)
        url = f"{MAVEN_REPO}/{destination.relative_to(repo).as_posix()}"
        if jar_is_complete(destination):
            print(f"SDK {sdk} already cached: {destination}")
            continue
        print(f"SDK {sdk}: {url}")
        if not dry_run:
            download(url, destination)
            print(f"Saved {destination}")


def download_robolectric_jar(version: str, destination: Path) -> None:
    url = f"{MAVEN_REPO}/org/robolectric/robolectric/{version}/robolectric-{version}.jar"
    destination.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        [
            "curl",
            "--fail",
            "--location",
            "--retry",
            "5",
            "--retry-all-errors",
            "--retry-delay",
            "2",
            "--output",
            str(destination),
            url,
        ],
        check=True,
    )


def parse_sdks(text: str) -> list[int]:
    sdks = [int(part) for part in re.split(r"[-,\s]+", text) if part.strip()]
    if not sdks:
        raise SystemExit("Pass at least one SDK, for example 32-34")
    return sdks


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sdks", help="API levels separated by commas or dashes, for example 32-34")
    parser.add_argument("--repo-root", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--m2", type=Path, default=Path.home() / ".m2/repository")
    parser.add_argument("--robolectric-jar", type=Path)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    version = robolectric_version(args.repo_root / "gradle/libs.versions.toml")
    if args.robolectric_jar:
        robolectric_jar = args.robolectric_jar
    else:
        robolectric_jar = Path(tempfile.gettempdir()) / f"robolectric-{version}.jar"
        download_robolectric_jar(version, robolectric_jar)
    prefetch(parse_sdks(args.sdks), robolectric_jar, args.m2, args.dry_run)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        command = error.cmd[0] if error.cmd else "command"
        sys.exit(f"{command} failed with exit code {error.returncode}")
