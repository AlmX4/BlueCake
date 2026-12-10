package com.bluecake.service;

import com.bluecake.dto.auth.LoginRequestDTO;
import com.bluecake.dto.auth.LoginResponseDTO;
import com.bluecake.dto.auth.RegisterRequestDTO;
import com.bluecake.dto.user.UserResponseDTO;
import com.bluecake.entity.Cart;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.JwtService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Service handling public customer registration and authentication flows.
 */
@Service
public class AuthService {

    private static final int MAX_FIRST_NAME_LENGTH = 60;
    private static final int MAX_LAST_NAME_LENGTH = 60;
    private static final int MAX_EMAIL_LENGTH = 150;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final int MIN_PHONE_DIGITS = 7;
    private static final int MIN_PASSWORD_CODE_POINTS = 8;
    private static final int MAX_PASSWORD_UTF8_BYTES = 72;
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";

    private static final Pattern CONTAINS_DIGIT = Pattern.compile("\\p{Nd}");
    private static final Pattern CONTAINS_LETTER = Pattern.compile("\\p{L}");
    private static final Pattern CONTAINS_WHITESPACE = Pattern.compile("\\s");
    private static final Pattern VALID_NAME_PATTERN = Pattern.compile("^[\\p{L}\\s'-]+$");
    private static final Pattern VALID_PHONE_PATTERN = Pattern.compile("^[0-9+\\-\\s]+$");

    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            CartRepository cartRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.cartRepository = cartRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponseDTO login(LoginRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Login request is required");
        }

        String rawEmail = request.getEmail();
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new BadRequestException("Email is required");
        }

        String password = request.getPassword();
        if (password == null || password.isBlank()) {
            throw new BadRequestException("Password is required");
        }

        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_UTF8_BYTES) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        String token = jwtService.generateToken(user);
        return new LoginResponseDTO(token, toUserResponseDTO(user));
    }

    @Transactional
    public UserResponseDTO register(RegisterRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Registration request is required");
        }

        String firstName = normalizeAndValidateName(request.getFirstName(), "First name", MAX_FIRST_NAME_LENGTH);
        String lastName = normalizeAndValidateName(request.getLastName(), "Last name", MAX_LAST_NAME_LENGTH);
        String normalizedEmail = normalizeAndValidateEmail(request.getEmail());
        String phone = normalizeAndValidatePhone(request.getPhone());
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

    private String normalizeAndValidateName(String value, String fieldName, int maxLength) {
        String trimmed = normalizeAndValidateText(value, fieldName, maxLength);
        if (CONTAINS_DIGIT.matcher(trimmed).find()) {
            throw new BadRequestException(fieldName + " must not contain numbers");
        }
        if (!VALID_NAME_PATTERN.matcher(trimmed).matches() || !CONTAINS_LETTER.matcher(trimmed).find()) {
            throw new BadRequestException(fieldName + " must contain only letters, spaces, hyphens, or apostrophes");
        }
        return trimmed;
    }

    private String normalizeAndValidateEmail(String email) {
        String normalized = normalizeAndValidateText(email, "Email", MAX_EMAIL_LENGTH)
                .toLowerCase(Locale.ROOT);
        if (CONTAINS_WHITESPACE.matcher(normalized).find()) {
            throw new BadRequestException("Email must not contain spaces");
        }
        int atIndex = normalized.indexOf('@');
        if (atIndex < 0) {
            throw new BadRequestException("Email must contain @");
        }
        if (atIndex != normalized.lastIndexOf('@')) {
            throw new BadRequestException("Email must contain only one @");
        }
        String localPart = normalized.substring(0, atIndex);
        if (localPart.isEmpty()) {
            throw new BadRequestException("Email must include a local part before @");
        }
        String domain = normalized.substring(atIndex + 1);
        if (domain.isEmpty()) {
            throw new BadRequestException("Email must include a domain after @");
        }
        if (!domain.contains(".") || domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")) {
            throw new BadRequestException("Email domain must include a valid dot (.)");
        }
        return normalized;
    }

    private String normalizeAndValidatePhone(String phone) {
        String trimmed = normalizeAndValidateText(phone, "Phone", MAX_PHONE_LENGTH);
        if (CONTAINS_LETTER.matcher(trimmed).find()) {
            throw new BadRequestException("Phone must not contain letters");
        }
        if (!VALID_PHONE_PATTERN.matcher(trimmed).matches()) {
            throw new BadRequestException("Phone must contain only digits, spaces, +, or -");
        }
        if (countDigits(trimmed) < MIN_PHONE_DIGITS) {
            throw new BadRequestException("Phone must contain at least " + MIN_PHONE_DIGITS + " digits");
        }
        return trimmed;
    }

    private int countDigits(String value) {
        int digits = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                digits++;
            }
        }
        return digits;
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
