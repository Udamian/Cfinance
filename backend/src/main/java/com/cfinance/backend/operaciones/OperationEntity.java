package com.cfinance.backend.operaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Tabla {@code operacion}. {@code creado_en} lo rellena la base de datos. */
@Entity
@Table(name = "operacion")
public class OperationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cartera_id", nullable = false)
    private Long portfolioId;

    @Column(name = "isin", nullable = false, length = 12)
    private String isin;

    @Column(name = "fecha", nullable = false)
    private LocalDate date;

    @Column(name = "tipo", nullable = false, length = 6)
    private String type;

    @Column(name = "cantidad", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(name = "precio_unitario", nullable = false, precision = 18, scale = 6)
    private BigDecimal price;

    @Column(name = "comision", precision = 18, scale = 6)
    private BigDecimal commission;

    @Column(name = "importe_eur", precision = 18, scale = 6)
    private BigDecimal amountEur;

    @Column(name = "motivo")
    private String motive;

    @Column(name = "motivo_anotado_en")
    private Instant motiveNotedAt;

    protected OperationEntity() {
    }

    OperationEntity(Long portfolioId, TradeDraft draft, Instant motiveNotedAt) {
        this.portfolioId = portfolioId;
        this.isin = draft.isin();
        this.date = draft.date();
        this.type = draft.type().dbValue();
        this.quantity = draft.quantity();
        this.price = draft.price();
        this.commission = draft.commission();
        this.amountEur = draft.amountEur();
        this.motive = draft.motive();
        this.motiveNotedAt = draft.motive() == null ? null : motiveNotedAt;
    }

    /**
     * Aplica una edición. La fecha del motivo solo cambia si el texto cambia: reescribirlo más tarde es
     * justo lo que esa fecha deja ver. Sin motivo no hay fecha.
     */
    void apply(TradeDraft draft, Instant now) {
        boolean motiveChanged = !java.util.Objects.equals(this.motive, draft.motive());
        this.isin = draft.isin();
        this.date = draft.date();
        this.type = draft.type().dbValue();
        this.quantity = draft.quantity();
        this.price = draft.price();
        this.commission = draft.commission();
        this.amountEur = draft.amountEur();
        this.motive = draft.motive();
        if (draft.motive() == null) {
            this.motiveNotedAt = null;
        } else if (motiveChanged) {
            this.motiveNotedAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public Long getPortfolioId() {
        return portfolioId;
    }

    public String getIsin() {
        return isin;
    }

    public LocalDate getDate() {
        return date;
    }

    public TradeType getType() {
        return TradeType.fromDb(type);
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public BigDecimal getCommission() {
        return commission;
    }

    public BigDecimal getAmountEur() {
        return amountEur;
    }

    public String getMotive() {
        return motive;
    }

    public Instant getMotiveNotedAt() {
        return motiveNotedAt;
    }
}
