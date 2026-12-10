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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String TEST_JWT_SECRET = "bluecake-auth-service-test-jwt-secret-32-bytes-min";

    @Mock
    private UserRepository userRepository;

    @Mock
    private CartRepository cartRepository;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService(TEST_JWT_SECRET, 86_400_000L);
        authService = new AuthService(userRepository, cartRepository, passwordEncoder, jwtService);
    }

    @Test
    void shouldRegisterCustomerWithHashedPasswordNormalizedEmailClientRoleAndCart() {
        RegisterRequestDTO request = buildValidRequest();
        request.setFirstName("  María José  ");
        request.setLastName("  O'Connor-Pérez  ");
        request.setEmail("  Laura.Torres@Example.COM  ");
        request.setPassword("  ejemplo123  ");
        request.setPhone("  +57 300-123-4567  ");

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

        assertEquals("María José", savedUser.getFirstName());
        assertEquals("O'Connor-Pérez", savedUser.getLastName());
        assertEquals("laura.torres@example.com", savedUser.getEmail());
        assertEquals("+57 300-123-4567", savedUser.getPhone());
        assertEquals(Role.CLIENT, savedUser.getRole());
        assertNotEquals("  ejemplo123  ", savedUser.getPassword());
        assertTrue(passwordEncoder.matches("  ejemplo123  ", savedUser.getPassword()));

        ArgumentCaptor<Cart> cartCaptor = ArgumentCaptor.forClass(Cart.class);
        verify(cartRepository).save(cartCaptor.capture());
        assertSame(savedUser, cartCaptor.getValue().getUser());

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("María José", response.getFirstName());
        assertEquals("O'Connor-Pérez", response.getLastName());
        assertEquals("laura.torres@example.com", response.getEmail());
        assertEquals("+57 300-123-4567", response.getPhone());
        assertEquals(Role.CLIENT, response.getRole());
    }

    @Test
    void shouldPreserveUserCasingForFirstAndLastName() {
        RegisterRequestDTO request = buildValidRequest();
        request.setFirstName("  JuLiO  ");
        request.setLastName("  De La Cruz  ");
        request.setPassword("abcdefgh");

        when(userRepository.existsByEmail("laura@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 3L);
            return user;
        });
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponseDTO response = authService.register(request);

        assertEquals("JuLiO", response.getFirstName());
        assertEquals("De La Cruz", response.getLastName());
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
    void shouldThrowBadRequestWhenNamesContainNumbersOrInvalidSymbols() {
        RegisterRequestDTO numericFirstName = buildValidRequest();
        numericFirstName.setFirstName("1234856");
        BadRequestException ex1 = assertThrows(BadRequestException.class, () -> authService.register(numericFirstName));
        assertEquals("First name must not contain numbers", ex1.getMessage());

        RegisterRequestDTO numericLastName = buildValidRequest();
        numericLastName.setLastName("Torres2");
        BadRequestException ex2 = assertThrows(BadRequestException.class, () -> authService.register(numericLastName));
        assertEquals("Last name must not contain numbers", ex2.getMessage());

        RegisterRequestDTO symbolFirstName = buildValidRequest();
        symbolFirstName.setFirstName("Laura@!");
        BadRequestException ex3 = assertThrows(BadRequestException.class, () -> authService.register(symbolFirstName));
        assertEquals("First name must contain only letters, spaces, hyphens, or apostrophes", ex3.getMessage());

        RegisterRequestDTO hyphensOnlyLastName = buildValidRequest();
        hyphensOnlyLastName.setLastName("---");
        BadRequestException ex4 = assertThrows(BadRequestException.class, () -> authService.register(hyphensOnlyLastName));
        assertEquals("Last name must contain only letters, spaces, hyphens, or apostrophes", ex4.getMessage());

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowSpecificBadRequestForInvalidEmailFormats() {
        RegisterRequestDTO spacesEmail = buildValidRequest();
        spacesEmail.setEmail("laura torres@example.com");
        BadRequestException exSpaces = assertThrows(BadRequestException.class, () -> authService.register(spacesEmail));
        assertEquals("Email must not contain spaces", exSpaces.getMessage());

        RegisterRequestDTO missingAt = buildValidRequest();
        missingAt.setEmail("laura.example.com");
        BadRequestException exNoAt = assertThrows(BadRequestException.class, () -> authService.register(missingAt));
        assertEquals("Email must contain @", exNoAt.getMessage());

        RegisterRequestDTO multipleAt = buildValidRequest();
        multipleAt.setEmail("laura@@example.com");
        BadRequestException exMultiAt = assertThrows(BadRequestException.class, () -> authService.register(multipleAt));
        assertEquals("Email must contain only one @", exMultiAt.getMessage());

        RegisterRequestDTO emptyLocal = buildValidRequest();
        emptyLocal.setEmail("@example.com");
        BadRequestException exEmptyLocal = assertThrows(BadRequestException.class, () -> authService.register(emptyLocal));
        assertEquals("Email must include a local part before @", exEmptyLocal.getMessage());

        RegisterRequestDTO emptyDomain = buildValidRequest();
        emptyDomain.setEmail("laura@");
        BadRequestException exEmptyDomain = assertThrows(BadRequestException.class, () -> authService.register(emptyDomain));
        assertEquals("Email must include a domain after @", exEmptyDomain.getMessage());

        RegisterRequestDTO missingDotDomain = buildValidRequest();
        missingDotDomain.setEmail("julio@gmail");
        BadRequestException exNoDot = assertThrows(BadRequestException.class, () -> authService.register(missingDotDomain));
        assertEquals("Email domain must include a valid dot (.)", exNoDot.getMessage());

        RegisterRequestDTO doubleDotDomain = buildValidRequest();
        doubleDotDomain.setEmail("julio@gmail..com");
        BadRequestException exDoubleDot = assertThrows(BadRequestException.class, () -> authService.register(doubleDotDomain));
        assertEquals("Email domain must include a valid dot (.)", exDoubleDot.getMessage());

        RegisterRequestDTO leadingDotDomain = buildValidRequest();
        leadingDotDomain.setEmail("julio@.gmail.com");
        BadRequestException exLeadingDot = assertThrows(BadRequestException.class, () -> authService.register(leadingDotDomain));
        assertEquals("Email domain must include a valid dot (.)", exLeadingDot.getMessage());

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowSpecificBadRequestForInvalidPhones() {
        RegisterRequestDTO phoneWithLetters = buildValidRequest();
        phoneWithLetters.setPhone("300abc1234");
        BadRequestException exLetters = assertThrows(BadRequestException.class, () -> authService.register(phoneWithLetters));
        assertEquals("Phone must not contain letters", exLetters.getMessage());

        RegisterRequestDTO phoneWithSymbols = buildValidRequest();
        phoneWithSymbols.setPhone("300@123#456");
        BadRequestException exSymbols = assertThrows(BadRequestException.class, () -> authService.register(phoneWithSymbols));
        assertEquals("Phone must contain only digits, spaces, +, or -", exSymbols.getMessage());

        RegisterRequestDTO shortPhone = buildValidRequest();
        shortPhone.setPhone("123456");
        BadRequestException exShort = assertThrows(BadRequestException.class, () -> authService.register(shortPhone));
        assertEquals("Phone must contain at least 7 digits", exShort.getMessage());

        verify(userRepository, never()).saveAndFlush(any(User.class));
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
        BadRequestException exFirst = assertThrows(BadRequestException.class, () -> authService.register(blankFirstName));
        assertEquals("First name is required", exFirst.getMessage());

        RegisterRequestDTO blankLastName = buildValidRequest();
        blankLastName.setLastName("   ");
        BadRequestException exLast = assertThrows(BadRequestException.class, () -> authService.register(blankLastName));
        assertEquals("Last name is required", exLast.getMessage());

        RegisterRequestDTO blankEmail = buildValidRequest();
        blankEmail.setEmail("   ");
        BadRequestException exEmail = assertThrows(BadRequestException.class, () -> authService.register(blankEmail));
        assertEquals("Email is required", exEmail.getMessage());

        RegisterRequestDTO blankPhone = buildValidRequest();
        blankPhone.setPhone("   ");
        BadRequestException exPhone = assertThrows(BadRequestException.class, () -> authService.register(blankPhone));
        assertEquals("Phone is required", exPhone.getMessage());

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldThrowBadRequestWhenTrimmedFieldsExceedMaxLength() {
        RegisterRequestDTO longFirstName = buildValidRequest();
        longFirstName.setFirstName("a".repeat(61));
        BadRequestException exFirst = assertThrows(BadRequestException.class, () -> authService.register(longFirstName));
        assertEquals("First name must not exceed 60 characters", exFirst.getMessage());

        RegisterRequestDTO longLastName = buildValidRequest();
        longLastName.setLastName("b".repeat(61));
        BadRequestException exLast = assertThrows(BadRequestException.class, () -> authService.register(longLastName));
        assertEquals("Last name must not exceed 60 characters", exLast.getMessage());

        RegisterRequestDTO longEmail = buildValidRequest();
        longEmail.setEmail("a".repeat(140) + "@example.com");
        BadRequestException exEmail = assertThrows(BadRequestException.class, () -> authService.register(longEmail));
        assertEquals("Email must not exceed 150 characters", exEmail.getMessage());

        RegisterRequestDTO longPhone = buildValidRequest();
        longPhone.setPhone("1".repeat(21));
        BadRequestException exPhone = assertThrows(BadRequestException.class, () -> authService.register(longPhone));
        assertEquals("Phone must not exceed 20 characters", exPhone.getMessage());

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void shouldLoginClientWithNormalizedEmailReturnJwtAndLeaveCartUntouched() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                passwordEncoder.encode("Ejemplo123"),
                "3001234567",
                Role.CLIENT
        );

        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail("  LAURA@Example.COM  ");
        request.setPassword("Ejemplo123");

        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(storedUser));

        LoginResponseDTO response = authService.login(request);

        assertNotNull(response);
        assertNotNull(response.getToken());
        assertTrue(jwtService.isTokenValid(response.getToken()));
        assertEquals("laura@example.com", jwtService.extractEmail(response.getToken()));
        assertEquals(10L, jwtService.extractUserId(response.getToken()));
        assertEquals("CLIENT", jwtService.extractRole(response.getToken()));

        assertNotNull(response.getUser());
        assertEquals(10L, response.getUser().getId());
        assertEquals("Laura", response.getUser().getFirstName());
        assertEquals("Torres", response.getUser().getLastName());
        assertEquals("laura@example.com", response.getUser().getEmail());
        assertEquals("3001234567", response.getUser().getPhone());
        assertEquals(Role.CLIENT, response.getUser().getRole());

        verify(userRepository).findByEmail("laura@example.com");
        verifyNoInteractions(cartRepository);
    }

    @Test
    void shouldLoginAdminWithBluecakeLocalEmailAndAdminRoleClaim() {
        User adminUser = buildStoredUser(
                1L,
                "Admin",
                "BlueCake",
                "admin@bluecake.local",
                passwordEncoder.encode("Admin1234"),
                "3000000000",
                Role.ADMIN
        );

        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail("  Admin@BlueCake.LOCAL ");
        request.setPassword("Admin1234");

        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(adminUser));

        LoginResponseDTO response = authService.login(request);

        assertNotNull(response);
        assertTrue(jwtService.isTokenValid(response.getToken()));
        assertEquals("admin@bluecake.local", jwtService.extractEmail(response.getToken()));
        assertEquals(1L, jwtService.extractUserId(response.getToken()));
        assertEquals("ADMIN", jwtService.extractRole(response.getToken()));
        assertEquals(Role.ADMIN, response.getUser().getRole());
        verifyNoInteractions(cartRepository);
    }

    @Test
    void shouldThrowBadCredentialsWhenLoginPasswordDoesNotMatch() {
        User storedUser = buildStoredUser(
                10L,
                "Laura",
                "Torres",
                "laura@example.com",
                passwordEncoder.encode("Ejemplo123"),
                "3001234567",
                Role.CLIENT
        );

        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail("laura@example.com");
        request.setPassword("WrongPassword1");

        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(storedUser));

        BadCredentialsException ex = assertThrows(BadCredentialsException.class, () -> authService.login(request));
        assertEquals("Invalid email or password", ex.getMessage());
        verifyNoInteractions(cartRepository);
    }

    @Test
    void shouldThrowBadCredentialsWhenLoginEmailDoesNotExist() {
        LoginRequestDTO request = new LoginRequestDTO();
        request.setEmail("unknown@example.com");
        request.setPassword("Ejemplo123");

        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        BadCredentialsException ex = assertThrows(BadCredentialsException.class, () -> authService.login(request));
        assertEquals("Invalid email or password", ex.getMessage());
        verifyNoInteractions(cartRepository);
    }

    @Test
    void shouldThrowBadCredentialsInsteadOfServerErrorWhenLoginPasswordExceeds72Utf8Bytes() {
        LoginRequestDTO longAscii = new LoginRequestDTO();
        longAscii.setEmail("laura@example.com");
        longAscii.setPassword("a".repeat(73));

        BadCredentialsException exAscii = assertThrows(
                BadCredentialsException.class,
                () -> authService.login(longAscii)
        );
        assertEquals("Invalid email or password", exAscii.getMessage());

        // 37 two-byte UTF-8 characters = 74 bytes (> 72)
        LoginRequestDTO longUtf8 = new LoginRequestDTO();
        longUtf8.setEmail("laura@example.com");
        longUtf8.setPassword("é".repeat(37));

        BadCredentialsException exUtf8 = assertThrows(
                BadCredentialsException.class,
                () -> authService.login(longUtf8)
        );
        assertEquals("Invalid email or password", exUtf8.getMessage());

        verifyNoInteractions(cartRepository);
    }

    @Test
    void shouldThrowBadRequestWhenLoginRequestOrFieldsAreNullOrBlank() {
        BadRequestException nullReq = assertThrows(BadRequestException.class, () -> authService.login(null));
        assertEquals("Login request is required", nullReq.getMessage());

        LoginRequestDTO nullEmail = new LoginRequestDTO();
        nullEmail.setEmail(null);
        nullEmail.setPassword("Ejemplo123");
        BadRequestException exNullEmail = assertThrows(BadRequestException.class, () -> authService.login(nullEmail));
        assertEquals("Email is required", exNullEmail.getMessage());

        LoginRequestDTO blankEmail = new LoginRequestDTO();
        blankEmail.setEmail("   ");
        blankEmail.setPassword("Ejemplo123");
        BadRequestException exBlankEmail = assertThrows(BadRequestException.class, () -> authService.login(blankEmail));
        assertEquals("Email is required", exBlankEmail.getMessage());

        LoginRequestDTO nullPassword = new LoginRequestDTO();
        nullPassword.setEmail("laura@example.com");
        nullPassword.setPassword(null);
        BadRequestException exNullPwd = assertThrows(BadRequestException.class, () -> authService.login(nullPassword));
        assertEquals("Password is required", exNullPwd.getMessage());

        LoginRequestDTO blankPassword = new LoginRequestDTO();
        blankPassword.setEmail("laura@example.com");
        blankPassword.setPassword("   ");
        BadRequestException exBlankPwd = assertThrows(BadRequestException.class, () -> authService.login(blankPassword));
        assertEquals("Password is required", exBlankPwd.getMessage());

        verifyNoInteractions(userRepository);
        verifyNoInteractions(cartRepository);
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
