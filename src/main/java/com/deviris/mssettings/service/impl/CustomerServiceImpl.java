package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctContact;
import com.deviris.mssettings.entity.CustAcctSite;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.mapper.EntityCopyHelper;
import com.deviris.mssettings.repository.CustAccountRepository;
import com.deviris.mssettings.repository.CustAcctContactRepository;
import com.deviris.mssettings.repository.CustAcctSiteRepository;
import com.deviris.mssettings.service.CustomerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class CustomerServiceImpl implements CustomerService {

	@Autowired
	private CustAccountRepository custAccountRepository;

	@Autowired
	private CustAcctSiteRepository custAcctSiteRepository;

	@Autowired
	private CustAcctContactRepository custAcctContactRepository;

	@Override
	@Transactional(readOnly = true)
	public List<CustAccount> getAllCustomers() {
		return listCustomers(null, null, null);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAccount> listCustomers(String search, Long custAccountId, String accountNumber) {
		return custAccountRepository.findAll().stream()
				.filter(row -> custAccountId == null || custAccountId.equals(row.getCustAccountId()))
				.filter(row -> !StringUtils.hasText(accountNumber)
						|| accountNumber.trim().equalsIgnoreCase(nullToEmpty(row.getAccountNumber())))
				.filter(row -> matchesSearch(search, row.getAccountNumber(), row.getAccountName(),
						row.getCustAccountId() == null ? null : String.valueOf(row.getCustAccountId())))
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public CustAccount getCustomer(Long customerId) {
		return custAccountRepository.findById(customerId)
				.orElseThrow(() -> new ResourceNotFoundException("Customer not found for id=" + customerId));
	}

	@Override
	public CustAccount createCustomer(CustAccount request) {
		validateForWrite(request, true);
		LocalDate today = LocalDate.now();
		request.setCustAccountId(null);
		if (request.getCreationDate() == null) {
			request.setCreationDate(today);
		}
		if (request.getLastUpdateDate() == null) {
			request.setLastUpdateDate(today);
		}
		if (request.getCreatedBy() == null) {
			request.setCreatedBy(0L);
		}
		if (request.getLastUpdatedBy() == null) {
			request.setLastUpdatedBy(request.getCreatedBy());
		}
		return custAccountRepository.save(request);
	}

	@Override
	public CustAccount updateCustomer(Long customerId, CustAccount request) {
		CustAccount existing = getCustomer(customerId);
		EntityCopyHelper.copyNonNull(request, existing, "custAccountId");
		existing.setCustAccountId(customerId);
		validateForWrite(existing, false);
		existing.setLastUpdateDate(LocalDate.now());
		if (existing.getLastUpdatedBy() == null) {
			existing.setLastUpdatedBy(0L);
		}
		return custAccountRepository.save(existing);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAcctSite> getSitesByCustomerId(Long customerId) {
		getCustomer(customerId);
		return custAcctSiteRepository.findByCustAccountId(customerId);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAcctSite> getAllSites() {
		return listSites(null, null);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAcctSite> listSites(Long custAccountId, String search) {
		List<CustAcctSite> rows = custAccountId == null
				? custAcctSiteRepository.findAll()
				: custAcctSiteRepository.findByCustAccountId(custAccountId);
		return rows.stream()
				.filter(row -> matchesSearch(search, row.getSiteName(), row.getSiteNumber(), row.getPurpose(),
						row.getCustAcctSiteId() == null ? null : String.valueOf(row.getCustAcctSiteId())))
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public CustAcctSite getSite(Long siteId) {
		return custAcctSiteRepository.findById(siteId)
				.orElseThrow(() -> new ResourceNotFoundException("Customer site not found for id=" + siteId));
	}

	@Override
	@Transactional(readOnly = true)
	public CustAccount getCustomerAccountBySiteId(Long siteId) {
		return getCustomer(getSite(siteId).getCustAccountId());
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAcctContact> getAllContacts() {
		return listContacts(null, null, null);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAcctContact> listContacts(Long custAccountId, Long custAcctSiteId, String search) {
		List<CustAcctContact> rows;
		if (custAccountId != null && custAcctSiteId != null) {
			rows = custAcctContactRepository.findByCustAccountIdAndCustAcctSiteId(custAccountId, custAcctSiteId);
		} else if (custAccountId != null) {
			rows = custAcctContactRepository.findByCustAccountId(custAccountId);
		} else if (custAcctSiteId != null) {
			rows = custAcctContactRepository.findByCustAcctSiteId(custAcctSiteId);
		} else {
			rows = custAcctContactRepository.findAll();
		}
		return rows.stream()
				.filter(row -> matchesSearch(search, row.getContactName(), row.getEmailAddress(), row.getRoleType(),
						row.getContactId() == null ? null : String.valueOf(row.getContactId())))
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public CustAcctContact getContact(Long contactId) {
		return custAcctContactRepository.findById(contactId)
				.orElseThrow(() -> new ResourceNotFoundException("Customer contact not found for id=" + contactId));
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustAcctContact> getContactsByCustomerId(Long customerId) {
		getCustomer(customerId);
		return custAcctContactRepository.findByCustAccountId(customerId);
	}

	private void validateForWrite(CustAccount account, boolean creating) {
		if (creating || account.getAccountNumber() != null) {
			if (!StringUtils.hasText(account.getAccountNumber())) {
				throw new InvalidRequestException("accountNumber is required");
			}
		}
		requireMaxLength("accountNumber", account.getAccountNumber(), 30);
		requireMaxLength("accountName", account.getAccountName(), 240);
		requireMaxLength("status", account.getStatus(), 1);
		requireMaxLength("customerType", account.getCustomerType(), 30);
		requireMaxLength("customerClass", account.getCustomerClass(), 150);
		requireMaxLength("primaryFlag", account.getPrimaryFlag(), 1);
		requireMaxLength("source", account.getSource(), 50);
		requireMaxLength("attributeCategory", account.getAttributeCategory(), 30);
		requireMaxLength("paymentTermId", account.getPaymentTermId(), 30);
		requireMaxLength("origSystemReference", account.getOrigSystemReference(), 240);
		requireMaxLength("origSystemReferenceValue", account.getOrigSystemReferenceValue(), 250);
		requireMaxLength("billingApplId", account.getBillingApplId(), 240);
	}

	private static void requireMaxLength(String field, String value, int max) {
		if (value != null && value.length() > max) {
			throw new InvalidRequestException(field + " exceeds max length of " + max);
		}
	}

	private static boolean matchesSearch(String search, String... values) {
		if (!StringUtils.hasText(search)) {
			return true;
		}
		String needle = search.trim().toLowerCase(Locale.ROOT);
		if (values == null) {
			return false;
		}
		for (String value : values) {
			if (value != null && value.toLowerCase(Locale.ROOT).contains(needle)) {
				return true;
			}
		}
		return false;
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}
}
