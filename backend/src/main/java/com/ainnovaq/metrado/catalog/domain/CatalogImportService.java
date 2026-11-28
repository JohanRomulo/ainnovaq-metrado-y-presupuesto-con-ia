package com.ainnovaq.metrado.catalog.domain;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.catalog.CatalogCodes;
import com.ainnovaq.metrado.catalog.domain.CatalogImportRow.Kind;
import com.ainnovaq.metrado.catalog.domain.CatalogImportRow.Values;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.CatalogExtraction;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ExtractedRow;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
public class CatalogImportService {

	public static final Set<String> DEFAULT_FAMILIES = Set.of("OE");

	static final int MAX_NAME = 255;

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final TypeReference<List<Remark>> REMARKS = new TypeReference<>() {
	};

	public record Issue(String level, String code, String message) {
	}

	public record Remark(String code, String message) {
	}

	public enum Change {

		NEW, UPDATED, UNCHANGED

	}

	public record RowView(CatalogImportRow row, List<Issue> issues, Change change, String previousName,
			String previousUnit, String previousGroupCode, BigDecimal previousTotalCost, boolean costChanged,
			String suggestedCode) {

		RowView(CatalogImportRow row, List<Issue> issues, Change change) {
			this(row, issues, change, null, null, null, null, false, null);
		}

		RowView withSuggestedCode(String code) {
			return new RowView(row, issues, change, previousName, previousUnit, previousGroupCode, previousTotalCost,
					costChanged, code);
		}

		public boolean hasErrors() {
			return issues.stream().anyMatch(i -> "ERROR".equals(i.level()));
		}

		public boolean hasWarnings() {
			return issues.stream().anyMatch(i -> "WARNING".equals(i.level()));
		}

	}

	public record Summary(int rowCount, int includedCount, int groupCount, int workItemCount, int errorCount,
			int warningCount, int newGroups, int newItems, int updatedItems, int costChanges,
			List<Long> earlierImportsOfTheSameFile) {
	}

	public record Preview(CatalogImport catalogImport, Summary summary, List<RowView> rows) {
	}

	private final CatalogImportRepository imports;

	private final CatalogImportRowRepository rows;

	private final ItemGroupRepository groups;

	private final WorkItemRepository items;

	private final UnitCostRepository costs;

	private final AiServiceClient aiService;

	private final TransactionTemplate transaction;

	public CatalogImportService(CatalogImportRepository imports, CatalogImportRowRepository rows,
			ItemGroupRepository groups, WorkItemRepository items, UnitCostRepository costs, AiServiceClient aiService,
			TransactionTemplate transaction) {
		this.imports = imports;
		this.rows = rows;
		this.groups = groups;
		this.items = items;
		this.costs = costs;
		this.aiService = aiService;
		this.transaction = transaction;
	}

	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public CatalogImport upload(MultipartFile file, String source, LocalDate costDate, Set<String> families) {
		String fileName = file.getOriginalFilename() == null ? "catalogo.pdf" : Path.of(file.getOriginalFilename())
			.getFileName()
			.toString();
		if (!fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
			throw new BusinessRuleException("INVALID_FILE_TYPE", "Upload the supplement as a .pdf file");
		}
		Path pdf = null;
		try {
			pdf = Files.createTempFile("catalog-", ".pdf");
			String hash = copy(file, pdf);
			CatalogExtraction extraction = aiService.extractCatalog(pdf);
			String sourceText = WorkItemService.blankToNull(source) != null ? source.trim()
					: "Revista Costos — " + fileName.substring(0, fileName.length() - 4);
			LocalDate date = costDate != null ? costDate : LocalDate.now();
			Set<String> included = families == null || families.isEmpty() ? DEFAULT_FAMILIES : families;
			return transaction.execute(status -> save(fileName, hash, truncate(sourceText, 150), date, extraction,
					included));
		}
		catch (IOException ex) {
			throw new IllegalStateException("Could not keep the uploaded PDF", ex);
		}
		finally {
			deleteQuietly(pdf);
		}
	}

