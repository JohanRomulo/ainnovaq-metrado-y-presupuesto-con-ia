package com.ainnovaq.metrado.drawings;

import java.util.Collection;
import java.util.Map;

public interface ProcessedViews {

	void requireChangeable(Long drawingSetId);

	Map<Long, Long> elementCounts(Collection<Long> viewIds);

	void removeElements(Long drawingSetId, Collection<Long> viewIds);

}
