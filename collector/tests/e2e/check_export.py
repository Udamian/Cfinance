"""Comprueba que cada JSON exportado encaja en el esquema OpenAPI de su endpoint (documento v2.0, sección 15).

Uso: ``python check_export.py <carpeta exportada> <url de /v3/api-docs>``. Falla si un fichero trae un campo que el
esquema no declara o con otro tipo.
"""

from __future__ import annotations

import json
import sys
import urllib.request
from pathlib import Path

# patrón del fichero -> ruta del endpoint en OpenAPI
ENDPOINTS = {
    "carteras.json": "/carteras",
    "instruments.json": "/instruments",
    "prices-status.json": "/prices/status",
    "trades.json": "/trades",
    "trades/*/review.json": "/trades/{id}/review",
    "trades/*/compare.json": "/trades/{id}/compare",
    "trades/*/alternatives.json": "/trades/{id}/alternatives",
    "instruments/*/history.json": "/instruments/{isin}/history",
    "scenarios/*.json": "/scenarios",
    "scenarios-in-progress.json": "/scenarios/in-progress",
    "positions.json": "/positions",
    "portfolio/evolution*.json": "/portfolio/evolution",
    "cash.json": "/cash",
    "settings.json": "/settings",
}

TYPES = {"string": str, "integer": int, "number": (int, float), "boolean": bool}


def problems(value, schema: dict, components: dict, where: str) -> list[str]:
    if "$ref" in schema:
        return problems(value, components[schema["$ref"].rsplit("/", 1)[-1]], components, where)
    if value is None:
        return []
    for key in ("oneOf", "anyOf"):
        if key in schema:
            found = [problems(value, option, components, where) for option in schema[key]]
            return [] if any(not f for f in found) else min(found, key=len)
    kind = schema.get("type")
    if isinstance(kind, list):
        kind = next((k for k in kind if k != "null"), None)
    if kind == "array":
        if not isinstance(value, list):
            return [f"{where}: se esperaba una lista"]
        return [p for i, item in enumerate(value) for p in problems(item, schema.get("items", {}), components, f"{where}[{i}]")][:5]
    if kind == "object" or "properties" in schema:
        if not isinstance(value, dict):
            return [f"{where}: se esperaba un objeto"]
        declared = schema.get("properties")
        if declared is None:
            return []
        found = [f"{where}.{name}: campo que no está en el esquema" for name in value if name not in declared]
        for name, child in value.items():
            if name in declared:
                found += problems(child, declared[name], components, f"{where}.{name}")
        return found[:10]
    if kind in TYPES:
        if not isinstance(value, TYPES[kind]) or (kind != "boolean" and isinstance(value, bool)):
            return [f"{where}: se esperaba {kind} y llega {type(value).__name__}"]
    return []


def main() -> int:
    folder, url = Path(sys.argv[1]), sys.argv[2]
    with urllib.request.urlopen(url, timeout=60) as response:
        api = json.load(response)
    components = api["components"]["schemas"]
    checked = 0
    failures: list[str] = []
    for pattern, path in ENDPOINTS.items():
        files = sorted(folder.glob(pattern))
        if not files:
            failures.append(f"Falta {pattern}")
            continue
        content = api["paths"][path]["get"]["responses"]["200"]["content"]
        schema = next(iter(content.values()))["schema"]
        for file in files:
            data = json.loads(file.read_text(encoding="utf-8"))
            # Los escenarios van juntos: un fichero por instrumento con todos los plazos.
            parts = data.items() if pattern == "scenarios/*.json" else [("", data)]
            for label, body in parts:
                if isinstance(body, dict) and "apiError" in body:
                    continue
                failures += problems(body, schema, components, f"{file.relative_to(folder)}{label and ':' + label}")
                checked += 1
    for failure in failures[:40]:
        print(failure)
    print(f"{checked} respuestas comprobadas, {len(failures)} problemas.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
