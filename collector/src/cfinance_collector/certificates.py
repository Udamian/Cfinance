"""Certificados TLS cuando la ruta del usuario de Windows tiene tildes.

yfinance descarga con ``curl_cffi``, que no consigue abrir el fichero de certificados si su ruta lleva caracteres
fuera de ASCII (por ejemplo ``C:\\Users\\Damián\\...``) y falla con ``curl: (77)``. Se copia ese mismo fichero a una
carpeta sin tildes y se le indica a ``curl_cffi`` que use la copia mientras dura el proceso. La verificación de
certificados no cambia: son los mismos.

Hay que llamarlo antes de importar yfinance: ``curl_cffi`` decide la ruta al importarse.
"""

from __future__ import annotations

import atexit
import os
import shutil
import ssl
import sys
import tempfile
from collections.abc import MutableMapping
from pathlib import Path

# En el mismo orden en que las mira curl_cffi.
ENV_VARS = ("SSL_CERT_FILE", "CURL_CA_BUNDLE", "REQUESTS_CA_BUNDLE")


def bundle_in_use(environ: MutableMapping[str, str]) -> tuple[str | None, str]:
    """El fichero que usaría ``curl_cffi`` y la variable de entorno que lo fija (o ``CURL_CA_BUNDLE``)."""
    for name in ENV_VARS:
        path = environ.get(name)
        if path and os.path.exists(path):
            return path, name
    path = ssl.get_default_verify_paths().cafile
    if path and os.path.exists(path):
        return path, "CURL_CA_BUNDLE"
    try:
        import certifi
    except ImportError:
        return None, "CURL_CA_BUNDLE"
    return certifi.where(), "CURL_CA_BUNDLE"


def ensure_ascii_ca_bundle(
    *,
    windows: bool = os.name == "nt",
    environ: MutableMapping[str, str] = os.environ,
    folders: tuple[str | None, ...] | None = None,
) -> Path | None:
    """Si hace falta, deja una copia de los certificados en una ruta sin tildes y la devuelve.

    No hace nada fuera de Windows o si la ruta ya es ASCII.
    """
    if not windows:
        return None
    source, variable = bundle_in_use(environ)
    if source is None or source.isascii():
        return None

    if folders is None:
        folders = (environ.get("PROGRAMDATA"), environ.get("PUBLIC"))
    for folder in folders:
        if not folder or not folder.isascii():
            continue
        try:
            # Carpeta nueva y propia en cada ejecución: nadie puede haber dejado antes un fichero en ella.
            target_dir = Path(tempfile.mkdtemp(prefix="cfinance-", dir=folder))
            atexit.register(shutil.rmtree, target_dir, ignore_errors=True)
            target = Path(shutil.copyfile(source, target_dir / "cacert.pem"))
        except OSError:
            continue
        environ[variable] = str(target)
        return target

    print(
        f"AVISO: los certificados están en una ruta con tildes ({source}) y no se han podido copiar. "
        "Define CURL_CA_BUNDLE apuntando a una copia en una ruta sin tildes.",
        file=sys.stderr,
    )
    return None
