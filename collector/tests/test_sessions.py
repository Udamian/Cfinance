from datetime import date, datetime
from zoneinfo import ZoneInfo

import pandas as pd
import pytest

from cfinance_collector.sessions import MILAN, XETRA, completed_sessions, last_complete_date

BERLIN = ZoneInfo("Europe/Berlin")
ROME = ZoneInfo("Europe/Rome")


def _frame(dates: list[str]) -> pd.DataFrame:
    index = pd.DatetimeIndex(pd.to_datetime(dates), tz="Europe/Berlin")
    return pd.DataFrame({"Close": [100.0] * len(dates)}, index=index)


def test_during_the_session_today_is_not_complete():
    now = datetime(2026, 12, 11, 16, 34, tzinfo=BERLIN)  # el momento de tu comprobación

    assert last_complete_date(now, XETRA) == date(2026, 12, 10)


def test_right_after_the_close_it_is_still_not_settled():
    now = datetime(2026, 12, 11, 17, 45, tzinfo=BERLIN)  # 17:30 de cierre + 30 min de margen = 18:00

    assert last_complete_date(now, XETRA) == date(2026, 12, 10)


def test_after_the_settle_margin_today_is_complete():
    now = datetime(2026, 12, 11, 18, 0, tzinfo=BERLIN)

    assert last_complete_date(now, XETRA) == date(2026, 12, 11)


def test_time_zone_of_the_clock_does_not_matter():
    utc_now = datetime(2026, 12, 11, 15, 34, tzinfo=ZoneInfo("UTC"))  # 16:34 en Berlín

    assert last_complete_date(utc_now, XETRA) == date(2026, 12, 10)


def test_milan_closes_five_minutes_later_than_xetra():
    now = datetime(2026, 12, 11, 18, 3, tzinfo=ROME)

    assert last_complete_date(now, MILAN) == date(2026, 12, 10)
    assert last_complete_date(datetime(2026, 12, 11, 18, 5, tzinfo=ROME), MILAN) == date(2026, 12, 11)


def test_naive_clock_is_rejected():
    with pytest.raises(ValueError):
        last_complete_date(datetime(2026, 12, 11, 12, 0), XETRA)


def test_completed_sessions_drops_the_bar_in_progress():
    frame = _frame(["2026-12-09", "2026-12-10", "2026-12-11"])
    now = datetime(2026, 12, 11, 16, 34, tzinfo=BERLIN)

    kept = completed_sessions(frame, now, XETRA)

    assert [d.date().isoformat() for d in kept.index] == ["2026-12-09", "2026-12-10"]


def test_completed_sessions_keeps_everything_after_the_settle():
    frame = _frame(["2026-12-10", "2026-12-11"])
    now = datetime(2026, 12, 11, 19, 0, tzinfo=BERLIN)

    assert len(completed_sessions(frame, now, XETRA)) == 2
