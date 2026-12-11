import json

import pandas as pd

from cfinance_collector import check_symbols
from cfinance_collector.check_symbols import SymbolReport, format_table, summarize


def _frame(dates: list[str]) -> pd.DataFrame:
    index = pd.DatetimeIndex(pd.to_datetime(dates), tz="Europe/Berlin")
    return pd.DataFrame({"Close": [100.0 + i for i in range(len(dates))]}, index=index)


def test_summarize_reports_first_last_rows_and_largest_gap():
    frame = _frame(["2024-12-30", "2024-12-31", "2025-01-03", "2025-01-06"])

    report = summarize("VUAA.DE", frame, "EUR")

    assert report.ok
    assert report.first_date == "2024-12-30"
    assert report.last_date == "2025-01-06"
    assert report.rows == 4
    assert report.currency == "EUR"
    assert report.max_gap_days == 3
    assert report.is_eur


def test_summarize_sorts_dates_before_measuring_gaps():
    frame = _frame(["2025-01-06", "2024-12-30"])

    report = summarize("X.DE", frame, "EUR")

    assert report.first_date == "2024-12-30"
    assert report.max_gap_days == 7


def test_summarize_single_row_has_no_gap():
    report = summarize("X.DE", _frame(["2025-01-02"]), "EUR")

    assert report.rows == 1
    assert report.max_gap_days == 0


def test_summarize_empty_frame_is_an_error():
    report = summarize("NOPE.DE", _frame([]), None)

    assert not report.ok
    assert report.error == "sin datos"


def test_non_euro_currency_is_flagged():
    report = summarize("VUAA.L", _frame(["2024-01-02"]), "USD")

    assert report.ok
    assert not report.is_eur
    assert "NO VÁLIDO" in format_table([report])


def test_format_table_has_one_row_per_symbol_plus_header():
    reports = [
        summarize("A.DE", _frame(["2024-01-02", "2024-01-03"]), "EUR"),
        SymbolReport(symbol="B.DE", ok=False, error="sin datos"),
    ]

    table = format_table(reports).splitlines()

    assert len(table) == 4
    assert table[2].startswith("A.DE")
    assert "sin datos" in table[3]


def test_run_writes_json_and_survives_a_failing_symbol(tmp_path, monkeypatch):
    def fake_fetch(symbol: str) -> SymbolReport:
        if symbol == "BAD.DE":
            return SymbolReport(symbol=symbol, ok=False, error="RuntimeError: 429")
        return summarize(symbol, _frame(["2024-01-02"]), "EUR")

    monkeypatch.setattr(check_symbols, "fetch", fake_fetch)
    out = tmp_path / "out" / "result.json"

    reports = check_symbols.run(["A.DE", "BAD.DE"], pause_seconds=0, out_path=out)

    assert [r.symbol for r in reports] == ["A.DE", "BAD.DE"]
    saved = json.loads(out.read_text(encoding="utf-8"))
    assert saved[0]["is_eur"] is True
    assert saved[1]["error"] == "RuntimeError: 429"


def test_fetch_returns_error_report_instead_of_raising(monkeypatch):
    import sys
    import types

    broken = types.ModuleType("yfinance")

    def boom(_symbol):
        raise RuntimeError("Too Many Requests")

    broken.Ticker = boom
    monkeypatch.setitem(sys.modules, "yfinance", broken)

    report = check_symbols.fetch("VUAA.DE")

    assert not report.ok
    assert "Too Many Requests" in (report.error or "")
