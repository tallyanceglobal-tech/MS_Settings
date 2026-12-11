package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CustAcctSite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustAcctSiteRepository extends JpaRepository<CustAcctSite, Long> {

	List<CustAcctSite> findByCustAccountId(Long custAccountId);
}
