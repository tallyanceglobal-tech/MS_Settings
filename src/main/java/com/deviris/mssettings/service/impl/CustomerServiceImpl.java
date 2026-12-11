package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctSite;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.mapper.EntityCopyHelper;
import com.deviris.mssettings.repository.CustAccountRepository;
import com.deviris.mssettings.repository.CustAcctSiteRepository;
import com.deviris.mssettings.service.CustomerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class CustomerServiceImpl implements CustomerService {

	@Autowired
	private CustAccountRepository custAccountRepository;

	@Autowired
	private CustAcctSiteRepository custAcctSiteRepository;

	@Override
	@Transactional(readOnly = true)
	public List<CustAccount> getAllCustomers() {
		return custAccountRepository.findAll();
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
	public CustAccount getCustomerAccountBySiteId(Long siteId) {
		CustAcctSite site = custAcctSiteRepository.findById(siteId)
				.orElseThrow(() -> new ResourceNotFoundException("Customer site not found for id=" + siteId));
		return getCustomer(site.getCustAccountId());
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
		requireMaxLength("ruleName", account.getRuleName(), 255);
	}

	private static void requireMaxLength(String field, String value, int max) {
		if (value != null && value.length() > max) {
			throw new InvalidRequestException(field + " exceeds max length of " + max);
		}
	}
}
