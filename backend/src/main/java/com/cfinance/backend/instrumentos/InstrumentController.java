package com.cfinance.backend.instrumentos;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/instruments")
class InstrumentController {

    private final InstrumentService service;

    InstrumentController(InstrumentService service) {
        this.service = service;
    }

    @GetMapping
    List<InstrumentView> list() {
        return service.list();
    }

    @GetMapping("/{isin}")
    ResponseEntity<InstrumentView> get(@PathVariable("isin") String isin) {
        return service.find(isin.strip().toUpperCase(Locale.ROOT))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    ResponseEntity<InstrumentView> register(@RequestBody InstrumentRequest request) {
        InstrumentView created = service.register(request);
        return ResponseEntity.created(URI.create("/instruments/" + created.isin())).body(created);
    }

    @PutMapping("/{isin}")
    ResponseEntity<InstrumentView> update(@PathVariable("isin") String isin, @RequestBody InstrumentRequest request) {
        return service.update(isin.strip().toUpperCase(Locale.ROOT), request)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
