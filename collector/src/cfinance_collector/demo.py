"""Exportador de la demo pública (documento v2.0, sección 15).

Con el backend local en marcha y los precios descargados:

1. Crea, si no existe, la cartera ficticia descrita en ``demo/cartera.json`` (marcada como demo). La semilla
   solo tiene fechas, importes y motivos: el precio de cada operación es el cierre de ese día en tu base.
2. Guarda en JSON las respuestas de la API que el front necesita, con el mismo formato.

Guarda de privacidad: solo se exporta una cartera marcada como demo **y** que coincida con la semilla
(operaciones, motivos y efectivo). De instrumentos y precios solo salen los del catálogo y los de la semilla.
"""

from __future__ import annotations

import argparse
import json
import math
import os
import shutil
import sys
import tempfile
import urllib.error
import urllib.request
from calendar import monthrange
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from decimal import ROUND_DOWN, Decimal
from pathlib import Path
from typing import Any

DEFAULT_API = "http://127.0.0.1:8080"
ROOT = Path(__file__).resolve().parents[3]
DEFAULT_SEED = ROOT / "demo" / "cartera.json"
DEFAULT_OUT = ROOT / "frontend" / "demo-data"

HORIZONS = (1, 3, 6, 12, 24, 36, 60)
# Meses de cierres que se publican antes de la primera operación de cada ETF (el gráfico enseña doce).
HISTORY_MONTHS_BEFORE = 13
# Un último cierre más antiguo que esto hace pensar que falta lanzar el recolector.
FRESH_DAYS = 10
SOURCE_NOTE = "Datos de Yahoo Finance, uso demostrativo."


class DemoError(Exception):
    """Algo impide generar la demo; el mensaje dice qué hacer."""


@dataclass(frozen=True)
class Reply:
    status: int
    body: Any


Transport = Callable[[str, str, Any], Reply]


def http_transport(base: str) -> Transport:
    """Llama a la API local, sin pasar por ningún proxy del sistema."""
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def call(method: str, path: str, body: Any = None) -> Reply:
        data = None if body is None else json.dumps(body).encode("utf-8")
        headers = {} if body is None else {"Content-Type": "application/json"}
        request = urllib.request.Request(base.rstrip("/") + path, data=data, method=method, headers=headers)
        try:
            with opener.open(request, timeout=120) as response:
                status, raw = response.status, response.read()
        except urllib.error.HTTPError as error:
            status, raw = error.code, error.read()
        except (urllib.error.URLError, TimeoutError, ConnectionError) as error:
            raise DemoError(
                f"No se puede conectar con el backend en {base}. Arráncalo con «docker compose up -d»."
            ) from error
        try:
            parsed = json.loads(raw) if raw else None
        except ValueError:
            parsed = None
        return Reply(status, parsed)

    return call


def _problems(body: Any) -> str:
    issues = body.get("errors") if isinstance(body, dict) else None
    if not issues:
        return ""
    return " " + " ".join(f"{i.get('field')}: {i.get('message')}" for i in issues)


def _get(api: Transport, path: str) -> Any:
    reply = api("GET", path, None)
    if reply.status != 200:
        raise DemoError(f"GET {path} respondió {reply.status}.{_problems(reply.body)}")
    return reply.body


def _get_or_rejection(api: Transport, path: str) -> Any:
    """Como ``_get``, pero un rechazo de la API (404, 409, 422) se guarda para que la demo lo enseñe igual."""
    reply = api("GET", path, None)
    if reply.status == 200:
        return reply.body
    if reply.status in (404, 409, 422):
        errors = reply.body.get("errors", []) if isinstance(reply.body, dict) else []
        return {"apiError": {"status": reply.status, "errors": errors}}
    raise DemoError(f"GET {path} respondió {reply.status}.{_problems(reply.body)}")


# --- semilla ---------------------------------------------------------------------------------------


