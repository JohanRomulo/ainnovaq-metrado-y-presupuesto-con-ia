package com.ainnovaq.metrado.takeoff.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import com.ainnovaq.metrado.drawings.DrawingLookup;
import com.ainnovaq.metrado.drawings.DrawingLookup.DrawingSetFiles;
import com.ainnovaq.metrado.drawings.DrawingLookup.HeightSuggestionRef;
import com.ainnovaq.metrado.drawings.DrawingLookup.ViewRef;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;
import com.ainnovaq.metrado.takeoff.ViewHeightSuggestion;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class HeightSuggestions {

	private final DrawingLookup drawings;

	private final DetectedElementRepository elements;

	HeightSuggestions(DrawingLookup drawings, DetectedElementRepository elements) {
		this.drawings = drawings;
		this.elements = elements;
	}

	public List<ViewHeightSuggestion> ofDrawingSet(Long drawingSetId) {
		DrawingSetFiles set = drawings.drawingSetFiles(drawingSetId)
			.orElseThrow(() -> new ResourceNotFoundException("Drawing set", drawingSetId));
		List<HeightSuggestionRef> read = drawings.heightSuggestions(drawingSetId);
		if (read.isEmpty()) {
			return List.of();
		}
		List<ViewRef> plans = set.drawings()
			.stream()
			.flatMap(d -> d.views().stream())
			.filter(ViewRef::isPlan)
			.toList();
		Map<Long, Map<String, int[]>> counts = new HashMap<>();
		for (DetectedElement e : elements.findByViews(plans.stream().map(ViewRef::id).toList())) {
			int[] c = counts.computeIfAbsent(e.getDrawingViewId(), k -> new HashMap<>())
				.computeIfAbsent(e.getElementClass(), k -> new int[2]);
			c[0]++;
			if (e.getParameter() == null || e.getParameter().getHeight() == null) {
				c[1]++;
			}
		}
		boolean processed = !counts.isEmpty();
		Set<String> suggested = new TreeSet<>(read.stream().map(HeightSuggestionRef::elementClass).toList());
		List<ViewHeightSuggestion> out = new ArrayList<>();
		for (ViewRef view : plans) {
			Map<String, int[]> inView = counts.getOrDefault(view.id(), Map.of());
			Set<String> classes = processed ? new TreeSet<>(inView.keySet()) : suggested;
			for (String elementClass : classes) {
				Optional<HeightSuggestionRef> height = pick(read, elementClass, "HEIGHT", view.floorLevel());
				Optional<HeightSuggestionRef> thickness = pick(read, elementClass, "THICKNESS", view.floorLevel());
				if (height.isEmpty() && thickness.isEmpty()) {
					continue;
				}
				int[] c = inView.getOrDefault(elementClass, new int[2]);
				out.add(new ViewHeightSuggestion(view.id(), view.sheetCode(), view.title(), view.floorLevel(),
						elementClass, c[0], c[1], height.map(HeightSuggestionRef::value).orElse(null),
						thickness.map(HeightSuggestionRef::value).orElse(null), source(height, thickness)));
			}
		}
		return out;
	}

	static Optional<HeightSuggestionRef> pick(List<HeightSuggestionRef> read, String elementClass, String parameter,
			String floorLevel) {
		List<HeightSuggestionRef> candidates = read.stream()
			.filter(s -> s.elementClass().equals(elementClass) && s.parameter().equals(parameter))
			.toList();
		String floor = floorLevel != null ? floorLevel : "1";
		return candidates.stream()
			.filter(s -> floor.equals(s.floorLevel()))
			.findFirst()
			.or(() -> candidates.stream().filter(s -> s.floorLevel() == null).findFirst());
	}

	private static String source(Optional<HeightSuggestionRef> height, Optional<HeightSuggestionRef> thickness) {
		Map<String, List<String>> byView = new LinkedHashMap<>();
		for (Optional<HeightSuggestionRef> s : List.of(height, thickness)) {
			s.ifPresent(h -> byView.computeIfAbsent(Objects.requireNonNullElse(h.viewTitle(), "Vista sin título")
					+ (h.sheetCode() != null ? " (" + h.sheetCode() + ")" : ""), k -> new ArrayList<>())
				.add(h.evidence()));
		}
		List<String> parts = new ArrayList<>();
		byView.forEach((view, evidence) -> {
			Set<String> pieces = new LinkedHashSet<>();
			evidence.forEach(e -> pieces.addAll(List.of(e.split("; "))));
			parts.add(view + ": " + String.join("; ", pieces));
		});
		return String.join(" · ", parts);
	}

}
