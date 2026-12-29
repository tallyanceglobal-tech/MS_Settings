package com.deviris.mssettings.controller;

import com.deviris.mssettings.service.impl.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

@RestController
@RequestMapping({
		"/api/internal/v1/files",
		"/api/external/v1/files"
})
@Tag(name = "Files", description = "Upload and download attachments (for example drawing files)")
public class FileController {

	private final FileStorageService fileStorageService;

	public FileController(FileStorageService fileStorageService) {
		this.fileStorageService = fileStorageService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(summary = "Upload one file (max 50 MB). Returns fileName, originalFileName, fileType, size and fileUrl.")
	public ResponseEntity<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) {
		return ResponseEntity.ok(fileStorageService.store(file));
	}

	@GetMapping("/{fileName}")
	@Operation(summary = "Download a file uploaded by the current tenant.")
	public ResponseEntity<Resource> download(@PathVariable String fileName) {
		Path path = fileStorageService.resolve(fileName);
		String original = fileName.substring(fileName.indexOf('_') + 1);
		MediaType type = MediaTypeFactory.getMediaType(original).orElse(MediaType.APPLICATION_OCTET_STREAM);
		return ResponseEntity.ok()
				.contentType(type)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(original, StandardCharsets.UTF_8).build().toString())
				.header("X-Content-Type-Options", "nosniff")
				.body(new FileSystemResource(path));
	}
}
