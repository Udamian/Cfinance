package com.cfinance.backend.operaciones;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface LotRepository extends JpaRepository<LotEntity, Long> {

    List<LotEntity> findByPurchaseIdIn(Collection<Long> purchaseIds);
}
