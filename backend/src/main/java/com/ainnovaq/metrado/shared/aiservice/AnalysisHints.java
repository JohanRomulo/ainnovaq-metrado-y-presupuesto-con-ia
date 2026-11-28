package com.ainnovaq.metrado.shared.aiservice;

import java.util.Collection;
import java.util.List;
import java.util.function.BooleanSupplier;

public record AnalysisHints(Collection<String> disciplines, List<LayoutSheet> layout, boolean onlyKeptViews,
		BooleanSupplier cancelled) {

	public static final AnalysisHints NONE = new AnalysisHints(List.of(), List.of());

	public AnalysisHints(Collection<String> disciplines, List<LayoutSheet> layout) {
		this(disciplines, layout, false, () -> false);
	}

	public AnalysisHints onlyKeptViews(boolean only) {
		return new AnalysisHints(disciplines, layout, only, cancelled);
	}

	public AnalysisHints cancelledWhen(BooleanSupplier stop) {
		return new AnalysisHints(disciplines, layout, onlyKeptViews, stop);
	}

	public record LayoutSheet(String code, String discipline, List<LayoutView> views) {
	}

	public record LayoutView(String title, String role, String discipline, List<List<Double>> outline) {
	}

}
