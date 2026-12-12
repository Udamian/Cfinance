package com.cfinance.backend.instrumentos;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ListingRepository extends JpaRepository<ListingEntity, Long> {

    boolean existsBySymbol(String symbol);

    List<ListingEntity> findByIsinIn(Collection<String> isins);
}
