package com.cfinance.backend.carteras;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/carteras")
class PortfolioController {

    private final PortfolioService service;

    PortfolioController(PortfolioService service) {
        this.service = service;
    }

    @GetMapping
    List<PortfolioView> list() {
        return service.list();
    }

    @PostMapping
    ResponseEntity<PortfolioView> create(@RequestBody PortfolioRequest request) {
        PortfolioView created = service.create(request);
        return ResponseEntity.created(URI.create("/carteras/" + created.id())).body(created);
    }
}
