package com.cfinance.backend.escenarios;

import com.cfinance.backend.analisis.PricePoint;
import com.cfinance.backend.analisis.PriceSeries;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Escenarios hacia atrás de un activo: se toma cada día de la serie como una compra hipotética y se mira qué dio
 * el horizonte completo. Las ventanas de un día a otro se solapan, por eso se informa también de las
 * independientes (documento v2.0, sección 11, punto 6).
 */
public final class ScenarioCalculator {

    /** Ventanas mínimas para mostrar una distribución (umbral provisional del documento, sección 20). */
    public static final int MIN_WINDOWS = 250;
    /** Menos años que estos y el resultado lleva la etiqueta «histórico corto». */
    public static final int SHORT_HISTORY_YEARS = 5;

    private static final int SCALE = 8;
    private static final double[] BIN_WIDTHS = {0.01, 0.02, 0.05, 0.10, 0.20, 0.50, 1.0};
    private static final int MAX_BINS = 20;

    private ScenarioCalculator() {
    }

    public static ScenarioStats compute(PriceSeries series, int horizonMonths) {
        if (horizonMonths < 1) {
            throw new IllegalArgumentException("El horizonte debe ser de al menos un mes");
        }
        if (series.isEmpty()) {
            return new ScenarioStats(horizonMonths, 0, BigDecimal.ZERO.setScale(1), 0, true, false, null, null);
        }
        double[] results = windowResults(series, horizonMonths);
        double years = ChronoUnit.DAYS.between(series.firstDate(), series.lastDate()) / 365.25;
        BigDecimal yearsRounded = BigDecimal.valueOf(years).setScale(1, RoundingMode.HALF_EVEN);
        int independent = (int) Math.floor(years * 12 / horizonMonths);
        boolean enough = results.length >= MIN_WINDOWS;
        return new ScenarioStats(
                horizonMonths, results.length, yearsRounded, independent, years < SHORT_HISTORY_YEARS, enough,
                enough ? distribution(results) : null, risk(series));
    }

    /** Resultado de cada ventana: cierre al final del horizonte (o el anterior) entre el cierre de entrada, menos 1. */
    static double[] windowResults(PriceSeries series, int horizonMonths) {
        LocalDate last = series.lastDate();
        List<PricePoint> points = series.between(series.firstDate(), last);
        double[] results = new double[points.size()];
        int count = 0;
        for (PricePoint entry : points) {
            LocalDate target = entry.date().plusMonths(horizonMonths);
            if (target.isAfter(last)) {
                break;
            }
            double exit = series.closeOnOrBefore(target).orElseThrow().close().doubleValue();
            results[count++] = exit / entry.close().doubleValue() - 1;
        }
        return Arrays.copyOf(results, count);
    }

    /** Porcentaje (0 a 100) de ventanas cuyo resultado es igual o menor que {@code value}. */
    public static int percentileOf(double[] sortedOrNot, double value) {
        if (sortedOrNot.length == 0) {
            throw new IllegalArgumentException("Sin ventanas");
        }
        long atOrBelow = Arrays.stream(sortedOrNot).filter(r -> r <= value).count();
        return (int) Math.floor(atOrBelow * 100.0 / sortedOrNot.length);
    }

    private static ScenarioStats.Distribution distribution(double[] results) {
        double[] sorted = results.clone();
        Arrays.sort(sorted);
        long negative = Arrays.stream(sorted).filter(r -> r < 0).count();
        return new ScenarioStats.Distribution(
                fraction(sorted[0]), fraction(quantile(sorted, 0.10)), fraction(quantile(sorted, 0.50)),
                fraction(quantile(sorted, 0.90)), fraction(sorted[sorted.length - 1]),
                BigDecimal.valueOf(negative).divide(BigDecimal.valueOf(sorted.length), SCALE, RoundingMode.HALF_EVEN),
                bins(sorted));
    }

    /** Cuantil con interpolación lineal entre los dos valores vecinos. */
    static double quantile(double[] sorted, double q) {
        double position = q * (sorted.length - 1);
        int low = (int) Math.floor(position);
        int high = (int) Math.ceil(position);
        return sorted[low] + (sorted[high] - sorted[low]) * (position - low);
    }

    /** Histograma con tramos alineados a múltiplos de su ancho, de modo que el 0 % cae siempre en un borde. */
    static List<ScenarioStats.Bin> bins(double[] sorted) {
        double min = sorted[0];
        double max = sorted[sorted.length - 1];
        double width = BIN_WIDTHS[BIN_WIDTHS.length - 1];
        for (double candidate : BIN_WIDTHS) {
            if ((max - min) / candidate <= MAX_BINS) {
                width = candidate;
                break;
            }
        }
        long first = (long) Math.floor(min / width + 1e-9);
        long last = (long) Math.floor(max / width + 1e-9);
        int[] counts = new int[(int) (last - first + 1)];
        for (double r : sorted) {
            long index = (long) Math.floor(r / width + 1e-9) - first;
            counts[(int) Math.min(Math.max(index, 0), counts.length - 1)]++;
        }
        List<ScenarioStats.Bin> bins = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            bins.add(new ScenarioStats.Bin(fraction((first + i) * width), fraction((first + i + 1) * width), counts[i]));
        }
        return List.copyOf(bins);
    }

    private static ScenarioStats.Risk risk(PriceSeries series) {
        List<PricePoint> points = series.between(series.firstDate(), series.lastDate());
        if (points.size() < 2) {
            return null;
        }
        double sum = 0;
        double sumSquares = 0;
        double peak = points.get(0).close().doubleValue();
        double worst = 0;
        for (int i = 1; i < points.size(); i++) {
            double previous = points.get(i - 1).close().doubleValue();
            double close = points.get(i).close().doubleValue();
            double daily = close / previous - 1;
            sum += daily;
            sumSquares += daily * daily;
            peak = Math.max(peak, close);
            worst = Math.min(worst, close / peak - 1);
        }
        int n = points.size() - 1;
        double variance = n > 1 ? Math.max(0, (sumSquares - sum * sum / n) / (n - 1)) : 0;
        return new ScenarioStats.Risk(fraction(Math.sqrt(variance) * Math.sqrt(252)), fraction(worst));
    }

    private static BigDecimal fraction(double value) {
        return BigDecimal.valueOf(value).setScale(SCALE, RoundingMode.HALF_EVEN);
    }
}
