package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.RoleAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FileStorageServiceTest {

	@TempDir
	Path dir;

	private FileStorageService service(long tenantId) {
		RoleAccessService access = mock(RoleAccessService.class);
		when(access.resolveTenantIdForCurrentUser()).thenReturn(tenantId);
		return new FileStorageService(dir.toString(), access);
	}

	@Test
	void store_savesInTenantFolder_andResolvesBack() throws Exception {
		FileStorageService service = service(200);
		Map<String, Object> saved = service.store(new MockMultipartFile(
				"file", "C:\\drawings\\Mark A1 (rev 2).pdf", "application/pdf", new byte[] {1, 2, 3}));

		String fileName = (String) saved.get("fileName");
		assertTrue(fileName.endsWith("_Mark_A1_rev_2_.pdf"), fileName);
		assertEquals("Mark A1 (rev 2).pdf", saved.get("originalFileName"));
		assertEquals("/api/external/v1/files/" + fileName, saved.get("fileUrl"));
		Path path = service.resolve(fileName);
		assertEquals(dir.resolve("200").resolve(fileName).toAbsolutePath(), path);
		assertEquals(3, Files.size(path));
		assertEquals(path.toString(), saved.get("filePath"));
	}

	@Test
	void resolve_otherTenantOrTraversal_notFound() {
		Map<String, Object> saved = service(200).store(new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes()));
		FileStorageService other = service(201);
		assertThrows(ResourceNotFoundException.class, () -> other.resolve((String) saved.get("fileName")));
		assertThrows(ResourceNotFoundException.class, () -> other.resolve("../200/" + saved.get("fileName")));
		assertThrows(ResourceNotFoundException.class, () -> other.resolve("..%2Fsecret"));
	}

	@Test
	void store_emptyFile_rejected() {
		assertThrows(InvalidRequestException.class,
				() -> service(200).store(new MockMultipartFile("file", "a.txt", "text/plain", new byte[0])));
	}
}
