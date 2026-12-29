package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.exception.InvalidRequestException;
import com.deviris.mssettings.exception.ResourceNotFoundException;
import com.deviris.mssettings.service.RoleAccessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Stores uploaded files on disk under {dir}/{tenantId}/{uuid}_{safeName}.
 * A tenant can only read files from its own folder.
 * filePath is the file's full location on the server; the UI saves it in the record's attachedFilePath.
 */
@Service
public class FileStorageService {

	private static final Pattern STORED_NAME = Pattern.compile("[0-9a-f]{32}_[A-Za-z0-9._-]{1,150}");
	private static final long MAX_BYTES = 50L * 1024 * 1024;

	private final Path root;
	private final RoleAccessService roleAccessService;

	public FileStorageService(
			@Value("${file-storage.dir:./data/files}") String dir,
			RoleAccessService roleAccessService) {
		this.root = Path.of(dir).toAbsolutePath().normalize();
		this.roleAccessService = roleAccessService;
	}

	public Map<String, Object> store(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new InvalidRequestException("Please choose a file to upload.");
		}
		if (file.getSize() > MAX_BYTES) {
			throw new InvalidRequestException("The file must be 50 MB or smaller.");
		}
		String original = originalName(file.getOriginalFilename());
		String stored = UUID.randomUUID().toString().replace("-", "") + "_" + safeName(original);
		Path folder = tenantFolder();
		try {
			Files.createDirectories(folder);
			try (InputStream in = file.getInputStream()) {
				Files.copy(in, folder.resolve(stored), StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException ex) {
			throw new IllegalStateException("The file could not be saved.", ex);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("fileName", stored);
		result.put("originalFileName", original);
		result.put("fileType", file.getContentType() == null ? "application/octet-stream" : file.getContentType());
		result.put("size", file.getSize());
		result.put("fileUrl", "/api/external/v1/files/" + stored);
		result.put("filePath", folder.resolve(stored).toString());
		return result;
	}

	public Path resolve(String fileName) {
		if (fileName == null || !STORED_NAME.matcher(fileName).matches()) {
			throw new ResourceNotFoundException("The requested file was not found.");
		}
		Path folder = tenantFolder();
		Path path = folder.resolve(fileName).normalize();
		if (!path.startsWith(folder) || !Files.isRegularFile(path)) {
			throw new ResourceNotFoundException("The requested file was not found.");
		}
		return path;
	}

	public static String originalName(String fileName) {
		String name = fileName == null ? "" : fileName.replace('\\', '/');
		name = name.substring(name.lastIndexOf('/') + 1).trim();
		return name.isEmpty() ? "file" : name;
	}

	static String safeName(String original) {
		String safe = original.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("^[._]+", "");
		if (safe.isEmpty()) {
			safe = "file";
		}
		return safe.length() > 150 ? safe.substring(safe.length() - 150) : safe;
	}

	private Path tenantFolder() {
		Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
		return root.resolve(tenantId == null ? "shared" : String.valueOf(tenantId)).normalize();
	}
}
