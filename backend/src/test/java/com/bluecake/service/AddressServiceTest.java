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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    @Mock private AddressRepository addressRepository;
    @Mock private UserRepository userRepository;
    @Mock private CurrentUserProvider currentUserProvider;

    private AddressService service;
    private User owner;
    private User other;

    @BeforeEach
    void setUp() {
        service = new AddressService(addressRepository, userRepository, currentUserProvider);
        owner = user(10L, "laura@example.com");
        other = user(20L, "carlos@example.com");
    }

    @Test
    void shouldListAndGetOwnedAddresses() {
        Address a1 = address(1L, owner, "Calle 10 # 3-25", "Centro", "Cúcuta", "Casa blanca");
        Address a2 = address(2L, owner, "Av. 0 # 15-40", "Caobos", "Cúcuta", null);
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(addressRepository.findByUserIdOrderByIdAsc(10L)).thenReturn(List.of(a1, a2));
        when(addressRepository.findById(1L)).thenReturn(Optional.of(a1));

        List<AddressResponseDTO> list = service.listMyAddresses();
        assertEquals(2, list.size());
        assertEquals("Cúcuta", list.get(0).city());
        assertNull(list.get(1).reference());

        AddressResponseDTO one = service.getMyAddress(1L);
        assertEquals("Calle 10 # 3-25", one.streetAddress());
        verify(currentUserProvider).assertOwner(10L);
    }

    @Test
    void shouldCreateWithTrimmedFieldsFixedCitySymbolsAndExactMaxLengths() {
        when(currentUserProvider.getCurrentUserId()).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(owner));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(inv -> {
            Address saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 15L);
            return saved;
        });

        AddressResponseDTO blankRef = service.createAddress(new AddressRequestDTO(
                "  Calle 10 # 3-25, Apto. 402-B (Torre Ñ)  ", "  Los Caobos — Sector 2  ", "   "));
        assertEquals(15L, blankRef.id());
        assertEquals("Calle 10 # 3-25, Apto. 402-B (Torre Ñ)", blankRef.streetAddress());
        assertEquals("Los Caobos — Sector 2", blankRef.neighborhood());
        assertEquals("Cúcuta", blankRef.city());
        assertNull(blankRef.reference());

        AddressResponseDTO max = service.createAddress(new AddressRequestDTO(
                "C".repeat(190) + " #1-2/3(Ñ)", "B".repeat(91) + " — Áéíóú!", "R".repeat(245) + " @&%*()+?-"));
        assertEquals(200, max.streetAddress().length());
        assertEquals(100, max.neighborhood().length());
        assertEquals(255, max.reference().length());
        assertEquals("Cúcuta", max.city());
    }

    @Test
    void shouldUpdateAndDeleteOwnedAddressKeepingOwnerAndFixedCity() {
        Address existing = address(5L, owner, "Old", "Old", "OtherCity", "Old ref");
        when(addressRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(addressRepository.saveAndFlush(any(Address.class))).thenAnswer(inv -> inv.getArgument(0));

        AddressResponseDTO updated = service.updateAddress(5L,
                new AddressRequestDTO("  Calle 15 # 8-20  ", "  La Riviera  ", "   "));
        assertSame(owner, existing.getUser());
        assertEquals("Calle 15 # 8-20", updated.streetAddress());
        assertEquals("La Riviera", updated.neighborhood());
        assertEquals("Cúcuta", updated.city());
        assertNull(updated.reference());

        service.deleteAddress(5L);
        verify(addressRepository).delete(existing);
        verify(addressRepository).flush();
    }

    @Test
    void shouldEnforceOwnershipAndNotFoundAcrossOperations() {
        Address otherAddress = address(8L, other, "Av. Libertadores 12", "Niza", "Cúcuta", null);
        when(addressRepository.findById(8L)).thenReturn(Optional.of(otherAddress));
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());
        doThrow(new AccessDeniedException("denied")).when(currentUserProvider).assertOwner(20L);
        AddressRequestDTO valid = new AddressRequestDTO("Calle 1", "Centro", null);

        assertThrows(AccessDeniedException.class, () -> service.getMyAddress(8L));
        assertThrows(AccessDeniedException.class, () -> service.updateAddress(8L, valid));
        assertThrows(AccessDeniedException.class, () -> service.deleteAddress(8L));
        verify(addressRepository, never()).saveAndFlush(any());
        verify(addressRepository, never()).delete(any());

        assertThrows(ResourceNotFoundException.class, () -> service.getMyAddress(999L));
        assertThrows(ResourceNotFoundException.class, () -> service.updateAddress(999L, valid));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteAddress(999L));

        when(currentUserProvider.getCurrentUserId()).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.createAddress(valid));
    }

    @Test
    void shouldRejectInvalidIdsNullRequestBlankFieldsAndExcessiveLengths() {
        AddressRequestDTO valid = new AddressRequestDTO("Calle 1", "Centro", null);
        assertThrows(BadRequestException.class, () -> service.getMyAddress(null));
        assertThrows(BadRequestException.class, () -> service.getMyAddress(0L));
        assertThrows(BadRequestException.class, () -> service.updateAddress(-1L, valid));
        assertThrows(BadRequestException.class, () -> service.deleteAddress(0L));
        assertThrows(BadRequestException.class, () -> service.createAddress(null));
        assertThrows(BadRequestException.class, () -> service.createAddress(new AddressRequestDTO("   ", "Centro", null)));
        assertThrows(BadRequestException.class, () -> service.createAddress(new AddressRequestDTO("Calle 1", null, null)));
        assertThrows(BadRequestException.class, () -> service.createAddress(new AddressRequestDTO("a".repeat(201), "Centro", null)));
        assertThrows(BadRequestException.class, () -> service.createAddress(new AddressRequestDTO("Calle 1", "b".repeat(101), null)));
        assertThrows(BadRequestException.class, () -> service.createAddress(new AddressRequestDTO("Calle 1", "Centro", "c".repeat(256))));
        verifyNoInteractions(addressRepository, userRepository, currentUserProvider);
    }

    private User user(Long id, String email) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setEmail(email);
        u.setRole(Role.CLIENT);
        return u;
    }

    private Address address(Long id, User user, String street, String neighborhood, String city, String ref) {
        Address a = new Address();
        ReflectionTestUtils.setField(a, "id", id);
        a.setUser(user);
        a.setStreetAddress(street);
        a.setNeighborhood(neighborhood);
        a.setCity(city);
        a.setReference(ref);
        return a;
    }
}
