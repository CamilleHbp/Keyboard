"""Mirror the app Gradle version rule for release and changelog checks."""
import re


def version_code(name):
    if not re.fullmatch(r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]{0,2})){2}", name):
        raise ValueError(f"Invalid public version: {name}")
    major, minor, patch = map(int, name.split("."))
    code = major * 1_000_000 + minor * 1_000 + patch
    if not 0 < code <= 2_100_000_000:
        raise ValueError(f"Version outside Android range: {name}")
    return code


def next_version(name):
    version_code(name)
    major, minor, patch = map(int, name.split("."))
    carry, patch = divmod(patch + 1, 1000)
    carry, minor = divmod(minor + carry, 1000)
    result = f"{major + carry}.{minor}.{patch}"
    return result, version_code(result)


def read_version(path):
    name, = re.findall(r'(?m)^\s*versionName = "([^"]+)"$', path.read_text())
    return name, version_code(name)
