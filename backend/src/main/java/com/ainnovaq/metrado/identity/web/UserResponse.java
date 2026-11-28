package com.ainnovaq.metrado.identity.web;

import com.ainnovaq.metrado.identity.UserRole;
import com.ainnovaq.metrado.identity.domain.User;

record UserResponse(Long id, String name, String email, UserRole role, boolean active) {

	static UserResponse of(User user) {
		return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isActive());
	}

}
