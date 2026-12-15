package com.cfinance.backend.carteras;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/settings")
class SettingsController {

    private final SettingsService service;

    SettingsController(SettingsService service) {
        this.service = service;
    }

    @GetMapping
    SettingsView get(@RequestParam("portfolioId") Long portfolioId) {
        return service.get(portfolioId);
    }

    @PutMapping
    SettingsView update(@RequestParam("portfolioId") Long portfolioId, @RequestBody SettingsRequest request) {
        return service.update(portfolioId, request);
    }
}