	private CatalogImport save(String fileName, String hash, String source, LocalDate date,
			CatalogExtraction extraction, Set<String> families) {
		CatalogImport catalogImport = imports
			.save(new CatalogImport(truncate(fileName, 255), hash, source, date, extraction.pageCount()));
		List<CatalogImportRow> list = new ArrayList<>();
		for (ExtractedRow r : extraction.rows()) {
			String code = r.code() != null && r.code().length() <= 30 ? r.code() : null;
			Kind kind = "GROUP".equals(r.kind()) ? Kind.GROUP : Kind.WORK_ITEM;
			List<Remark> remarks = r.issues() == null ? List.of()
					: r.issues()
						.stream()
						.filter(i -> "WARNING".equals(i.level()))
						.map(i -> new Remark(i.code(), i.message()))
						.toList();
			boolean included = r.family() == null || families.contains(r.family());
			list.add(new CatalogImportRow(catalogImport.getId(), r.rowNumber(), r.page(),
					truncate(r.rawCode() == null ? "" : r.rawCode(), 40),
					new Values(code, kind, truncate(r.name(), 500), truncate(r.unit(), 20), r.totalCost(),
							r.laborCost(), r.materialsCost(), r.equipmentCost()),
					included, JSON.writeValueAsString(remarks)));
		}
		rows.saveAll(list);
		return catalogImport;
	}

	@Transactional(readOnly = true)
	public List<CatalogImport> imports() {
		return imports.findAllByOrderByCreatedAtDesc();
	}

	@Transactional(readOnly = true)
	public CatalogImport get(Long id) {
		return imports.findById(id).orElseThrow(() -> new ResourceNotFoundException("Catalog import", id));
	}

	@Transactional(readOnly = true)
	public Preview preview(Long id) {
		CatalogImport catalogImport = get(id);
		List<CatalogImportRow> list = rows.findByImportIdOrderByRowNumber(id);
		List<RowView> views = new Validation(list).views();
		List<RowView> included = views.stream().filter(v -> v.row().isIncluded()).toList();
		Summary summary = new Summary(views.size(), included.size(),
				(int) included.stream().filter(v -> v.row().getKind() == Kind.GROUP).count(),
				(int) included.stream().filter(v -> v.row().getKind() == Kind.WORK_ITEM).count(),
				(int) included.stream().filter(RowView::hasErrors).count(),
				(int) included.stream().filter(RowView::hasWarnings).count(),
				count(included, Kind.GROUP, Change.NEW), count(included, Kind.WORK_ITEM, Change.NEW),
				count(included, Kind.WORK_ITEM, Change.UPDATED),
				(int) included.stream().filter(RowView::costChanged).count(),
				imports.findByFileHashAndStatusAndIdNot(catalogImport.getFileHash(), CatalogImport.Status.CONFIRMED, id)
					.stream()
					.map(CatalogImport::getId)
					.toList());
		return new Preview(catalogImport, summary, views);
	}

	public RowView editRow(Long importId, Long rowId, Values values, boolean included) {
		requirePreview(get(importId));
		CatalogImportRow row = rows.findById(rowId)
			.filter(r -> r.getImportId().equals(importId))
			.orElseThrow(() -> new ResourceNotFoundException("Catalog import row", rowId));
		String code = WorkItemService.blankToNull(values.code());
		row.edit(new Values(code == null ? null : code.toUpperCase(Locale.ROOT), values.kind(), values.name(),
				values.unit(), values.totalCost(), values.laborCost(), values.materialsCost(), values.equipmentCost()),
				included);
		rows.flush();
		return new Validation(rows.findByImportIdOrderByRowNumber(importId)).views()
			.stream()
			.filter(v -> v.row().getId().equals(rowId))
			.findFirst()
			.orElseThrow();
	}

