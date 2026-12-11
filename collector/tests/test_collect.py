import re
from datetime import datetime
from decimal import Decimal
from pathlib import Path
from zoneinfo import ZoneInfo

import pandas as pd
import pytest

from cfinance_collector import store
from cfinance_collector.collect import CotizacionDesconocida, collect

BERLIN = ZoneInfo("Europe/Berlin")
AFTER_CLOSE = datetime(2026, 12, 11, 19, 0, tzinfo=BERLIN)
DURING_SESSION = datetime(2026, 12, 11, 16, 34, tzinfo=BERLIN)


def _history(rows: list[tuple[str, float, float]]) -> pd.DataFrame:
    index = pd.DatetimeIndex(pd.to_datetime([r[0] for r in rows]), tz="Europe/Berlin")
    return pd.DataFrame({"Close": [r[1] for r in rows], "Adj Close": [r[2] for r in rows]}, index=index)


def _downloader(frame: pd.DataFrame, currency: str | None = "EUR"):
    return lambda _symbol: (frame, currency)


@pytest.fixture
def cotizacion(db):
    db.execute(
        "INSERT INTO instrumento (isin, nombre, acumula) VALUES ('IE00BFMXXD54', 'Vanguard S&P 500 UCITS ETF', TRUE)"
    )
    db.execute(
        "INSERT INTO cotizacion (isin, rol, mercado, simbolo) VALUES ('IE00BFMXXD54', 'referencia', 'XETRA', 'VUAA.DE')"
    )
    db.commit()
    return store.find_cotizacion(db, "VUAA.DE")


def _prices(db):
    return db.execute("SELECT fecha, cierre, cierre_ajustado, fuente FROM precio_diario ORDER BY fecha").fetchall()


def test_collect_stores_completed_sessions_and_updates_status(db, cotizacion):
    frame = _history([("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)])

    result = collect(db, "VUAA.DE", _downloader(frame), now=AFTER_CLOSE)

    assert result.stored == 2
    assert [(str(r[0]), r[1], r[3]) for r in _prices(db)] == [
        ("2026-12-09", Decimal("105.250000"), "yfinance"),
        ("2026-12-10", Decimal("106.500000"), "yfinance"),
    ]
    status = db.execute(
        "SELECT primera_fecha, ultima_fecha, ultima_descarga_en IS NOT NULL, ultimo_error FROM cotizacion"
    ).fetchone()
    assert (str(status[0]), str(status[1]), status[2], status[3]) == ("2026-12-09", "2026-12-10", True, None)


def test_collect_discards_the_bar_of_a_session_still_in_progress(db, cotizacion):
    frame = _history([("2026-12-10", 106.5, 106.5), ("2026-12-11", 107.0, 107.0)])

    result = collect(db, "VUAA.DE", _downloader(frame), now=DURING_SESSION)

    assert result.stored == 1
    assert result.discarded_in_progress == 1
    assert [str(r[0]) for r in _prices(db)] == ["2026-12-10"]


def test_collect_twice_is_idempotent_and_overwrites_adjusted_close(db, cotizacion):
    first = _history([("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)])
    second = _history([("2026-12-09", 105.25, 104.0), ("2026-12-10", 106.5, 105.0)])

    collect(db, "VUAA.DE", _downloader(first), now=AFTER_CLOSE)
    collect(db, "VUAA.DE", _downloader(second), now=AFTER_CLOSE)

    rows = _prices(db)
    assert len(rows) == 2
    assert [r[2] for r in rows] == [Decimal("104.000000"), Decimal("105.000000")]


def test_bars_without_a_usable_close_are_skipped(db, cotizacion):
    frame = _history([("2026-12-08", float("nan"), float("nan")), ("2026-12-09", 105.25, 105.25)])

    result = collect(db, "VUAA.DE", _downloader(frame), now=AFTER_CLOSE)

    assert result.stored == 1
    assert [str(r[0]) for r in _prices(db)] == ["2026-12-09"]


def test_unknown_symbol_asks_for_the_instrument_to_be_registered(db):
    with pytest.raises(CotizacionDesconocida):
        collect(db, "NOPE.DE", _downloader(_history([])), now=AFTER_CLOSE)


def test_non_euro_currency_is_rejected_and_the_error_is_recorded(db, cotizacion):
    frame = _history([("2026-12-09", 105.25, 105.25)])

    with pytest.raises(ValueError, match="USD"):
        collect(db, "VUAA.DE", _downloader(frame, currency="USD"), now=AFTER_CLOSE)

    assert _prices(db) == []
    error = db.execute("SELECT ultimo_error FROM cotizacion").fetchone()[0]
    assert error is not None and "USD" in error


def test_download_failure_is_recorded_in_the_status(db, cotizacion):
    def failing(_symbol):
        raise RuntimeError("429 Too Many Requests")

    with pytest.raises(RuntimeError):
        collect(db, "VUAA.DE", failing, now=AFTER_CLOSE)

    error = db.execute("SELECT ultimo_error FROM cotizacion").fetchone()[0]
    assert "429" in error


def test_the_collector_only_writes_to_price_and_quote_tables():
    source = (Path(store.__file__)).read_text(encoding="utf-8")
    written = set(re.findall(r"(?:INSERT INTO|(?<!DO )UPDATE|DELETE FROM)\s+(\w+)", source))

    assert written <= {"precio_diario", "cotizacion"}
    assert written == {"precio_diario", "cotizacion"}
