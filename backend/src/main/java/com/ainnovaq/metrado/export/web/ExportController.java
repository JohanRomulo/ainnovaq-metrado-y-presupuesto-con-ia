package com.ainnovaq.metrado.export.web;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import com.ainnovaq.metrado.export.domain.ExportService;
import com.ainnovaq.metrado.export.domain.ExportService.ExportFile;
import com.ainnovaq.metrado.export.domain.ExportService.Format;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ExportController {

	private final ExportService exports;

	ExportController(ExportService exports) {
		this.exports = exports;
	}

	@GetMapping("/api/takeoffs/{id}/export")
	ResponseEntity<byte[]> takeoff(@PathVariable Long id, @RequestParam(defaultValue = "xlsx") String format) {
		return download(exports.takeoff(id, format(format)));
	}

	@GetMapping("/api/budgets/{id}/export")
	ResponseEntity<byte[]> budget(@PathVariable Long id, @RequestParam(defaultValue = "xlsx") String format) {
		return download(exports.budget(id, format(format)));
	}

	private static Format format(String format) {
		try {
			return Format.valueOf(format.toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException ex) {
			throw new BusinessRuleException("INVALID_EXPORT_FORMAT", "The format must be xlsx or pdf");
		}
	}

	private static ResponseEntity<byte[]> download(ExportFile file) {
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
			.body(file.content());
	}

}