	public CatalogImport.Result confirm(Long id) {
		CatalogImport catalogImport = get(id);
		requirePreview(catalogImport);
		List<CatalogImportRow> list = rows.findByImportIdOrderByRowNumber(id);
		long withErrors = new Validation(list).views()
			.stream()
			.filter(v -> v.row().isIncluded() && v.hasErrors())
			.count();
		if (withErrors > 0) {
			throw new BusinessRuleException("IMPORT_HAS_ERRORS",
					withErrors + " included rows have errors: correct them or leave them out of the import");
		}
		List<CatalogImportRow> included = list.stream().filter(CatalogImportRow::isIncluded).toList();
		Confirmation confirmation = new Confirmation(catalogImport, included);
		CatalogImport.Result result = confirmation.run();
		catalogImport.confirm(result);
		return result;
	}

	public void delete(Long id) {
		CatalogImport catalogImport = get(id);
		requirePreview(catalogImport);
		imports.delete(catalogImport);
	}

	private static void requirePreview(CatalogImport catalogImport) {
		if (catalogImport.getStatus() != CatalogImport.Status.PREVIEW) {
			throw new BusinessRuleException("IMPORT_ALREADY_CONFIRMED", "The import was already confirmed");
		}
	}

	private static int count(List<RowView> views, Kind kind, Change change) {
		return (int) views.stream().filter(v -> v.row().getKind() == kind && v.change() == change).count();
	}

	private final class Validation {

		private final List<CatalogImportRow> list;

		private final Map<String, ItemGroup> groupsByCode;

		private final Map<String, WorkItem> itemsByCode;

		private final Map<Long, UnitCost> latestCosts;

		Validation(List<CatalogImportRow> list) {
			this.list = list;
			this.groupsByCode = groups.findAll()
				.stream()
				.collect(Collectors.toMap(ItemGroup::getCode, Function.identity()));
			this.itemsByCode = itemsByCatalogCode(items.findByCatalogCodeIsNotNullOrderByIdAsc());
			Set<String> codes = list.stream().map(CatalogImportRow::getCode).filter(Objects::nonNull)
				.collect(Collectors.toSet());
			List<Long> ids = itemsByCode.entrySet()
				.stream()
				.filter(e -> codes.contains(e.getKey()))
				.map(e -> e.getValue().getId())
				.toList();
			this.latestCosts = ids.isEmpty() ? Map.of()
					: costs.findLatest(ids)
						.stream()
						.collect(Collectors.toMap(UnitCost::getWorkItemId, Function.identity()));
		}

		List<RowView> views() {
			List<CatalogImportRow> included = list.stream().filter(CatalogImportRow::isIncluded).toList();
			Set<String> importGroups = codes(included, Kind.GROUP);
			Set<String> parents = included.stream()
				.map(CatalogImportRow::getCode)
				.filter(CatalogCodes::isValid)
				.flatMap(c -> CatalogCodes.parent(c).stream())
				.collect(Collectors.toSet());
			Set<String> seen = new HashSet<>();
			Set<String> taken = new HashSet<>(codes(list, Kind.GROUP));
			taken.addAll(codes(list, Kind.WORK_ITEM));
			taken.addAll(groupsByCode.keySet());
			taken.addAll(itemsByCode.keySet());
			Set<String> importCodes = codes(included, Kind.WORK_ITEM);
			Map<String, String> codesByNameAndUnit = itemsByCode.values()
				.stream()
				.filter(WorkItem::isActive)
				.collect(Collectors.toMap(w -> w.getName() + "|" + w.getUnit(), WorkItem::getCatalogCode, (a, b) -> a));
			String previousItemCode = null;
			List<RowView> views = new ArrayList<>();
			for (CatalogImportRow row : list) {
				List<Issue> issues = new ArrayList<>();
				String code = row.getCode();
				boolean validCode = CatalogCodes.isValid(code);
				if (code == null) {
					issues.add(error("MISSING_CODE", "The row has no code; enter it or leave the row out"));
				}
				else if (!validCode) {
					issues.add(error("INVALID_CODE", "'" + code + "' is not a catalog code like OE.2.3.7"));
				}
				else {
					if (row.isIncluded() && !seen.add(code)) {
						issues.add(error("DUPLICATE_CODE", "Code " + code + " appears in an earlier row"));
					}
					codeConflicts(row, importGroups, parents, issues);
				}
				if (row.getName().isBlank()) {
					issues.add(error("MISSING_NAME", "The row has no name"));
				}
				else if (row.getName().length() > MAX_NAME) {
					issues.add(error("NAME_TOO_LONG", "The name has more than " + MAX_NAME + " characters"));
				}
				if (row.getKind() == Kind.WORK_ITEM) {
					itemErrors(row, issues);
				}
				if (!row.isEdited()) {
					remarks(row).forEach(r -> issues.add(new Issue("WARNING", r.code(), r.message())));
				}
				RowView view = validCode ? withChange(row, issues) : new RowView(row, issues, null);
				if (row.getKind() == Kind.WORK_ITEM && issues.stream()
					.anyMatch(i -> "MISSING_CODE".equals(i.code()) || "DUPLICATE_CODE".equals(i.code()))) {
					String known = codesByNameAndUnit.get(row.getName() + "|" + row.getUnit());
					view = view.withSuggestedCode(known != null && !importCodes.contains(known) ? known
							: nextFreeCode(code != null ? code : previousItemCode, taken));
				}
				if (validCode && row.getKind() == Kind.WORK_ITEM) {
					previousItemCode = code;
				}
				views.add(view);
			}
			return views;
		}

