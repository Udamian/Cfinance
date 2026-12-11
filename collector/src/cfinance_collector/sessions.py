"""Sesiones completas: solo se guardan cierres de sesiones ya terminadas.

Mientras la bolsa está abierta, Yahoo devuelve para el día en curso una barra cuyo «cierre» es el
último precio negociado, no un cierre. Guardarla falsearía los análisis y, además, la siguiente
descarga la sobrescribiría. Por eso se descarta toda barra posterior al último cierre completo.
"""

from __future__ import annotations

from dataclasses import dataclass
from datetime import date, datetime, time, timedelta
from typing import Any
from zoneinfo import ZoneInfo

# Yahoo publica los datos con retraso; el margen evita tomar la barra justo al cerrar la sesión.
SETTLE_MARGIN = timedelta(minutes=30)


@dataclass(frozen=True)
class Exchange:
    name: str
    timezone: str
    close: time


XETRA = Exchange("XETRA", "Europe/Berlin", time(17, 30))
MILAN = Exchange("MILAN", "Europe/Rome", time(17, 35))
EXCHANGES: dict[str, Exchange] = {e.name: e for e in (XETRA, MILAN)}


def last_complete_date(now: datetime, exchange: Exchange) -> date:
    """Última fecha cuya sesión ya ha terminado y está asentada en ``exchange``."""
    if now.tzinfo is None:
        raise ValueError("now debe llevar zona horaria")
    local_now = now.astimezone(ZoneInfo(exchange.timezone))
    settled_at = datetime.combine(local_now.date(), exchange.close, tzinfo=local_now.tzinfo) + SETTLE_MARGIN
    return local_now.date() if local_now >= settled_at else local_now.date() - timedelta(days=1)


def completed_sessions(frame: Any, now: datetime, exchange: Exchange) -> Any:
    """Devuelve ``frame`` sin las barras de sesiones que aún no han terminado."""
    limit = last_complete_date(now, exchange)
    keep = [index_value.date() <= limit for index_value in frame.index]
    return frame[keep]
