package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.PricePoint;
import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Validaciones de una operación (documento v2.0, sección 12). Es un cálculo puro: no usa la base de
 * datos ni el reloj; todo lo externo llega en el {@link TradeContext}.
 *
 * <p>Los errores impiden guardar; los avisos no. Las mismas reglas valen al editar una operación (el
 * servicio quita la operación editada de {@code existing}).
 */
public final class TradeValidator {

    static final int MAX_MOTIVE_LENGTH = 2000;
    /** {@code NUMERIC(18,6)}: hasta 6 decimales y 12 cifras enteras. */
    private static final int MAX_DECIMALS = 6;
    private static final int MAX_INTEGER_DIGITS = 12;

    private TradeValidator() {
    }

    public static TradeValidation validate(TradeRequest request, TradeContext context) {
        return validate(request, context, true);
    }

    /**
     * Las mismas reglas del formulario y de cobertura de las ventas, pero sin comparar con los precios: al
     * restaurar una copia de seguridad los precios pueden no estar descargados todavía. La serie de
     * {@code context} se ignora.
     */
    public static TradeValidation validateForRestore(TradeRequest request, TradeContext context) {
        return validate(request, context, false);
    }

    private static TradeValidation validate(TradeRequest request, TradeContext context, boolean checkPrices) {
        List<ValidationIssue> errors = new ArrayList<>();
        List<ValidationIssue> warnings = new ArrayList<>();

        String isin = request.isin() == null ? "" : request.isin().strip().toUpperCase(Locale.ROOT);
        if (isin.isEmpty()) {
            errors.add(issue("ISIN_OBLIGATORIO", "isin", "Indica el instrumento."));
        } else if (!context.instrumentKnown()) {
            errors.add(issue("ISIN_DESCONOCIDO", "isin",
                    "El instrumento " + isin + " no está dado de alta. Regístralo antes de añadir operaciones."));
        }

        LocalDate date = request.date();
        boolean dateUsable = false;
        if (date == null) {
            errors.add(issue("FECHA_OBLIGATORIA", "date", "Indica la fecha de la operación."));
        } else if (date.isAfter(context.today())) {
            errors.add(issue("FECHA_FUTURA", "date", "La fecha no puede ser futura."));
        } else {
            dateUsable = true;
        }

        Optional<TradeType> type = TradeType.parse(request.type());
        if (type.isEmpty()) {
            errors.add(issue("TIPO_INVALIDO", "type", "El tipo debe ser compra (buy) o venta (sell)."));
        }

        BigDecimal quantity = positive(request.quantity(), "quantity", "CANTIDAD", "La cantidad", errors);
        BigDecimal price = positive(request.price(), "price", "PRECIO", "El precio unitario", errors);
        BigDecimal commission = optionalNonNegative(request.commission(), "commission", "COMISION", "La comisión", errors);
        BigDecimal amountEur = optionalPositive(request.amountEur(), "amountEur", "IMPORTE", "El importe", errors);

        String motive = request.motive() == null || request.motive().isBlank() ? null : request.motive();
        if (motive != null && motive.codePointCount(0, motive.length()) > MAX_MOTIVE_LENGTH) {
            errors.add(issue("MOTIVO_LARGO", "motive",
                    "El motivo admite como máximo " + MAX_MOTIVE_LENGTH + " caracteres."));
        }

        if (checkPrices && !isin.isEmpty() && context.instrumentKnown() && dateUsable) {
            checkAgainstPrices(date, price, context, errors, warnings);
        }

        if (type.isPresent() && quantity != null && dateUsable && !isin.isEmpty() && context.instrumentKnown()) {
            checkCoverage(date, type.get(), quantity, context, errors);
            if (price != null) {
                checkDuplicate(date, type.get(), quantity, price, context, warnings);
            }
        }

        if (!errors.isEmpty()) {
            return new TradeValidation(null, List.copyOf(errors), List.copyOf(warnings));
        }
        TradeDraft draft = new TradeDraft(isin, date, type.orElseThrow(), quantity, price, commission, amountEur, motive);
        return new TradeValidation(draft, List.of(), List.copyOf(warnings));
    }

    // ---- precios -------------------------------------------------------------------------------

    private static void checkAgainstPrices(
            LocalDate date, BigDecimal price, TradeContext context,
            List<ValidationIssue> errors, List<ValidationIssue> warnings) {
        PriceSeries series = context.series();
        if (series.isEmpty()) {
            errors.add(issue("SIN_PRECIOS", "isin",
                    "Todavía no hay precios de este instrumento, así que no se puede comprobar la operación. "
                            + "Lanza el recolector para descargarlos y vuelve a intentarlo."));
            return;
        }

        if (context.launchDate() != null && date.isBefore(context.launchDate())) {
            errors.add(issue("FECHA_ANTERIOR_AL_LANZAMIENTO", "date",
                    "El fondo se lanzó el " + context.launchDate() + ": no se pudo operar antes."));
        } else if (date.isBefore(series.firstDate())) {
            errors.add(issue("FECHA_ANTERIOR_A_PRIMER_PRECIO", "date",
                    "El primer precio disponible es del " + series.firstDate()
                            + ": no se puede revisar una operación anterior."));
        } else if (!date.isAfter(series.lastDate())) {
            PricePoint close = series.closeOnOrBefore(date).orElseThrow();
            if (!close.date().equals(date)) {
                warnings.add(issue("FECHA_SIN_COTIZACION", "date",
                        "El " + date + " no hubo cotización (fin de semana o festivo). Se usará el cierre del "
                                + close.date() + "."));
            }
            if (price != null) {
                BigDecimal deviation = price.divide(close.close(), 8, RoundingMode.HALF_EVEN)
                        .subtract(BigDecimal.ONE).abs();
                BigDecimal threshold = context.priceDeviationPct().divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_EVEN);
                if (deviation.compareTo(threshold) > 0) {
                    warnings.add(issue("PRECIO_DISTINTO_DEL_CIERRE", "price", String.format(Locale.ROOT,
                            "El precio %s € se aleja un %.1f %% del cierre del %s (%s €): ¿listado equivocado, "
                                    + "error de tecleo o split?",
                            price.stripTrailingZeros().toPlainString(), deviation.doubleValue() * 100,
                            close.date(), close.close().stripTrailingZeros().toPlainString())));
                }
            }
        }

