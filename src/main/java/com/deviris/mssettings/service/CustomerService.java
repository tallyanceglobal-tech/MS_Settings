package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctContact;
import com.deviris.mssettings.entity.CustAcctSite;

import java.util.List;

public interface CustomerService {

	List<CustAccount> getAllCustomers();

	List<CustAccount> listCustomers(String search, Long custAccountId, String accountNumber);

	CustAccount getCustomer(Long customerId);

	CustAccount createCustomer(CustAccount request);

	CustAccount updateCustomer(Long customerId, CustAccount request);

	List<CustAcctSite> getSitesByCustomerId(Long customerId);

	List<CustAcctSite> getAllSites();

	List<CustAcctSite> listSites(Long custAccountId, String search);

	CustAcctSite getSite(Long siteId);

	CustAccount getCustomerAccountBySiteId(Long siteId);

	List<CustAcctContact> getAllContacts();

	List<CustAcctContact> listContacts(Long custAccountId, Long custAcctSiteId, String search);

	CustAcctContact getContact(Long contactId);

	List<CustAcctContact> getContactsByCustomerId(Long customerId);
}