		private void codeConflicts(CatalogImportRow row, Set<String> importGroups, Set<String> parents,
				List<Issue> issues) {
			String code = row.getCode();
			if (row.getKind() == Kind.WORK_ITEM) {
				if (CatalogCodes.level(code) < 2) {
					issues.add(error("ITEM_NEEDS_GROUP", "A work item needs a group: " + code + " is a chapter code"));
				}
				if (groupsByCode.containsKey(code) || importGroups.contains(code)) {
					issues.add(error("CODE_IS_GROUP", code + " is a group of the catalog"));
				}
				if (row.isIncluded() && parents.contains(code)) {
					issues.add(error("ITEM_HAS_CHILDREN", "Other rows are under " + code + ": it must be a group"));
				}
			}
			else {
				WorkItem item = itemsByCode.get(code);
				if (item != null && item.isActive()) {
					issues.add(error("CODE_IS_WORK_ITEM", code + " is a work item of the catalog"));
				}
			}
		}

		private void itemErrors(CatalogImportRow row, List<Issue> issues) {
			if (row.getUnit() == null) {
				issues.add(error("MISSING_UNIT", "The work item has no unit"));
			}
			if (row.getTotalCost() == null) {
				issues.add(error("MISSING_COST", "The work item has no unit cost"));
			}
			if (negative(row.getTotalCost()) || negative(row.getLaborCost()) || negative(row.getMaterialsCost())
					|| negative(row.getEquipmentCost())) {
				issues.add(error("NEGATIVE_COST", "Costs cannot be negative"));
			}
		}

		private RowView withChange(CatalogImportRow row, List<Issue> issues) {
			if (row.getKind() == Kind.GROUP) {
				ItemGroup group = groupsByCode.get(row.getCode());
				if (group == null) {
					return new RowView(row, issues, Change.NEW);
				}
				boolean renamed = !group.getName().equals(row.getName());
				String parentCode = CatalogCodes.parent(row.getCode()).orElse(null);
				ItemGroup parent = parentCode == null ? null : groupsByCode.get(parentCode);
				boolean moved = !Objects.equals(group.parentId(), parent == null ? null : parent.getId())
						|| (parentCode != null && parent == null);
				return new RowView(row, issues, renamed || moved ? Change.UPDATED : Change.UNCHANGED,
						renamed ? group.getName() : null, null, null, null, false, null);
			}
			WorkItem item = itemsByCode.get(row.getCode());
			if (item == null) {
				return new RowView(row, issues, Change.NEW);
			}
			boolean renamed = !item.getName().equals(row.getName());
			boolean unitChanged = row.getUnit() != null && !item.getUnit().equals(row.getUnit());
			boolean regrouped = !CatalogCodes.parent(row.getCode()).map(item.getGroup().getCode()::equals).orElse(true);
			if (unitChanged) {
				issues.add(new Issue("WARNING", "UNIT_CHANGED", "The catalog measures " + row.getCode() + " in "
						+ item.getUnit() + "; takeoffs made before keep that unit"));
			}
			UnitCost latest = latestCosts.get(item.getId());
			boolean costChanged = row.getTotalCost() != null
					&& (latest == null || latest.getTotalCost().compareTo(row.getTotalCost()) != 0);
			return new RowView(row, issues, renamed || unitChanged || regrouped ? Change.UPDATED : Change.UNCHANGED,
					renamed ? item.getName() : null, unitChanged ? item.getUnit() : null,
					regrouped ? item.getGroup().getCode() : null, latest == null ? null : latest.getTotalCost(),
					costChanged, null);
		}

	}