        long daysWithoutData = ChronoUnit.DAYS.between(series.lastDate(), context.today());
        if (daysWithoutData > context.staleDays()) {
            warnings.add(issue("DATO_ANTIGUO", "date",
                    "El último precio es del " + series.lastDate() + " (hace " + daysWithoutData
                            + " días). Lanza el recolector."));
        }
    }

    // ---- ventas y duplicados -------------------------------------------------------------------

    /**
     * Ninguna venta debe quedar por encima de lo comprado hasta su fecha, con esta operación incluida.
     * Vale para cualquier tipo: al editar una compra (menos cantidad, fecha posterior) también puede
     * dejar sin cobertura una venta que ya existía.
     */
    private static void checkCoverage(
            LocalDate date, TradeType type, BigDecimal quantity, TradeContext context, List<ValidationIssue> errors) {
        List<ExistingTrade> all = new ArrayList<>(context.existing());
        all.add(new ExistingTrade(null, date, type, quantity, BigDecimal.ONE));
        Optional<Holdings.Shortfall> shortfall = Holdings.firstShortfall(all);
        if (shortfall.isEmpty()) {
            return;
        }
        if (type == TradeType.SELL && shortfall.get().date().equals(date)) {
            BigDecimal held = Holdings.heldOn(context.existing(), date).max(BigDecimal.ZERO);
            errors.add(issue("VENTA_SUPERA_LO_COMPRADO", "quantity", "Vendes " + plain(quantity)
                    + " unidades, pero a fecha " + date + " solo tienes " + plain(held) + "."));
        } else {
            errors.add(issue("VENTA_SUPERA_LO_COMPRADO", "quantity", "Con esta operación la venta del "
                    + shortfall.get().date() + " se quedaría sin unidades suficientes."));
        }
    }

    /**
     * Comprueba que, al quitar una operación (borrarla o moverla a otro instrumento), las que quedan
     * siguen cubiertas: no se puede borrar una compra de la que depende una venta.
     *
     * @param remaining las operaciones del instrumento <b>sin</b> la que se quita
     */
    public static Optional<ValidationIssue> validateRemoval(List<ExistingTrade> remaining) {
        return Holdings.firstShortfall(remaining).map(shortfall -> issue("QUITAR_DEJA_VENTA_SIN_COBERTURA", "id",
                "Sin esta operación, la venta del " + shortfall.date() + " se quedaría sin unidades suficientes."));
    }

    private static void checkDuplicate(
            LocalDate date, TradeType type, BigDecimal quantity, BigDecimal price,
            TradeContext context, List<ValidationIssue> warnings) {
        boolean duplicate = context.existing().stream().anyMatch(t ->
                t.date().equals(date) && t.type() == type
                        && t.quantity().compareTo(quantity) == 0 && t.price().compareTo(price) == 0);
        if (duplicate) {
            warnings.add(issue("OPERACION_DUPLICADA", "date",
                    "Ya hay una operación igual (mismo instrumento, fecha, tipo, cantidad y precio)."));
        }
    }

    // ---- números -------------------------------------------------------------------------------

    private static BigDecimal positive(
            BigDecimal value, String field, String code, String label, List<ValidationIssue> errors) {
        if (value == null) {
            errors.add(issue(code + "_OBLIGATORIA", field, label + " es obligatoria."));
            return null;
        }
        if (value.signum() <= 0) {
            errors.add(issue(code + "_NO_POSITIVA", field, label + " debe ser mayor que cero."));
            return null;
        }
        return fits(value, field, code, label, errors) ? value : null;
    }

    private static BigDecimal optionalPositive(
            BigDecimal value, String field, String code, String label, List<ValidationIssue> errors) {
        if (value == null) {
            return null;
        }
        if (value.signum() <= 0) {
            errors.add(issue(code + "_NO_POSITIVO", field, label + " debe ser mayor que cero."));
            return null;
        }
        return fits(value, field, code, label, errors) ? value : null;
    }

    private static BigDecimal optionalNonNegative(
            BigDecimal value, String field, String code, String label, List<ValidationIssue> errors) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0) {
            errors.add(issue(code + "_NEGATIVA", field, label + " no puede ser negativa."));
            return null;
        }
        return fits(value, field, code, label, errors) ? value : null;
    }

    private static boolean fits(BigDecimal value, String field, String code, String label, List<ValidationIssue> errors) {
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() > MAX_DECIMALS || stripped.precision() - stripped.scale() > MAX_INTEGER_DIGITS) {
            errors.add(issue(code + "_FORMATO", field, label + " admite hasta " + MAX_INTEGER_DIGITS
                    + " cifras enteras y " + MAX_DECIMALS + " decimales."));
            return false;
        }
        return true;
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static ValidationIssue issue(String code, String field, String message) {
        return new ValidationIssue(code, field, message);
    }
}
