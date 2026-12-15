package com.cfinance.backend.valoracion;

import com.cfinance.backend.analisis.PriceSeries;
import java.util.List;

/** Un instrumento de la cartera con todas sus operaciones y su serie de cierres (vacía si no hay precios). */
public record Holding(String isin, String name, List<Movement> movements, PriceSeries prices) {
}