def load_seed(path: Path) -> dict[str, Any]:
    try:
        seed = json.loads(Path(path).read_text(encoding="utf-8"))
    except OSError as error:
        raise DemoError(f"No se puede leer la semilla {path}: {error}") from error
    except ValueError as error:
        raise DemoError(f"La semilla {path} no es un JSON válido: {error}") from error
    for key in ("nombre", "comision", "ajustes", "operaciones", "efectivo"):
        if key not in seed:
            raise DemoError(f"A la semilla le falta «{key}».")
    for trade in seed["operaciones"]:
        wanted = "importe" if trade.get("tipo") == "compra" else "fraccion"
        if trade.get("tipo") not in ("compra", "venta") or wanted not in trade:
            raise DemoError(f"Operación de la semilla mal definida: {trade}")
    return seed


def months_before(day: date, months: int) -> date:
    year, month = divmod(day.year * 12 + day.month - 1 - months, 12)
    return date(year, month + 1, min(day.day, monthrange(year, month + 1)[1]))


def close_on_or_before(api: Transport, isin: str, day: date) -> Decimal:
    """El cierre de ``day`` (o del último día anterior con cotización, como mucho dos semanas antes)."""
    start = day - timedelta(days=14)
    reply = api("GET", f"/instruments/{isin}/history?from={start.isoformat()}", None)
    if reply.status == 404:
        raise DemoError(f"El instrumento {isin} no está dado de alta en el backend. Actualiza y reinícialo.")
    if reply.status != 200:
        raise DemoError(f"No se pueden leer los precios de {isin}: {reply.status}.{_problems(reply.body)}")
    window = [p for p in reply.body["points"] if start.isoformat() <= p["date"] <= day.isoformat()]
    if not window:
        raise DemoError(f"No hay precios de {isin} hacia el {day}. Lanza «cfinance-collect --all».")
    return Decimal(str(window[-1]["close"]))


def build_backup(api: Transport, seed: dict[str, Any]) -> dict[str, Any]:
    """La cartera ficticia como copia de seguridad: restaurarla conserva la fecha de cada motivo."""
    commission = float(seed["comision"])
    held: dict[str, Decimal] = {}
    trades = []
    for item in sorted(seed["operaciones"], key=lambda t: t["fecha"]):
        day = date.fromisoformat(item["fecha"])
        isin = item["isin"]
        price = close_on_or_before(api, isin, day)
        if item["tipo"] == "compra":
            quantity = (Decimal(str(item["importe"])) / price).to_integral_value(ROUND_DOWN)
            kind = "buy"
        else:
            quantity = (held.get(isin, Decimal(0)) * Decimal(str(item["fraccion"]))).to_integral_value(ROUND_DOWN)
            kind = "sell"
        if quantity <= 0:
            raise DemoError(f"La operación del {day} en {item.get('codigo', isin)} sale con cero participaciones.")
        held[isin] = held.get(isin, Decimal(0)) + (quantity if kind == "buy" else -quantity)
        trades.append(
            {
                "isin": isin,
                "date": item["fecha"],
                "type": kind,
                "quantity": int(quantity),
                "price": float(price),
                "commission": commission,
                "amountEur": None,
                "motive": item.get("motivo"),
                "motiveNotedAt": f"{item['fecha']}T18:00:00Z" if item.get("motivo") else None,
            }
        )
    cash = [
        {"name": c["nombre"], "since": c["desde"], "balance": c["saldo"], "tae": c.get("tae")}
        for c in seed["efectivo"]
    ]
    return {
        "format": "cfinance-backup",
        "version": 1,
        "exportedAt": datetime.now(UTC).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "portfolio": {"name": seed["nombre"], "demo": True},
        "settings": seed["ajustes"],
        "trades": trades,
        "cash": cash,
    }