	private final class Confirmation {

		private final CatalogImport catalogImport;

		private final List<CatalogImportRow> included;

		private final Map<String, ItemGroup> groupsByCode;

		private final Map<String, String> importGroupNames;

		private int createdGroups;

		private int updatedGroups;

		Confirmation(CatalogImport catalogImport, List<CatalogImportRow> included) {
			this.catalogImport = catalogImport;
			this.included = included;
			this.groupsByCode = groups.findAll()
				.stream()
				.collect(Collectors.toMap(ItemGroup::getCode, Function.identity(), (a, b) -> a, HashMap::new));
			this.importGroupNames = included.stream()
				.filter(r -> r.getKind() == Kind.GROUP)
				.collect(Collectors.toMap(CatalogImportRow::getCode, CatalogImportRow::getName));
		}

		CatalogImport.Result run() {
			included.stream()
				.filter(r -> r.getKind() == Kind.GROUP)
				.sorted(Comparator.comparing(CatalogImportRow::getCode, CatalogCodes.BY_CODE))
				.forEach(r -> {
					ItemGroup existing = groupsByCode.get(r.getCode());
					if (existing == null) {
						group(r.getCode());
					}
					else {
						ItemGroup parent = CatalogCodes.parent(r.getCode()).map(this::group).orElse(null);
						boolean renamed = !existing.getName().equals(r.getName());
						boolean moved = !Objects.equals(existing.parentId(), parent == null ? null : parent.getId());
						if (renamed) {
							existing.rename(r.getName());
						}
						if (moved) {
							existing.moveUnder(parent);
						}
						if (renamed || moved) {
							updatedGroups++;
						}
					}
				});
			List<CatalogImportRow> itemRows = included.stream()
				.filter(r -> r.getKind() == Kind.WORK_ITEM)
				.sorted(Comparator.comparing(CatalogImportRow::getCode, CatalogCodes.BY_CODE))
				.toList();
			Map<String, WorkItem> itemsByCode = itemsByCatalogCode(items.findByCatalogCodeIsNotNullOrderByIdAsc());
			int createdItems = 0;
			int updatedItems = 0;
			List<WorkItem> touched = new ArrayList<>();
			for (CatalogImportRow r : itemRows) {
				ItemGroup group = group(CatalogCodes.parent(r.getCode()).orElseThrow());
				WorkItem item = itemsByCode.get(r.getCode());
				if (item == null) {
					item = items.save(new WorkItem(group, internalCode(r.getCode()), r.getCode(), r.getName(),
							r.getUnit()));
					createdItems++;
				}
				else if (!item.getName().equals(r.getName()) || !item.getUnit().equals(r.getUnit())
						|| !item.getGroup().getId().equals(group.getId())) {
					item.update(group, r.getCode(), r.getName(), r.getUnit());
					updatedItems++;
				}
				touched.add(item);
			}
			int createdCosts = addCosts(itemRows, touched);
			return new CatalogImport.Result(createdGroups, updatedGroups, createdItems, updatedItems, createdCosts);
		}

