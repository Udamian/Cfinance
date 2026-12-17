package com.cfinance.backend.instrumentos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Tabla {@code instrumento}. {@code creado_en} lo rellena la base de datos. */
@Entity
@Table(name = "instrumento")
public class InstrumentEntity {

    @Id
    @Column(name = "isin", length = 12)
    private String isin;

    @Column(name = "nombre", nullable = false)
    private String name;

    @Column(name = "acumula", nullable = false)
    private boolean accumulating;

    @Column(name = "fecha_lanzamiento")
    private LocalDate launchDate;

    @Column(name = "en_catalogo", nullable = false)
    private boolean inCatalog;

    protected InstrumentEntity() {
    }

    InstrumentEntity(String isin, String name, boolean accumulating, LocalDate launchDate, boolean inCatalog) {
        this.isin = isin;
        this.name = name;
        this.accumulating = accumulating;
        this.launchDate = launchDate;
        this.inCatalog = inCatalog;
    }

    void update(String name, LocalDate launchDate) {
        this.name = name;
        this.launchDate = launchDate;
    }

    public String getIsin() {
        return isin;
    }

    public String getName() {
        return name;
    }

    public boolean isAccumulating() {
        return accumulating;
    }

    public LocalDate getLaunchDate() {
        return launchDate;
    }

    public boolean isInCatalog() {
        return inCatalog;
    }
}
