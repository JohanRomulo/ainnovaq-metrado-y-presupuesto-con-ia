package com.ainnovaq.metrado.identity.domain;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.ainnovaq.metrado.identity.UserLookup;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
class JpaUserLookup implements UserLookup {

	private final UserRepository users;

	JpaUserLookup(UserRepository users) {
		this.users = users;
	}

	@Override
	public Optional<UserSummary> user(Long id) {
		return users.findById(id).map(JpaUserLookup::summary);
	}

	@Override
	public Map<Long, UserSummary> users(Collection<Long> ids) {
		return users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, JpaUserLookup::summary));
	}

	private static UserSummary summary(User user) {
		return new UserSummary(user.getId(), user.getName(), user.getRole(), user.isActive());
	}

}
