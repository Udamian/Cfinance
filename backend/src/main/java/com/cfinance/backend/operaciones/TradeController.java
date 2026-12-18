package com.cfinance.backend.operaciones;

import java.net.URI;
import java.util.List;
import java.util.Optional;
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
@RequestMapping("/trades")
class TradeController {

    private final TradeService service;
    private final ReviewService reviews;
    private final CompareService comparisons;

    TradeController(TradeService service, ReviewService reviews, CompareService comparisons) {
        this.service = service;
        this.reviews = reviews;
        this.comparisons = comparisons;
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

    @PutMapping("/{id}")
    ResponseEntity<TradeCreated> update(@PathVariable("id") Long id, @RequestBody TradeRequest request) {
        return service.update(id, request).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        if (service.delete(id)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }

    @GetMapping("/{id}/review")
    ResponseEntity<Review> review(@PathVariable("id") Long id) {
        Optional<Review> review = reviews.review(id);
        if (review.isPresent()) {
            return ResponseEntity.ok(review.get());
        }
        return ResponseEntity.notFound().build();
    }

    @GetMapping("/{id}/compare")
    ResponseEntity<TradeComparison> compare(
            @PathVariable("id") Long id, @RequestParam(name = "alt", required = false) String alt) {
        return comparisons.compare(id, alt).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/alternatives")
    ResponseEntity<TradeAlternatives> alternatives(@PathVariable("id") Long id) {
        return comparisons.compareAll(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }
}
