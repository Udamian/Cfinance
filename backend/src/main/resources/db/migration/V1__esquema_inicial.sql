-- CFinance · esquema inicial (documento v2.0, sección 9).
-- Convenciones (ADR 0003): dinero y cantidades en NUMERIC; rentabilidades y TAE como fracción
-- (0,0345 = 3,45 %); todo en euros; fechas de operación y de precio como DATE.

CREATE TABLE instrumento (
    isin              VARCHAR(12)  PRIMARY KEY,
    nombre            TEXT         NOT NULL,
    acumula           BOOLEAN      NOT NULL,
    fecha_lanzamiento DATE,
    en_catalogo       BOOLEAN      NOT NULL DEFAULT FALSE,
    creado_en         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT instrumento_isin_formato CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$')
);

-- Un registro por listado. Cada instrumento tiene una referencia (Xetra) y, como mucho, un respaldo.
CREATE TABLE cotizacion (
    id                 BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    isin               VARCHAR(12) NOT NULL REFERENCES instrumento (isin) ON DELETE CASCADE,
    rol                VARCHAR(10) NOT NULL,
    mercado            VARCHAR(20) NOT NULL,
    simbolo            VARCHAR(20) NOT NULL,
    divisa             VARCHAR(3)  NOT NULL DEFAULT 'EUR',
    primera_fecha      DATE,
    ultima_fecha       DATE,
    ultima_descarga_en TIMESTAMPTZ,
    ultimo_error       TEXT,
    desviacion_media   NUMERIC(10, 8),
    CONSTRAINT cotizacion_simbolo_unico UNIQUE (simbolo),
    CONSTRAINT cotizacion_un_rol_por_isin UNIQUE (isin, rol),
    CONSTRAINT cotizacion_rol_valido CHECK (rol IN ('referencia', 'respaldo')),
    CONSTRAINT cotizacion_solo_euros CHECK (divisa = 'EUR'),
    CONSTRAINT cotizacion_desviacion_solo_respaldo CHECK (desviacion_media IS NULL OR rol = 'respaldo'),
    CONSTRAINT cotizacion_fechas_coherentes CHECK (
        primera_fecha IS NULL OR ultima_fecha IS NULL OR primera_fecha <= ultima_fecha)
);

CREATE TABLE cartera (
    id                   BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre               TEXT         NOT NULL,
    divisa_base          VARCHAR(3)   NOT NULL DEFAULT 'EUR',
    es_demo              BOOLEAN      NOT NULL DEFAULT FALSE,
    alternativa_defecto  VARCHAR(12)  REFERENCES instrumento (isin) ON DELETE SET NULL,
    umbral_dato_antiguo  INTEGER      NOT NULL DEFAULT 5,
    umbral_precio_pct    NUMERIC(5, 2) NOT NULL DEFAULT 3.00,
    creado_en            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT cartera_solo_euros CHECK (divisa_base = 'EUR'),
    CONSTRAINT cartera_umbral_dato_positivo CHECK (umbral_dato_antiguo > 0),
    CONSTRAINT cartera_umbral_precio_positivo CHECK (umbral_precio_pct > 0)
);

CREATE TABLE operacion (
    id                BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cartera_id        BIGINT        NOT NULL REFERENCES cartera (id) ON DELETE CASCADE,
    isin              VARCHAR(12)   NOT NULL REFERENCES instrumento (isin),
    fecha             DATE          NOT NULL,
    tipo              VARCHAR(6)    NOT NULL,
    cantidad          NUMERIC(18, 6) NOT NULL,
    precio_unitario   NUMERIC(18, 6) NOT NULL,
    comision          NUMERIC(18, 6),
    importe_eur       NUMERIC(18, 6),
    motivo            TEXT,
    motivo_anotado_en TIMESTAMPTZ,
    creado_en         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT operacion_tipo_valido CHECK (tipo IN ('compra', 'venta')),
    CONSTRAINT operacion_cantidad_positiva CHECK (cantidad > 0),
    CONSTRAINT operacion_precio_positivo CHECK (precio_unitario > 0),
    CONSTRAINT operacion_comision_no_negativa CHECK (comision IS NULL OR comision >= 0),
    CONSTRAINT operacion_importe_positivo CHECK (importe_eur IS NULL OR importe_eur > 0),
    CONSTRAINT operacion_motivo_longitud CHECK (motivo IS NULL OR char_length(motivo) <= 2000),
    CONSTRAINT operacion_motivo_con_fecha CHECK (motivo IS NULL OR motivo_anotado_en IS NOT NULL)
);

