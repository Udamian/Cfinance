"""Exportador de la demo: semilla, cartera ficticia y guarda de privacidad. No necesita base de datos ni red."""

from __future__ import annotations

import copy
import json
from datetime import date
from decimal import Decimal

import pytest

from cfinance_collector import demo

VUAA = "IE00BFMXXD54"
MINE = "IE00B4L5Y983"
PRIVATE = "IE0000000001"


class FakeApi:
    """La API local en memoria: lo justo para el exportador."""

    def __init__(self, close: float = 80.0):
        self.close = close
        self.portfolios: list[dict] = []
        self.trades: dict[int, list[dict]] = {}
        self.cash: dict[int, list[dict]] = {}
        self.posted: list[dict] = []

    def restore(self, backup: dict) -> demo.Reply:
        self.posted.append(backup)
        pid = len(self.portfolios) + 1
        self.portfolios.append({"id": pid, **backup["portfolio"]})
        self.trades[pid] = [
            {**t, "id": i, "portfolioId": pid, "type": t["type"].upper()} for i, t in enumerate(backup["trades"], 1)
        ]
        self.cash[pid] = [{**c, "id": i, "portfolioId": pid} for i, c in enumerate(backup["cash"], 1)]
        return demo.Reply(201, {"portfolio": self.portfolios[-1]})

    def __call__(self, method: str, path: str, body=None) -> demo.Reply:
        if method == "POST":
            assert path == "/backup/restore"
            return self.restore(body)
        route, _, query = path.partition("?")
        params = dict(p.split("=") for p in query.split("&") if p)
        pid = int(params.get("portfolioId", 0))
        if route == "/carteras":
            return demo.Reply(200, self.portfolios)
        if route == "/trades":
            return demo.Reply(200, self.trades.get(pid, []))
        if route == "/cash":
            return demo.Reply(200, self.cash.get(pid, []))
        if route.endswith("/history"):
            start = date.fromisoformat(params["from"])
            return demo.Reply(200, {"points": [{"date": start.isoformat(), "close": self.close}], "trades": []})
        if route == "/instruments":
            return demo.Reply(200, [
                {"isin": i, "inCatalog": i != PRIVATE} for i in (VUAA, MINE, PRIVATE, "IE0006WW1TQ4", "IE00BF4RFH31")
            ])
        if route == "/prices/status":
            row = {"role": "referencia", "symbol": "X.DE", "ageDays": 1, "lastError": r"C:\Users\alguien"}
            return demo.Reply(200, [dict(row, isin=VUAA), dict(row, isin=PRIVATE)])
        if route.endswith("/compare"):
            return demo.Reply(409, {"errors": [{"code": "SIN_ALTERNATIVA", "field": None, "message": "No hay."}]})
        if route == "/positions":
            return demo.Reply(200, {"valuationDate": "2026-12-23", "positions": [{"isin": VUAA}]})
        return demo.Reply(200, {"route": route})


@pytest.fixture
def seed() -> dict:
    return demo.load_seed(demo.DEFAULT_SEED)


def test_the_seed_in_the_repository_tells_the_cases_of_the_spec(seed):
    trades = seed["operaciones"]
    assert 6 <= len(trades) <= 8
    assert all(t["motivo"] for t in trades)
    assert any(t["tipo"] == "venta" for t in trades)
    # EXUS necesita doce meses de contexto desde su lanzamiento en marzo de 2024.
    assert all(t["fecha"] >= "2025-03-06" for t in trades if t["codigo"] == "EXUS")
    assert all(date.fromisoformat(t["fecha"]).weekday() < 5 for t in trades)
    assert set(seed) == {"nombre", "comision", "ajustes", "operaciones", "efectivo"}
    assert not any("precio" in t for t in trades), "la semilla no puede llevar precios"


def test_months_before_respects_short_months():
    assert demo.months_before(date(2025, 3, 31), 1) == date(2025, 2, 28)
    assert demo.months_before(date(2025, 1, 15), 13) == date(2023, 12, 15)


