package com.ainnovaq.metrado.identity.domain;

import java.util.List;

import com.ainnovaq.metrado.identity.UserRole;
import com.ainnovaq.metrado.shared.error.BusinessRuleException;
import com.ainnovaq.metrado.shared.error.ResourceNotFoundException;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService {

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public List<User> findAll() {
		return users.findAllByOrderByNameAsc();
	}

	@Transactional(readOnly = true)
	public User get(Long id) {
		return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
	}

	public User create(String name, String email, String password, UserRole role) {
		if (users.existsByEmail(User.normalizeEmail(email))) {
			throw emailAlreadyUsed();
		}
		return users.save(new User(name, email, passwordEncoder.encode(password), role));
	}

	public User update(Long id, String name, String email, UserRole role, String password, Long actingUserId) {
		User user = get(id);
		if (users.existsByEmailAndIdNot(User.normalizeEmail(email), id)) {
			throw emailAlreadyUsed();
		}
		if (id.equals(actingUserId) && role != user.getRole()) {
			throw new BusinessRuleException("CANNOT_CHANGE_OWN_ROLE", "Users cannot change their own role");
		}
		user.update(name, email, role);
		if (password != null) {
			user.changePasswordHash(passwordEncoder.encode(password));
		}
		return user;
	}

	public User changeOwnPassword(Long id, String currentPassword, String newPassword) {
		User user = get(id);
		if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			throw new BusinessRuleException("WRONG_CURRENT_PASSWORD", "The current password is not right");
		}
		if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
			throw new BusinessRuleException("SAME_PASSWORD", "The new password must differ from the current one");
		}
		user.changePasswordHash(passwordEncoder.encode(newPassword));
		return user;
	}

	public User deactivate(Long id, Long actingUserId) {
		if (id.equals(actingUserId)) {
			throw new BusinessRuleException("CANNOT_DEACTIVATE_SELF", "Users cannot deactivate themselves");
		}
		User user = get(id);
		user.deactivate();
		return user;
	}

	public User activate(Long id) {
		User user = get(id);
		user.activate();
		return user;
	}

	private static BusinessRuleException emailAlreadyUsed() {
		return new BusinessRuleException("EMAIL_ALREADY_USED", "Another user already has this email");
	}

}
