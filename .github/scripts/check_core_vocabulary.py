#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
# SPDX-License-Identifier: Apache-2.0
"""Check that the code of the core holds no word of a business domain.

    check_core_vocabulary.py

The core serves any business that a model file declares, so its code never names one. The words below belong to the
student one-stop service, the first sample model; the sample models themselves (backend/dx-engine/.../templates) are
the place for them. Only words that mean one domain are listed: `booking` and `leave` also name generic things, such as
the reservation process family, and are not checked.

Checked: the main code of the backend modules, the web app, the portal and the SSO folder. Not checked: tests, built
output and the files in ALLOWED, each with its reason.

Exit code 0 when no file holds such a word, 1 otherwise.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

WORDS = ("sinh viên", "student", "onestop", "đào tạo", "học phần", "giảng viên", "lecturer", "phúc khảo", "hoãn thi")

ROOTS = ("backend/*/src/main", "frontend/src", "portal", "sso")
SOURCE_SUFFIXES = {".java", ".kt", ".ts", ".tsx", ".js", ".jsx", ".sql", ".xml", ".yaml", ".yml", ".json", ".properties", ".html", ".css"}
SKIPPED_DIRS = {"node_modules", "target", "dist", "build", "test", "tests", "__tests__"}

# path of a file -> why it may name the domain
ALLOWED = {
    "backend/dx-engine/src/main/resources/templates": "the sample models and their catalog are the place for domain words",
    "frontend/src/shell/en/console.ts": "the English names and descriptions of the sample models that the catalog lists",
}

PATTERN = re.compile("|".join(re.escape(word) for word in WORDS), re.IGNORECASE)


def allowed(relative: str) -> bool:
    return any(relative == path or relative.startswith(path + "/") for path in ALLOWED)


def files_under(root: Path):
    for pattern in ROOTS:
        for base in sorted(root.glob(pattern)):
            for path in sorted(base.rglob("*")):
                relative_parts = path.relative_to(base).parts
                if path.is_file() and path.suffix in SOURCE_SUFFIXES and not SKIPPED_DIRS.intersection(relative_parts):
                    yield path


def scan(root: Path) -> list[str]:
    """One line for each place of the code that holds a word of a domain, outside the allowed files."""
    found = []
    for path in files_under(root):
        relative = path.relative_to(root).as_posix()
        if allowed(relative):
            continue
        for number, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            match = PATTERN.search(line)
            if match:
                found.append(f"{relative}:{number}: the word {match.group(0)!r} names a business domain")
    return found


def main() -> int:
    problems = [f"{pattern}: no such folder, so nothing of it is checked" for pattern in ROOTS if not any(ROOT.glob(pattern))]
    problems += scan(ROOT)
    for problem in problems:
        print(f"::error::{problem}")
    if problems:
        print(f"check_core_vocabulary: {len(problems)} place(s) of the core name a business domain; "
              "use a neutral example, or put the text in a sample model", file=sys.stderr)
        return 1
    print("check_core_vocabulary: the core code holds no word of a business domain")
    return 0


if __name__ == "__main__":
    sys.exit(main())
