package com.cfinance.backend.instrumentos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Tabla {@code cotizacion}: un listado de un instrumento. El backend solo escribe los datos de
 * identidad; las columnas de estado de la descarga ({@code primera_fecha}, {@code ultima_fecha}, …) son del
 * recolector (documento v2.0, sección 7.6).
 */
@Entity
@Table(name = "cotizacion")
public class ListingEntity {

    public static final String ROLE_REFERENCE = "referencia";
    public static final String ROLE_BACKUP = "respaldo";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "isin", nullable = false, length = 12)
    private String isin;

    @Column(name = "rol", nullable = false, length = 10)
    private String role;

    @Column(name = "mercado", nullable = false, length = 20)
    private String market;

    @Column(name = "simbolo", nullable = false, length = 20)
    private String symbol;

    @Column(name = "divisa", nullable = false, length = 3)
    private String currency;

    protected ListingEntity() {
    }

    ListingEntity(String isin, String role, Market market, String symbol) {
        this.isin = isin;
        this.role = role;
        this.market = market.name();
        this.symbol = symbol;
        this.currency = "EUR";
    }

    /** Cambia el símbolo (y con él el mercado). Solo es seguro si todavía no hay precios guardados. */
    void changeSymbol(Market market, String symbol) {
        this.market = market.name();
        this.symbol = symbol;
    }

    public Long getId() {
        return id;
    }

    public String getIsin() {
        return isin;
    }

    public String getRole() {
        return role;
    }

    public String getMarket() {
        return market;
    }

    public String getSymbol() {
        return symbol;
    }
}
