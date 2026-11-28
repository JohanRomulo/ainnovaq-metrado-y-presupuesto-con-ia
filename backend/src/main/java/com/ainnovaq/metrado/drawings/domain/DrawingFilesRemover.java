package com.ainnovaq.metrado.drawings.domain;

import com.ainnovaq.metrado.drawings.storage.DrawingStorage;
import com.ainnovaq.metrado.projects.ProjectDataRemover;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
class DrawingFilesRemover implements ProjectDataRemover {

	private final DrawingStorage storage;

	DrawingFilesRemover(DrawingStorage storage) {
		this.storage = storage;
	}

	@Override
	public void removeDataOf(Long projectId) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			storage.deleteProject(projectId);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				storage.deleteProject(projectId);
			}
		});
	}

}
