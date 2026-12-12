package com.cfinance.backend.carteras;

/** Alta de una cartera. {@code demo} es falso si no se indica. */
public record PortfolioRequest(String name, Boolean demo) {
}
