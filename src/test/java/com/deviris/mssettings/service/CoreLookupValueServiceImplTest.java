package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.LookupTypeResponse;
import com.deviris.mssettings.dto.LookupTypeWriteRequest;
import com.deviris.mssettings.dto.LookupTypesResponse;
import com.deviris.mssettings.dto.LookupValueResponse;
import com.deviris.mssettings.dto.LookupValueWriteRequest;
import com.deviris.mssettings.dto.LookupValuesResponse;
import com.deviris.mssettings.entity.CoreLookupValue;
import com.deviris.mssettings.entity.CoreSettingMenu;
import com.deviris.mssettings.exception.ForbiddenException;
import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.repository.CoreLookupValueRepository;
import com.deviris.mssettings.repository.LookupTypeAggregate;
import com.deviris.mssettings.service.impl.CoreLookupValueServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CoreLookupValueServiceImplTest {

	@Mock
	private CoreLookupValueRepository repository;

	@Mock
	private RoleAccessService roleAccessService;

	@Mock
	private CurrentUserService currentUserService;

	@Mock
	private MenuCatalogService menuCatalogService;

	@InjectMocks
	private CoreLookupValueServiceImpl service;

	@BeforeEach
	void currentTenant() {
		when(roleAccessService.resolveTenantIdForCurrentUser()).thenReturn(200L);
	}

	@Test
	void listTypes_returnsCountsAndSearch() {
		when(repository.summarizeTypes(200L)).thenReturn(List.of(
				aggregate("ACCOUNTING_ENTRY_STATUS", "Accounting Entry status", "Accounting Entry status", "Y", 5L),
				aggregate("YES_NO", "Yes No", "Yes No", "Y", 2L)));

		LookupTypesResponse result = service.listTypes("account", 1, 500);

		assertThat(result.getTotalElements()).isEqualTo(1);
		assertThat(result.getData()).hasSize(1);
		assertThat(result.getData().get(0).getLookupType()).isEqualTo("ACCOUNTING_ENTRY_STATUS");
		assertThat(result.getData().get(0).getValueCount()).isEqualTo(5);
		assertThat(result.getData().get(0).isEditable()).isTrue();
	}

	@Test
	void getByLookupType_usesTenantAwareQuery() {
		CoreLookupValue row = value(11L, "YES_NO", "Y", "Yes");
		when(repository.findVisibleByLookupType(eq("YES_NO"), eq(200L), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(row)));
		when(repository.summarizeTypes(200L)).thenReturn(List.of(
				aggregate("YES_NO", "Yes No", "Yes No", "Y", 1L)));

		LookupValuesResponse result = service.getByLookupType("YES_NO", null, 1, 20, null);

		assertThat(result.getTotalElements()).isEqualTo(1);
		assertThat(result.getLookupName()).isEqualTo("Yes No");
		assertThat(result.getData()).hasSize(1);
		LookupValueResponse first = (LookupValueResponse) result.getData().get(0);
		assertThat(first.getLookupCode()).isEqualTo("Y");
		assertThat(first.getMeaning()).isEqualTo("Yes");
	}

	@Test
	void getByLookupType_acceptsAnotherType() {
		CoreLookupValue row = value(21L, "ACCOUNTING_ENTRY_STATUS", "ERROR", "Error");
		when(repository.findVisibleByLookupType(eq("ACCOUNTING_ENTRY_STATUS"), eq(200L), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(row)));
		when(repository.summarizeTypes(200L)).thenReturn(List.of(
				aggregate("ACCOUNTING_ENTRY_STATUS", "Accounting Entry status", "Accounting Entry status", "Y", 5L)));

		LookupValuesResponse result = service.getByLookupType("ACCOUNTING_ENTRY_STATUS", null, 1, 20, null);

		assertThat(result.getLookupType()).isEqualTo("ACCOUNTING_ENTRY_STATUS");
		assertThat(result.getValueCount()).isEqualTo(5);
		LookupValueResponse first = (LookupValueResponse) result.getData().get(0);
		assertThat(first.getLookupCode()).isEqualTo("ERROR");
	}

	@Test
	void createValue_savesWhenTypeIsEditable() {
		stubWritableMenu();
		when(currentUserService.requireCurrentUserId()).thenReturn(9L);
		CoreLookupValue template = value(1L, "YES_NO", "Y", "Yes");
		template.setLookupTypeDesc("Yes No");
		template.setLookupTypePurpose("Yes No");
		template.setEditableFlag("Y");
		when(repository.findVisibleRowsByLookupType("YES_NO", 200L)).thenReturn(List.of(template));
		when(repository.summarizeTypes(200L)).thenReturn(List.of(
				aggregate("YES_NO", "Yes No", "Yes No", "Y", 2L)));
		when(repository.countDuplicateCode("YES_NO", "M", "US", 200L, null)).thenReturn(0L);
		when(repository.save(any(CoreLookupValue.class))).thenAnswer(invocation -> {
			CoreLookupValue saved = invocation.getArgument(0);
			saved.setLookupValueId(22L);
			return saved;
		});

		LookupValueWriteRequest request = writeRequest("YES_NO", "M", "Maybe", "Maybe", "US", 3L);
		LookupValueResponse created = service.createValue(request);

		assertThat(created.getLookupValueId()).isEqualTo(22L);
		assertThat(created.getLookupType()).isEqualTo("YES_NO");
		assertThat(created.getEnabledFlag()).isEqualTo("Y");
		assertThat(created.getLookupCode()).isEqualTo("M");
	}

	@Test
	void createValue_rejectsDuplicateCode() {
		stubWritableMenu();
		CoreLookupValue template = value(1L, "YES_NO", "Y", "Yes");
		template.setEditableFlag("Y");
		when(repository.findVisibleRowsByLookupType("YES_NO", 200L)).thenReturn(List.of(template));
		when(repository.summarizeTypes(200L)).thenReturn(List.of(
				aggregate("YES_NO", "Yes No", "Yes No", "Y", 2L)));
		when(repository.countDuplicateCode("YES_NO", "Y", "US", 200L, null)).thenReturn(1L);

		assertThatThrownBy(() -> service.createValue(writeRequest("YES_NO", "Y", "Yes", "Yes", "US", 3L)))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("already used");
		verify(repository, never()).save(any());
	}

	@Test
	void createValue_rejectsReadOnlyRole() {
		when(currentUserService.requireCurrentUser()).thenReturn(null);
		CoreSettingMenu menu = new CoreSettingMenu();
		menu.setUiName("Core Lookup");
		menu.setPerName("CORE_LOOKUP");
		when(menuCatalogService.menusForTenant(200L)).thenReturn(List.of(menu));
		when(roleAccessService.currentUserHasPermission("CORE_LOOKUP")).thenReturn(true);
		when(roleAccessService.currentUserPermissionIsReadOnly("CORE_LOOKUP")).thenReturn(true);

		assertThatThrownBy(() -> service.createValue(writeRequest("YES_NO", "M", "Maybe", "Maybe", "US", 3L)))
				.isInstanceOf(ForbiddenException.class);
	}

	@Test
	void updateValue_notFound() {
		stubWritableMenu();
		when(repository.findVisibleById(99L, 200L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.updateValue(99L, writeRequest("YES_NO", "Y", "Yes", "Yes", "US", 3L)))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void createType_insertsHeaderRow() {
		stubWritableMenu();
		when(currentUserService.requireCurrentUserId()).thenReturn(9L);
		when(repository.findVisibleRowsByLookupType("PAYMENT_MODE", 200L)).thenReturn(List.of());
		when(repository.save(any(CoreLookupValue.class))).thenAnswer(invocation -> invocation.getArgument(0));

		LookupTypeWriteRequest request = new LookupTypeWriteRequest();
		request.setLookupType("PAYMENT_MODE");
		request.setLookupName("Payment Mode");
		request.setPurpose("How a customer pays");

		LookupTypeResponse created = service.createType(request);

		assertThat(created.getLookupType()).isEqualTo("PAYMENT_MODE");
		assertThat(created.getLookupName()).isEqualTo("Payment Mode");
		assertThat(created.getPurpose()).isEqualTo("How a customer pays");
		assertThat(created.isEditable()).isTrue();
		assertThat(created.getValueCount()).isEqualTo(0);
	}

	@Test
	void createType_rejectsDuplicate() {
		stubWritableMenu();
		when(repository.findVisibleRowsByLookupType("YES_NO", 200L))
				.thenReturn(List.of(value(1L, "YES_NO", "Y", "Yes")));

		LookupTypeWriteRequest request = new LookupTypeWriteRequest();
		request.setLookupType("YES_NO");

		assertThatThrownBy(() -> service.createType(request))
				.isInstanceOf(InvalidRequestException.class)
				.hasMessageContaining("already exists");
		verify(repository, never()).save(any());
	}

	@Test
	void getType_missing() {
		when(repository.summarizeTypes(200L)).thenReturn(List.of());

		assertThatThrownBy(() -> service.getType("MISSING"))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	private void stubWritableMenu() {
		when(currentUserService.requireCurrentUser()).thenReturn(null);
		CoreSettingMenu menu = new CoreSettingMenu();
		menu.setUiName("Core Lookup");
		menu.setPerName("CORE_LOOKUP");
		when(menuCatalogService.menusForTenant(200L)).thenReturn(List.of(menu));
		when(roleAccessService.currentUserHasPermission("CORE_LOOKUP")).thenReturn(true);
		when(roleAccessService.currentUserPermissionIsReadOnly("CORE_LOOKUP")).thenReturn(false);
	}

	private static LookupValueWriteRequest writeRequest(
			String type, String code, String meaning, String description, String language, Long applicationId) {
		LookupValueWriteRequest request = new LookupValueWriteRequest();
		request.setLookupType(type);
		request.setLookupCode(code);
		request.setMeaning(meaning);
		request.setDescription(description);
		request.setLanguage(language);
		request.setApplicationId(applicationId);
		request.setEnabledFlag("Y");
		return request;
	}

	private static CoreLookupValue value(Long id, String type, String code, String meaning) {
		CoreLookupValue row = new CoreLookupValue();
		row.setLookupValueId(id);
		row.setLookupType(type);
		row.setLookupCode(code);
		row.setMeaning(meaning);
		row.setEnabledFlag("Y");
		row.setTenantId(200L);
		return row;
	}

	private static LookupTypeAggregate aggregate(
			String type, String name, String purpose, String editable, Long count) {
		return new LookupTypeAggregate() {
			@Override
			public String getLookupType() {
				return type;
			}

			@Override
			public String getLookupName() {
				return name;
			}

			@Override
			public String getPurpose() {
				return purpose;
			}

			@Override
			public String getEditableFlag() {
				return editable;
			}

			@Override
			public Long getValueCount() {
				return count;
			}
		};
	}
}
