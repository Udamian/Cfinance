"""Descarga de precios y escritura en la base de datos (documento v2.0, sección 7.6).

Un instrumento nuevo recibe su histórico completo una sola vez; después solo se descarga lo nuevo. En cada
pasada se comparan los últimos cierres guardados con lo que devuelve la fuente: si difieren (un dividendo o
un split reajusta toda la serie hacia atrás), se rehace la serie de ese activo.
"""

from __future__ import annotations

import argparse
import os
import sys
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from decimal import Decimal
from typing import Any

import psycopg

from cfinance_collector import store
from cfinance_collector.sessions import EXCHANGES, completed_sessions
from cfinance_collector.yahoo import download_history

DEFAULT_DSN = "postgresql://cfinance:cfinance@127.0.0.1:5432/cfinance"
EXPECTED_CURRENCY = "EUR"

# Días naturales anteriores a la última fecha guardada que se piden de nuevo para poder comparar.
OVERLAP_DAYS = 10
# Cuántos de los últimos cierres guardados se comparan con la fuente.
CHECK_SESSIONS = 3
# Desviación media del respaldo frente a la referencia a partir de la cual se avisa (0,5 %, provisional).
DEVIATION_WARNING = Decimal("0.005")

# Tolerancia al comparar: el ruido de coma flotante de Yahoo no es un reajuste.
ABSOLUTE_TOLERANCE = Decimal("0.000002")
RELATIVE_TOLERANCE = Decimal("0.000001")

Downloader = Callable[..., tuple[Any, str | None]]  # download(symbol, start=None) -> (DataFrame, divisa)

MODE_FULL = "completo"
MODE_INCREMENTAL = "incremental"
MODE_RESTATED = "reajuste"


class CotizacionDesconocida(Exception):
    """El símbolo no está dado de alta; hay que registrar el instrumento en el backend primero."""


@dataclass(frozen=True)
class CollectResult:
    symbol: str
    mode: str
    stored: int
    discarded_in_progress: int
    first_date: str | None
    last_date: str | None
    restated_reason: str | None = None
    deviation: Decimal | None = None
    warnings: tuple[str, ...] = ()


def _differs(stored: Decimal | None, fresh: Decimal | None) -> bool:
    if stored is None or fresh is None:
        return False
    return abs(stored - fresh) > max(ABSOLUTE_TOLERANCE, abs(fresh) * RELATIVE_TOLERANCE)


def restatement_reason(stored: list[store.PriceRow], fresh: list[store.PriceRow]) -> str | None:
    """Por qué hay que rehacer la serie, o ``None`` si lo guardado coincide con lo que devuelve la fuente.

    Se comparan el cierre y el cierre ajustado de los días que están en las dos partes. Si no hay ningún día
    en común no se puede comprobar nada, y se rehace por precaución.
    """
    fresh_by_date = {row.fecha: row for row in fresh}
    common = [row for row in stored if row.fecha in fresh_by_date]
    if not common:
        return "la fuente no devolvió ninguno de los últimos días guardados"
    for row in common:
        other = fresh_by_date[row.fecha]
        if _differs(row.cierre, other.cierre) or _differs(row.cierre_ajustado, other.cierre_ajustado):
            return f"el cierre del {row.fecha} ha cambiado en la fuente"
    return None


