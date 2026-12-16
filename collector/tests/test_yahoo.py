"""Ritmo y reintentos de las peticiones a Yahoo (documento v2.0, sección 7.6), sin esperar de verdad."""

import pytest

from cfinance_collector.yahoo import Pacer, call_with_retries, is_rate_limited


class RateLimited(Exception):
    pass


def _flaky(failures: int, error: Exception):
    state = {"calls": 0}

    def call():
        state["calls"] += 1
        if state["calls"] <= failures:
            raise error
        return "ok"

    return call, state


def test_a_rate_limit_is_retried_with_the_spaced_delays_until_it_works():
    call, state = _flaky(2, RuntimeError("429 Too Many Requests"))
    waits: list[float] = []

    assert call_with_retries(call, delays=(2.0, 5.0, 15.0), sleep=waits.append) == "ok"

    assert state["calls"] == 3
    assert waits == [2.0, 5.0]


def test_after_the_last_delay_the_error_reaches_the_caller():
    call, state = _flaky(99, RuntimeError("429 Too Many Requests"))
    waits: list[float] = []

    with pytest.raises(RuntimeError, match="429"):
        call_with_retries(call, delays=(1.0, 2.0), sleep=waits.append)

    assert state["calls"] == 3                  # el intento inicial más uno por cada espera
    assert waits == [1.0, 2.0]


def test_other_errors_are_not_retried():
    call, state = _flaky(99, ValueError("símbolo raro"))
    waits: list[float] = []

    with pytest.raises(ValueError):
        call_with_retries(call, sleep=waits.append)

    assert state["calls"] == 1
    assert waits == []


def test_what_counts_as_a_rate_limit():
    assert is_rate_limited(RuntimeError("HTTP Error 429"))
    assert is_rate_limited(RuntimeError("Too Many Requests. Rate limited."))
    assert is_rate_limited(RateLimited("x"))
    assert not is_rate_limited(ValueError("no data found"))


def test_the_pacer_keeps_at_least_the_minimum_interval_between_requests():
    now = [100.0]
    waits: list[float] = []

    def sleep(seconds: float) -> None:
        waits.append(seconds)
        now[0] += seconds

    pacer = Pacer(min_interval=0.5, clock=lambda: now[0], sleep=sleep)

    pacer.wait()                  # la primera no espera
    now[0] += 0.2                 # pasan 0,2 s
    pacer.wait()                  # faltan 0,3 s
    now[0] += 0.7                 # pasa más que el mínimo
    pacer.wait()

    assert len(waits) == 1
    assert waits[0] == pytest.approx(0.3)
