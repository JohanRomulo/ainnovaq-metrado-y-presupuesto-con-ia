package com.ainnovaq.metrado.shared.aiservice;

import java.nio.file.Path;
import java.util.List;

import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Analysis;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.ComparedElement;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Comparison;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Correction;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.FeedbackResult;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Inspection;
import com.ainnovaq.metrado.shared.aiservice.AiServiceClient.Mapping;

public interface DrawingReader {

	Inspection inspect(Path drawing, boolean render);

	String renderSvg(Path drawing, String unit);

	Analysis analyze(Path drawing, String unit, List<Mapping> mappings, AnalysisHints hints);

	Comparison compare(List<ComparedElement> previous, List<ComparedElement> current);

	FeedbackResult feedback(Path drawing, String unit, List<Mapping> mappings, List<Correction> corrections,
			String source);

}
