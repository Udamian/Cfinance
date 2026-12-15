package com.cfinance.backend.efectivo;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cash")
class CashController {

    private final CashService service;

    CashController(CashService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<CashView> create(@RequestBody CashRequest request) {
        CashView created = service.create(request);
        return ResponseEntity.created(URI.create("/cash/" + created.id())).body(created);
    }

    @GetMapping
    List<CashView> list(@RequestParam("portfolioId") Long portfolioId) {
        return service.list(portfolioId);
    }

    @GetMapping("/{id}")
    ResponseEntity<CashView> get(@PathVariable("id") Long id) {
        return service.find(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    ResponseEntity<CashView> update(@PathVariable("id") Long id, @RequestBody CashRequest request) {
        return service.update(id, request).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        if (service.delete(id)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
