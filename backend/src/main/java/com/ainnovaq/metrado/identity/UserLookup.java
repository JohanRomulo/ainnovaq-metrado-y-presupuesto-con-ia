package com.ainnovaq.metrado.identity;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface UserLookup {

	record UserSummary(Long id, String name, UserRole role, boolean active) {
	}

	Optional<UserSummary> user(Long id);

	Map<Long, UserSummary> users(Collection<Long> ids);

}