def collect(
    conn: psycopg.Connection,
    symbol: str,
    download: Downloader = download_history,
    now: datetime | None = None,
    *,
    full: bool = False,
) -> CollectResult:
    """Descarga ``symbol`` y guarda los cierres de sesiones completas.

    Con datos ya guardados y sin ``full``, pide solo desde unos días antes del último cierre guardado; si los
    días comunes difieren, rehace la serie con el histórico completo. Si algo falla, anota el error en
    ``cotizacion.ultimo_error`` y lo relanza.
    """
    cotizacion = store.find_cotizacion(conn, symbol)
    if cotizacion is None:
        raise CotizacionDesconocida(f"{symbol} no está dado de alta; regístralo en el backend antes de descargar")
    exchange = EXCHANGES.get(cotizacion.mercado)
    if exchange is None:
        raise ValueError(f"mercado desconocido para {symbol}: {cotizacion.mercado}")
    moment = now or datetime.now(UTC)

    def fetch(start: date | None) -> tuple[list[store.PriceRow], int]:
        frame, currency = download(symbol, start)
        if currency is not None and currency != EXPECTED_CURRENCY:
            raise ValueError(f"{symbol} cotiza en {currency}; CFinance solo admite {EXPECTED_CURRENCY}")
        complete = completed_sessions(frame, moment, exchange)
        return store.rows_from_frame(complete), len(frame) - len(complete)

    try:
        stored_tail = [] if full else store.last_rows(conn, cotizacion.id, CHECK_SESSIONS)
        reason: str | None = None
        if not stored_tail:
            mode = MODE_FULL
            rows, discarded = fetch(None)
            to_write = rows
        else:
            last_stored = stored_tail[0].fecha
            rows, discarded = fetch(last_stored - timedelta(days=OVERLAP_DAYS))
            reason = restatement_reason(stored_tail, rows)
            if reason is None:
                mode = MODE_INCREMENTAL
                to_write = [row for row in rows if row.fecha > last_stored]
            else:
                mode = MODE_RESTATED
                rows, discarded = fetch(None)
                to_write = rows
        if not rows:
            raise ValueError(f"{symbol}: Yahoo no devolvió ninguna sesión completa")

        store.upsert_prices(conn, cotizacion.id, to_write, source="yfinance")
        store.refresh_status(conn, cotizacion.id, error=None)
        deviation = store.refresh_backup_deviation(conn, cotizacion.isin)
        conn.commit()
    except Exception as error:
        conn.rollback()
        store.refresh_status(conn, cotizacion.id, error=f"{type(error).__name__}: {error}")
        conn.commit()
        raise

    warnings: list[str] = []
    if deviation is not None and deviation > DEVIATION_WARNING:
        warnings.append(
            f"la desviación media del respaldo frente a la referencia es {deviation * 100:.2f} % "
            f"(el aviso salta por encima del {DEVIATION_WARNING * 100:.1f} %)"
        )
    return CollectResult(
        symbol=symbol,
        mode=mode,
        stored=len(to_write),
        discarded_in_progress=discarded,
        first_date=to_write[0].fecha.isoformat() if to_write else None,
        last_date=to_write[-1].fecha.isoformat() if to_write else None,
        restated_reason=reason,
        deviation=deviation,
        warnings=tuple(warnings),
    )


def describe(result: CollectResult) -> str:
    """Una línea para la persona usuaria."""
    if result.mode == MODE_FULL:
        text = f"histórico completo, {result.stored} cierres ({result.first_date} a {result.last_date})"
    elif result.mode == MODE_RESTATED:
        text = (
            f"serie rehecha porque {result.restated_reason}: {result.stored} cierres "
            f"({result.first_date} a {result.last_date})"
        )
    elif result.stored:
        text = f"{result.stored} cierre(s) nuevo(s) ({result.first_date} a {result.last_date})"
    else:
        text = "al día, sin cierres nuevos"
    return f"{result.symbol}: {text}; {result.discarded_in_progress} barra(s) de sesión en curso descartada(s)"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Descarga precios de Yahoo Finance a la base de datos de CFinance.")
    parser.add_argument("symbols", nargs="*", help="símbolos ya dados de alta, por ejemplo VUAA.DE")
    parser.add_argument("--all", action="store_true", help="actualiza todos los símbolos dados de alta")
    parser.add_argument("--full", action="store_true", help="vuelve a descargar el histórico completo")
    parser.add_argument("--dsn", default=os.environ.get("CFINANCE_DSN", DEFAULT_DSN), help="cadena de conexión")
    args = parser.parse_args(argv)
    if not args.symbols and not args.all:
        parser.error("indica uno o más símbolos, o --all")

    failures = 0
    with psycopg.connect(args.dsn) as conn:
        symbols = store.all_symbols(conn) if args.all else args.symbols
        for symbol in symbols:
            try:
                result = collect(conn, symbol, full=args.full)
            except Exception as error:  # noqa: BLE001 - se informa y se sigue con el siguiente símbolo
                failures += 1
                print(f"{symbol}: ERROR {error}", file=sys.stderr)
                continue
            print(describe(result))
            for warning in result.warnings:
                print(f"{symbol}: AVISO {warning}", file=sys.stderr)
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
