package com.cfinance.backend.copia;

import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/backup")
class BackupController {

    private final BackupService service;

    BackupController(BackupService service) {
        this.service = service;
    }

    @GetMapping
    BackupFile export(@RequestParam("portfolioId") Long portfolioId) {
        return service.export(portfolioId);
    }

    @PostMapping("/restore")
    ResponseEntity<RestoreResult> restore(@RequestBody BackupFile file) {
        RestoreResult result = service.restore(file);
        return ResponseEntity.created(URI.create("/carteras/" + result.portfolio().id())).body(result);
    }
}
