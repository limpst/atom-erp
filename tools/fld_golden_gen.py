"""FLD 결함 계보 — 회차 사이 1:1 최적 매칭 골든 픽스처 생성기 (05_FLD P4-4 · TC-FLD-010, BR-FLD-005).

Kotlin `DefectLineage.score` · `DefectLineage.matchRounds` 와 **독립적으로** 같은 규칙을 Python 으로 다시 구현해 기대 짝을 만든다.
전부 **합성 사례**다(실제 점검 보고서 · 실제 결함 아님).

  점수   : 총점 = 위치 0.5 + 도면 좌표 0.3 + 크기 0.2 (소수 3자리 HALF_UP)
           위치  = 같은 부재 노드 1.0 · 같은 층 + 같은 부재 유형 0.6 · 같은 층 0.3 · 그 밖 0
           좌표  = 1 - 중심 거리 / 0.25 (0 아래는 0), 좌표가 없으면 0.5
           크기  = 1 - |a-b| / max(a,b) (균열폭, 없으면 길이), 값이 없으면 0.5
  자격   : 다른 회차 · 이전 결함 관측일 < 다음 결함 관측일 · 같은 유형 · 총점 >= 최소 점수(기본 0.550)
  매칭   : 자격 있는 짝의 총점 합이 가장 큰 1:1 짝(Hungarian / Kuhn–Munkres). 자격 없는 짝은 연결 없음.
  출처   : 임계값 0.800 · 0.550 · 진전 기준(폭 +0.05mm · 길이 +10 %) = 05 FSD B7.4 원문(확인 2026-12-03).
           ⚠️ 점수 가중치(3항)는 설계 4항(거리 0.40 · 부재 0.25 · 형상 0.20 · 방향 0.15)과 다르다 — 사람 결정.
           docs/DEFECT_LINEAGE_RULES.md

정답 계산은 두 갈래로 한다. (1) 모든 1:1 짝 조합을 다 세는 완전 탐색(scipy 없이), (2) scipy 가 있으면
`scipy.optimize.linear_sum_assignment(maximize=True)` 로 같은 총점이 나오는지 교차 확인. 최적 짝이 둘 이상인 사례는
구현마다 다른 짝을 고를 수 있으므로 생성을 멈춘다(골든은 최적이 하나뿐인 사례만).

실행:  python3 tools/fld_golden_gen.py           → modules/fld/src/test/resources/golden/lineage/match_golden.json
       python3 tools/fld_golden_gen.py --check   → 파일과 다시 계산한 값이 같은지만 본다(다르면 exit 1)
"""
from __future__ import annotations

import argparse
import json
import math
import sys
from decimal import ROUND_HALF_UP, Decimal
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "modules/fld/src/test/resources/golden/lineage/match_golden.json"

STRONG = Decimal("0.800")
CANDIDATE = Decimal("0.550")
MAX_DISTANCE = 0.25
WIDTH_DELTA = Decimal("0.05")
LENGTH_GROWTH = Decimal("0.10")


def uid(prefix: int, n: int) -> str:
    """합성 UUID — 앞 칸으로 종류(결함 0 · 회차 a · 노드 c)를 나눈다"""
    return "00000000-0000-7000-8000-%s%011x" % ("%x" % prefix, n)


def s3(x: float) -> Decimal:
    # Kotlin BigDecimal.valueOf(double) = Double.toString(최단 표기, JDK 19+) = Python repr
    q = Decimal(repr(x)).quantize(Decimal("0.001"), rounding=ROUND_HALF_UP)
    # 반올림 경계(…5)에 너무 가까운 값은 구현 차이가 날 수 있으니 골든에 쓰지 않는다
    frac = abs(Decimal(repr(x)) * 1000 - (Decimal(repr(x)) * 1000).to_integral_value(rounding="ROUND_FLOOR") - Decimal("0.5"))
    if frac < Decimal("1e-9"):
        raise SystemExit(f"반올림 경계 값 {x!r} — 입력을 바꾸세요")
    return q


def location(p: dict, n: dict) -> float:
    if p["node"] is not None and p["node"] == n["node"]:
        return 1.0
    if p["floor"] is not None and p["floor"] == n["floor"] and p["member"] is not None and p["member"] == n["member"]:
        return 0.6
    if p["floor"] is not None and p["floor"] == n["floor"]:
        return 0.3
    return 0.0


