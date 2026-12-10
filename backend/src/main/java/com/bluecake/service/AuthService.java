package com.bluecake.service;

import com.bluecake.dto.auth.RegisterRequestDTO;
import com.bluecake.dto.user.UserResponseDTO;
import com.bluecake.entity.Cart;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Service handling public customer registration and authentication flows.
 */
@Service
public class AuthService {

    private static final int MAX_FIRST_NAME_LENGTH = 60;
    private static final int MAX_LAST_NAME_LENGTH = 60;
    private static final int MAX_EMAIL_LENGTH = 150;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final int MIN_PASSWORD_CODE_POINTS = 8;
    private static final int MAX_PASSWORD_UTF8_BYTES = 72;

    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            UserRepository userRepository,
            CartRepository cartRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.cartRepository = cartRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponseDTO register(RegisterRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Registration request is required");
        }

        String firstName = normalizeAndValidateText(request.getFirstName(), "First name", MAX_FIRST_NAME_LENGTH);
        String lastName = normalizeAndValidateText(request.getLastName(), "Last name", MAX_LAST_NAME_LENGTH);
        String normalizedEmail = normalizeAndValidateEmail(request.getEmail());
        String phone = normalizeAndValidateText(request.getPhone(), "Phone", MAX_PHONE_LENGTH);
        String password = request.getPassword();
        validatePassword(password);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }

        User user = new User();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(password));
        user.setPhone(phone);
        user.setRole(Role.CLIENT);

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Email is already registered", ex);
        }

        Cart cart = new Cart();
        cart.setUser(savedUser);
        cartRepository.save(cart);

        return toUserResponseDTO(savedUser);
    }

    private String normalizeAndValidateText(String value, String fieldName, int maxLength) {
        if (value == null) {
            throw new BadRequestException(fieldName + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException(fieldName + " is required");
        }
        if (trimmed.length() > maxLength) {
            throw new BadRequestException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }

    private String normalizeAndValidateEmail(String email) {
        String trimmed = normalizeAndValidateText(email, "Email", MAX_EMAIL_LENGTH);
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank()) {
            throw new BadRequestException("Password is required");
        }
        if (password.codePointCount(0, password.length()) < MIN_PASSWORD_CODE_POINTS) {
            throw new BadRequestException("Password must be at least " + MIN_PASSWORD_CODE_POINTS + " characters long");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_UTF8_BYTES) {
            throw new BadRequestException("Password must not exceed " + MAX_PASSWORD_UTF8_BYTES + " bytes");
        }
    }

    private UserResponseDTO toUserResponseDTO(User user) {
        return new UserResponseDTO(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole()
        );
    }
}
