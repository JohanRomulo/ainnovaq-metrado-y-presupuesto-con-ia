package com.ainnovaq.metrado.projects;

import java.util.Optional;

public interface ProjectLookup {

	record ProjectSummary(Long id, String name, String clientName, String clientDocument, String architectName,
			ProjectType type, int floorCount) {
	}

	boolean exists(Long projectId);

	boolean isDelivered(Long projectId);

	Optional<ProjectSummary> summary(Long projectId);

	void drawingSetUploaded(Long projectId);

	void takeoffApproved(Long projectId);

}
