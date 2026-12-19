package com.cfinance.backend.escenarios;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ScenarioController {

    private final ScenarioService service;

    ScenarioController(ScenarioService service) {
        this.service = service;
    }

    @GetMapping("/scenarios")
    ResponseEntity<ScenarioView> scenarios(@RequestParam("isin") String isin, @RequestParam("horizon") int horizon) {
        return service.scenarios(isin, horizon).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/scenarios/in-progress")
    List<InProgressView> inProgress(@RequestParam("portfolioId") Long portfolioId) {
        return service.inProgress(portfolioId);
    }
}
