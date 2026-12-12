package com.cfinance.backend.operaciones;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationRepository extends JpaRepository<OperationEntity, Long> {

    List<OperationEntity> findByPortfolioId(Long portfolioId);

    List<OperationEntity> findByPortfolioIdAndIsin(Long portfolioId, String isin);

    List<OperationEntity> findByPortfolioIdOrderByDateDescIdDesc(Long portfolioId);
}
