package com.ainnovaq.metrado.drawings.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.ainnovaq.metrado.drawings.domain.DrawingService;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InspectionInProgressTests {

	@Mock
	DrawingService drawings;

	@InjectMocks
	DrawingController controller;

	@Test
	void aSecondInspectionOfTheSameSetIsToldToAskAgain() throws Exception {
		CountDownLatch reading = new CountDownLatch(1);
		CountDownLatch finish = new CountDownLatch(1);
		given(drawings.inspect(1L)).willAnswer(call -> {
			reading.countDown();
			finish.await(30, TimeUnit.SECONDS);
			return List.of();
		});
		CompletableFuture<?> first = CompletableFuture.runAsync(() -> controller.inspect(1L));
		assertThat(reading.await(30, TimeUnit.SECONDS)).isTrue();

		assertThatThrownBy(() -> controller.inspect(1L)).isInstanceOf(BusinessRuleException.class)
			.hasFieldOrPropertyWithValue("code", "INSPECTION_IN_PROGRESS");
		assertThat(controller.inspect(2L)).isEmpty();

		finish.countDown();
		first.get(30, TimeUnit.SECONDS);
		controller.inspect(1L);
		verify(drawings, times(2)).inspect(1L);
	}

	@Test
	void aFailedInspectionCanBeTriedAgain() {
		given(drawings.inspect(1L)).willThrow(new IllegalStateException("ai-service down")).willReturn(List.of());

		assertThatThrownBy(() -> controller.inspect(1L)).isInstanceOf(IllegalStateException.class);

		assertThat(controller.inspect(1L)).isEmpty();
	}

}