def geometry(p: dict, n: dict) -> float:
    if None in (p["u"], p["v"], n["u"], n["v"]):
        return 0.5
    d = math.hypot(p["u"] - n["u"], p["v"] - n["v"])
    return max(0.0, 1.0 - d / MAX_DISTANCE)


def size(p: dict, n: dict) -> float:
    a = p["w"] if p["w"] is not None else p["l"]
    b = n["w"] if p["w"] is not None else n["l"]
    if a is None or b is None:
        return 0.5
    x, y = float(Decimal(a)), float(Decimal(b))
    m = max(x, y)
    return 1.0 if m <= 0.0 else 1.0 - min(1.0, abs(x - y) / m)


def succession(p: dict, n: dict) -> str:
    if p["w"] is not None and n["w"] is not None and Decimal(n["w"]) - Decimal(p["w"]) >= WIDTH_DELTA:
        return "PROGRESSED"
    if p["l"] is not None and n["l"] is not None and Decimal(p["l"]) > 0:
        g = ((Decimal(n["l"]) - Decimal(p["l"])) / Decimal(p["l"])).quantize(Decimal("0.000001"), rounding=ROUND_HALF_UP)
        if g >= LENGTH_GROWTH:
            return "PROGRESSED"
    return "UNCHANGED"


def score(p: dict, n: dict) -> dict:
    loc, geo, sz = location(p, n), geometry(p, n), size(p, n)
    total = s3(0.5 * loc + 0.3 * geo + 0.2 * sz)
    level = "STRONG" if total >= STRONG else "CANDIDATE" if total >= CANDIDATE else "WEAK"
    return {"score": str(total), "level": level, "location": str(s3(loc)), "geometry": str(s3(geo)),
            "size": str(s3(sz)), "suggestedSuccession": succession(p, n)}


def eligible(p: dict, n: dict, min_score: Decimal) -> dict | None:
    if p["round"] == n["round"] or not p["on"] < n["on"] or p["type"] != n["type"]:
        return None
    s = score(p, n)
    return s if Decimal(s["score"]) >= min_score else None


def brute_force(nexts: list, prevs: list, w: dict) -> tuple[int, list[list[tuple[int, int]]]]:
    """모든 1:1 짝 조합(자격 있는 짝만)을 세어 최대 총점(천분율 정수)과 그 총점을 내는 조합 전부"""
    best = -1
    arg: list[list[tuple[int, int]]] = []

    def go(i: int, used: frozenset, total: int, acc: list):
        nonlocal best, arg
        if i == len(nexts):
            if total > best:
                best, arg = total, [list(acc)]
            elif total == best:
                arg.append(list(acc))
            return
        go(i + 1, used, total, acc)                       # i 번째 다음 결함은 연결 없음
        for j in range(len(prevs)):
            if j not in used and (i, j) in w:
                acc.append((i, j))
                go(i + 1, used | {j}, total + w[(i, j)], acc)
                acc.pop()

    go(0, frozenset(), 0, [])
    return best, arg


def scipy_total(nexts: list, prevs: list, w: dict) -> int | None:
    try:
        import numpy as np
        from scipy.optimize import linear_sum_assignment
    except ImportError:
        return None
    if not nexts or not prevs:
        return 0
    m = np.zeros((len(nexts), len(prevs)), dtype=np.int64)
    for (i, j), v in w.items():
        m[i, j] = v
    r, c = linear_sum_assignment(m, maximize=True)
    return int(sum(m[i, j] for i, j in zip(r, c)))


def greedy_total(nexts: list, prevs: list, w: dict) -> int:
    """참고용: 예전 방식(점수 높은 짝부터 탐욕적으로) 총점 — 최적 매칭과 차이를 보이려고 적는다"""
    edges = sorted(w.items(), key=lambda kv: -kv[1])
    ui, uj, total = set(), set(), 0
    for (i, j), v in edges:
        if i not in ui and j not in uj:
            ui.add(i)
            uj.add(j)
            total += v
    return total


