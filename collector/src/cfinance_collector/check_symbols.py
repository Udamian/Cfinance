"""Comprobación de símbolos de Yahoo Finance (documento v2.0, sección 20, pendiente 2).

Para cada símbolo descarga el histórico diario completo y muestra la primera fecha, la última,
el número de filas, la divisa y el mayor hueco entre sesiones. CFinance solo admite listados
en euros, así que cualquier otra divisa se marca como no válida.

Uso, desde la carpeta ``collector``::

    pip install -e .
    cfinance-check                      # símbolos por defecto
    cfinance-check VUAA.DE VUAA.MI      # símbolos a elegir

Deja el resultado en ``out/check_symbols.json``; es el fichero que hay que enviar.
"""

from __future__ import annotations

import argparse
import json
import sys
import time
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Any

from cfinance_collector.yahoo import download_history

# Los cuatro ETF de Damián (referencia en Xetra y respaldo en Milán cuando se conoce)
# y los candidatos del catálogo (sección 8 del documento). Los candidatos no están verificados.
DEFAULT_SYMBOLS: tuple[str, ...] = (
    "VUAA.DE", "VUAA.MI",
    "EXUS.DE", "EXUS.MI",
    "IUSN.DE", "IUSN.MI",
    "EUNL.DE", "EUNL.MI",
    "SXR8.DE", "VWCE.DE", "IUSQ.DE", "XDWD.DE", "SXRV.DE",
    "IS3N.DE", "XMME.DE", "DBXD.DE", "ZPRV.DE", "ZPRX.DE",
)

# Ritmo bajo: como máximo 2 peticiones por segundo (sección 7.6).
DEFAULT_PAUSE_SECONDS = 0.5
EXPECTED_CURRENCY = "EUR"


@dataclass
class SymbolReport:
    """Resultado de comprobar un símbolo."""

    symbol: str
    ok: bool
    first_date: str | None = None
    last_date: str | None = None
    rows: int = 0
    currency: str | None = None
    max_gap_days: int | None = None
    error: str | None = None

    @property
    def is_eur(self) -> bool:
        return self.currency == EXPECTED_CURRENCY


def summarize(symbol: str, frame: Any, currency: str | None) -> SymbolReport:
    """Resume un histórico diario (``DataFrame`` con índice de fechas y columna ``Close``)."""
    if frame is None or len(frame) == 0:
        return SymbolReport(symbol=symbol, ok=False, currency=currency, error="sin datos")

    dates = frame.index.sort_values()
    gaps = dates.to_series().diff().dropna().dt.days
    return SymbolReport(
        symbol=symbol,
        ok=True,
        first_date=dates[0].date().isoformat(),
        last_date=dates[-1].date().isoformat(),
        rows=int(len(dates)),
        currency=currency,
        max_gap_days=int(gaps.max()) if len(gaps) else 0,
    )


def fetch(symbol: str) -> SymbolReport:
    """Descarga el histórico completo de un símbolo. Nunca lanza: devuelve el error en el informe."""
    try:
        frame, currency = download_history(symbol)
        return summarize(symbol, frame, currency)
    except Exception as error:  # noqa: BLE001 - se informa al usuario, no se detiene la comprobación
        return SymbolReport(symbol=symbol, ok=False, error=f"{type(error).__name__}: {error}")


def format_table(reports: list[SymbolReport]) -> str:
    """Tabla de texto con una fila por símbolo."""
    header = f"{'Símbolo':<10} {'Primera':<11} {'Última':<11} {'Filas':>6} {'Divisa':<7} {'Hueco':>6}  Estado"
    lines = [header, "-" * len(header)]
    for r in reports:
        if not r.ok:
            lines.append(f"{r.symbol:<10} {'—':<11} {'—':<11} {'—':>6} {'—':<7} {'—':>6}  {r.error}")
            continue
        status = "ok" if r.is_eur else f"NO VÁLIDO: divisa {r.currency or 'desconocida'}, se exige EUR"
        lines.append(
            f"{r.symbol:<10} {r.first_date:<11} {r.last_date:<11} {r.rows:>6} "
            f"{r.currency or '—':<7} {str(r.max_gap_days) + ' d':>6}  {status}"
        )
    return "\n".join(lines)


def run(symbols: list[str], pause_seconds: float, out_path: Path) -> list[SymbolReport]:
    reports: list[SymbolReport] = []
    for index, symbol in enumerate(symbols):
        if index:
            time.sleep(pause_seconds)
        print(f"Descargando {symbol}...", file=sys.stderr, flush=True)
        reports.append(fetch(symbol))

    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(
        json.dumps([asdict(r) | {"is_eur": r.is_eur} for r in reports], indent=2, ensure_ascii=False),
        encoding="utf-8",
    )
    return reports


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Comprueba símbolos de Yahoo Finance para CFinance.")
    parser.add_argument("symbols", nargs="*", help="símbolos de Yahoo; sin argumentos, los de por defecto")
    parser.add_argument("--pause", type=float, default=DEFAULT_PAUSE_SECONDS, help="segundos entre peticiones")
    parser.add_argument("--out", type=Path, default=Path("out/check_symbols.json"), help="fichero de salida")
    args = parser.parse_args(argv)

    symbols = args.symbols or list(DEFAULT_SYMBOLS)
    reports = run(symbols, args.pause, args.out)

    print()
    print(format_table(reports))
    print(f"\nResultado guardado en {args.out}")
    return 0 if all(r.ok and r.is_eur for r in reports) else 1


if __name__ == "__main__":
    raise SystemExit(main())
