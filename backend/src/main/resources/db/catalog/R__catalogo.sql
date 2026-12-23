-- CFinance · catálogo de ETF (documento v2.0, sección 8): todos de acumulación y en euros en Xetra.
--
-- Migración repetible de Flyway: se vuelve a aplicar cada vez que cambia este fichero, así que añadir un ETF es
-- añadir una fila. Nunca pisa datos que ya existan: a un instrumento dado de alta a mano solo lo marca como
-- parte del catálogo. Los símbolos se comprobaron contra Yahoo Finance (docs/simbolos-verificados.md) y los ISIN
-- y la acumulación, contra las fichas de los fondos.

CREATE TEMPORARY TABLE catalogo (
    isin              VARCHAR(12) PRIMARY KEY,
    nombre            TEXT        NOT NULL,
    fecha_lanzamiento DATE        NOT NULL,
    referencia        VARCHAR(20) NOT NULL,
    respaldo          VARCHAR(20)
) ON COMMIT DROP;

INSERT INTO catalogo (isin, nombre, fecha_lanzamiento, referencia, respaldo) VALUES
    ('IE00BFMXXD54', 'Vanguard S&P 500 UCITS ETF USD Accumulation',          '2019-05-14', 'VUAA.DE', 'VUAA.MI'),
    ('IE0006WW1TQ4', 'Xtrackers MSCI World ex USA UCITS ETF 1C',             '2024-03-06', 'EXUS.DE', NULL),
    ('IE00BF4RFH31', 'iShares MSCI World Small Cap UCITS ETF USD (Acc)',     '2018-03-27', 'IUSN.DE', NULL),
    ('IE00B4L5Y983', 'iShares Core MSCI World UCITS ETF USD (Acc)',          '2009-09-25', 'EUNL.DE', NULL),
    ('IE00B5BMR087', 'iShares Core S&P 500 UCITS ETF USD (Acc)',             '2010-05-19', 'SXR8.DE', NULL),
    ('IE00BK5BQT80', 'Vanguard FTSE All-World UCITS ETF USD Accumulating',   '2019-07-23', 'VWCE.DE', NULL),
    ('IE00B6R52259', 'iShares MSCI ACWI UCITS ETF USD (Acc)',                '2011-10-21', 'IUSQ.DE', NULL),
    ('IE00BJ0KDQ92', 'Xtrackers MSCI World UCITS ETF 1C',                    '2014-07-22', 'XDWD.DE', NULL),
    ('IE00B53SZB19', 'iShares Nasdaq 100 UCITS ETF USD (Acc)',               '2010-01-26', 'SXRV.DE', NULL),
    ('IE00BKM4GZ66', 'iShares Core MSCI Emerging Markets IMI UCITS ETF (Acc)', '2014-05-30', 'IS3N.DE', NULL),
    ('IE00BTJRMP35', 'Xtrackers MSCI Emerging Markets UCITS ETF 1C',         '2017-06-21', 'XMME.DE', NULL),
    ('LU0274211480', 'Xtrackers DAX UCITS ETF 1C',                           '2007-01-10', 'DBXD.DE', NULL),
    ('IE00BSPLC413', 'SPDR MSCI USA Small Cap Value Weighted UCITS ETF',     '2015-02-18', 'ZPRV.DE', NULL),
    ('IE00BSPLC298', 'SPDR MSCI Europe Small Cap Value Weighted UCITS ETF',  '2015-02-18', 'ZPRX.DE', NULL);

-- Si alguien ya usa uno de estos símbolos con otro ISIN, ese ETF no se añade: quedaría sin cotización.
INSERT INTO instrumento (isin, nombre, acumula, fecha_lanzamiento, en_catalogo)
SELECT c.isin, c.nombre, TRUE, c.fecha_lanzamiento, TRUE
  FROM catalogo c
 WHERE NOT EXISTS (SELECT 1 FROM cotizacion q
                    WHERE q.simbolo IN (c.referencia, c.respaldo) AND q.isin <> c.isin)
ON CONFLICT (isin) DO NOTHING;

UPDATE instrumento SET en_catalogo = TRUE
 WHERE isin IN (SELECT isin FROM catalogo) AND NOT en_catalogo;

INSERT INTO cotizacion (isin, rol, mercado, simbolo)
SELECT c.isin, 'referencia', 'XETRA', c.referencia
  FROM catalogo c JOIN instrumento i ON i.isin = c.isin
ON CONFLICT DO NOTHING;

INSERT INTO cotizacion (isin, rol, mercado, simbolo)
SELECT c.isin, 'respaldo', 'MILAN', c.respaldo
  FROM catalogo c JOIN instrumento i ON i.isin = c.isin
 WHERE c.respaldo IS NOT NULL
ON CONFLICT DO NOTHING;
