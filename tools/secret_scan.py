#!/usr/bin/env python3
"""비밀값 스캔(묶음 AD, 2026-12-04) — 키 · 토큰 · 비밀번호 패턴을 현재 트리와 최근 commit 의 추가 줄에서 찾는다.

gitleaks 가 없는 환경(로컬 · CI)에서 외부 다운로드 없이 돈다(Python 3 표준 라이브러리 + git 만).

사용:
  python3 tools/secret_scan.py                 # 현재 트리(git ls-files) + 최근 200 commit 추가 줄
  python3 tools/secret_scan.py --history 0     # 현재 트리만
  python3 tools/secret_scan.py --json out.json # 결과를 JSON 으로도 저장
  python3 tools/secret_scan.py --self-test     # 규칙 자체 시험(합성 견본은 잡고 자리표시 · 경로는 안 잡는지)

끝 코드: 0 = 허용 목록 밖 발견 0건, 1 = 발견 있음(줄 · 규칙 · 지문 출력, 값은 앞 4글자만 보인다).
허용 목록: tools/secret_scan_allowlist.txt — 한 줄에 `지문<TAB>이유`. 지문 = sha256(규칙 id + ":" + 값) 앞 16자.
  공개 고정 시험 키(합성 값)처럼 사람이 확인한 것만 넣는다. 같은 값이 다른 파일에 새로 나와도 같은 지문이라 허용된다.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from dataclasses import dataclass, asdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ALLOWLIST = os.path.join(ROOT, "tools", "secret_scan_allowlist.txt")

# (규칙 id, 정규식, 값 그룹 번호) — 값 그룹이 지문 · 자리표시 판정 대상
RULES: list[tuple[str, re.Pattern[str], int]] = [
    ("aws-access-key-id", re.compile(r"\b((?:AKIA|ASIA|AGPA|AIDA|AROA|ANPA|ANVA)[0-9A-Z]{16})\b"), 1),
    ("aws-secret-access-key", re.compile(
        r"(?i)aws_?secret_?access_?key[\"']?\s*[:=]\s*[\"']?([A-Za-z0-9/+=]{40})(?![A-Za-z0-9/+=])"), 1),
    ("github-token", re.compile(r"\b((?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{36,})\b"), 1),
    ("github-fine-grained-pat", re.compile(r"\b(github_pat_[A-Za-z0-9_]{60,})\b"), 1),
    ("slack-token", re.compile(r"\b(xox[abprs]-[A-Za-z0-9-]{10,})\b"), 1),
    ("slack-webhook", re.compile(r"(https://hooks\.slack\.com/services/[A-Za-z0-9/]{20,})"), 1),
    ("google-api-key", re.compile(r"\b(AIza[0-9A-Za-z_\-]{35})\b"), 1),
    ("anthropic-api-key", re.compile(r"\b(sk-ant-[A-Za-z0-9_\-]{20,})\b"), 1),
    ("openai-api-key", re.compile(r"\b(sk-(?:proj-)?[A-Za-z0-9]{32,})\b"), 1),
    ("stripe-live-key", re.compile(r"\b((?:sk|rk)_live_[A-Za-z0-9]{20,})\b"), 1),
    ("private-key-block", re.compile(r"(-----BEGIN (?:RSA |EC |DSA |OPENSSH |PGP |ENCRYPTED )?PRIVATE KEY(?: BLOCK)?-----)"), 1),
    ("jwt", re.compile(r"\b(eyJ[A-Za-z0-9_\-]{10,}\.eyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{16,})\b"), 1),
    ("url-credentials", re.compile(r"\b[a-z][a-z0-9+.\-]*://[^\s/:@\"'<>]+:([^\s/@\"'<>$]{6,})@[^\s\"'<>]+"), 1),
    # 설정 파일 대입: password / secret / token / api key = 값 (자리표시 · 환경변수 참조는 아래에서 거른다)
    ("generic-assignment", re.compile(
        r"(?i)\b[\w.\-]*(?:password|passwd|pwd|secret|token|api[_\-.]?key|access[_\-.]?key|client[_\-.]?secret|"
        r"private[_\-.]?key|credential)s?[\w.\-]*\b[\"']?\s*(?::|=|:=)\s*[\"']?([^\s\"'#,;]{8,})"), 1),
]

# generic-assignment 는 설정 · 스크립트 파일에서만 본다(소스 코드의 변수 이름 · 시험 문자열 오탐이 너무 많다)
CONFIG_EXT = (".yml", ".yaml", ".properties", ".env", ".toml", ".ini", ".cfg", ".conf", ".sh", ".ps1", ".json",
              ".xml", ".gradle", ".kts", ".tf", ".service", ".example")
CONFIG_NAMES = ("Dockerfile", "Caddyfile", "docker-compose.yml", ".npmrc", ".netrc")

SKIP_PATH = re.compile(r"(^|/)(node_modules|build|\.gradle|\.dart_tool|\.idea|dist)/|"
                       r"\.(png|jpe?g|gif|webp|ico|pdf|hwpx|zip|jar|woff2?|ttf|otf|lock|svg|bin|dat)$|"
                       r"(^|/)package-lock\.json$|(^|/)pubspec\.lock$")

# 값이 이렇게 생기면 자리표시 · 참조로 본다(비밀값 아님)
PLACEHOLDER = re.compile(
    r"(?i)^(\$\{|\$\(|\$[A-Z_]|%\(|\{\{|<|\[|@|\*{3,}|x{6,}|changeme|change[_-]?me|example|placeholder|"
    r"your[_-]|dummy|redacted|replace|todo|null|none|true|false|undefined|password|secret|token|"
    r"env\.|process\.env|System\.getenv|os\.environ|secrets\.|vars\.|github\.|inputs\.|steps\.)")


@dataclass
class Hit:
    rule: str
    where: str        # 파일:줄 또는 commit:파일
    preview: str      # 값 앞 4글자 + 길이
    fingerprint: str
    allowed: str      # 허용 이유(허용 목록에 있으면)


def fingerprint(rule: str, value: str) -> str:
    return hashlib.sha256(f"{rule}:{value}".encode("utf-8")).hexdigest()[:16]


def load_allowlist() -> dict[str, str]:
    out: dict[str, str] = {}
    if not os.path.exists(ALLOWLIST):
        return out
    with open(ALLOWLIST, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            fp, _, reason = line.partition("\t")
            out[fp.strip()] = reason.strip() or "(이유 없음)"
    return out


def is_config(path: str) -> bool:
    base = os.path.basename(path)
    return base.endswith(CONFIG_EXT) or base in CONFIG_NAMES or base.startswith(".env")


def scan_line(path: str, line: str, where: str, allow: dict[str, str], hits: list[Hit]) -> None:
    if len(line) > 4000:
        return  # 한 줄짜리 묶음 · 데이터
    for rule, rx, grp in RULES:
        if rule == "generic-assignment" and not is_config(path):
            continue
        for m in rx.finditer(line):
            value = m.group(grp)
            if rule in ("generic-assignment", "url-credentials") and PLACEHOLDER.search(value):
                continue
            if rule == "generic-assignment" and (
                    (re.fullmatch(r"[A-Za-z_][\w.\-]*", value) and not re.search(r"\d", value))   # 다른 키 이름 · 식별자
                    or "${" in value or value[0] in "?-:"          # 셸 기본값 · 필수 표시(${X:-…} · ${X:?…})
                    or re.match(r"[A-Za-z]+\(", value)             # 정책 식(length(12) …)
                    or re.fullmatch(r"[\w./\-]+\.(?:py|sh|md|kt|kts|ts|js|json|ya?ml|txt|sql|gradle|html)", value)):  # 파일 경로
                continue
            fp = fingerprint(rule, value)
            hits.append(Hit(rule, where, f"{value[:4]}…({len(value)})", fp, allow.get(fp, "")))


def git(*args: str) -> str:
    return subprocess.run(["git", "-C", ROOT, *args], check=True, capture_output=True, text=True,
                          encoding="utf-8", errors="replace").stdout


def scan_tree(allow: dict[str, str], hits: list[Hit]) -> int:
    files = [p for p in git("ls-files", "-z").split("\0") if p and not SKIP_PATH.search(p)]
    for p in files:
        full = os.path.join(ROOT, p)
        try:
            with open(full, encoding="utf-8") as f:
                for i, line in enumerate(f, 1):
                    scan_line(p, line, f"{p}:{i}", allow, hits)
        except (UnicodeDecodeError, IsADirectoryError, FileNotFoundError):
            continue
    return len(files)


def scan_history(n: int, allow: dict[str, str], hits: list[Hit]) -> int:
    """최근 n commit 의 추가 줄(+)만 본다 — 지금 트리에서 지워졌어도 이력에 남은 값을 찾는다"""
    out = git("log", f"-n{n}", "-p", "--no-color", "--no-ext-diff", "--unified=0", "--format=__COMMIT__%h")
    commit, path, count = "", "", 0
    for line in out.splitlines():
        if line.startswith("__COMMIT__"):
            commit = line[len("__COMMIT__"):]
            count += 1
        elif line.startswith("+++ "):
            path = line[6:] if line.startswith("+++ b/") else ""
        elif line.startswith("+") and not line.startswith("+++") and path and not SKIP_PATH.search(path):
            scan_line(path, line[1:], f"{commit}:{path}", allow, hits)
    return count


def self_test() -> int:
    """규칙이 살아 있는지 — 합성 견본(실행 중에 이어 붙여 만든다. 이 파일 자체가 걸리지 않게)이 잡히고 자리표시는 안 잡힌다"""
    fake = "Q" * 16
    must = {
        "aws-access-key-id": ("a.kt", 'val k = "AKIA' + fake + '"'),
        "github-token": ("a.kt", "ghp" + "_" + "a1" * 18),
        "private-key-block": ("k.txt", "-----BEGIN " + "RSA PRIVATE KEY-----"),
        "jwt": ("a.ts", "eyJ" + "hbGciOiJIUzI1NiJ9" + ".eyJ" + "zdWIiOiIxMjM0NTY3ODkwIn0" + "." + "s" * 20),
        "generic-assignment": ("app.yml", "  password: " + "Zx9" + "kq2Lm7Rt"),
        "url-credentials": ("app.yml", "url: postgres://app:" + "Zx9kq2Lm" + "@db:5432/erp"),
    }
    never = [("app.yml", "  password: ${PG_APP_PASSWORD}"), ("app.yml", "  password: changeme"),
             ("run.sh", 'DB_PASS="${ATOM_PG_PASSWORD:-}"'), ("a.kt", 'val password = "Zx9kq2Lm7Rt"'),
             ("ci.yml", "#  5) secret-scan : tools/secret_scan.py — 설명")]
    bad = 0
    for rule, (path, line) in must.items():
        hits: list[Hit] = []
        scan_line(path, line, path, {}, hits)
        if rule not in {h.rule for h in hits}:
            print(f"self-test 실패: {rule} 를 못 잡음 — {path}")
            bad += 1
    for path, line in never:
        hits = []
        scan_line(path, line, path, {}, hits)
        if hits:
            print(f"self-test 실패: 오탐 {[h.rule for h in hits]} — {path}: {line}")
            bad += 1
    print(f"secret_scan self-test: 규칙 {len(must)}개 · 오탐 견본 {len(never)}개 · 실패 {bad}")
    return 1 if bad else 0


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--history", type=int, default=200, help="최근 commit 수(0 = 이력 안 봄)")
    ap.add_argument("--json", help="결과 JSON 경로")
    ap.add_argument("--self-test", action="store_true", help="규칙 자체 시험만")
    a = ap.parse_args()
    if a.self_test:
        return self_test()
    allow = load_allowlist()
    hits: list[Hit] = []
    nfiles = scan_tree(allow, hits)
    ncommits = scan_history(a.history, allow, hits) if a.history > 0 else 0
    # 같은 지문 · 같은 위치는 한 번만
    seen: set[tuple[str, str]] = set()
    uniq = []
    for h in hits:
        if (h.fingerprint, h.where) not in seen:
            seen.add((h.fingerprint, h.where))
            uniq.append(h)
    bad = [h for h in uniq if not h.allowed]
    print(f"secret_scan: 파일 {nfiles}개 · commit {ncommits}개 · 발견 {len(uniq)}건(허용 {len(uniq) - len(bad)} · 위반 {len(bad)})")
    for h in uniq:
        tag = "허용" if h.allowed else "위반"
        print(f"  [{tag}] {h.rule:24s} {h.fingerprint} {h.preview:12s} {h.where}" + (f"  — {h.allowed}" if h.allowed else ""))
    used = {h.fingerprint for h in uniq}
    for fp in sorted(set(allow) - used):
        print(f"  [허용 목록에만 있음 — 지워도 됨] {fp} {allow[fp]}")
    if a.json:
        with open(a.json, "w", encoding="utf-8") as f:
            json.dump({"files": nfiles, "commits": ncommits, "hits": [asdict(h) for h in uniq]}, f, ensure_ascii=False,
                      indent=1)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