CREATE INDEX operacion_cartera_isin_fecha ON operacion (cartera_id, isin, fecha, id);

-- Se deriva de las operaciones: se regenera desde cero para un ISIN tras cualquier alta, edición o borrado.
CREATE TABLE lote (
    id                   BIGINT         GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    operacion_compra_id  BIGINT         NOT NULL REFERENCES operacion (id) ON DELETE CASCADE,
    cantidad_inicial     NUMERIC(18, 6) NOT NULL,
    cantidad_pendiente   NUMERIC(18, 6) NOT NULL,
    CONSTRAINT lote_una_compra UNIQUE (operacion_compra_id),
    CONSTRAINT lote_cantidad_inicial_positiva CHECK (cantidad_inicial > 0),
    CONSTRAINT lote_pendiente_en_rango CHECK (cantidad_pendiente >= 0 AND cantidad_pendiente <= cantidad_inicial)
);

CREATE TABLE precio_diario (
    cotizacion_id   BIGINT         NOT NULL REFERENCES cotizacion (id) ON DELETE CASCADE,
    fecha           DATE           NOT NULL,
    cierre          NUMERIC(18, 6) NOT NULL,
    cierre_ajustado NUMERIC(18, 6),
    fuente          VARCHAR(10)    NOT NULL,
    descargado_en   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    PRIMARY KEY (cotizacion_id, fecha),
    CONSTRAINT precio_cierre_positivo CHECK (cierre > 0),
    CONSTRAINT precio_ajustado_positivo CHECK (cierre_ajustado IS NULL OR cierre_ajustado > 0),
    CONSTRAINT precio_fuente_valida CHECK (fuente IN ('yfinance', 'csv'))
);

-- Efectivo y dinero remunerado. Cada fila es un tramo; un cambio de saldo o de TAE crea un tramo nuevo.
-- La TAE es una fracción: 0,03 = 3 %.
CREATE TABLE activo_manual (
    id          BIGINT         GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cartera_id  BIGINT         NOT NULL REFERENCES cartera (id) ON DELETE CASCADE,
    nombre      TEXT           NOT NULL,
    fecha_desde DATE           NOT NULL,
    saldo       NUMERIC(18, 2) NOT NULL,
    tae         NUMERIC(8, 6),
    CONSTRAINT activo_manual_tramo_unico UNIQUE (cartera_id, nombre, fecha_desde),
    CONSTRAINT activo_manual_saldo_no_negativo CHECK (saldo >= 0),
    CONSTRAINT activo_manual_tae_en_rango CHECK (tae IS NULL OR (tae >= 0 AND tae <= 1))
);

-- Caché del análisis, no fuente de verdad: se recalcula cuando llegan precios nuevos.
-- Las rentabilidades y distancias son fracciones (0,0345 = 3,45 %).
CREATE TABLE analisis (
    id                     BIGINT         GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    operacion_id           BIGINT         NOT NULL REFERENCES operacion (id) ON DELETE CASCADE,
    version_metodo         INTEGER        NOT NULL,
    calculado_en           TIMESTAMPTZ    NOT NULL DEFAULT now(),
    fecha_valoracion       DATE           NOT NULL,
    ctx_pos_media          NUMERIC(14, 8),
    ctx_pos_rango          NUMERIC(14, 8),
    ctx_dist_maximo        NUMERIC(14, 8),
    ctx_meses              SMALLINT,
    r1                     NUMERIC(14, 8),
    r3                     NUMERIC(14, 8),
    r12                    NUMERIC(14, 8),
    peor_caida             NUMERIC(14, 8),
    alt_isin               VARCHAR(12)    REFERENCES instrumento (isin),
    alt_r1                 NUMERIC(14, 8),
    alt_r3                 NUMERIC(14, 8),
    alt_r12                NUMERIC(14, 8),
    timing_pct_mes         NUMERIC(14, 8),
    timing_dif_media_mes   NUMERIC(14, 8),
    plusvalia_eur          NUMERIC(18, 6),
    valor_si_mantenida_eur NUMERIC(18, 6),
    notas                  JSONB          NOT NULL DEFAULT '[]'::jsonb,
    CONSTRAINT analisis_unico_por_version UNIQUE (operacion_id, version_metodo),
    CONSTRAINT analisis_ctx_meses_rango CHECK (ctx_meses IS NULL OR ctx_meses BETWEEN 3 AND 12),
    CONSTRAINT analisis_timing_pct_rango CHECK (timing_pct_mes IS NULL OR timing_pct_mes BETWEEN 0 AND 1)
);
