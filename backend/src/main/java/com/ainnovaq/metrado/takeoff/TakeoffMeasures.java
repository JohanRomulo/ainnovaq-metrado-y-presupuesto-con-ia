package com.ainnovaq.metrado.takeoff;

import java.math.BigDecimal;
import java.util.Map;

public record TakeoffMeasures(BigDecimal footprintArea, BigDecimal builtArea, BigDecimal foundationVolume,
		BigDecimal footingPlanArea, BigDecimal openingPerimeter, Map<Long, BigDecimal> netQuantityByRule) {
}
