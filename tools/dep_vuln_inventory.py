#!/usr/bin/env python3
"""의존성 알려진 취약점 목록(묶음 AD, 2026-12-04) — OSV(https://osv.dev) 공개 API 에 패키지 · 판을 물어 표로 낸다.

새 도구를 내려받지 않는다(Python 3 표준 라이브러리 + HTTPS 질의). 보내는 것은 패키지 이름 · 판뿐이다.
입력:
  --gradle FILE   `gradle :apps:erp-server:dependencies --configuration runtimeClasspath` 출력(여러 번 줄 수 있음)
  --pub FILE      apps/erp_flutter/pubspec.lock
  --npm FILE      apps/erp-web/package-lock.json (dev 의존 제외 — npm audit --omit=dev 와 같은 범위)
출력: 표준 출력에 Markdown 표(생태계 · 패키지 · 쓰는 판 · 취약점 id · 심각도 · 고친 판 · 요약). --json 으로 원자료 저장.

사용 예:
  ./gradlew :apps:erp-server:dependencies --configuration runtimeClasspath > /tmp/rt.txt
  python3 tools/dep_vuln_inventory.py --gradle /tmp/rt.txt --pub apps/erp_flutter/pubspec.lock \\
      --npm apps/erp-web/package-lock.json
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import urllib.request

OSV = "https://api.osv.dev/v1"
COORD = re.compile(r"[+\\]--- ([\w.\-]+):([\w.\-]+):([\w.\-]+)(?: -> ([\w.\-]+))?")


def gradle_packages(path: str) -> set[tuple[str, str, str]]:
    out = set()
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = COORD.search(line)
            if m and "(n)" not in line:
                group, artifact, ver, resolved = m.groups()
                out.add(("Maven", f"{group}:{artifact}", resolved or ver))
    return out


def pub_packages(path: str) -> set[tuple[str, str, str]]:
    out = set()
    name = None
    hosted = False
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"^  ([\w]+):\s*$", line)
            if m:
                name, hosted = m.group(1), False
                continue
            if name and re.match(r"^    source: hosted", line):
                hosted = True
            v = re.match(r'^    version: "([^"]+)"', line)
            if name and v and hosted:
                out.add(("Pub", name, v.group(1)))
    return out


def npm_packages(path: str) -> set[tuple[str, str, str]]:
    d = json.load(open(path, encoding="utf-8"))
    out = set()
    for key, p in d.get("packages", {}).items():
        if not key or p.get("dev") or p.get("devOptional") or "version" not in p:
            continue
        out.add(("npm", key.split("node_modules/")[-1], p["version"]))
    return out


def post(url: str, body: dict) -> dict:
    req = urllib.request.Request(url, data=json.dumps(body).encode(), headers={"Content-Type": "application/json",
                                 "User-Agent": "dep-vuln-inventory"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def get(url: str) -> dict:
    req = urllib.request.Request(url, headers={"User-Agent": "dep-vuln-inventory"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def severity(v: dict) -> str:
    s = (v.get("database_specific") or {}).get("severity")
    if s:
        return str(s).upper()
    for a in v.get("affected", []):
        s = (a.get("database_specific") or {}).get("severity") or (a.get("ecosystem_specific") or {}).get("severity")
        if s:
            return str(s).upper()
    return "(점수만)" if v.get("severity") else "?"


def fixed_versions(v: dict, eco: str, name: str) -> list[str]:
    out = []
    for a in v.get("affected", []):
        pk = a.get("package", {})
        if pk.get("ecosystem") != eco or pk.get("name") != name:
            continue
        for r in a.get("ranges", []):
            for e in r.get("events", []):
                if "fixed" in e:
                    out.append(e["fixed"])
    return sorted(set(out))


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--gradle", action="append", default=[])
    ap.add_argument("--pub")
    ap.add_argument("--npm")
    ap.add_argument("--json")
    a = ap.parse_args()
    pkgs: set[tuple[str, str, str]] = set()
    for g in a.gradle:
        pkgs |= gradle_packages(g)
    if a.pub:
        pkgs |= pub_packages(a.pub)
    if a.npm:
        pkgs |= npm_packages(a.npm)
    pkgs_l = sorted(pkgs)
    counts: dict[str, int] = {}
    for eco, _, _ in pkgs_l:
        counts[eco] = counts.get(eco, 0) + 1
    rows = []
    for i in range(0, len(pkgs_l), 500):
        chunk = pkgs_l[i:i + 500]
        res = post(f"{OSV}/querybatch", {"queries": [
            {"package": {"ecosystem": e, "name": n}, "version": v} for e, n, v in chunk]})
        for (eco, name, ver), r in zip(chunk, res.get("results", [])):
            for vref in r.get("vulns", []) or []:
                v = get(f"{OSV}/vulns/{vref['id']}")
                aliases = [x for x in v.get("aliases", []) if x.startswith("CVE-")]
                rows.append({"ecosystem": eco, "package": name, "version": ver, "id": v["id"], "cve": aliases,
                             "severity": severity(v), "fixed": fixed_versions(v, eco, name),
                             "summary": (v.get("summary") or v.get("details", "")[:120]).replace("|", "/")})
    print(f"질의 패키지 수: " + " · ".join(f"{k} {n}" for k, n in sorted(counts.items())) + f" · 취약점 {len(rows)}건")
    print("| 생태계 | 패키지 | 쓰는 판 | 취약점 | 심각도 | 고친 판 | 요약 |")
    print("|---|---|---|---|---|---|---|")
    for r in sorted(rows, key=lambda x: (x["ecosystem"], x["package"], x["id"])):
        ident = r["id"] + (" (" + ", ".join(r["cve"]) + ")" if r["cve"] else "")
        print(f"| {r['ecosystem']} | {r['package']} | {r['version']} | {ident} | {r['severity']} | "
              f"{', '.join(r['fixed']) or '없음'} | {r['summary']} |")
    if a.json:
        json.dump({"counts": counts, "vulns": rows}, open(a.json, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    return 0


if __name__ == "__main__":
    sys.exit(main())
