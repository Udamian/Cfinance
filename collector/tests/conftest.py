"""Pruebas contra un PostgreSQL real.

Necesitan la variable ``CFINANCE_TEST_DSN`` con una base de datos desechable, por ejemplo::

    docker compose up -d db
    set CFINANCE_TEST_DSN=postgresql://cfinance:cfinance@127.0.0.1:5432/cfinance   (PowerShell: $env:...)

Cada prueba crea un esquema propio, aplica la migración del backend y lo borra al terminar, así que
no toca tus datos. Sin la variable, estas pruebas se omiten.
"""

from __future__ import annotations

import os
import uuid
from pathlib import Path

import psycopg
import pytest

MIGRATIONS = Path(__file__).resolve().parents[2] / "backend" / "src" / "main" / "resources" / "db" / "migration"


def apply_migrations(conn: psycopg.Connection) -> None:
    for script in sorted(MIGRATIONS.glob("V*__*.sql"), key=lambda p: int(p.name[1:].split("__")[0])):
        conn.execute(script.read_text(encoding="utf-8"))


@pytest.fixture
def db():
    dsn = os.environ.get("CFINANCE_TEST_DSN")
    if not dsn:
        pytest.skip("define CFINANCE_TEST_DSN para ejecutar las pruebas con PostgreSQL")

    schema = f"test_{uuid.uuid4().hex[:12]}"
    with psycopg.connect(dsn, autocommit=True) as admin:
        admin.execute(f'CREATE SCHEMA "{schema}"')
    conn = psycopg.connect(dsn, options=f"-c search_path={schema}")
    try:
        apply_migrations(conn)
        conn.commit()
        yield conn
    finally:
        conn.rollback()
        conn.close()
        with psycopg.connect(dsn, autocommit=True) as admin:
            admin.execute(f'DROP SCHEMA "{schema}" CASCADE')
