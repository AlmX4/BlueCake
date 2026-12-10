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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CartRepository cartRepository;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new AuthService(userRepository, cartRepository, passwordEncoder);
    }

    @Test
    void shouldRegisterCustomerWithHashedPasswordNormalizedEmailClientRoleAndCart() {
        RegisterRequestDTO request = buildValidRequest();
        request.setFirstName("  Laura  ");
        request.setLastName("  Torres  ");
        request.setEmail("  Laura.Torres@Example.COM  ");
        request.setPassword("  Ejemplo123  ");
        request.setPhone("  3001234567  ");

        when(userRepository.existsByEmail("laura.torres@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 1L);
            return user;
        });
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO response = authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        User savedUser = userCaptor.getValue();

        assertEquals("Laura", savedUser.getFirstName());
        assertEquals("Torres", savedUser.getLastName());
        assertEquals("laura.torres@example.com", savedUser.getEmail());
        assertEquals("3001234567", savedUser.getPhone());
        assertEquals(Role.CLIENT, savedUser.getRole());
        assertNotEquals("  Ejemplo123  ", savedUser.getPassword());
        assertTrue(passwordEncoder.matches("  Ejemplo123  ", savedUser.getPassword()));

        ArgumentCaptor<Cart> cartCaptor = ArgumentCaptor.forClass(Cart.class);
        verify(cartRepository).save(cartCaptor.capture());
        assertSame(savedUser, cartCaptor.getValue().getUser());

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("Laura", response.getFirstName());
        assertEquals("Torres", response.getLastName());
        assertEquals("laura.torres@example.com", response.getEmail());
        assertEquals("3001234567", response.getPhone());
        assertEquals(Role.CLIENT, response.getRole());
    }

    @Test
    void shouldThrowConflictWhenEmailAlreadyExists() {
        RegisterRequestDTO request = buildValidRequest();
        request.setEmail("LAURA@EXAMPLE.COM");

        when(userRepository.existsByEmail("laura@example.com")).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class, () -> authService.register(request));

        assertEquals("Email is already registered", exception.getMessage());
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void shouldThrowConflictWhenConcurrentDuplicateTriggersDataIntegrityViolation() {
        RegisterRequestDTO request = buildValidRequest();

        when(userRepository.existsByEmail("laura@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry for uk_users_1"));

        ConflictException exception = assertThrows(ConflictException.class, () -> authService.register(request));

        assertEquals("Email is already registered", exception.getMessage());
        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void shouldThrowBadRequestWhenPasswordIsNullOrBlank() {
        RegisterRequestDTO nullPassword = buildValidRequest();
        nullPassword.setPassword(null);
        assertThrows(BadRequestException.class, () -> authService.register(nullPassword));

        RegisterRequestDTO blankPassword = buildValidRequest();
        blankPassword.setPassword("        ");
        assertThrows(BadRequestException.class, () -> authService.register(blankPassword));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowBadRequestWhenPasswordHasFewerThanEightCodePoints() {
        RegisterRequestDTO shortAscii = buildValidRequest();
        shortAscii.setPassword("Short12");
        assertThrows(BadRequestException.class, () -> authService.register(shortAscii));

        RegisterRequestDTO shortUnicode = buildValidRequest();
        shortUnicode.setPassword("\uD83C\uDF70\uD83C\uDF70\uD83C\uDF70\uD83C\uDF70");
        assertThrows(BadRequestException.class, () -> authService.register(shortUnicode));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowBadRequestWhenPasswordExceeds72Utf8Bytes() {
        RegisterRequestDTO longAscii = buildValidRequest();
        longAscii.setPassword("a".repeat(73));
        assertThrows(BadRequestException.class, () -> authService.register(longAscii));

        // 37 two-byte UTF-8 characters = 74 bytes (> 72), even though length is 37 chars
        RegisterRequestDTO longUtf8 = buildValidRequest();
        longUtf8.setPassword("é".repeat(37));
        assertThrows(BadRequestException.class, () -> authService.register(longUtf8));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldAcceptPasswordAtExact72Utf8BytesBoundary() {
        RegisterRequestDTO request = buildValidRequest();
        request.setPassword("a".repeat(72));

        when(userRepository.existsByEmail("laura@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 2L);
            return user;
        });
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO response = authService.register(request);
        assertEquals(2L, response.getId());
    }

    @Test
    void shouldThrowBadRequestWhenTrimmedFieldsAreBlank() {
        RegisterRequestDTO blankFirstName = buildValidRequest();
        blankFirstName.setFirstName("   ");
        assertThrows(BadRequestException.class, () -> authService.register(blankFirstName));

        RegisterRequestDTO blankLastName = buildValidRequest();
        blankLastName.setLastName("   ");
        assertThrows(BadRequestException.class, () -> authService.register(blankLastName));

        RegisterRequestDTO blankEmail = buildValidRequest();
        blankEmail.setEmail("   ");
        assertThrows(BadRequestException.class, () -> authService.register(blankEmail));

        RegisterRequestDTO blankPhone = buildValidRequest();
        blankPhone.setPhone("   ");
        assertThrows(BadRequestException.class, () -> authService.register(blankPhone));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowBadRequestWhenTrimmedFieldsExceedMaxLength() {
        RegisterRequestDTO longFirstName = buildValidRequest();
        longFirstName.setFirstName("a".repeat(61));
        assertThrows(BadRequestException.class, () -> authService.register(longFirstName));

        RegisterRequestDTO longLastName = buildValidRequest();
        longLastName.setLastName("b".repeat(61));
        assertThrows(BadRequestException.class, () -> authService.register(longLastName));

        RegisterRequestDTO longEmail = buildValidRequest();
        longEmail.setEmail("a".repeat(140) + "@example.com");
        assertThrows(BadRequestException.class, () -> authService.register(longEmail));

        RegisterRequestDTO longPhone = buildValidRequest();
        longPhone.setPhone("1".repeat(21));
        assertThrows(BadRequestException.class, () -> authService.register(longPhone));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    private RegisterRequestDTO buildValidRequest() {
        RegisterRequestDTO dto = new RegisterRequestDTO();
        dto.setFirstName("Laura");
        dto.setLastName("Torres");
        dto.setEmail("laura@example.com");
        dto.setPassword("Ejemplo123");
        dto.setPhone("3001234567");
        return dto;
    }
}
