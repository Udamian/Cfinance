"""Acceso a Yahoo Finance mediante yfinance. Es el único módulo que importa yfinance."""

from __future__ import annotations

from typing import Any


def download_history(symbol: str) -> tuple[Any, str | None]:
    """Descarga el histórico diario completo de un símbolo.

    Devuelve ``(DataFrame, divisa)``. El ``DataFrame`` tiene un índice de fechas y las columnas
    ``Close`` (cierre de la sesión) y ``Adj Close`` (cierre ajustado). La divisa sale de los
    metadatos de Yahoo y puede ser ``None``.
    """
    import yfinance as yf

    ticker = yf.Ticker(symbol)
    frame = ticker.history(period="max", interval="1d", auto_adjust=False)
    metadata = ticker.history_metadata or {}
    return frame, metadata.get("currency")
