package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctSite;

import java.util.List;

public interface CustomerService {

	List<CustAccount> getAllCustomers();

	CustAccount getCustomer(Long customerId);

	CustAccount createCustomer(CustAccount request);

	CustAccount updateCustomer(Long customerId, CustAccount request);

	List<CustAcctSite> getSitesByCustomerId(Long customerId);

	CustAccount getCustomerAccountBySiteId(Long siteId);
}
