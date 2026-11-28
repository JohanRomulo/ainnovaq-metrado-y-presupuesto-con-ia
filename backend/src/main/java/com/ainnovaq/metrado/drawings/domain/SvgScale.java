package com.ainnovaq.metrado.drawings.domain;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class SvgScale {

	private static final Pattern VIEW_BOX = Pattern.compile("viewBox=\"([^\"]+)\"");

	private static final String SCALE = "<g transform=\"scale(0.001)\"";

	private SvgScale() {
	}

	static byte[] scaled(byte[] gzippedSvg, double ratio) {
		String svg = gunzip(gzippedSvg);
		int scale = svg.indexOf(SCALE);
		Matcher viewBox = VIEW_BOX.matcher(svg);
		if (scale < 0 || !viewBox.find() || viewBox.start() > scale) {
			return null;
		}
		String box = Arrays.stream(viewBox.group(1).trim().split("\\s+"))
			.map(v -> format(Double.parseDouble(v) * ratio))
			.collect(Collectors.joining(" "));
		String head = svg.substring(0, viewBox.start()) + "viewBox=\"" + box + "\""
				+ svg.substring(viewBox.end(), scale) + "<g transform=\"scale(" + format(0.001 * ratio) + ")\"";
		return gzip(head + svg.substring(scale + SCALE.length()));
	}

	static byte[] gzip(String svg) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
			out.write(svg.getBytes(StandardCharsets.UTF_8));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		return bytes.toByteArray();
	}

	static String gunzip(byte[] gzipped) {
		try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(gzipped))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static String format(double value) {
		return String.format(Locale.ROOT, "%.6f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
	}

}
