package com.cfinance.backend.operaciones;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/trades")
class TradeController {

    private final TradeService service;
    private final ReviewService reviews;

    TradeController(TradeService service, ReviewService reviews) {
        this.service = service;
        this.reviews = reviews;
    }

    @PostMapping
    ResponseEntity<TradeCreated> create(@RequestBody TradeRequest request) {
        TradeCreated created = service.create(request);
        return ResponseEntity.created(URI.create("/trades/" + created.trade().id())).body(created);
    }

    @GetMapping
    List<TradeView> list(@RequestParam("portfolioId") Long portfolioId) {
        return service.list(portfolioId);
    }

    @GetMapping("/{id}")
    ResponseEntity<TradeView> get(@PathVariable("id") Long id) {
        return service.find(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/review")
    ResponseEntity<TradeReview> review(@PathVariable("id") Long id) {
        return reviews.review(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }
}
