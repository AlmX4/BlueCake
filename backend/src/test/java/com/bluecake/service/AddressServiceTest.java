package com.bluecake.service;

import com.bluecake.dto.address.AddressRequestDTO;
import com.bluecake.dto.address.AddressResponseDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.AddressRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    @Mock
    private AddressRepository addressRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    private AddressService addressService;

    private User ownerUser;
    private User otherUser;

    @BeforeEach
    void setUp() {
        addressService = new AddressService(addressRepository, userRepository, currentUserProvider);
        ownerUser = buildUser(10L, "laura@example.com");
        otherUser = buildUser(20L, "carlos@example.com");
    }

    @Test
    void shouldListCurrentUserAddressesOrderedByIdAsc() {
        Address first = buildAddress(1L, ownerUser, "Calle 10 # 3-25", "Centro", "Cúcuta", "Casa blanca");
        Address second = buildAddress(2L, ownerUser, "Av. 0 # 15-40", "Caobos", "Cúcuta", null);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(addressRepository.findByUserIdOrderByIdAsc(10L)).thenReturn(List.of(first, second));

        List<AddressResponseDTO> result = addressService.listMyAddresses();

        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("Calle 10 # 3-25", result.get(0).getStreetAddress());
        assertEquals("Centro", result.get(0).getNeighborhood());
        assertEquals("Cúcuta", result.get(0).getCity());
        assertEquals("Casa blanca", result.get(0).getReference());

        assertEquals(2L, result.get(1).getId());
        assertEquals("Av. 0 # 15-40", result.get(1).getStreetAddress());
        assertEquals("Caobos", result.get(1).getNeighborhood());
        assertEquals("Cúcuta", result.get(1).getCity());
        assertNull(result.get(1).getReference());
    }

    @Test
    void shouldReturnEmptyListWhenCurrentUserHasNoAddresses() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(addressRepository.findByUserIdOrderByIdAsc(10L)).thenReturn(List.of());

        List<AddressResponseDTO> result = addressService.listMyAddresses();

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldGetMyAddressWhenOwnedByCurrentUser() {
        Address address = buildAddress(5L, ownerUser, "Calle 10 # 3-25", "Centro", "Cúcuta", "Portón azul");

        when(addressRepository.findById(5L)).thenReturn(Optional.of(address));
        doNothing().when(currentUserProvider).assertOwner(10L);

        AddressResponseDTO result = addressService.getMyAddress(5L);

        assertEquals(5L, result.getId());
        assertEquals("Calle 10 # 3-25", result.getStreetAddress());
        assertEquals("Centro", result.getNeighborhood());
        assertEquals("Cúcuta", result.getCity());
        assertEquals("Portón azul", result.getReference());
        verify(currentUserProvider).assertOwner(10L);
    }

    @Test
    void shouldThrowBadRequestOnGetMyAddressWhenIdIsNullZeroOrNegative() {
        assertEquals(
                "Address id must be a positive number",
                assertThrows(BadRequestException.class, () -> addressService.getMyAddress(null)).getMessage()
        );
        assertEquals(
                "Address id must be a positive number",
                assertThrows(BadRequestException.class, () -> addressService.getMyAddress(0L)).getMessage()
        );
        assertEquals(
                "Address id must be a positive number",
                assertThrows(BadRequestException.class, () -> addressService.getMyAddress(-3L)).getMessage()
        );

        verifyNoInteractions(addressRepository, userRepository, currentUserProvider);
    }

    @Test
    void shouldThrowNotFoundOnGetMyAddressWhenAddressDoesNotExist() {
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> addressService.getMyAddress(999L)
        );

        assertEquals("Address not found", ex.getMessage());
        verifyNoInteractions(currentUserProvider);
    }

    @Test
    void shouldThrowAccessDeniedOnGetMyAddressWhenAddressBelongsToAnotherUser() {
        Address otherAddress = buildAddress(8L, otherUser, "Av. Libertadores 12", "Niza", "Cúcuta", null);

        when(addressRepository.findById(8L)).thenReturn(Optional.of(otherAddress));
        doThrow(new AccessDeniedException("Access denied: insufficient permissions"))
                .when(currentUserProvider).assertOwner(20L);

        assertThrows(AccessDeniedException.class, () -> addressService.getMyAddress(8L));
    }

    @Test
    void shouldCreateAddressTrimmingFieldsFixingCityToCucutaAndNormalizingBlankReferenceToNull() {
        AddressRequestDTO request = new AddressRequestDTO();
        request.setStreetAddress("  Calle 10 # 3-25, Apto. 402-B (Torre Ñ)  ");
        request.setNeighborhood("  Los Caobos — Sector 2  ");
        request.setReference("   ");

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(ownerUser));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> {
            Address saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 15L);
            return saved;
        });

        AddressResponseDTO created = addressService.createAddress(request);

        ArgumentCaptor<Address> captor = ArgumentCaptor.forClass(Address.class);
        verify(addressRepository).saveAndFlush(captor.capture());
        Address persisted = captor.getValue();

        assertSame(ownerUser, persisted.getUser());
        assertEquals("Calle 10 # 3-25, Apto. 402-B (Torre Ñ)", persisted.getStreetAddress());
        assertEquals("Los Caobos — Sector 2", persisted.getNeighborhood());
        assertEquals(AddressService.FIXED_CITY, persisted.getCity());
        assertNull(persisted.getReference());

        assertEquals(15L, created.getId());
        assertEquals("Calle 10 # 3-25, Apto. 402-B (Torre Ñ)", created.getStreetAddress());
        assertEquals("Los Caobos — Sector 2", created.getNeighborhood());
        assertEquals("Cúcuta", created.getCity());
        assertNull(created.getReference());
    }

    @Test
    void shouldCreateAddressAcceptingExactMaxLengthsAndSymbolsWithoutExtraRegex() {
        String maxStreet = "C".repeat(190) + " #1-2/3(Ñ)";
        String maxNeighborhood = "B".repeat(91) + " — Áéíóú!";
        String maxReference = "R".repeat(245) + " @&%*()+?-";

        assertEquals(200, maxStreet.length());
        assertEquals(100, maxNeighborhood.length());
        assertEquals(255, maxReference.length());

        AddressRequestDTO request = new AddressRequestDTO();
        request.setStreetAddress(maxStreet);
        request.setNeighborhood(maxNeighborhood);
        request.setReference(maxReference);

        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(ownerUser));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> {
            Address saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 16L);
            return saved;
        });

        AddressResponseDTO created = addressService.createAddress(request);

        assertEquals(16L, created.getId());
        assertEquals(200, created.getStreetAddress().length());
        assertEquals(100, created.getNeighborhood().length());
        assertEquals(255, created.getReference().length());
        assertEquals("Cúcuta", created.getCity());
    }

    @Test
    void shouldThrowNotFoundOnCreateAddressWhenAuthenticatedUserDoesNotExist() {
        AddressRequestDTO request = buildValidRequest();

        when(currentUserProvider.getCurrentUserId()).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> addressService.createAddress(request)
        );

        assertEquals("User not found", ex.getMessage());
        verify(addressRepository, never()).saveAndFlush(any(Address.class));
    }

    @Test
    void shouldThrowBadRequestOnCreateAddressForNullRequestBlankFieldsOrExcessiveLengths() {
        assertEquals(
                "Address request is required",
                assertThrows(BadRequestException.class, () -> addressService.createAddress(null)).getMessage()
        );

        AddressRequestDTO blankStreet = buildValidRequest();
        blankStreet.setStreetAddress("   ");
        assertEquals(
                "Street address is required",
                assertThrows(BadRequestException.class, () -> addressService.createAddress(blankStreet)).getMessage()
        );

        AddressRequestDTO nullNeighborhood = buildValidRequest();
        nullNeighborhood.setNeighborhood(null);
        assertEquals(
                "Neighborhood is required",
                assertThrows(BadRequestException.class, () -> addressService.createAddress(nullNeighborhood)).getMessage()
        );

        AddressRequestDTO longStreet = buildValidRequest();
        longStreet.setStreetAddress("a".repeat(201));
        assertEquals(
                "Street address must not exceed 200 characters",
                assertThrows(BadRequestException.class, () -> addressService.createAddress(longStreet)).getMessage()
        );

        AddressRequestDTO longNeighborhood = buildValidRequest();
        longNeighborhood.setNeighborhood("b".repeat(101));
        assertEquals(
                "Neighborhood must not exceed 100 characters",
                assertThrows(BadRequestException.class, () -> addressService.createAddress(longNeighborhood)).getMessage()
        );

        AddressRequestDTO longReference = buildValidRequest();
        longReference.setReference("c".repeat(256));
        assertEquals(
                "Reference must not exceed 255 characters",
                assertThrows(BadRequestException.class, () -> addressService.createAddress(longReference)).getMessage()
        );

        verifyNoInteractions(addressRepository, userRepository, currentUserProvider);
    }

    @Test
    void shouldUpdateAddressKeepingOwnerAndReaffirmingFixedCity() {
        Address existing = buildAddress(5L, ownerUser, "Old Street", "Old Barrio", "OtherCity", "Old Ref");
        AddressRequestDTO request = new AddressRequestDTO();
        request.setStreetAddress("  Calle 15 # 8-20  ");
        request.setNeighborhood("  La Riviera  ");
        request.setReference("  Frente al parque  ");

        when(addressRepository.findById(5L)).thenReturn(Optional.of(existing));
        doNothing().when(currentUserProvider).assertOwner(10L);
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AddressResponseDTO updated = addressService.updateAddress(5L, request);

        verify(currentUserProvider).assertOwner(10L);
        verify(addressRepository).saveAndFlush(existing);

        assertSame(ownerUser, existing.getUser());
        assertEquals("Calle 15 # 8-20", existing.getStreetAddress());
        assertEquals("La Riviera", existing.getNeighborhood());
        assertEquals("Cúcuta", existing.getCity());
        assertEquals("Frente al parque", existing.getReference());

        assertEquals(5L, updated.getId());
        assertEquals("Calle 15 # 8-20", updated.getStreetAddress());
        assertEquals("La Riviera", updated.getNeighborhood());
        assertEquals("Cúcuta", updated.getCity());
        assertEquals("Frente al parque", updated.getReference());
    }

    @Test
    void shouldClearReferenceToNullWhenUpdatingWithBlankOrNullReference() {
        Address existing = buildAddress(5L, ownerUser, "Calle 10", "Centro", "Cúcuta", "Old Ref");
        AddressRequestDTO request = buildValidRequest();
        request.setReference("   ");

        when(addressRepository.findById(5L)).thenReturn(Optional.of(existing));
        doNothing().when(currentUserProvider).assertOwner(10L);
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AddressResponseDTO updated = addressService.updateAddress(5L, request);

        assertNull(existing.getReference());
        assertNull(updated.getReference());
    }

    @Test
    void shouldThrowAccessDeniedOnUpdateAddressWhenAddressBelongsToAnotherUser() {
        Address otherAddress = buildAddress(8L, otherUser, "Av. Libertadores 12", "Niza", "Cúcuta", null);
        AddressRequestDTO request = buildValidRequest();

        when(addressRepository.findById(8L)).thenReturn(Optional.of(otherAddress));
        doThrow(new AccessDeniedException("Access denied: insufficient permissions"))
                .when(currentUserProvider).assertOwner(20L);

        assertThrows(AccessDeniedException.class, () -> addressService.updateAddress(8L, request));
        assertEquals("Av. Libertadores 12", otherAddress.getStreetAddress());
        verify(addressRepository, never()).saveAndFlush(any(Address.class));
    }

    @Test
    void shouldThrowNotFoundOnUpdateAddressWhenAddressDoesNotExist() {
        AddressRequestDTO request = buildValidRequest();
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> addressService.updateAddress(999L, request)
        );

        assertEquals("Address not found", ex.getMessage());
        verify(addressRepository, never()).saveAndFlush(any(Address.class));
    }

    @Test
    void shouldThrowBadRequestOnUpdateAddressWhenIdInvalidOrRequestNull() {
        AddressRequestDTO request = buildValidRequest();

        assertEquals(
                "Address id must be a positive number",
                assertThrows(BadRequestException.class, () -> addressService.updateAddress(0L, request)).getMessage()
        );
        assertEquals(
                "Address request is required",
                assertThrows(BadRequestException.class, () -> addressService.updateAddress(1L, null)).getMessage()
        );

        verifyNoInteractions(addressRepository, currentUserProvider);
    }

    @Test
    void shouldDeleteAddressAndFlushWhenOwnedByCurrentUser() {
        Address address = buildAddress(5L, ownerUser, "Calle 10 # 3-25", "Centro", "Cúcuta", null);

        when(addressRepository.findById(5L)).thenReturn(Optional.of(address));
        doNothing().when(currentUserProvider).assertOwner(10L);

        addressService.deleteAddress(5L);

        verify(currentUserProvider).assertOwner(10L);
        verify(addressRepository).delete(address);
        verify(addressRepository).flush();
    }

    @Test
    void shouldThrowAccessDeniedOnDeleteAddressWhenAddressBelongsToAnotherUser() {
        Address otherAddress = buildAddress(8L, otherUser, "Av. Libertadores 12", "Niza", "Cúcuta", null);

        when(addressRepository.findById(8L)).thenReturn(Optional.of(otherAddress));
        doThrow(new AccessDeniedException("Access denied: insufficient permissions"))
                .when(currentUserProvider).assertOwner(20L);

        assertThrows(AccessDeniedException.class, () -> addressService.deleteAddress(8L));
        verify(addressRepository, never()).delete(any(Address.class));
        verify(addressRepository, never()).flush();
    }

    @Test
    void shouldThrowNotFoundOnDeleteAddressWhenAddressDoesNotExist() {
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> addressService.deleteAddress(999L)
        );

        assertEquals("Address not found", ex.getMessage());
        verify(addressRepository, never()).delete(any(Address.class));
    }

    @Test
    void shouldThrowBadRequestOnDeleteAddressWhenIdIsNonPositive() {
        assertEquals(
                "Address id must be a positive number",
                assertThrows(BadRequestException.class, () -> addressService.deleteAddress(-5L)).getMessage()
        );
        verifyNoInteractions(addressRepository, currentUserProvider);
    }

    private User buildUser(Long id, String email) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFirstName("Test");
        user.setLastName("User");
        user.setEmail(email);
        user.setPassword("$2a$10$encodedPasswordHash");
        user.setPhone("3001234567");
        user.setRole(Role.CLIENT);
        return user;
    }

    private Address buildAddress(
            Long id,
            User user,
            String streetAddress,
            String neighborhood,
            String city,
            String reference) {
        Address address = new Address();
        ReflectionTestUtils.setField(address, "id", id);
        address.setUser(user);
        address.setStreetAddress(streetAddress);
        address.setNeighborhood(neighborhood);
        address.setCity(city);
        address.setReference(reference);
        return address;
    }

    private AddressRequestDTO buildValidRequest() {
        AddressRequestDTO dto = new AddressRequestDTO();
        dto.setStreetAddress("Calle 10 # 3-25");
        dto.setNeighborhood("Centro");
        dto.setReference("Casa de fachada blanca");
        return dto;
    }
}
