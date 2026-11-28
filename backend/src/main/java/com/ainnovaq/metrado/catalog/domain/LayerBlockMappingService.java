package com.ainnovaq.metrado.catalog.domain;

import java.util.List;
import java.util.Locale;

import com.ainnovaq.metrado.catalog.ElementClasses;
import com.ainnovaq.metrado.catalog.LayerBlockScope;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class LayerBlockMappingService {

	private final LayerBlockMappingRepository mappings;

	private final WorkItemRepository items;

	public LayerBlockMappingService(LayerBlockMappingRepository mappings, WorkItemRepository items) {
		this.mappings = mappings;
		this.items = items;
	}

	@Transactional(readOnly = true)
	public List<LayerBlockMapping> list() {
		return mappings.findAllByOrderByNameAsc();
	}

	@Transactional(readOnly = true)
	public LayerBlockMapping get(Long id) {
		return mappings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Layer-block mapping", id));
	}

	public LayerBlockMapping create(String name, String elementType, LayerBlockScope appliesTo, Long workItemId) {
		String pattern = validate(null, name, elementType, workItemId);
		return mappings.save(new LayerBlockMapping(pattern, elementType, appliesTo, workItemId));
	}

	public LayerBlockMapping update(Long id, String name, String elementType, LayerBlockScope appliesTo,
			Long workItemId) {
		LayerBlockMapping mapping = get(id);
		mapping.update(validate(id, name, elementType, workItemId), elementType, appliesTo, workItemId);
		return mapping;
	}

	public void delete(Long id) {
		LayerBlockMapping mapping = get(id);
		if (mappings.isUsedByDetectedElements(id)) {
			throw new BusinessRuleException("MAPPING_IN_USE", "Detected elements refer to this mapping");
		}
		mappings.delete(mapping);
	}

	@Transactional(readOnly = true)
	public String exportCsv() {
		StringBuilder csv = new StringBuilder("name,elementType,appliesTo\n");
		for (LayerBlockMapping m : list()) {
			csv.append(csvField(m.getName())).append(',').append(m.getElementType()).append(',')
				.append(m.getAppliesTo()).append('\n');
		}
		return csv.toString();
	}

	private String validate(Long id, String name, String elementType, Long workItemId) {
		String pattern = name.trim().toUpperCase(Locale.ROOT);
		if (mappings.existsByNameAndIdNot(pattern, id == null ? -1L : id)) {
			throw new BusinessRuleException("MAPPING_NAME_IN_USE", "Another mapping has the pattern " + pattern);
		}
		if (!ElementClasses.ALL.contains(elementType)) {
			throw invalidElementClass(elementType);
		}
		if (workItemId != null && !items.existsById(workItemId)) {
			throw new BusinessRuleException("WORK_ITEM_NOT_FOUND", "Work item " + workItemId + " not found");
		}
		return pattern;
	}

	static BusinessRuleException invalidElementClass(String elementClass) {
		return new BusinessRuleException("INVALID_ELEMENT_CLASS", "'" + elementClass + "' is not an element class");
	}

	private static String csvField(String value) {
		return value.contains(",") || value.contains("\"") ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
	}

}
