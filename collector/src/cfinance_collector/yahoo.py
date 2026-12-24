"""Acceso a Yahoo Finance mediante yfinance. Es el único módulo que importa yfinance.

Documento v2.0, sección 7.6: ritmo bajo (como máximo 2 peticiones por segundo) y reintentos espaciados ante
un 429. Las dos cosas están aquí y reciben el reloj y la espera por parámetro para probarlas sin esperar.
"""

from __future__ import annotations

import time
from collections.abc import Callable
from datetime import date
from typing import Any, TypeVar

from cfinance_collector.certificates import ensure_ascii_ca_bundle

MIN_INTERVAL_SECONDS = 0.5
RETRY_DELAYS = (2.0, 5.0, 15.0)

T = TypeVar("T")


def is_rate_limited(error: Exception) -> bool:
    """Verdadero si el error parece un límite de peticiones de Yahoo (429)."""
    text = f"{type(error).__name__} {error}"
    return "RateLimit" in text or "429" in text or "Too Many Requests" in text


def call_with_retries(
    call: Callable[[], T],
    *,
    delays: tuple[float, ...] = RETRY_DELAYS,
    sleep: Callable[[float], None] = time.sleep,
    retryable: Callable[[Exception], bool] = is_rate_limited,
) -> T:
    """Ejecuta ``call``; si falla por límite de peticiones espera y reintenta, una vez por cada espera de ``delays``.

    El último intento no se captura: si también falla, el error llega a quien llama. Cualquier otro error
    se relanza sin reintentar.
    """
    for delay in delays:
        try:
            return call()
        except Exception as error:  # noqa: BLE001 - se decide abajo si es reintentable
            if not retryable(error):
                raise
            sleep(delay)
    return call()


class Pacer:
    """Garantiza un intervalo mínimo entre peticiones."""

    def __init__(
        self,
        min_interval: float = MIN_INTERVAL_SECONDS,
        clock: Callable[[], float] = time.monotonic,
        sleep: Callable[[float], None] = time.sleep,
    ) -> None:
        self._min_interval = min_interval
        self._clock = clock
        self._sleep = sleep
        self._last: float | None = None

    def wait(self) -> None:
        if self._last is not None:
            elapsed = self._clock() - self._last
            if elapsed < self._min_interval:
                self._sleep(self._min_interval - elapsed)
        self._last = self._clock()


_PACER = Pacer()


def download_history(symbol: str, start: date | None = None) -> tuple[Any, str | None]:
    """Descarga el histórico diario de un símbolo: completo si ``start`` es ``None`` y, si no, desde esa fecha.

    Devuelve ``(DataFrame, divisa)``. El ``DataFrame`` tiene un índice de fechas y las columnas
    ``Close`` (cierre de la sesión) y ``Adj Close`` (cierre ajustado). La divisa sale de los
    metadatos de Yahoo y puede ser ``None``.
    """

    def request() -> tuple[Any, str | None]:
        ensure_ascii_ca_bundle()  # antes de importar yfinance
        import yfinance as yf

        _PACER.wait()
        ticker = yf.Ticker(symbol)
        if start is None:
            frame = ticker.history(period="max", interval="1d", auto_adjust=False)
        else:
            frame = ticker.history(start=start.isoformat(), interval="1d", auto_adjust=False)
        metadata = ticker.history_metadata or {}
        return frame, metadata.get("currency")

    return call_with_retries(request)
