package com.ainnovaq.metrado.drawings;

import java.util.List;

import com.ainnovaq.metrado.drawings.DrawingInspection.SheetDetails;

public record DrawingSheets(Long drawingId, String fileName, List<SheetDetails> sheets) {
}