def matches_seed(seed: dict[str, Any], trades: list[dict], cash: list[dict]) -> bool:
    """¿La cartera guardada es exactamente la de la semilla? Las cantidades y precios no se comparan."""
    kinds = {"compra": "BUY", "venta": "SELL"}
    expected_trades = sorted(
        (t["isin"], t["fecha"], kinds[t["tipo"]], t.get("motivo") or "") for t in seed["operaciones"]
    )
    actual_trades = sorted((t["isin"], t["date"], t["type"], t.get("motive") or "") for t in trades)

    def segment(name: str, since: str, balance: Any, tae: Any) -> tuple:
        return (name, since, float(balance), None if tae is None else float(tae))

    expected_cash = sorted(segment(c["nombre"], c["desde"], c["saldo"], c.get("tae")) for c in seed["efectivo"])
    actual_cash = sorted(segment(c["name"], c["since"], c["balance"], c.get("tae")) for c in cash)
    return expected_trades == actual_trades and expected_cash == actual_cash


def find_demo_portfolio(api: Transport, seed: dict[str, Any]) -> dict[str, Any] | None:
    """La cartera demo que coincide con la semilla (la más reciente), o ``None``."""
    candidates = [p for p in _get(api, "/carteras") if p["demo"]]
    for portfolio in sorted(candidates, key=lambda p: p["id"], reverse=True):
        trades = _get(api, f"/trades?portfolioId={portfolio['id']}")
        cash = _get(api, f"/cash?portfolioId={portfolio['id']}")
        if matches_seed(seed, trades, cash):
            return portfolio
    return None


def ensure_portfolio(api: Transport, seed: dict[str, Any]) -> tuple[dict[str, Any], bool]:
    """Devuelve la cartera demo de la semilla y si se acaba de crear. Nunca toca carteras existentes."""
    existing = find_demo_portfolio(api, seed)
    if existing is not None:
        return existing, False
    reply = api("POST", "/backup/restore", build_backup(api, seed))
    if reply.status not in (200, 201):
        raise DemoError(f"El backend no ha aceptado la cartera de la demo ({reply.status}).{_problems(reply.body)}")
    created = find_demo_portfolio(api, seed)
    if created is None:
        raise DemoError("La cartera creada no coincide con la semilla. No se exporta nada.")
    return created, True


# --- exportación -----------------------------------------------------------------------------------


def _write(folder: Path, name: str, payload: Any) -> None:
    target = folder / f"{name}.json"
    target.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
    target.write_text(text, encoding="utf-8")


