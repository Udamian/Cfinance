package com.cfinance.backend.efectivo;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashRepository extends JpaRepository<CashEntity, Long> {

    List<CashEntity> findByPortfolioIdOrderByNameAscSinceAsc(Long portfolioId);

    Optional<CashEntity> findByPortfolioIdAndNameAndSince(Long portfolioId, String name, LocalDate since);
}
