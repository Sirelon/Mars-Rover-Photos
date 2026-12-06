#!/usr/bin/env python3
"""List doc references that no longer resolve.

Run from the repository root:  python3 scripts/check-docs.py

It reads every tracked Markdown file (AGENTS.md, READMEs, docs/, skills) and reports:

  link    a relative Markdown link whose target does not exist
  path    a backticked repo path (`ui/AppCard.kt`, `docs/RELEASE.md`) that names no file or folder
  name    a backticked `UpperCamelCase` name, `lowerCamel()` call or `Type.lowerCamel` member that
          occurs nowhere in the code
  orphan  a Markdown file that no other Markdown file mentions

It cannot tell whether a sentence is true: a doc can pass and still describe a flow the code no
longer has. Exit code 1 when it reports something.

When a report is wrong, add the token to one of the lists below with the reason, so that a clean
repository gives a clean run.
"""
import os
import re
import subprocess
import sys

# Docs that quote old paths and names on purpose.
SKIP_DOCS = ("docs/release-notes/",)

# Generated files: they keep the names of deleted classes, so they prove nothing.
SKIP_CODE = ("androidApp/src/release/generated/",)

# Paths that exist only outside git or only in an example.
KNOWN_PATHS = {
    # gitignored credentials, named without their folder
    "GoogleService-Info.plist", "upload.jks", "anyNew2.jks",
    # build outputs and fastlane defaults, named without their folder
    "XCFrameworks/debug", "XCFrameworks/release", "fastlane/metadata", "fastlane/metadata/android",
    "default.txt", "release_notes.txt", "promotional_text.txt", "metadata.json",
    # layout of the app before the Kotlin Multiplatform migration (release-notes skill)
    "app/build.gradle", "feature/popular", "PopularPhotosActivity.kt",
    # not a path
    "roles/datastore.user", "roles/firebasecloudmessaging.admin", "path/File.kt", "shared/commonMain",
    "Release.Change.title/summary/detail",
}

# Names the docs use that the code does not contain.
KNOWN_NAMES = {
    # removed things an Insights note names as the wrong answer
    "MissionInfoTheme", "StoryBackground",
    # generic examples in the architecture rules
    "ReleaseChange", "UiState", "XUiState",
    # Compose, Kotlin/Native and store vocabulary
    "DatePickerDialog", "DevirtualizationAnalysis", "OutOfMemoryError", "SharedTransitionScopeImpl",
    "PhotoSeen", "SavePhoto", "SharePhoto", "FavoritePhoto", "UnFavoritePhoto",
}

PATH_EXT = re.compile(
    r"\.(kt|kts|md|mjs|js|json|xml|txt|swift|yml|yaml|rb|sh|py|toml|plist|properties|pbxproj|html)$"
)
PLACEHOLDER = re.compile(r"[<>*{}$…\s=()|,]|\.\.\.")
DOMAIN = re.compile(r"^[a-z0-9.-]+\.(gov|com|app|org|dev|io|net)(/|$)")
UPPER_CAMEL = re.compile(r"\b[A-Z][a-z0-9]+(?:[A-Z][a-z0-9]*)+\b")
CAMEL_CALL = re.compile(r"\b([a-z]+(?:[A-Z][a-z0-9]+)+)\(")
CAMEL_MEMBER = re.compile(r"\b[A-Z]\w*\.([a-z]+(?:[A-Z][a-z0-9]+)+)\b")


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True).stdout


def is_ignored(path):
    if path.startswith(".."):
        return False
    return subprocess.run(["git", "check-ignore", "-q", path], capture_output=True).returncode == 0


def main():
    tracked = [p for p in git("ls-files").splitlines() if p]
    tracked_set = set(tracked)
    folders = {os.path.dirname(p) for p in tracked}
    folders |= {f[: i] for f in folders for i, c in enumerate(f) if c == "/"}
    docs = [p for p in tracked if p.endswith(".md") and not p.startswith(SKIP_DOCS)]

    # Every word of the code, plus file names: `RoverConstants` is a file, not a class.
    code = [p for p in tracked if not p.endswith(".md") and not p.startswith(SKIP_CODE)]
    words = {os.path.basename(p).split(".")[0] for p in tracked}
    for chunk in range(0, len(code), 400):
        out = git("grep", "-I", "-h", "-o", "-w", "-E", r"[A-Za-z_][A-Za-z0-9_]{2,}", "--",
                  *code[chunk:chunk + 400])
        words.update(out.split())

    def path_resolves(token, doc):
        token = re.sub(r":\d+$", "", token).removeprefix("./").strip("/")
        if token in KNOWN_PATHS or token.startswith(("~", "http")) or DOMAIN.match(token):
            return True
        local = os.path.normpath(os.path.join(os.path.dirname(doc), token))
        for candidate in (token, local):
            if candidate in tracked_set or candidate in folders or os.path.exists(candidate):
                return True
            if is_ignored(candidate):
                return True
        # Docs shorten paths (`ui/AppCard.kt`, `data/paging/`, `platform/AppUpdate`): accept any
        # tracked path that ends so, with or without its extension.
        tail = "/" + token
        return (any(p.endswith(tail) or (tail + ".") in p for p in tracked)
                or any(f.endswith(tail) for f in folders))

    findings = []
    for doc in docs:
        for number, line in enumerate(open(doc, encoding="utf-8"), 1):
            for target in re.findall(r"\]\(<?([^)>#\s]+)", line):
                if re.match(r"[a-z]+:", target):
                    continue
                if not os.path.exists(os.path.normpath(os.path.join(os.path.dirname(doc), target))):
                    findings.append((doc, number, "link", target))
            for token in re.findall(r"`([^`]+)`", line):
                token = token.strip()
                bare = token.rstrip(".")
                if "gradlew" in token or token.startswith((":", "-", "--")):
                    continue
                looks_like_path = not PLACEHOLDER.search(bare) and "://" not in bare and (
                    (PATH_EXT.search(bare) and not bare.startswith(".")) or
                    ("/" in bare and re.match(r"^[\w.~-]+(/[\w.@~-]+)+/?$", bare))
                )
                if looks_like_path:
                    if not path_resolves(bare, doc):
                        findings.append((doc, number, "path", token))
                    continue
                names = (set(UPPER_CAMEL.findall(token)) | set(CAMEL_CALL.findall(token))
                         | set(CAMEL_MEMBER.findall(token)))
                for name in sorted(names - KNOWN_NAMES):
                    if name not in words:
                        findings.append((doc, number, "name", name))

    # Reachability: a doc nobody points at is a doc nobody reads.
    entry_points = {"AGENTS.md", "CLAUDE.md", "README.md", ".claude/decider/rules.md"}
    texts = {doc: open(doc, encoding="utf-8").read() for doc in docs}
    for doc in docs:
        if doc in entry_points or doc.endswith("/SKILL.md"):
            continue
        name = os.path.basename(doc)
        mentioned = any(
            (doc in text or (name in text and os.path.dirname(doc).startswith(os.path.dirname(other))))
            for other, text in texts.items() if other != doc
        )
        if not mentioned:
            findings.append((doc, 1, "orphan", "no other Markdown file mentions it"))

    for doc, number, kind, token in findings:
        print(f"{doc}:{number}: {kind}: {token}")
    if findings:
        print(f"\n{len(findings)} reference(s) to check. A wrong report goes into KNOWN_PATHS or "
              "KNOWN_NAMES in scripts/check-docs.py, with the reason.")
        return 1
    print(f"check-docs: {len(docs)} Markdown files, every link, path and name resolves.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
