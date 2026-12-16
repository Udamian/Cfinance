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
        {
            "id",
            "isin",
            "rol",
            "simbolo",
            "mercado",
            "divisa",
            "primera_fecha",
            "ultima_fecha",
            "ultima_descarga_en",
            "ultimo_error",
            "desviacion_media",
        }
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
    isin: str
    rol: str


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
        "SELECT id, simbolo, mercado, divisa, isin, rol FROM cotizacion WHERE simbolo = %s", (symbol,)
    ).fetchone()
    return Cotizacion(*row) if row else None


def all_symbols(conn: psycopg.Connection) -> list[str]:
    """Todos los símbolos dados de alta, con la referencia de cada instrumento antes que su respaldo."""
    rows = conn.execute(
        "SELECT simbolo FROM cotizacion ORDER BY isin, CASE rol WHEN 'referencia' THEN 0 ELSE 1 END"
    ).fetchall()
    return [r[0] for r in rows]


def last_rows(conn: psycopg.Connection, cotizacion_id: int, count: int) -> list[PriceRow]:
    """Los últimos ``count`` cierres guardados, del más reciente al más antiguo."""
    rows = conn.execute(
        "SELECT fecha, cierre, cierre_ajustado FROM precio_diario WHERE cotizacion_id = %s "
        "ORDER BY fecha DESC LIMIT %s",
        (cotizacion_id, count),
    ).fetchall()
    return [PriceRow(fecha=r[0], cierre=r[1], cierre_ajustado=r[2]) for r in rows]


DEVIATION_QUANTUM = Decimal("0.00000001")


def refresh_backup_deviation(conn: psycopg.Connection, isin: str) -> Decimal | None:
    """Recalcula la desviación media del respaldo de ``isin`` frente a su referencia y la guarda.

    Es la media de ``|respaldo - referencia| / referencia`` en los días en que existen las dos series
    (documento v2.0, sección 7.5), como fracción. Devuelve ``None`` si el instrumento no tiene respaldo o
    las series no tienen ningún día en común (y entonces deja la columna vacía).
    """
    backup = conn.execute("SELECT id FROM cotizacion WHERE isin = %s AND rol = 'respaldo'", (isin,)).fetchone()
    if backup is None:
        return None
    average = conn.execute(
        """
        SELECT avg(abs(b.cierre - r.cierre) / r.cierre)
          FROM precio_diario b
          JOIN cotizacion c ON c.isin = %s AND c.rol = 'referencia'
          JOIN precio_diario r ON r.cotizacion_id = c.id AND r.fecha = b.fecha
         WHERE b.cotizacion_id = %s
        """,
        (isin, backup[0]),
    ).fetchone()[0]
    deviation = None if average is None else Decimal(average).quantize(DEVIATION_QUANTUM)
    conn.execute("UPDATE cotizacion SET desviacion_media = %s WHERE id = %s", (deviation, backup[0]))
    return deviation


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