def pt(n: int, rnd: int, on: str, node: int | None, u, v, w, l, typ="CRK", floor="1F", member="COL") -> dict:
    return {"id": uid(0, n), "round": uid(0xa, rnd), "on": on, "type": typ, "node": None if node is None else uid(0xc, node),
            "floor": floor, "member": member, "u": u, "v": v, "w": w, "l": l}


# 회차: 1 = 2024-11, 2 = 2025-11, 3 = 2026-11 (같은 시설물). 노드 1~6 = 1층 기둥 C1~C6 (합성)
CASES = [
    {
        "id": "G-01", "title": "탐욕적 짝과 최적 짝이 다르다 — 최고 점수 짝을 고르면 다른 결함이 짝을 잃는다",
        "prev": [pt(1, 2, "2025-11-10", 1, 0.40, 0.30, "0.30", "1.20"),
                 pt(2, 2, "2025-11-10", None, 0.50, 0.30, "0.30", "1.20")],
        "next": [pt(11, 3, "2026-11-20", 1, 0.40, 0.31, "0.33", "1.25"),
                 pt(12, 3, "2026-11-20", 1, 0.30, 0.45, "0.20", "1.00")],
    },
    {
        "id": "G-02", "title": "최소 점수 미만은 연결 없음 — 다음 결함 1건은 신규, 이전 결함 1건은 남는다",
        "prev": [pt(1, 2, "2025-11-10", 1, 0.40, 0.30, "0.30", "1.20"),
                 pt(2, 2, "2025-11-10", None, 0.90, 0.90, "0.10", "0.30", floor="3F", member="SLB")],
        "next": [pt(11, 3, "2026-11-20", 1, 0.41, 0.30, "0.35", "1.30"),
                 pt(12, 3, "2026-11-20", None, 0.10, 0.10, "0.60", "2.00", floor="2F", member="BEM")],
    },
    {
        "id": "G-03", "title": "자격 없는 짝은 점수가 높아도 제외 — 다른 유형 · 같은 회차 · 나중 관측",
        "prev": [pt(1, 2, "2025-11-10", 2, 0.20, 0.20, "0.20", "1.00", typ="LEK"),
                 pt(2, 3, "2026-11-20", 2, 0.20, 0.20, "0.20", "1.00"),
                 pt(3, 2, "2025-11-10", 2, 0.30, 0.20, "0.20", "1.00")],
        "next": [pt(11, 3, "2026-11-20", 2, 0.20, 0.20, "0.21", "1.05")],
    },
    {
        "id": "G-04", "title": "다음 결함 3 · 이전 결함 2 (직사각 행렬) — 총점 합 최대, 남는 다음 결함 1건",
        "prev": [pt(1, 2, "2025-11-10", 3, 0.20, 0.50, "0.25", "0.80"),
                 pt(2, 2, "2025-11-10", 4, 0.70, 0.50, "0.40", "1.60")],
        "next": [pt(11, 3, "2026-11-20", 3, 0.22, 0.50, "0.30", "0.90"),
                 pt(12, 3, "2026-11-20", 4, 0.70, 0.52, "0.45", "1.80"),
                 pt(13, 3, "2026-11-20", 3, 0.30, 0.60, "0.25", "0.85")],
    },
    {
        "id": "G-05", "title": "세 짝이 엇갈린 경우 — 가장 가까운 짝부터 고르면 총점이 낮다(한 줄 위 좌표)",
        "prev": [pt(1, 2, "2025-11-10", 5, 0.50, 0.50, "0.30", "1.00"),
                 pt(2, 2, "2025-11-10", 5, 0.56, 0.50, "0.30", "1.00"),
                 pt(3, 2, "2025-11-10", 5, 0.70, 0.50, "0.30", "1.00")],
        "next": [pt(11, 3, "2026-11-20", 5, 0.54, 0.50, "0.30", "1.00"),
                 pt(12, 3, "2026-11-20", 5, 0.60, 0.50, "0.30", "1.00"),
                 pt(13, 3, "2026-11-20", 5, 0.66, 0.50, "0.30", "1.00")],
    },
    {
        "id": "G-06", "title": "값이 없는 결함(좌표 · 크기 없음 → 0.5) · 길이만 있는 결함 · 회차를 건너뛴 이전 결함",
        "prev": [pt(1, 1, "2024-11-05", 6, None, None, None, "1.00"),
                 pt(2, 2, "2025-11-10", 6, 0.80, 0.20, None, None)],
        "next": [pt(11, 3, "2026-11-20", 6, None, None, None, "1.20"),
                 pt(12, 3, "2026-11-20", 6, 0.81, 0.20, None, None)],
    },
    {
        "id": "G-07", "title": "빈 목록 — 이전 결함이 없으면 짝도 없다",
        "prev": [],
        "next": [pt(11, 3, "2026-11-20", 1, 0.40, 0.30, "0.30", "1.20")],
    },
]