def collect_files(api: Transport, seed: dict[str, Any], today: date) -> tuple[dict[str, Any], list[str]]:
    """Todos los ficheros de la demo (nombre sin ``.json`` → contenido) y los avisos para quien exporta."""
    portfolio = find_demo_portfolio(api, seed)
    if portfolio is None:
        raise DemoError("No hay ninguna cartera demo que coincida con la semilla: no se exporta nada.")
    pid = portfolio["id"]
    warnings: list[str] = []
    files: dict[str, Any] = {"carteras": [portfolio]}

    trades = _get(api, f"/trades?portfolioId={pid}")
    traded = sorted({t["isin"] for t in trades})

    all_instruments = _get(api, "/instruments")
    instruments = [i for i in all_instruments if i["inCatalog"] or i["isin"] in traded]
    public = {i["isin"] for i in instruments}
    files["instruments"] = instruments

    status = [dict(s, lastError=None) for s in _get(api, "/prices/status") if s["isin"] in public]
    files["prices-status"] = status
    stale = sorted(
        s["symbol"]
        for s in status
        if s["role"] == "referencia" and (s["ageDays"] is None or s["ageDays"] > FRESH_DAYS)
    )
    if stale:
        warnings.append(f"Sin precios recientes de {', '.join(stale)}: lanza «cfinance-collect --all» y repite.")

    files["trades"] = trades
    for trade in trades:
        base = f"trades/{trade['id']}"
        files[f"{base}/review"] = _get(api, f"/trades/{trade['id']}/review")
        if trade["type"] == "BUY":
            files[f"{base}/compare"] = _get_or_rejection(api, f"/trades/{trade['id']}/compare")
            files[f"{base}/alternatives"] = _get_or_rejection(api, f"/trades/{trade['id']}/alternatives")

    for isin in traded:
        first = date.fromisoformat(min(t["date"] for t in trades if t["isin"] == isin))
        start = months_before(first, HISTORY_MONTHS_BEFORE)
        files[f"instruments/{isin}/history"] = _get(
            api, f"/instruments/{isin}/history?portfolioId={pid}&from={start.isoformat()}"
        )

    for instrument in instruments:
        if not instrument["inCatalog"]:
            continue
        isin = instrument["isin"]
        files[f"scenarios/{isin}"] = {
            str(months): _get_or_rejection(api, f"/scenarios?isin={isin}&horizon={months}") for months in HORIZONS
        }
    files["scenarios-in-progress"] = _get(api, f"/scenarios/in-progress?portfolioId={pid}")

    positions = _get(api, f"/positions?portfolioId={pid}")
    files["positions"] = positions
    files["portfolio/evolution"] = _get(api, f"/portfolio/evolution?portfolioId={pid}")
    for position in positions["positions"]:
        files[f"portfolio/evolution-{position['isin']}"] = _get(
            api, f"/portfolio/evolution?portfolioId={pid}&isin={position['isin']}"
        )

    files["cash"] = _get(api, f"/cash?portfolioId={pid}")
    files["settings"] = _get(api, f"/settings?portfolioId={pid}")

    cut_off = positions.get("valuationDate")
    if not cut_off:
        raise DemoError("La cartera demo no tiene valoración: faltan precios. Lanza «cfinance-collect --all».")
    files["meta"] = {
        "cutOffDate": cut_off,
        "generatedOn": today.isoformat(),
        "source": SOURCE_NOTE,
        "portfolioNotice": "La cartera mostrada es ficticia.",
    }
    return files, warnings


def write_folder(files: dict[str, Any], out: Path) -> int:
    """Sustituye ``out`` por los ficheros nuevos; solo borra una carpeta que generó antes este programa."""
    out = Path(out)
    if out.exists() and any(out.iterdir()) and not (out / "meta.json").is_file():
        raise DemoError(f"{out} no está vacía y no parece una exportación anterior: elige otra carpeta.")
    out.parent.mkdir(parents=True, exist_ok=True)
    # Se escribe aparte y se cambia al final: si algo falla a medias, la exportación anterior sigue entera.
    staging = Path(tempfile.mkdtemp(prefix=".demo-", dir=out.parent))
    try:
        for name, payload in files.items():
            _write(staging, name, payload)
        if out.exists():
            shutil.rmtree(out)
        staging.rename(out)
    finally:
        if staging.exists():
            shutil.rmtree(staging, ignore_errors=True)
    return sum(f.stat().st_size for f in out.rglob("*.json"))


def run(api: Transport, seed_path: Path, out: Path, today: date | None = None) -> None:
    seed = load_seed(seed_path)
    portfolio, created = ensure_portfolio(api, seed)
    print(f"Cartera «{portfolio['name']}» {'creada' if created else 'ya existente'} (id {portfolio['id']}).")
    files, warnings = collect_files(api, seed, today or date.today())
    size = write_folder(files, out)
    print(f"Exportados {len(files)} ficheros ({math.ceil(size / 1024)} KiB) en {out}")
    print(f"Fecha de corte de los datos: {files['meta']['cutOffDate']}")
    for warning in warnings:
        print(f"AVISO: {warning}")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="cfinance-demo", description="Genera los datos de la demo pública.")
    parser.add_argument("--api", default=os.environ.get("CFINANCE_API", DEFAULT_API), help="dirección del backend")
    parser.add_argument("--seed", type=Path, default=DEFAULT_SEED, help="cartera ficticia (demo/cartera.json)")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="carpeta de salida (frontend/demo-data)")
    args = parser.parse_args(argv)
    try:
        run(http_transport(args.api), args.seed, args.out)
    except DemoError as error:
        print(f"Error: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
