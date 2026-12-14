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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, currentUserProvider);
    }

    @Test
    void shouldReturnCurrentClientProfileWithoutExposingPassword() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$encodedClientPasswordHash",
                "3001234567",
                Role.CLIENT
        );

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(storedUser));

        UserResponseDTO profile = userService.getCurrentUserProfile();

        assertNotNull(profile);
        assertEquals(10L, profile.getId());
        assertEquals("Laura", profile.getFirstName());
        assertEquals("Torres", profile.getLastName());
        assertEquals("laura@example.com", profile.getEmail());
        assertEquals("3001234567", profile.getPhone());
        assertEquals(Role.CLIENT, profile.getRole());
    }

    @Test
    void shouldReturnCurrentAdminProfile() {
        User adminUser = buildStoredUser(
                1L,
                "Admin",
                "BlueCake",
                "admin@bluecake.local",
                "$2a$10$encodedAdminPasswordHash",
                "3000000000",
                Role.ADMIN
        );

        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        UserResponseDTO profile = userService.getCurrentUserProfile();

        assertEquals(1L, profile.getId());
        assertEquals("Admin", profile.getFirstName());
        assertEquals("BlueCake", profile.getLastName());
        assertEquals("admin@bluecake.local", profile.getEmail());
        assertEquals("3000000000", profile.getPhone());
        assertEquals(Role.ADMIN, profile.getRole());
    }

    @Test
    void shouldThrowResourceNotFoundWhenCurrentUserDoesNotExistOnGetProfile() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> userService.getCurrentUserProfile()
        );

        assertEquals("User not found", ex.getMessage());
    }

    @Test
    void shouldUpdateProfileKeepingSameEmailWithMixedCaseAndPreserveRoleAndPassword() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$originalClientHash",
                "3001234567",
                Role.CLIENT
        );

        UpdateProfileRequestDTO request = new UpdateProfileRequestDTO();
        request.setFirstName("  Laura María  ");
        request.setLastName("  Torres Gómez  ");
        request.setEmail("  LAURA@Example.COM  ");
        request.setPhone("  3019876543  ");

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(storedUser));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO updated = userService.updateCurrentUserProfile(request);

        verify(userRepository, never()).existsByEmailAndIdNot(anyString(), anyLong());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        User savedUser = userCaptor.getValue();

        assertEquals(10L, savedUser.getId());
        assertEquals("Laura María", savedUser.getFirstName());
        assertEquals("Torres Gómez", savedUser.getLastName());
        assertEquals("laura@example.com", savedUser.getEmail());
        assertEquals("3019876543", savedUser.getPhone());
        assertEquals(Role.CLIENT, savedUser.getRole());
        assertEquals("$2a$10$originalClientHash", savedUser.getPassword());

        assertEquals(10L, updated.getId());
        assertEquals("Laura María", updated.getFirstName());
        assertEquals("Torres Gómez", updated.getLastName());
        assertEquals("laura@example.com", updated.getEmail());
        assertEquals("3019876543", updated.getPhone());
        assertEquals(Role.CLIENT, updated.getRole());
    }

    @Test
    void shouldUpdateProfileChangingEmailToNormalizedLowercaseAndPreserveAdminRoleAndPassword() {
        User adminUser = buildStoredUser(
                1L,
                "Admin",
                "BlueCake",
                "admin@bluecake.local",
                "$2a$10$originalAdminHash",
                "3000000000",
                Role.ADMIN
        );

        UpdateProfileRequestDTO request = new UpdateProfileRequestDTO();
        request.setFirstName("Ana");
        request.setLastName("Administradora");
        request.setEmail("  Admin.New@BlueCake.LOCAL  ");
        request.setPhone("3001112233");

        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(userRepository.existsByEmailAndIdNot("admin.new@bluecake.local", 1L)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO updated = userService.updateCurrentUserProfile(request);

        verify(userRepository).existsByEmailAndIdNot("admin.new@bluecake.local", 1L);
        assertEquals(1L, updated.getId());
        assertEquals("Ana", updated.getFirstName());
        assertEquals("Administradora", updated.getLastName());
        assertEquals("admin.new@bluecake.local", updated.getEmail());
        assertEquals("3001112233", updated.getPhone());
        assertEquals(Role.ADMIN, updated.getRole());
        assertEquals(Role.ADMIN, adminUser.getRole());
        assertEquals("$2a$10$originalAdminHash", adminUser.getPassword());
    }

    @Test
    void shouldAcceptStrictContractInputsWithoutExtraRegexRestrictions() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$originalClientHash",
                "3001234567",
                Role.CLIENT
        );

        UpdateProfileRequestDTO request = new UpdateProfileRequestDTO();
        request.setFirstName("Dr. Ana");
        request.setLastName("Pérez Jr. 2");
        request.setEmail("user@localhost");
        request.setPhone("(607) 555-123");

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(storedUser));
        when(userRepository.existsByEmailAndIdNot("user@localhost", 10L)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO updated = userService.updateCurrentUserProfile(request);

        assertEquals("Dr. Ana", updated.getFirstName());
        assertEquals("Pérez Jr. 2", updated.getLastName());
        assertEquals("user@localhost", updated.getEmail());
        assertEquals("(607) 555-123", updated.getPhone());
    }

    @Test
    void shouldAcceptExactMaxLengthContractBoundaries() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$originalClientHash",
                "3001234567",
                Role.CLIENT
        );

        String maxFirstName = "A".repeat(60);
        String maxLastName = "B".repeat(60);
        String maxEmail = "u".repeat(140) + "@localhost";
        String maxPhone = "1".repeat(20);

        UpdateProfileRequestDTO request = new UpdateProfileRequestDTO();
        request.setFirstName(maxFirstName);
        request.setLastName(maxLastName);
        request.setEmail(maxEmail);
        request.setPhone(maxPhone);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(storedUser));
        when(userRepository.existsByEmailAndIdNot(maxEmail, 10L)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO updated = userService.updateCurrentUserProfile(request);

        assertEquals(60, updated.getFirstName().length());
        assertEquals(60, updated.getLastName().length());
        assertEquals(150, updated.getEmail().length());
        assertEquals(20, updated.getPhone().length());
    }

    @Test
    void shouldThrowConflictWhenNewEmailAlreadyBelongsToAnotherUser() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$originalClientHash",
                "3001234567",
                Role.CLIENT
        );

        UpdateProfileRequestDTO request = buildValidUpdateRequest();
        request.setEmail("OTHER@Example.com");

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(storedUser));
        when(userRepository.existsByEmailAndIdNot("other@example.com", 10L)).thenReturn(true);

        ConflictException ex = assertThrows(
                ConflictException.class,
                () -> userService.updateCurrentUserProfile(request)
        );

        assertEquals("Email is already registered", ex.getMessage());
        assertEquals("laura@example.com", storedUser.getEmail());
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowConflictWhenConcurrentDuplicateTriggersDataIntegrityViolation() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$originalClientHash",
                "3001234567",
                Role.CLIENT
        );

        UpdateProfileRequestDTO request = buildValidUpdateRequest();
        request.setEmail("race@example.com");

        DataIntegrityViolationException dbEx = new DataIntegrityViolationException("Duplicate entry for uk_users_1");
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(storedUser));
        when(userRepository.existsByEmailAndIdNot("race@example.com", 10L)).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(dbEx);

        ConflictException ex = assertThrows(
                ConflictException.class,
                () -> userService.updateCurrentUserProfile(request)
        );

        assertEquals("Email is already registered", ex.getMessage());
        assertSame(dbEx, ex.getCause());
    }

    @Test
    void shouldThrowResourceNotFoundWhenCurrentUserDoesNotExistOnUpdateProfile() {
        UpdateProfileRequestDTO request = buildValidUpdateRequest();

        when(currentUserProvider.getCurrentUserId()).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> userService.updateCurrentUserProfile(request)
        );

        assertEquals("User not found", ex.getMessage());
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowBadRequestWhenRequestIsNullOrRequiredFieldsAreBlank() {
        BadRequestException nullReq = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(null)
        );
        assertEquals("Profile update request is required", nullReq.getMessage());

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);

        UpdateProfileRequestDTO blankFirstName = buildValidUpdateRequest();
        blankFirstName.setFirstName("   ");
        BadRequestException exFirst = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(blankFirstName)
        );
        assertEquals("First name is required", exFirst.getMessage());

        UpdateProfileRequestDTO nullLastName = buildValidUpdateRequest();
        nullLastName.setLastName(null);
        BadRequestException exLast = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(nullLastName)
        );
        assertEquals("Last name is required", exLast.getMessage());

        UpdateProfileRequestDTO blankEmail = buildValidUpdateRequest();
        blankEmail.setEmail("   ");
        BadRequestException exEmail = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(blankEmail)
        );
        assertEquals("Email is required", exEmail.getMessage());

        UpdateProfileRequestDTO blankPhone = buildValidUpdateRequest();
        blankPhone.setPhone("   ");
        BadRequestException exPhone = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(blankPhone)
        );
        assertEquals("Phone is required", exPhone.getMessage());

        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldThrowBadRequestWhenFieldsExceedMaxContractLengths() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);

        UpdateProfileRequestDTO longFirstName = buildValidUpdateRequest();
        longFirstName.setFirstName("a".repeat(61));
        BadRequestException exFirst = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(longFirstName)
        );
        assertEquals("First name must not exceed 60 characters", exFirst.getMessage());

        UpdateProfileRequestDTO longLastName = buildValidUpdateRequest();
        longLastName.setLastName("b".repeat(61));
        BadRequestException exLast = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(longLastName)
        );
        assertEquals("Last name must not exceed 60 characters", exLast.getMessage());

        UpdateProfileRequestDTO longEmail = buildValidUpdateRequest();
        longEmail.setEmail("a".repeat(141) + "@localhost");
        BadRequestException exEmail = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(longEmail)
        );
        assertEquals("Email must not exceed 150 characters", exEmail.getMessage());

        UpdateProfileRequestDTO longPhone = buildValidUpdateRequest();
        longPhone.setPhone("1".repeat(21));
        BadRequestException exPhone = assertThrows(
                BadRequestException.class,
                () -> userService.updateCurrentUserProfile(longPhone)
        );
        assertEquals("Phone must not exceed 20 characters", exPhone.getMessage());

        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldThrowBadRequestForInvalidEmailFormats() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);

        UpdateProfileRequestDTO spacesEmail = buildValidUpdateRequest();
        spacesEmail.setEmail("laura torres@example.com");
        assertEquals(
                "Email must not contain spaces",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(spacesEmail))
                        .getMessage()
        );

        UpdateProfileRequestDTO missingAt = buildValidUpdateRequest();
        missingAt.setEmail("laura.example.com");
        assertEquals(
                "Email must contain @",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(missingAt))
                        .getMessage()
        );

        UpdateProfileRequestDTO multipleAt = buildValidUpdateRequest();
        multipleAt.setEmail("laura@@example.com");
        assertEquals(
                "Email must contain only one @",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(multipleAt))
                        .getMessage()
        );

        UpdateProfileRequestDTO emptyLocal = buildValidUpdateRequest();
        emptyLocal.setEmail("@example.com");
        assertEquals(
                "Email must include a local part before @",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(emptyLocal))
                        .getMessage()
        );

        UpdateProfileRequestDTO emptyDomain = buildValidUpdateRequest();
        emptyDomain.setEmail("laura@");
        assertEquals(
                "Email must include a domain after @",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(emptyDomain))
                        .getMessage()
        );

        UpdateProfileRequestDTO leadingDotDomain = buildValidUpdateRequest();
        leadingDotDomain.setEmail("laura@.example.com");
        assertEquals(
                "Email must be valid",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(leadingDotDomain))
                        .getMessage()
        );

        UpdateProfileRequestDTO trailingDotDomain = buildValidUpdateRequest();
        trailingDotDomain.setEmail("laura@example.com.");
        assertEquals(
                "Email must be valid",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(trailingDotDomain))
                        .getMessage()
        );

        UpdateProfileRequestDTO doubleDotDomain = buildValidUpdateRequest();
        doubleDotDomain.setEmail("laura@example..com");
        assertEquals(
                "Email must be valid",
                assertThrows(BadRequestException.class, () -> userService.updateCurrentUserProfile(doubleDotDomain))
                        .getMessage()
        );

        verifyNoInteractions(userRepository);
    }

    @Test
    void shouldReturnRegisteredClientsOrderedAndMappedWithoutExposingPassword() {
        User firstClient = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                "$2a$10$encodedClientOneHash",
                "3001234567",
                Role.CLIENT
        );
        User secondClient = buildStoredUser(
                12L,
                "Carlos",
                "Ruiz",
                "carlos@example.com",
                "$2a$10$encodedClientTwoHash",
                "3015556677",
                Role.CLIENT
        );

        when(userRepository.findByRoleOrderByIdAsc(Role.CLIENT))
                .thenReturn(List.of(firstClient, secondClient));

        List<UserResponseDTO> clients = userService.getRegisteredClients();

        assertNotNull(clients);
        assertEquals(2, clients.size());

        UserResponseDTO firstDto = clients.get(0);
        assertEquals(10L, firstDto.getId());
        assertEquals("Laura", firstDto.getFirstName());
        assertEquals("Torres", firstDto.getLastName());
        assertEquals("laura@example.com", firstDto.getEmail());
        assertEquals("3001234567", firstDto.getPhone());
        assertEquals(Role.CLIENT, firstDto.getRole());

        UserResponseDTO secondDto = clients.get(1);
        assertEquals(12L, secondDto.getId());
        assertEquals("Carlos", secondDto.getFirstName());
        assertEquals("Ruiz", secondDto.getLastName());
        assertEquals("carlos@example.com", secondDto.getEmail());
        assertEquals("3015556677", secondDto.getPhone());
        assertEquals(Role.CLIENT, secondDto.getRole());

        verify(userRepository).findByRoleOrderByIdAsc(Role.CLIENT);
        verify(userRepository, never()).findByRoleOrderByIdAsc(Role.ADMIN);
        verify(userRepository, never()).findAll();
        verifyNoInteractions(currentUserProvider);
    }

    @Test
    void shouldReturnEmptyListWhenNoRegisteredClientsExist() {
        when(userRepository.findByRoleOrderByIdAsc(Role.CLIENT)).thenReturn(List.of());

        List<UserResponseDTO> clients = userService.getRegisteredClients();

        assertNotNull(clients);
        assertTrue(clients.isEmpty());

        verify(userRepository).findByRoleOrderByIdAsc(Role.CLIENT);
        verify(userRepository, never()).findByRoleOrderByIdAsc(Role.ADMIN);
        verifyNoInteractions(currentUserProvider);
    }

    private User buildStoredUser(
            Long id,
            String firstName,
            String lastName,
            String email,
            String hashedPassword,
            String phone,
            Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPassword(hashedPassword);
        user.setPhone(phone);
        user.setRole(role);
        return user;
    }

    private UpdateProfileRequestDTO buildValidUpdateRequest() {
        UpdateProfileRequestDTO dto = new UpdateProfileRequestDTO();
        dto.setFirstName("Laura");
        dto.setLastName("Torres");
        dto.setEmail("laura@example.com");
        dto.setPhone("3001234567");
        return dto;
    }
}