def test_the_demo_portfolio_buys_at_the_close_and_sells_half(seed):
    backup = demo.build_backup(FakeApi(close=80.0), seed)
    assert backup["portfolio"] == {"name": "Cartera de demostración", "demo": True}
    first = backup["trades"][0]
    assert (first["quantity"], first["price"], first["type"]) == (18, 80.0, "buy")
    assert first["motiveNotedAt"] == "2024-08-06T18:00:00Z"
    sale = next(t for t in backup["trades"] if t["type"] == "sell")
    bought = sum(t["quantity"] for t in backup["trades"]
                 if t["isin"] == VUAA and t["type"] == "buy" and t["date"] < sale["date"])
    assert sale["quantity"] == bought // 2


def test_it_is_created_once_and_reused_afterwards(seed):
    api = FakeApi()
    first, created = demo.ensure_portfolio(api, seed)
    again, created_again = demo.ensure_portfolio(api, seed)
    assert (created, created_again) == (True, False)
    assert first == again and len(api.posted) == 1


def test_it_refuses_to_export_a_portfolio_that_is_not_the_demo(seed):
    api = FakeApi()
    demo.ensure_portfolio(api, seed)
    api.portfolios[0]["demo"] = False
    with pytest.raises(demo.DemoError, match="no se exporta nada"):
        demo.collect_files(api, seed, date(2026, 12, 25))


@pytest.mark.parametrize("change", ["extra_trade", "motive", "cash"])
def test_it_refuses_to_export_a_demo_portfolio_with_other_content(seed, change):
    api = FakeApi()
    demo.ensure_portfolio(api, seed)
    if change == "extra_trade":
        api.trades[1].append({**api.trades[1][0], "id": 99, "isin": MINE})
    elif change == "motive":
        api.trades[1][0]["motive"] = "algo mío"
    else:
        api.cash[1][0]["balance"] = 123456
    with pytest.raises(demo.DemoError):
        demo.collect_files(api, seed, date(2026, 12, 25))


def test_only_public_instruments_leave_the_machine(seed, tmp_path):
    api = FakeApi()
    demo.ensure_portfolio(api, seed)
    files, warnings = demo.collect_files(api, seed, date(2026, 12, 25))
    assert PRIVATE not in json.dumps(files)
    assert [s["lastError"] for s in files["prices-status"]] == [None]
    assert files["carteras"] == [{"id": 1, "name": "Cartera de demostración", "demo": True}]
    assert files["trades/1/compare"]["apiError"]["status"] == 409
    assert files["meta"]["cutOffDate"] == "2026-12-23"
    assert set(files[f"scenarios/{VUAA}"]) == {"1", "3", "6", "12", "24", "36", "60"}
    assert warnings == []

    out = tmp_path / "demo-data"
    demo.write_folder(files, out)
    assert json.loads((out / "trades" / "1" / "review.json").read_text(encoding="utf-8"))
    (out / "sobrante.json").write_text("{}")
    demo.write_folder(files, out)
    assert not (out / "sobrante.json").exists()


def test_it_never_overwrites_a_folder_it_did_not_create(tmp_path):
    (tmp_path / "importante.txt").write_text("no borrar")
    with pytest.raises(demo.DemoError, match="no está vacía"):
        demo.write_folder({"meta": {}}, tmp_path)
    assert (tmp_path / "importante.txt").exists()


def test_it_says_what_to_do_without_prices(seed):
    api = FakeApi()
    empty = lambda method, path, body=None: demo.Reply(200, {"points": [], "trades": []})
    with pytest.raises(demo.DemoError, match="cfinance-collect"):
        demo.build_backup(empty, copy.deepcopy(seed))
    assert api.posted == []
    assert demo.close_on_or_before(api, VUAA, date(2025, 2, 18)) == Decimal("80.0")
