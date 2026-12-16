import re
from datetime import date, datetime
from decimal import Decimal
from pathlib import Path
from zoneinfo import ZoneInfo

import pandas as pd
import pytest

from cfinance_collector import store
from cfinance_collector.collect import CotizacionDesconocida, collect, describe

BERLIN = ZoneInfo("Europe/Berlin")
AFTER_CLOSE = datetime(2026, 12, 11, 19, 0, tzinfo=BERLIN)
DURING_SESSION = datetime(2026, 12, 11, 16, 34, tzinfo=BERLIN)


def _history(rows: list[tuple[str, float, float]]) -> pd.DataFrame:
    index = pd.DatetimeIndex(pd.to_datetime([r[0] for r in rows]), tz="Europe/Berlin")
    return pd.DataFrame({"Close": [r[1] for r in rows], "Adj Close": [r[2] for r in rows]}, index=index)


def _downloader(frame: pd.DataFrame, currency: str | None = "EUR", calls: list | None = None):
    """Un descargador falso: devuelve ``frame`` (recortado desde ``start`` si se pide) y anota cada petición."""

    def download(_symbol, start=None):
        if calls is not None:
            calls.append(start)
        if start is None:
            return frame, currency
        return frame[[stamp.date() >= start for stamp in frame.index]], currency

    return download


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
    def failing(_symbol, _start=None):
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


# ---- modo incremental, reajustes y respaldo (documento v2.0, secciones 7.5 y 7.6) ---------------------------


def _prices_by_date(db):
    return {str(r[0]): (r[1], r[2]) for r in _prices(db)}


