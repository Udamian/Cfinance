"""Descarga de precios de un símbolo y escritura en la base de datos (fase 1: histórico completo)."""

from __future__ import annotations

import argparse
import os
import sys
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import Any

import psycopg

from cfinance_collector import store
from cfinance_collector.sessions import EXCHANGES, completed_sessions
from cfinance_collector.yahoo import download_history

DEFAULT_DSN = "postgresql://cfinance:cfinance@127.0.0.1:5432/cfinance"
EXPECTED_CURRENCY = "EUR"

Downloader = Callable[[str], tuple[Any, str | None]]


class CotizacionDesconocida(Exception):
    """El símbolo no está dado de alta; hay que registrar el instrumento en el backend primero."""


@dataclass(frozen=True)
class CollectResult:
    symbol: str
    stored: int
    discarded_in_progress: int
    first_date: str | None
    last_date: str | None


def collect(
    conn: psycopg.Connection,
    symbol: str,
    download: Downloader = download_history,
    now: datetime | None = None,
) -> CollectResult:
    """Descarga el histórico de ``symbol`` y guarda los cierres de sesiones completas.

    Si algo falla, anota el error en ``cotizacion.ultimo_error`` y lo relanza.
    """
    cotizacion = store.find_cotizacion(conn, symbol)
    if cotizacion is None:
        raise CotizacionDesconocida(f"{symbol} no está dado de alta; regístralo en el backend antes de descargar")
    exchange = EXCHANGES.get(cotizacion.mercado)
    if exchange is None:
        raise ValueError(f"mercado desconocido para {symbol}: {cotizacion.mercado}")

    try:
        frame, currency = download(symbol)
        if currency is not None and currency != EXPECTED_CURRENCY:
            raise ValueError(f"{symbol} cotiza en {currency}; CFinance solo admite {EXPECTED_CURRENCY}")
        complete = completed_sessions(frame, now or datetime.now(UTC), exchange)
        rows = store.rows_from_frame(complete)
        if not rows:
            raise ValueError(f"{symbol}: Yahoo no devolvió ninguna sesión completa")
        store.upsert_prices(conn, cotizacion.id, rows, source="yfinance")
        store.refresh_status(conn, cotizacion.id, error=None)
        conn.commit()
    except Exception as error:
        conn.rollback()
        store.refresh_status(conn, cotizacion.id, error=f"{type(error).__name__}: {error}")
        conn.commit()
        raise

    return CollectResult(
        symbol=symbol,
        stored=len(rows),
        discarded_in_progress=len(frame) - len(complete),
        first_date=rows[0].fecha.isoformat(),
        last_date=rows[-1].fecha.isoformat(),
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Descarga precios de Yahoo Finance a la base de datos de CFinance.")
    parser.add_argument("symbols", nargs="+", help="símbolos ya dados de alta, por ejemplo VUAA.DE")
    parser.add_argument("--dsn", default=os.environ.get("CFINANCE_DSN", DEFAULT_DSN), help="cadena de conexión")
    args = parser.parse_args(argv)

    failures = 0
    with psycopg.connect(args.dsn) as conn:
        for symbol in args.symbols:
            try:
                result = collect(conn, symbol)
            except Exception as error:  # noqa: BLE001 - se informa y se sigue con el siguiente símbolo
                failures += 1
                print(f"{symbol}: ERROR {error}", file=sys.stderr)
                continue
            print(
                f"{symbol}: {result.stored} cierres ({result.first_date} a {result.last_date}); "
                f"{result.discarded_in_progress} barra(s) de sesión en curso descartada(s)"
            )
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
