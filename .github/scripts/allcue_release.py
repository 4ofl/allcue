"""Choose the next AllCue release version from published stable tags."""

import os
import re
import subprocess
import sys
from pathlib import Path

TAG = re.compile(r"v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)")


def next_version(tags, bump):
    if bump not in {"patch", "minor"}:
        raise ValueError("Select patch or minor.")
    versions = [tuple(map(int, match.groups())) for tag in tags if (match := TAG.fullmatch(tag))]
    if not versions:
        return None, (0, 1, 0)
    previous = max(versions)
    major, minor, patch = previous
    return previous, (major, minor, patch + 1) if bump == "patch" else (major, minor + 1, 0)


def build_number(version):
    major, minor, patch = version
    if minor >= 1_000 or patch >= 1_000:
        raise ValueError("Minor and patch versions must be below 1000.")
    # Restarted 0.1.0 must update installs from the old 0.1.1 (code 1101).
    code = major * 1_000_000 + minor * 1_000 + patch + 102
    if not 0 < code <= 2_100_000_000:
        raise ValueError("The Android build number is outside its supported range.")
    return code


def version_text(version):
    return ".".join(map(str, version))


def git(*args):
    return subprocess.check_output(["git", *args], text=True, encoding="utf-8").strip()


def main():
    tags_path, bump, notes_path = sys.argv[1:]
    previous, version = next_version(Path(tags_path).read_text().splitlines(), bump)
    version_name = version_text(version)
    tag = f"v{version_name}"
    if tag in git("tag", "--list", tag).splitlines():
        raise SystemExit(f"{tag} already exists. Resolve the existing tag or draft before releasing.")

    if previous is None:
        notes = "First AllCue Android release."
    else:
        old_tag = f"v{version_text(previous)}"
        git("merge-base", "--is-ancestor", old_tag, "HEAD")
        notes = git("log", "--first-parent", "--format=- %s", f"{old_tag}..HEAD")
        notes = notes or "No commit subjects since the previous release."

    Path(notes_path).write_text(notes + "\n", encoding="utf-8")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"version={version_name}\ntag={tag}\ncode={build_number(version)}", file=output)


if __name__ == "__main__":
    main()
