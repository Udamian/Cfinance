package com.cfinance.backend.efectivo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Tabla {@code activo_manual}: un tramo de efectivo (saldo y TAE desde una fecha). */
@Entity
@Table(name = "activo_manual")
public class CashEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cartera_id", nullable = false)
    private Long portfolioId;

    @Column(name = "nombre", nullable = false)
    private String name;

    @Column(name = "fecha_desde", nullable = false)
    private LocalDate since;

    @Column(name = "saldo", nullable = false, precision = 18, scale = 2)
    private BigDecimal balance;

    @Column(name = "tae", precision = 8, scale = 6)
    private BigDecimal tae;

    protected CashEntity() {
    }

    CashEntity(Long portfolioId, CashDraft draft) {
        this.portfolioId = portfolioId;
        apply(draft);
    }

    void apply(CashDraft draft) {
        this.name = draft.name();
        this.since = draft.since();
        this.balance = draft.balance();
        this.tae = draft.tae();
    }

    public Long getId() {
        return id;
    }

    public Long getPortfolioId() {
        return portfolioId;
    }

    public String getName() {
        return name;
    }

    public LocalDate getSince() {
        return since;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getTae() {
        return tae;
    }

    public CashSegment toSegment() {
        return new CashSegment(name, since, balance, tae);
    }
}
