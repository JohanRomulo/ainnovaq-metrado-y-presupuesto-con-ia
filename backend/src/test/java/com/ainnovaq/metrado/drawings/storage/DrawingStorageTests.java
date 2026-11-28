package com.ainnovaq.metrado.drawings.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.ainnovaq.metrado.drawings.storage.DrawingStorage.StoredFile;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

class DrawingStorageTests {

	static final byte[] DXF = "0\nSECTION\n2\nENTITIES\n0\nENDSEC\n0\nEOF\n".repeat(50).getBytes(StandardCharsets.UTF_8);

	@TempDir
	Path root;

	@Test
	void storesPlainUploadsCompressedUnderProjectAndVersion() throws IOException {
		StoredFile stored = storage(DataSize.ofMegabytes(1)).store(new ByteArrayInputStream(DXF), 7L, 2);

		assertThat(stored.relativePath()).isEqualTo("projects/7/sets/2/" + stored.sha256() + ".dxf.gz");
		assertThat(stored.originalSize()).isEqualTo(DXF.length);
		assertThat(stored.storedSize()).isLessThan(DXF.length);
		assertThat(gunzip(root.resolve(stored.relativePath()))).isEqualTo(DXF);
	}

	@Test
	void compressedUploadHasTheSameHashAsThePlainFile() throws IOException {
		DrawingStorage storage = storage(DataSize.ofMegabytes(1));

		StoredFile plain = storage.store(new ByteArrayInputStream(DXF), 1L, 1);
		StoredFile compressed = storage.store(new ByteArrayInputStream(gzip(DXF)), 1L, 2);

		assertThat(compressed.sha256()).isEqualTo(plain.sha256());
		assertThat(compressed.originalSize()).isEqualTo(DXF.length);
	}

	@Test
	void rejectsDrawingsOverTheUncompressedLimitAndLeavesNoFile() throws IOException {
		DrawingStorage storage = storage(DataSize.ofBytes(100));

		assertThatThrownBy(() -> storage.store(new ByteArrayInputStream(gzip(DXF)), 1L, 1))
			.isInstanceOf(BusinessRuleException.class)
			.hasFieldOrPropertyWithValue("code", "FILE_TOO_LARGE");
		try (var files = Files.list(root.resolve("projects/1/sets/1"))) {
			assertThat(files).isEmpty();
		}
	}

	@Test
	void cachesSvgPerUnit() {
		DrawingStorage storage = storage(DataSize.ofMegabytes(1));
		StoredFile stored = storage.store(new ByteArrayInputStream(DXF), 1L, 1);

		storage.cacheSvg(stored.relativePath(), "cm", new byte[] { 1, 2, 3 });

		assertThat(storage.cachedSvg(stored.relativePath(), "cm")).hasValue(new byte[] { 1, 2, 3 });
		assertThat(storage.cachedSvg(stored.relativePath(), "m")).isEmpty();
	}

	private DrawingStorage storage(DataSize limit) {
		return new DrawingStorage(root, limit);
	}

	static byte[] gzip(byte[] data) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
			gz.write(data);
		}
		return out.toByteArray();
	}

	private static byte[] gunzip(Path file) throws IOException {
		try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
			return in.readAllBytes();
		}
	}

}
