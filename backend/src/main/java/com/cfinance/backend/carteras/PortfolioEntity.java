package com.cfinance.backend.carteras;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Tabla {@code cartera}. {@code divisa_base} y {@code creado_en} los rellena la base de datos (siempre
 * euros). Los umbrales llevan aquí los mismos valores por defecto que el esquema.
 */
@Entity
@Table(name = "cartera")
public class PortfolioEntity {

    static final int DEFAULT_STALE_DAYS = 5;
    static final BigDecimal DEFAULT_PRICE_DEVIATION_PCT = new BigDecimal("3.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nombre", nullable = false)
    private String name;

    @Column(name = "es_demo", nullable = false)
    private boolean demo;

    @Column(name = "alternativa_defecto", length = 12)
    private String defaultAlternative;

    @Column(name = "umbral_dato_antiguo", nullable = false)
    private int staleDays;

    @Column(name = "umbral_precio_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal priceDeviationPct;

    protected PortfolioEntity() {
    }

    PortfolioEntity(String name, boolean demo) {
        this.name = name;
        this.demo = demo;
        this.staleDays = DEFAULT_STALE_DAYS;
        this.priceDeviationPct = DEFAULT_PRICE_DEVIATION_PCT;
    }

    void updateSettings(String defaultAlternative, int staleDays, BigDecimal priceDeviationPct) {
        this.defaultAlternative = defaultAlternative;
        this.staleDays = staleDays;
        this.priceDeviationPct = priceDeviationPct;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public boolean isDemo() {
        return demo;
    }

    /** ISIN de la alternativa por defecto del comparador, o {@code null} si no hay ninguna. */
    public String getDefaultAlternative() {
        return defaultAlternative;
    }

    public int getStaleDays() {
        return staleDays;
    }

    public BigDecimal getPriceDeviationPct() {
        return priceDeviationPct;
    }
}
