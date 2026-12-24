"""Copia de los certificados a una ruta sin tildes, simulando Windows."""

import pytest

from cfinance_collector.certificates import ensure_ascii_ca_bundle


@pytest.fixture
def folders(tmp_path):
    accented = tmp_path / "Damián"
    plain = tmp_path / "datos"
    accented.mkdir()
    plain.mkdir()
    bundle = accented / "cacert.pem"
    bundle.write_bytes(b"certificados")
    return bundle, plain


@pytest.mark.parametrize("variable", ["SSL_CERT_FILE", "CURL_CA_BUNDLE", "REQUESTS_CA_BUNDLE"])
def test_an_accented_path_is_replaced_by_an_identical_copy(folders, variable):
    bundle, plain = folders
    environ = {variable: str(bundle)}

    copy = ensure_ascii_ca_bundle(windows=True, environ=environ, folders=(str(plain),))

    assert copy is not None
    assert str(copy).isascii()
    assert copy.read_bytes() == b"certificados"
    # Se cambia la variable que mandaba; otra de menor prioridad no serviría de nada.
    assert environ == {variable: str(copy)}


def test_nothing_changes_outside_windows_or_with_an_ascii_path(folders):
    bundle, plain = folders
    accented = {"CURL_CA_BUNDLE": str(bundle)}
    assert ensure_ascii_ca_bundle(windows=False, environ=accented, folders=(str(plain),)) is None
    assert accented == {"CURL_CA_BUNDLE": str(bundle)}

    ascii_bundle = plain / "propio.pem"
    ascii_bundle.write_bytes(b"x")
    chosen = {"CURL_CA_BUNDLE": str(ascii_bundle)}
    assert ensure_ascii_ca_bundle(windows=True, environ=chosen, folders=(str(plain),)) is None
    assert chosen == {"CURL_CA_BUNDLE": str(ascii_bundle)}


def test_without_a_usable_folder_it_warns_and_leaves_the_environment_alone(folders, capsys):
    bundle, plain = folders
    environ = {"CURL_CA_BUNDLE": str(bundle)}

    assert ensure_ascii_ca_bundle(windows=True, environ=environ, folders=(None, str(plain / "no-existe"))) is None

    assert environ == {"CURL_CA_BUNDLE": str(bundle)}
    assert "CURL_CA_BUNDLE" in capsys.readouterr().err
