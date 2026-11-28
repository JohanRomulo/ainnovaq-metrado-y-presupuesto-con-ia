package com.ainnovaq.metrado.drawings.storage;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

@Component
public class DrawingStorage {

	private static final int GZIP_MAGIC = 0x8b1f;

	private final Path root;

	private final long maxFileSize;

	public DrawingStorage(@Value("${ainnovaq.storage.root}") Path root,
			@Value("${ainnovaq.storage.max-file-size}") DataSize maxFileSize) {
		this.root = root.toAbsolutePath().normalize();
		this.maxFileSize = maxFileSize.toBytes();
	}

	public record StoredFile(String relativePath, String sha256, long originalSize, long storedSize) {
	}

	public StoredFile store(InputStream upload, Long projectId, int version) {
		Path directory = setDirectory(projectId, version);
		Path temporary = null;
		try {
			Files.createDirectories(directory);
			temporary = Files.createTempFile(directory, "upload-", ".tmp");
			MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
			long originalSize;
			try (InputStream dxf = new DigestInputStream(uncompressed(upload), sha256);
					OutputStream out = new GZIPOutputStream(Files.newOutputStream(temporary), 64 * 1024)) {
				originalSize = copyWithLimit(dxf, out);
			}
			String hash = HexFormat.of().formatHex(sha256.digest());
			Path target = directory.resolve(hash + ".dxf.gz");
			Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
			return new StoredFile(root.relativize(target).toString().replace('\\', '/'), hash, originalSize,
					Files.size(target));
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not store the drawing", ex);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
		finally {
			deleteQuietly(temporary);
		}
	}

	public Path resolve(String relativePath) {
		return root.resolve(relativePath);
	}

	public Optional<byte[]> cachedSvg(String relativePath, String unit) {
		Path svg = svgPath(relativePath, unit);
		try {
			return Files.exists(svg) ? Optional.of(Files.readAllBytes(svg)) : Optional.empty();
		}
		catch (IOException ex) {
			return Optional.empty();
		}
	}

	public void cacheSvg(String relativePath, String unit, byte[] gzippedSvg) {
		try {
			Files.write(svgPath(relativePath, unit), gzippedSvg);
		}
		catch (IOException ex) {
		}
	}

	public void cacheLayouts(String relativePath, List<String> names, List<byte[]> gzippedSvgs) {
		String base = base(relativePath);
		try {
			for (int i = 0; Files.exists(root.resolve(base + ".layout-" + i + ".v2.svg.gz")); i++) {
				Files.deleteIfExists(root.resolve(base + ".layout-" + i + ".v2.svg.gz"));
			}
			for (int i = 0; i < names.size(); i++) {
				Files.write(root.resolve(base + ".layout-" + i + ".v2.svg.gz"), gzippedSvgs.get(i));
			}
			Files.write(root.resolve(base + ".layouts.v2.txt"), names, StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
		}
	}

	public List<String> layoutNames(String relativePath) {
		Path names = root.resolve(base(relativePath) + ".layouts.v2.txt");
		try {
			return Files.exists(names) ? Files.readAllLines(names, StandardCharsets.UTF_8) : List.of();
		}
		catch (IOException ex) {
			return List.of();
		}
	}

	public Optional<byte[]> cachedLayout(String relativePath, int index) {
		Path svg = root.resolve(base(relativePath) + ".layout-" + index + ".v2.svg.gz");
		try {
			return Files.exists(svg) ? Optional.of(Files.readAllBytes(svg)) : Optional.empty();
		}
		catch (IOException ex) {
			return Optional.empty();
		}
	}

	public boolean exists(String relativePath) {
		return Files.exists(resolve(relativePath));
	}

	public long deleteDrawing(String relativePath) {
		Path file = resolve(relativePath);
		try {
			long size = Files.exists(file) ? Files.size(file) : 0;
			Files.deleteIfExists(file);
			return size;
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not delete " + relativePath, ex);
		}
	}

	public void deleteSet(Long projectId, int version) {
		Path directory = setDirectory(projectId, version);
		try (var files = Files.exists(directory) ? Files.list(directory) : java.util.stream.Stream.<Path>empty()) {
			files.forEach(DrawingStorage::deleteQuietly);
			deleteQuietly(directory);
		}
		catch (IOException ex) {
		}
	}

	public void deleteProject(Long projectId) {
		Path directory = root.resolve("projects").resolve(projectId.toString());
		if (!Files.exists(directory)) {
			return;
		}
		try (var paths = Files.walk(directory)) {
			paths.sorted(java.util.Comparator.reverseOrder()).forEach(DrawingStorage::deleteQuietly);
		}
		catch (IOException ex) {
		}
	}

	private Path setDirectory(Long projectId, int version) {
		return root.resolve("projects").resolve(projectId.toString()).resolve("sets").resolve(String.valueOf(version));
	}

	private Path svgPath(String relativePath, String unit) {
		return root.resolve(base(relativePath) + "." + (unit == null ? "auto" : unit) + ".v2.svg.gz");
	}

	private static String base(String relativePath) {
		return relativePath.substring(0, relativePath.length() - ".dxf.gz".length());
	}

	private static InputStream uncompressed(InputStream upload) throws IOException {
		BufferedInputStream in = new BufferedInputStream(upload);
		in.mark(2);
		int magic = in.read() | (in.read() << 8);
		in.reset();
		return magic == GZIP_MAGIC ? new GZIPInputStream(in, 64 * 1024) : in;
	}

	private long copyWithLimit(InputStream in, OutputStream out) throws IOException {
		byte[] buffer = new byte[64 * 1024];
		long total = 0;
		int read;
		while ((read = in.read(buffer)) != -1) {
			total += read;
			if (total > maxFileSize) {
				throw new BusinessRuleException("FILE_TOO_LARGE",
						"Each drawing may have at most " + DataSize.ofBytes(maxFileSize).toMegabytes()
								+ " MB uncompressed");
			}
			out.write(buffer, 0, read);
		}
		return total;
	}

	private static void deleteQuietly(Path path) {
		if (path == null) {
			return;
		}
		try {
			Files.deleteIfExists(path);
		}
		catch (IOException ex) {
		}
	}

}