def solve(case: dict, min_score: Decimal) -> dict:
    prevs, nexts = case["prev"], case["next"]
    scores, w = {}, {}
    for i, n in enumerate(nexts):
        for j, p in enumerate(prevs):
            s = eligible(p, n, min_score)
            if s is not None:
                scores[(i, j)] = s
                w[(i, j)] = int(Decimal(s["score"]) * 1000)
    best, arg = brute_force(nexts, prevs, w)
    if len(arg) != 1:
        raise SystemExit(f"{case['id']}: 최적 짝이 {len(arg)}개 — 최적이 하나뿐이게 입력을 바꾸세요")
    sp = scipy_total(nexts, prevs, w)
    if sp is not None and sp != best:
        raise SystemExit(f"{case['id']}: 완전 탐색 {best} ≠ scipy {sp}")
    pairs = sorted(arg[0], key=lambda ij: nexts[ij[0]]["id"])
    used_n = {i for i, _ in pairs}
    used_p = {j for _, j in pairs}
    return {
        "pairs": [dict({"nextDefectId": nexts[i]["id"], "prevDefectId": prevs[j]["id"]}, **scores[(i, j)]) for i, j in pairs],
        "unmatchedNext": sorted(nexts[i]["id"] for i in range(len(nexts)) if i not in used_n),
        "unmatchedPrev": sorted(prevs[j]["id"] for j in range(len(prevs)) if j not in used_p),
        "totalScore": str(Decimal(best) / 1000),
        "greedyTotalScore": str(Decimal(greedy_total(nexts, prevs, w)) / 1000),
        "eligiblePairs": len(w),
        "scipyChecked": sp is not None,
    }


def build() -> dict:
    cases = []
    for c in CASES:
        cases.append({"id": c["id"], "title": c["title"], "minScore": str(CANDIDATE),
                      "prev": c["prev"], "next": c["next"], "expected": solve(c, CANDIDATE)})
    return {"note": "합성 사례 — 실제 결함 · 실제 보고서 아님. tools/fld_golden_gen.py 로 다시 생성 (TC-FLD-010)",
            "weights": {"location": "0.5", "geometry": "0.3", "size": "0.2"},
            "thresholds": {"strong": str(STRONG), "candidate": str(CANDIDATE), "maxDistance": MAX_DISTANCE},
            "cases": cases}


def dump(d: dict) -> str:
    return json.dumps(d, ensure_ascii=False, indent=2) + "\n"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="파일과 다시 계산한 값이 같은지만 본다")
    a = ap.parse_args()
    d = build()
    # scipy 유무는 기록만 다르게 하므로 비교에서 뺀다
    def strip(x: dict) -> dict:
        y = json.loads(json.dumps(x))
        for c in y["cases"]:
            c["expected"].pop("scipyChecked", None)
        return y
    if a.check:
        old = json.loads(OUT.read_text(encoding="utf-8"))
        if strip(old) != strip(d):
            print("다름:", OUT.relative_to(ROOT))
            sys.exit(1)
        print("같음:", OUT.relative_to(ROOT), len(d["cases"]), "cases")
        return
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(dump(d), encoding="utf-8")
    print("wrote", OUT.relative_to(ROOT), len(d["cases"]), "cases")
    for c in d["cases"]:
        e = c["expected"]
        print(c["id"], "pairs", [(p["nextDefectId"][-2:], p["prevDefectId"][-2:], p["score"]) for p in e["pairs"]],
              "total", e["totalScore"], "greedy", e["greedyTotalScore"], "eligible", e["eligiblePairs"],
              "scipy", e["scipyChecked"])


if __name__ == "__main__":
    main()
