package com.cfinance.backend.instrumentos;

import org.springframework.data.jpa.repository.JpaRepository;

interface InstrumentRepository extends JpaRepository<InstrumentEntity, String> {
}
