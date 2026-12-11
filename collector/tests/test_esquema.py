"""Contrato entre el recolector y el backend, y restricciones de la migración V1."""

import psycopg
import pytest

from cfinance_collector.store import CONTRACT

ISIN = "IE00BFMXXD54"


def test_the_migration_creates_the_eight_tables(db):
    tables = {
        r[0]
        for r in db.execute(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema()"
        ).fetchall()
    }

    assert tables == {
        "instrumento", "cotizacion", "cartera", "operacion", "lote", "precio_diario", "activo_manual", "analisis",
    }


@pytest.mark.parametrize("table", sorted(CONTRACT))
def test_collector_contract_columns_exist(db, table):
    columns = {
        r[0]
        for r in db.execute(
            "SELECT column_name FROM information_schema.columns "
            "WHERE table_schema = current_schema() AND table_name = %s",
            (table,),
        ).fetchall()
    }

    assert CONTRACT[table] <= columns, f"faltan en {table}: {CONTRACT[table] - columns}"


def test_price_columns_have_the_types_the_collector_sends(db):
    types = dict(
        db.execute(
            "SELECT column_name, data_type FROM information_schema.columns "
            "WHERE table_schema = current_schema() AND table_name = 'precio_diario'"
        ).fetchall()
    )

    assert types["fecha"] == "date"
    assert types["cierre"] == "numeric"
    assert types["cierre_ajustado"] == "numeric"


@pytest.fixture
def base(db):
    db.execute(f"INSERT INTO instrumento (isin, nombre, acumula) VALUES ('{ISIN}', 'VUAA', TRUE)")
    db.execute("INSERT INTO cartera (nombre) VALUES ('Prueba')")
    db.commit()
    return db


def _rejects(db, sql: str, params=()):
    with pytest.raises(psycopg.errors.IntegrityError):
        db.execute(sql, params)
    db.rollback()


def test_isin_must_have_the_iso_format(base):
    _rejects(base, "INSERT INTO instrumento (isin, nombre, acumula) VALUES ('ie00bfmxxd54', 'x', TRUE)")


def test_only_euro_listings_are_accepted(base):
    _rejects(
        base,
        "INSERT INTO cotizacion (isin, rol, mercado, simbolo, divisa) VALUES (%s, 'referencia', 'LSE', 'VUAA.L', 'USD')",
        (ISIN,),
    )


def test_symbol_is_unique_and_an_instrument_has_one_reference(base):
    base.execute("INSERT INTO cotizacion (isin, rol, mercado, simbolo) VALUES (%s, 'referencia', 'XETRA', 'VUAA.DE')", (ISIN,))
    base.commit()
    _rejects(base, "INSERT INTO cotizacion (isin, rol, mercado, simbolo) VALUES (%s, 'respaldo', 'MILAN', 'VUAA.DE')", (ISIN,))
    _rejects(base, "INSERT INTO cotizacion (isin, rol, mercado, simbolo) VALUES (%s, 'referencia', 'MILAN', 'VUAA.MI')", (ISIN,))


def test_only_a_backup_listing_can_carry_a_deviation(base):
    _rejects(
        base,
        "INSERT INTO cotizacion (isin, rol, mercado, simbolo, desviacion_media) "
        "VALUES (%s, 'referencia', 'XETRA', 'VUAA.DE', 0.001)",
        (ISIN,),
    )


@pytest.mark.parametrize(
    "quantity, price, kind",
    [(0, 100, "compra"), (-1, 100, "compra"), (1, 0, "compra"), (1, 100, "regalo")],
)
def test_operation_rejects_invalid_values(base, quantity, price, kind):
    _rejects(
        base,
        "INSERT INTO operacion (cartera_id, isin, fecha, tipo, cantidad, precio_unitario) "
        "VALUES ((SELECT id FROM cartera), %s, '2025-03-14', %s, %s, %s)",
        (ISIN, kind, quantity, price),
    )


def test_motive_is_limited_to_2000_characters_and_needs_its_timestamp(base):
    insert = (
        "INSERT INTO operacion (cartera_id, isin, fecha, tipo, cantidad, precio_unitario, motivo, motivo_anotado_en) "
        "VALUES ((SELECT id FROM cartera), %s, '2025-03-14', 'compra', 1, 100, %s, %s)"
    )
    _rejects(base, insert, (ISIN, "x" * 2001, "2025-03-14T10:00:00Z"))
    _rejects(base, insert, (ISIN, "porque sí", None))
    base.execute(insert, (ISIN, "x" * 2000, "2025-03-14T10:00:00Z"))


def test_lot_pending_quantity_cannot_exceed_the_initial_one(base):
    op_id = base.execute(
        "INSERT INTO operacion (cartera_id, isin, fecha, tipo, cantidad, precio_unitario) "
        "VALUES ((SELECT id FROM cartera), %s, '2025-03-14', 'compra', 10, 100) RETURNING id",
        (ISIN,),
    ).fetchone()[0]
    base.commit()
    _rejects(base, "INSERT INTO lote (operacion_compra_id, cantidad_inicial, cantidad_pendiente) VALUES (%s, 10, 11)", (op_id,))
    base.execute("INSERT INTO lote (operacion_compra_id, cantidad_inicial, cantidad_pendiente) VALUES (%s, 10, 4)", (op_id,))
    base.commit()
    _rejects(base, "INSERT INTO lote (operacion_compra_id, cantidad_inicial, cantidad_pendiente) VALUES (%s, 10, 4)", (op_id,))


def test_analysis_is_unique_per_operation_and_method_version(base):
    op_id = base.execute(
        "INSERT INTO operacion (cartera_id, isin, fecha, tipo, cantidad, precio_unitario) "
        "VALUES ((SELECT id FROM cartera), %s, '2025-03-14', 'compra', 10, 100) RETURNING id",
        (ISIN,),
    ).fetchone()[0]
    insert = "INSERT INTO analisis (operacion_id, version_metodo, fecha_valoracion) VALUES (%s, %s, '2026-12-10')"
    base.commit()
    base.execute(insert, (op_id, 1))
    base.execute(insert, (op_id, 2))
    base.commit()
    _rejects(base, insert, (op_id, 1))


def test_deleting_a_purchase_removes_its_lot_and_analysis(base):
    op_id = base.execute(
        "INSERT INTO operacion (cartera_id, isin, fecha, tipo, cantidad, precio_unitario) "
        "VALUES ((SELECT id FROM cartera), %s, '2025-03-14', 'compra', 10, 100) RETURNING id",
        (ISIN,),
    ).fetchone()[0]
    base.execute("INSERT INTO lote (operacion_compra_id, cantidad_inicial, cantidad_pendiente) VALUES (%s, 10, 10)", (op_id,))
    base.execute("INSERT INTO analisis (operacion_id, version_metodo, fecha_valoracion) VALUES (%s, 1, '2026-12-10')", (op_id,))

    base.execute("DELETE FROM operacion WHERE id = %s", (op_id,))

    assert base.execute("SELECT count(*) FROM lote").fetchone()[0] == 0
    assert base.execute("SELECT count(*) FROM analisis").fetchone()[0] == 0


def test_cash_tranche_rejects_negative_balance_and_apy_over_100_percent(base):
    insert = "INSERT INTO activo_manual (cartera_id, nombre, fecha_desde, saldo, tae) VALUES ((SELECT id FROM cartera), 'Cuenta', '2025-01-01', %s, %s)"
    _rejects(base, insert, (-1, 0.03))
    _rejects(base, insert, (1000, 3))
    base.execute(insert, (1000, 0.03))