		private int addCosts(List<CatalogImportRow> itemRows, List<WorkItem> touched) {
			Map<Long, UnitCost> latest = touched.isEmpty() ? Map.of()
					: costs.findLatest(touched.stream().map(WorkItem::getId).toList())
						.stream()
						.collect(Collectors.toMap(UnitCost::getWorkItemId, Function.identity()));
			List<UnitCost> added = new ArrayList<>();
			for (int i = 0; i < itemRows.size(); i++) {
				CatalogImportRow r = itemRows.get(i);
				WorkItem item = touched.get(i);
				BigDecimal labor = zeroIfNull(r.getLaborCost());
				BigDecimal materials = zeroIfNull(r.getMaterialsCost());
				BigDecimal equipment = zeroIfNull(r.getEquipmentCost());
				UnitCost last = latest.get(item.getId());
				if (last == null || !last.sameAs(catalogImport.getCostDate(), labor, materials, equipment,
						r.getTotalCost())) {
					added.add(new UnitCost(item.getId(), r.getCode(), catalogImport.getCostDate(),
							catalogImport.getSource(), labor, materials, equipment, r.getTotalCost()));
				}
			}
			costs.saveAll(added);
			return added.size();
		}

		private ItemGroup group(String code) {
			ItemGroup existing = groupsByCode.get(code);
			if (existing != null) {
				return existing;
			}
			ItemGroup parent = CatalogCodes.parent(code).map(this::group).orElse(null);
			String name = importGroupNames.getOrDefault(code,
					CatalogCodes.normaName(code).orElse("GRUPO " + code));
			ItemGroup group = groups.save(new ItemGroup(code, name, parent));
			groupsByCode.put(code, group);
			createdGroups++;
			return group;
		}

		private String internalCode(String code) {
			String candidate = code;
			for (int n = 2; items.existsByInternalCode(candidate); n++) {
				candidate = code + "-" + n;
			}
			return candidate;
		}

	}

	private static Map<String, WorkItem> itemsByCatalogCode(Collection<WorkItem> all) {
		Map<String, WorkItem> result = new HashMap<>();
		for (WorkItem w : all) {
			WorkItem current = result.get(w.getCatalogCode());
			if (current == null || (!current.isActive() && w.isActive())) {
				result.put(w.getCatalogCode(), w);
			}
		}
		return result;
	}

	static String nextFreeCode(String base, Set<String> taken) {
		if (!CatalogCodes.isValid(base)) {
			return null;
		}
		int dot = base.lastIndexOf('.');
		String last = base.substring(dot + 1);
		for (int n = Integer.parseInt(last) + 1; n < Integer.parseInt(last) + 1000; n++) {
			String candidate = base.substring(0, dot + 1) + String.format("%0" + last.length() + "d", n);
			if (!taken.contains(candidate)) {
				return candidate;
			}
		}
		return null;
	}

	private static Set<String> codes(List<CatalogImportRow> list, Kind kind) {
		return list.stream()
			.filter(r -> r.getKind() == kind && r.getCode() != null)
			.map(CatalogImportRow::getCode)
			.collect(Collectors.toSet());
	}

	private static List<Remark> remarks(CatalogImportRow row) {
		return JSON.readValue(row.getWarnings(), REMARKS);
	}

	private static Issue error(String code, String message) {
		return new Issue("ERROR", code, message);
	}

	private static boolean negative(BigDecimal value) {
		return value != null && value.signum() < 0;
	}

	private static BigDecimal zeroIfNull(BigDecimal value) {
		return value == null ? BigDecimal.ZERO : value;
	}

	private static String truncate(String text, int max) {
		return text == null || text.length() <= max ? text : text.substring(0, max);
	}

	private static String copy(MultipartFile file, Path target) throws IOException {
		try {
			MessageDigest sha = MessageDigest.getInstance("SHA-256");
			try (InputStream in = file.getInputStream();
					OutputStream out = new DigestOutputStream(Files.newOutputStream(target), sha)) {
				in.transferTo(out);
			}
			return HexFormat.of().formatHex(sha.digest());
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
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