def test_the_first_download_is_the_full_history_and_the_next_asks_only_for_what_is_new(db, cotizacion):
    calls: list = []
    first = _history([("2026-12-08", 104.0, 104.0), ("2026-12-09", 105.25, 105.25)])
    second = _history(
        [("2026-12-08", 104.0, 104.0), ("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)]
    )

    r1 = collect(db, "VUAA.DE", _downloader(first, calls=calls), now=AFTER_CLOSE)
    r2 = collect(db, "VUAA.DE", _downloader(second, calls=calls), now=AFTER_CLOSE)

    assert (r1.mode, r1.stored) == ("completo", 2)
    assert (r2.mode, r2.stored) == ("incremental", 1)
    assert (r2.first_date, r2.last_date) == ("2026-12-10", "2026-12-10")
    # Segunda petición: desde 10 días antes del último cierre guardado (2026-12-09).
    assert calls == [None, date(2026, 11, 29)]
    assert sorted(_prices_by_date(db)) == ["2026-12-08", "2026-12-09", "2026-12-10"]
    status = db.execute("SELECT primera_fecha, ultima_fecha FROM cotizacion").fetchone()
    assert (str(status[0]), str(status[1])) == ("2026-12-08", "2026-12-10")


def test_an_incremental_run_does_not_rewrite_what_was_already_stored(db, cotizacion):
    first = _history([("2026-12-09", 105.25, 105.25)])
    second = _history([("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)])
    collect(db, "VUAA.DE", _downloader(first), now=AFTER_CLOSE)
    before = db.execute("SELECT descargado_en FROM precio_diario WHERE fecha = '2026-12-09'").fetchone()[0]

    collect(db, "VUAA.DE", _downloader(second), now=AFTER_CLOSE)

    after = db.execute("SELECT descargado_en FROM precio_diario WHERE fecha = '2026-12-09'").fetchone()[0]
    assert before == after


def test_a_run_with_nothing_new_is_up_to_date_and_not_an_error(db, cotizacion):
    frame = _history([("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)])
    collect(db, "VUAA.DE", _downloader(frame), now=AFTER_CLOSE)

    result = collect(db, "VUAA.DE", _downloader(frame), now=AFTER_CLOSE)

    assert (result.mode, result.stored, result.first_date, result.last_date) == ("incremental", 0, None, None)
    assert db.execute("SELECT ultimo_error FROM cotizacion").fetchone()[0] is None
    assert "al día" in describe(result)


def test_a_restated_adjusted_close_rebuilds_the_whole_series(db, cotizacion):
    calls: list = []
    old = _history([("2026-12-07", 100.0, 100.0), ("2026-12-08", 104.0, 104.0), ("2026-12-09", 105.0, 105.0)])
    # Un dividendo reajusta hacia atrás todo el cierre ajustado, también los días que no se vuelven a pedir.
    restated = _history([("2026-12-07", 100.0, 98.0), ("2026-12-08", 104.0, 101.92), ("2026-12-09", 105.0, 102.9),
                         ("2026-12-10", 106.0, 103.88)])
    collect(db, "VUAA.DE", _downloader(old), now=AFTER_CLOSE)

    result = collect(db, "VUAA.DE", _downloader(restated, calls=calls), now=AFTER_CLOSE)

    assert result.mode == "reajuste"
    assert "2026-12-09" in result.restated_reason
    assert result.stored == 4
    assert calls == [date(2026, 11, 29), None]
    assert _prices_by_date(db)["2026-12-07"][1] == Decimal("98.000000")


def test_a_restated_close_such_as_a_split_also_rebuilds_the_series(db, cotizacion):
    old = _history([("2026-12-08", 200.0, 200.0), ("2026-12-09", 210.0, 210.0)])
    split = _history([("2026-12-08", 100.0, 100.0), ("2026-12-09", 105.0, 105.0), ("2026-12-10", 106.0, 106.0)])
    collect(db, "VUAA.DE", _downloader(old), now=AFTER_CLOSE)

    result = collect(db, "VUAA.DE", _downloader(split), now=AFTER_CLOSE)

    assert result.mode == "reajuste"
    assert _prices_by_date(db)["2026-12-08"][0] == Decimal("100.000000")


def test_floating_point_noise_is_not_a_restatement(db, cotizacion):
    old = _history([("2026-12-09", 105.25, 105.25)])
    noisy = _history([("2026-12-09", 105.2500004, 105.2499996), ("2026-12-10", 106.5, 106.5)])
    collect(db, "VUAA.DE", _downloader(old), now=AFTER_CLOSE)

    result = collect(db, "VUAA.DE", _downloader(noisy), now=AFTER_CLOSE)

    assert result.mode == "incremental"


def test_if_the_source_returns_none_of_the_stored_days_the_series_is_rebuilt(db, cotizacion):
    old = _history([("2026-11-02", 100.0, 100.0)])
    new = _history([("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)])
    collect(db, "VUAA.DE", _downloader(old), now=AFTER_CLOSE)

    result = collect(db, "VUAA.DE", _downloader(new), now=AFTER_CLOSE)

    assert result.mode == "reajuste"
    assert "ninguno de los últimos días" in result.restated_reason


def test_full_forces_the_whole_history(db, cotizacion):
    calls: list = []
    frame = _history([("2026-12-09", 105.25, 105.25), ("2026-12-10", 106.5, 106.5)])
    collect(db, "VUAA.DE", _downloader(frame), now=AFTER_CLOSE)

    result = collect(db, "VUAA.DE", _downloader(frame, calls=calls), now=AFTER_CLOSE, full=True)

    assert result.mode == "completo"
    assert calls == [None]


def test_an_incremental_run_without_any_session_records_the_error(db, cotizacion):
    old = _history([("2026-12-09", 105.25, 105.25)])
    collect(db, "VUAA.DE", _downloader(old), now=AFTER_CLOSE)

    with pytest.raises(ValueError, match="ninguna sesión completa"):
        collect(db, "VUAA.DE", _downloader(_history([])), now=AFTER_CLOSE)

    assert "ninguna sesión completa" in db.execute("SELECT ultimo_error FROM cotizacion").fetchone()[0]
    assert len(_prices(db)) == 1


@pytest.fixture
def with_backup(db, cotizacion):
    db.execute(
        "INSERT INTO cotizacion (isin, rol, mercado, simbolo) VALUES ('IE00BFMXXD54', 'respaldo', 'MILAN', 'VUAA.MI')"
    )
    db.commit()


def _deviation(db):
    return db.execute("SELECT desviacion_media FROM cotizacion WHERE rol = 'respaldo'").fetchone()[0]


def test_the_backup_deviation_is_the_mean_relative_gap_over_the_common_days(db, with_backup):
    reference = _history([("2026-12-09", 100.0, 100.0), ("2026-12-10", 100.0, 100.0)])
    backup = _history([("2026-12-08", 90.0, 90.0), ("2026-12-09", 100.5, 100.5), ("2026-12-10", 99.0, 99.0)])

    collect(db, "VUAA.DE", _downloader(reference), now=AFTER_CLOSE)
    result = collect(db, "VUAA.MI", _downloader(backup), now=AFTER_CLOSE)

    # 12-09: |100,5 - 100| / 100 = 0,005; 12-10: |99 - 100| / 100 = 0,01; media 0,0075. El 12-08 no cuenta.
    assert _deviation(db) == Decimal("0.00750000")
    assert result.deviation == Decimal("0.00750000")
    assert len(result.warnings) == 1 and "0.75 %" in result.warnings[0].replace(",", ".")


def test_a_small_deviation_does_not_warn(db, with_backup):
    reference = _history([("2026-12-09", 100.0, 100.0)])
    backup = _history([("2026-12-09", 100.2, 100.2)])

    collect(db, "VUAA.DE", _downloader(reference), now=AFTER_CLOSE)
    result = collect(db, "VUAA.MI", _downloader(backup), now=AFTER_CLOSE)

    assert result.deviation == Decimal("0.00200000")
    assert result.warnings == ()


def test_collecting_the_reference_again_refreshes_the_backup_deviation(db, with_backup):
    backup = _history([("2026-12-09", 101.0, 101.0)])
    collect(db, "VUAA.MI", _downloader(backup), now=AFTER_CLOSE)
    assert _deviation(db) is None                                   # aún no hay referencia en común

    collect(db, "VUAA.DE", _downloader(_history([("2026-12-09", 100.0, 100.0)])), now=AFTER_CLOSE)

    assert _deviation(db) == Decimal("0.01000000")


def test_a_reference_without_backup_has_no_deviation(db, cotizacion):
    result = collect(db, "VUAA.DE", _downloader(_history([("2026-12-09", 100.0, 100.0)])), now=AFTER_CLOSE)

    assert result.deviation is None


def test_all_symbols_lists_the_reference_before_the_backup(db, with_backup):
    assert store.all_symbols(db) == ["VUAA.DE", "VUAA.MI"]
