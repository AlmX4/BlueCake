package com.bluecake.service;

import com.bluecake.dto.user.UpdateProfileRequestDTO;
import com.bluecake.dto.user.UserResponseDTO;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Service handling authenticated user profile consultation and updates (HU-004, RN-001, RN-003, RN-006)
 * and administrative consultation of registered clients (HU-005, RF-007, RN-004, RN-006).
 */
@Service
public class UserService {

    private static final int MAX_FIRST_NAME_LENGTH = 60;
    private static final int MAX_LAST_NAME_LENGTH = 60;
    private static final int MAX_EMAIL_LENGTH = 150;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final String USER_NOT_FOUND_MESSAGE = "User not found";
    private static final String EMAIL_CONFLICT_MESSAGE = "Email is already registered";

    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;

    public UserService(UserRepository userRepository, CurrentUserProvider currentUserProvider) {
        this.userRepository = userRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public UserResponseDTO getCurrentUserProfile() {
        Long userId = currentUserProvider.getCurrentUserId();
        User user = findUserById(userId);
        return toUserResponseDTO(user);
    }

    @Transactional
    public UserResponseDTO updateCurrentUserProfile(UpdateProfileRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Profile update request is required");
        }

        Long userId = currentUserProvider.getCurrentUserId();

        String firstName = normalizeAndValidateText(request.getFirstName(), "First name", MAX_FIRST_NAME_LENGTH);
        String lastName = normalizeAndValidateText(request.getLastName(), "Last name", MAX_LAST_NAME_LENGTH);
        String normalizedEmail = normalizeAndValidateEmail(request.getEmail());
        String phone = normalizeAndValidateText(request.getPhone(), "Phone", MAX_PHONE_LENGTH);

        User user = findUserById(userId);

        if (!normalizedEmail.equals(user.getEmail())
                && userRepository.existsByEmailAndIdNot(normalizedEmail, user.getId())) {
            throw new ConflictException(EMAIL_CONFLICT_MESSAGE);
        }

        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(normalizedEmail);
        user.setPhone(phone);

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(EMAIL_CONFLICT_MESSAGE, ex);
        }

        return toUserResponseDTO(savedUser);
    }

    @Transactional(readOnly = true)
    public List<UserResponseDTO> getRegisteredClients() {
        return userRepository.findByRoleOrderByIdAsc(Role.CLIENT)
                .stream()
                .map(this::toUserResponseDTO)
                .toList();
    }

    private User findUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MESSAGE));
    }

    private String normalizeAndValidateText(String value, String fieldName, int maxLength) {
        if (value == null) {
            throw new BadRequestException(fieldName + " is required");
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw new BadRequestException(fieldName + " is required");
        }
        if (trimmed.length() > maxLength) {
            throw new BadRequestException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }

    private String normalizeAndValidateEmail(String email) {
        String normalized = normalizeAndValidateText(email, "Email", MAX_EMAIL_LENGTH)
                .toLowerCase(Locale.ROOT);
        if (containsWhitespace(normalized)) {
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
        if (domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")) {
            throw new BadRequestException("Email must be valid");
        }
        return normalized;
    }

    private boolean containsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return true;
            }
        }
        return false;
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
