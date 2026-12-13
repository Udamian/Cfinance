package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.SaleAnalysis;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Revisión de una venta (documento v2.0, sección 11.5). Se presenta sin juicio: un precio posterior más
 * alto o más bajo no dice si vender fue buena decisión. Las fracciones son tantos por uno (0,0345 = 3,45 %).
 *
 * @param exitClose cierre de la serie el día de la venta
 * @param context contexto de salida con datos hasta la venta; {@code null} si había menos de 3 meses
 * @param horizons variación del precio del activo a 1, 3 y 12 meses después de vender
 * @param realizedGainEur plusvalía FIFO de esta venta, en euros (no es un cálculo fiscal)
 * @param consumedLots las compras de las que salen las unidades vendidas, la más antigua primero
 * @param proceedsEur lo cobrado
 * @param valueIfHeldEur lo que valdrían hoy (a la fecha de valoración) las unidades vendidas
 * @param differenceEur {@code valueIfHeldEur - proceedsEur}
 */
public record SaleReview(
        TradeView trade,
        LocalDate valuationDate,
        BigDecimal exitClose,
        LocalDate exitCloseDate,
        TradeReview.ContextView context,
        List<TradeReview.HorizonView> horizons,
        BigDecimal realizedGainEur,
        List<ConsumedLotView> consumedLots,
        BigDecimal proceedsEur,
        BigDecimal valueIfHeldEur,
        LocalDate valueIfHeldCloseDate,
        BigDecimal differenceEur,
        List<TradeReview.NoteView> notes) implements Review {

    public record ConsumedLotView(Long purchaseTradeId, LocalDate purchaseDate, BigDecimal quantity, BigDecimal buyPrice) {
    }

    static SaleReview of(TradeView trade, SaleAnalysis analysis, BigDecimal realizedGain, List<FifoLedger.Consumption> consumed) {
        return new SaleReview(
                trade,
                analysis.valuationDate(),
                analysis.exitClose(),
                analysis.exitCloseDate(),
                analysis.context().map(TradeReview::contextOf).orElse(null),
                analysis.horizons().stream().map(TradeReview::horizonOf).toList(),
                realizedGain,
                consumed.stream()
                        .map(c -> new ConsumedLotView(c.purchaseId(), c.purchaseDate(), c.quantity(), c.buyPrice()))
                        .toList(),
                analysis.proceeds(),
                analysis.valueIfHeld(),
                analysis.valueCloseDate(),
                analysis.difference(),
                analysis.notes().stream().map(TradeReview::noteOf).toList());
    }
}
