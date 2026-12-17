package com.cfinance.backend.precios;

import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PriceController {

    private final PriceStatusService status;
    private final PriceHistoryService history;

    PriceController(PriceStatusService status, PriceHistoryService history) {
        this.status = status;
        this.history = history;
    }

    @GetMapping("/prices/status")
    List<PriceStatusView> status() {
        return status.status();
    }

    @GetMapping("/instruments/{isin}/history")
    ResponseEntity<PriceHistoryView> history(
            @PathVariable("isin") String isin,
            @RequestParam(name = "portfolioId", required = false) Long portfolioId,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return history.history(isin, portfolioId, from).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }
}
