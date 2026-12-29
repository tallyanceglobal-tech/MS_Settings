package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.CustAccount;
import com.deviris.mssettings.entity.CustAcctContact;
import com.deviris.mssettings.entity.CustAcctSite;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CustAccountRepository;
import com.deviris.mssettings.repository.CustAcctContactRepository;
import com.deviris.mssettings.repository.CustAcctSiteRepository;
import com.deviris.mssettings.service.impl.CustomerServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceImplTest {

	@Mock
	private CustAccountRepository custAccountRepository;

	@Mock
	private CustAcctSiteRepository custAcctSiteRepository;

	@Mock
	private CustAcctContactRepository custAcctContactRepository;

	@InjectMocks
	private CustomerServiceImpl service;

	@Test
	void getAllCustomers_returnsList() {
		CustAccount account = new CustAccount();
		account.setCustAccountId(1L);
		when(custAccountRepository.findAll()).thenReturn(List.of(account));

		assertThat(service.getAllCustomers()).hasSize(1);
	}

	@Test
	void listCustomers_filtersBySearch() {
		CustAccount match = new CustAccount();
		match.setCustAccountId(3L);
		match.setAccountNumber("ABC Customer");
		match.setAccountName("ABC Account");
		CustAccount other = new CustAccount();
		other.setCustAccountId(4L);
		other.setAccountNumber("ZZ");
		other.setAccountName("Other");
		when(custAccountRepository.findAll()).thenReturn(List.of(match, other));

		assertThat(service.listCustomers("abc", null, null)).containsExactly(match);
	}

	@Test
	void listSites_filtersByCustomer() {
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(1L);
		site.setCustAccountId(3L);
		site.setSiteName("HYD");
		when(custAcctSiteRepository.findByCustAccountId(3L)).thenReturn(List.of(site));

		assertThat(service.listSites(3L, null)).containsExactly(site);
	}

	@Test
	void getCustomer_notFound() {
		when(custAccountRepository.findById(50L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getCustomer(50L))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void createCustomer_requiresAccountNumber() {
		CustAccount request = new CustAccount();
		request.setAccountName("No Number");

		assertThatThrownBy(() -> service.createCustomer(request))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("accountNumber");
	}

	@Test
	void createCustomer_rejectsBlankAccountNumber() {
		CustAccount request = new CustAccount();
		request.setAccountNumber("   ");
		request.setAccountName("Blank");

		assertThatThrownBy(() -> service.createCustomer(request))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("accountNumber");
	}

	@Test
	void createCustomer_rejectsAccountNumberLongerThan30() {
		CustAccount request = new CustAccount();
		request.setAccountNumber("1234567890123456789012345678901");
		request.setAccountName("Len31");

		assertThatThrownBy(() -> service.createCustomer(request))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("accountNumber exceeds max length of 30");
	}

	@Test
	void createCustomer_rejectsStatusLongerThan1() {
		CustAccount request = new CustAccount();
		request.setAccountNumber("OK-STATUS");
		request.setStatus("true");

		assertThatThrownBy(() -> service.createCustomer(request))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("status exceeds max length of 1");
	}

	@Test
	void getSitesByCustomerId_customerMissing_throws() {
		when(custAccountRepository.findById(404L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getSitesByCustomerId(404L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("404");
	}

	@Test
	void createCustomer_setsDefaultsAndSaves() {
		CustAccount request = new CustAccount();
		request.setAccountNumber("C-1");
		request.setAccountName("Acme");

		when(custAccountRepository.save(any(CustAccount.class))).thenAnswer(inv -> {
			CustAccount saved = inv.getArgument(0);
			saved.setCustAccountId(11L);
			return saved;
		});

		CustAccount created = service.createCustomer(request);

		assertThat(created.getCustAccountId()).isEqualTo(11L);
		assertThat(created.getCreatedBy()).isEqualTo(0L);
		assertThat(created.getCreationDate()).isNotNull();
		assertThat(created.getLastUpdateDate()).isNotNull();
		verify(custAccountRepository).save(any(CustAccount.class));
	}

	@Test
	void updateCustomer_updatesName() {
		CustAccount existing = new CustAccount();
		existing.setCustAccountId(2L);
		existing.setAccountNumber("C-2");
		existing.setAccountName("Old");

		CustAccount request = new CustAccount();
		request.setAccountName("New");

		when(custAccountRepository.findById(2L)).thenReturn(Optional.of(existing));
		when(custAccountRepository.save(any(CustAccount.class))).thenAnswer(inv -> inv.getArgument(0));

		CustAccount updated = service.updateCustomer(2L, request);

		assertThat(updated.getAccountName()).isEqualTo("New");
		assertThat(updated.getAccountNumber()).isEqualTo("C-2");
		assertThat(updated.getCustAccountId()).isEqualTo(2L);
	}

	@Test
	void getSitesByCustomerId_returnsSites() {
		CustAccount account = new CustAccount();
		account.setCustAccountId(3L);
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(30L);
		site.setCustAccountId(3L);
		site.setSiteName("Main");

		when(custAccountRepository.findById(3L)).thenReturn(Optional.of(account));
		when(custAcctSiteRepository.findByCustAccountId(3L)).thenReturn(List.of(site));

		List<CustAcctSite> sites = service.getSitesByCustomerId(3L);

		assertThat(sites).hasSize(1);
		assertThat(sites.get(0).getSiteName()).isEqualTo("Main");
	}

	@Test
	void getCustomerAccountBySiteId_resolvesParentAccount() {
		CustAcctSite site = new CustAcctSite();
		site.setCustAcctSiteId(9L);
		site.setCustAccountId(7L);

		CustAccount account = new CustAccount();
		account.setCustAccountId(7L);
		account.setAccountNumber("C-7");

		when(custAcctSiteRepository.findById(9L)).thenReturn(Optional.of(site));
		when(custAccountRepository.findById(7L)).thenReturn(Optional.of(account));

		CustAccount result = service.getCustomerAccountBySiteId(9L);

		assertThat(result.getAccountNumber()).isEqualTo("C-7");
	}

	@Test
	void getCustomerAccountBySiteId_siteMissing() {
		when(custAcctSiteRepository.findById(404L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getCustomerAccountBySiteId(404L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("site");
	}

	@Test
	void getAllContacts_returnsList() {
		CustAcctContact contact = new CustAcctContact();
		contact.setContactId(8L);
		when(custAcctContactRepository.findAll()).thenReturn(List.of(contact));

		assertThat(service.getAllContacts()).hasSize(1);
	}

	@Test
	void getContact_notFound() {
		when(custAcctContactRepository.findById(404L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getContact(404L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("contact");
	}

	@Test
	void getContactsByCustomerId_returnsContacts() {
		CustAccount account = new CustAccount();
		account.setCustAccountId(3L);
		CustAcctContact contact = new CustAcctContact();
		contact.setContactId(8L);
		contact.setCustAccountId(3L);
		contact.setContactName("Pat");

		when(custAccountRepository.findById(3L)).thenReturn(Optional.of(account));
		when(custAcctContactRepository.findByCustAccountId(3L)).thenReturn(List.of(contact));

		List<CustAcctContact> contacts = service.getContactsByCustomerId(3L);

		assertThat(contacts).hasSize(1);
		assertThat(contacts.get(0).getContactName()).isEqualTo("Pat");
	}
}
