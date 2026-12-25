"""Precios **inventados** para probar el exportador de la demo contra el backend real (solo en CI).

Rellena todos los listados del catálogo con un paseo aleatorio reproducible. No son datos de mercado.
"""

from __future__ import annotations

import os
import random
from datetime import date, timedelta
from decimal import Decimal

import psycopg

from cfinance_collector import store

FIRST_DAY = date(2019, 6, 3)


def weekdays(start: date, end: date):
    day = start
    while day <= end:
        if day.weekday() < 5:
            yield day
        day += timedelta(days=1)


def main() -> None:
    dsn = os.environ["CFINANCE_DSN"]
    end = date.today() - timedelta(days=1)
    with psycopg.connect(dsn) as conn:
        listings = conn.execute(
            "SELECT c.id, c.isin, i.fecha_lanzamiento FROM cotizacion c JOIN instrumento i USING (isin) "
            "ORDER BY c.isin, c.rol"
        ).fetchall()
        if not listings:
            raise SystemExit("No hay listados: ¿ha cargado el backend el catálogo?")
        for listing_id, isin, launch in listings:
            # Misma semilla para la referencia y el respaldo: series casi iguales, como en la realidad.
            walk = random.Random(isin)
            price = walk.uniform(20, 120)
            rows = []
            for day in weekdays(max(FIRST_DAY, launch or FIRST_DAY), end):
                price *= 1 + walk.gauss(0.0004, 0.009)
                close = Decimal(f"{price:.4f}")
                rows.append(store.PriceRow(fecha=day, cierre=close, cierre_ajustado=close))
            # La columna solo admite «yfinance» o «csv»; lo inventado entra como «csv».
            store.upsert_prices(conn, listing_id, rows, "csv")
            store.refresh_status(conn, listing_id, None)
        print(f"Precios inventados para {len(listings)} listados, hasta {end}.")


if __name__ == "__main__":
    main()
