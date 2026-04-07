package com.moviestore.app.service;

import com.moviestore.app.dto.RegisterForm;
import com.moviestore.app.model.Role;
import com.moviestore.app.model.User;
import com.moviestore.app.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {
  private static final String PASSWORD_RULE_MESSAGE =
      "Password must be at least 8 characters and include an uppercase letter, a lowercase letter, a number, and a special character.";
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
  }

  public User register(RegisterForm form) {
    validateRegistration(form);

    User user = new User();
    user.setName(form.getName());
    user.setUsername(form.getUsername().toLowerCase());
    user.setEmail(form.getEmail().toLowerCase());
    user.setPhone(form.getPhone());
    user.setPassword(passwordEncoder.encode(form.getPassword()));
    user.setRole(Role.GUEST);
    return userRepository.save(user);
  }

  public void validateRegistration(RegisterForm form) {
    validatePasswordStrength(form.getPassword());
    validatePhoneNumber(form.getPhone());
    if (userRepository.existsByUsername(form.getUsername())) {
      throw new IllegalArgumentException("Username already exists");
    }
    if (userRepository.existsByEmail(form.getEmail())) {
      throw new IllegalArgumentException("Email already exists");
    }
    if (form.getPhone() != null && !form.getPhone().isBlank() && userRepository.existsByPhone(form.getPhone())) {
      throw new IllegalArgumentException("Phone number already exists");
    }
  }

  public boolean emailExists(String email) {
    return email != null && userRepository.existsByEmail(email.toLowerCase());
  }

  public User findByEmail(String email) {
    if (email == null || email.isBlank()) {
      return null;
    }
    return userRepository.findByEmail(email.toLowerCase()).orElse(null);
  }

  public void updatePasswordByEmail(String email, String newPassword) {
    User user = findByEmail(email);
    if (user == null) {
      throw new IllegalArgumentException("No account found with that email.");
    }
    validatePasswordStrength(newPassword);
    user.setPassword(passwordEncoder.encode(newPassword));
    userRepository.save(user);
  }

  private void validatePasswordStrength(String password) {
    if (password == null
        || password.length() < 8
        || !password.matches(".*[A-Z].*")
        || !password.matches(".*[a-z].*")
        || !password.matches(".*\\d.*")
        || !password.matches(".*[^A-Za-z0-9].*")) {
      throw new IllegalArgumentException(PASSWORD_RULE_MESSAGE);
    }
  }

  private void validatePhoneNumber(String phone) {
    if (phone == null || !phone.matches("\\d{10}")) {
      throw new IllegalArgumentException("Phone number must be exactly 10 digits.");
    }
  }

  public User getCurrentUser() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || auth.getName() == null || auth.getName().equals("anonymousUser")) {
      return null;
    }
    return userRepository.findByUsername(auth.getName()).orElse(null);
  }
}
