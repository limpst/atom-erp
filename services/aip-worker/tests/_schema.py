"""시험 도우미 — OpenAPI 3.1 문서의 JSON Schema 일부(이 계약에 쓰인 키워드만)로 값을 검증한다.

의존(jsonschema)을 늘리지 않으려고 직접 쓴다. 지원: $ref · type · required · properties · additionalProperties(false) ·
enum · const · minimum · maximum · minLength · maxLength · pattern · items · maxItems. format 은 검사하지 않는다(Java 쪽도 같음).
"""
from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Any

REPO = Path(__file__).resolve().parents[3]
FRAME_CONTRACT = REPO / "modules" / "aip" / "contract" / "frame-extract.openapi.json"

_TYPES = {"object": dict, "array": list, "string": str, "boolean": bool}


def load_frame_contract() -> dict[str, Any]:
    return json.loads(FRAME_CONTRACT.read_text(encoding="utf-8"))


def validate(spec: dict[str, Any], schema_name: str, value: Any) -> list[str]:
    errs: list[str] = []
    _check(spec, {"$ref": f"#/components/schemas/{schema_name}"}, value, "$", errs)
    return errs


def _resolve(spec: dict[str, Any], ref: str) -> dict[str, Any]:
    node: Any = spec
    for part in ref.lstrip("#/").split("/"):
        node = node[part]
    return node


def _check(spec: dict[str, Any], s: dict[str, Any], v: Any, at: str, errs: list[str]) -> None:
    if "$ref" in s:
        _check(spec, _resolve(spec, s["$ref"]), v, at, errs)
        return
    t = s.get("type")
    if t == "integer":
        if not isinstance(v, int) or isinstance(v, bool):
            errs.append(f"{at}: integer 아님")
            return
    elif t == "number":
        if not isinstance(v, (int, float)) or isinstance(v, bool):
            errs.append(f"{at}: number 아님")
            return
    elif t in _TYPES and not isinstance(v, _TYPES[t]):
        errs.append(f"{at}: {t} 아님")
        return
    if "enum" in s and v not in s["enum"]:
        errs.append(f"{at}: {v!r} 는 enum {s['enum']} 밖")
    if "const" in s and v != s["const"]:
        errs.append(f"{at}: const {s['const']!r} 아님")
    if isinstance(v, (int, float)) and not isinstance(v, bool):
        if "minimum" in s and v < s["minimum"]:
            errs.append(f"{at}: {v} < {s['minimum']}")
        if "maximum" in s and v > s["maximum"]:
            errs.append(f"{at}: {v} > {s['maximum']}")
    if isinstance(v, str):
        if "minLength" in s and len(v) < s["minLength"]:
            errs.append(f"{at}: 길이 < {s['minLength']}")
        if "maxLength" in s and len(v) > s["maxLength"]:
            errs.append(f"{at}: 길이 > {s['maxLength']}")
        if "pattern" in s and not re.search(s["pattern"], v):
            errs.append(f"{at}: pattern {s['pattern']} 불일치")
    if isinstance(v, dict):
        props = s.get("properties", {})
        for r in s.get("required", []):
            if r not in v:
                errs.append(f"{at}: 필수 {r} 없음")
        for k, x in v.items():
            if k in props:
                _check(spec, props[k], x, f"{at}.{k}", errs)
            elif s.get("additionalProperties") is False:
                errs.append(f"{at}: 모르는 필드 {k}")
    if isinstance(v, list):
        if "maxItems" in s and len(v) > s["maxItems"]:
            errs.append(f"{at}: 항목 수 > {s['maxItems']}")
        if "items" in s:
            for i, x in enumerate(v):
                _check(spec, s["items"], x, f"{at}[{i}]", errs)
