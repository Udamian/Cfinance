package com.cfinance.backend.operaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Tabla {@code lote}: lo que queda sin vender de una compra. Se deriva de las operaciones; no se edita a mano. */
@Entity
@Table(name = "lote")
public class LotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "operacion_compra_id", nullable = false)
    private Long purchaseId;

    @Column(name = "cantidad_inicial", nullable = false, precision = 18, scale = 6)
    private BigDecimal initialQuantity;

    @Column(name = "cantidad_pendiente", nullable = false, precision = 18, scale = 6)
    private BigDecimal pendingQuantity;

    protected LotEntity() {
    }

    LotEntity(Long purchaseId, BigDecimal initialQuantity, BigDecimal pendingQuantity) {
        this.purchaseId = purchaseId;
        this.initialQuantity = initialQuantity;
        this.pendingQuantity = pendingQuantity;
    }

    void update(BigDecimal initialQuantity, BigDecimal pendingQuantity) {
        this.initialQuantity = initialQuantity;
        this.pendingQuantity = pendingQuantity;
    }

    public Long getPurchaseId() {
        return purchaseId;
    }

    public BigDecimal getInitialQuantity() {
        return initialQuantity;
    }

    public BigDecimal getPendingQuantity() {
        return pendingQuantity;
    }
}
