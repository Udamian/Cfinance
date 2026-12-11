"""Escritura en la base de datos.

Regla del proyecto (documento v2.0, sección 7.6): el recolector escribe solo en ``precio_diario`` y
``cotizacion`` (precios y estado de descarga) y nunca en las demás tablas. ``CONTRACT`` lista lo que
el recolector necesita del esquema; una prueba lo comprueba contra la migración del backend.
"""

from __future__ import annotations

from collections.abc import Iterable
from dataclasses import dataclass
from datetime import date
from decimal import Decimal
from typing import Any

import psycopg

# tabla -> columnas que el recolector lee o escribe
CONTRACT: dict[str, frozenset[str]] = {
    "cotizacion": frozenset(
        {"id", "simbolo", "mercado", "divisa", "primera_fecha", "ultima_fecha", "ultima_descarga_en", "ultimo_error"}
    ),
    "precio_diario": frozenset({"cotizacion_id", "fecha", "cierre", "cierre_ajustado", "fuente", "descargado_en"}),
}

PRICE_QUANTUM = Decimal("0.000001")


@dataclass(frozen=True)
class Cotizacion:
    id: int
    simbolo: str
    mercado: str
    divisa: str


@dataclass(frozen=True)
class PriceRow:
    fecha: date
    cierre: Decimal
    cierre_ajustado: Decimal | None


def _to_decimal(value: Any) -> Decimal | None:
    """Convierte un número de pandas a Decimal con 6 decimales; ``None`` si falta o no es finito."""
    if value is None:
        return None
    text = str(value)
    if text.lower() in {"nan", "none", "inf", "-inf"}:
        return None
    return Decimal(text).quantize(PRICE_QUANTUM)


def rows_from_frame(frame: Any) -> list[PriceRow]:
    """Filas de ``precio_diario`` a partir de un histórico de yfinance.

    Se omiten las barras sin cierre o con cierre menor o igual que cero, que la base rechazaría.
    """
    rows: list[PriceRow] = []
    has_adjusted = "Adj Close" in frame.columns
    for index_value, record in frame.iterrows():
        close = _to_decimal(record["Close"])
        if close is None or close <= 0:
            continue
        adjusted = _to_decimal(record["Adj Close"]) if has_adjusted else None
        if adjusted is not None and adjusted <= 0:
            adjusted = None
        rows.append(PriceRow(fecha=index_value.date(), cierre=close, cierre_ajustado=adjusted))
    return rows


def find_cotizacion(conn: psycopg.Connection, symbol: str) -> Cotizacion | None:
    row = conn.execute(
        "SELECT id, simbolo, mercado, divisa FROM cotizacion WHERE simbolo = %s", (symbol,)
    ).fetchone()
    return Cotizacion(*row) if row else None


def upsert_prices(conn: psycopg.Connection, cotizacion_id: int, rows: Iterable[PriceRow], source: str) -> int:
    """Inserta o actualiza cierres. Un reajuste retroactivo sobrescribe el valor anterior."""
    params = [(cotizacion_id, r.fecha, r.cierre, r.cierre_ajustado, source) for r in rows]
    if not params:
        return 0
    with conn.cursor() as cursor:
        cursor.executemany(
            """
            INSERT INTO precio_diario (cotizacion_id, fecha, cierre, cierre_ajustado, fuente)
            VALUES (%s, %s, %s, %s, %s)
            ON CONFLICT (cotizacion_id, fecha) DO UPDATE
               SET cierre = EXCLUDED.cierre,
                   cierre_ajustado = EXCLUDED.cierre_ajustado,
                   fuente = EXCLUDED.fuente,
                   descargado_en = now()
            """,
            params,
        )
    return len(params)


def refresh_status(conn: psycopg.Connection, cotizacion_id: int, error: str | None) -> None:
    """Actualiza el estado de la última descarga y el rango de fechas guardado."""
    conn.execute(
        """
        UPDATE cotizacion c
           SET primera_fecha = r.primera,
               ultima_fecha = r.ultima,
               ultima_descarga_en = now(),
               ultimo_error = %s
          FROM (SELECT min(fecha) AS primera, max(fecha) AS ultima
                  FROM precio_diario WHERE cotizacion_id = %s) r
         WHERE c.id = %s
        """,
        (error, cotizacion_id, cotizacion_id),
    )
