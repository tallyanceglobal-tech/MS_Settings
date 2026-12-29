package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CustAcctContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustAcctContactRepository extends JpaRepository<CustAcctContact, Long> {

	List<CustAcctContact> findByCustAccountId(Long custAccountId);

	List<CustAcctContact> findByCustAcctSiteId(Long custAcctSiteId);

	List<CustAcctContact> findByCustAccountIdAndCustAcctSiteId(Long custAccountId, Long custAcctSiteId);
}
