package com.bluecake.service;

import com.bluecake.dto.address.AddressRequestDTO;
import com.bluecake.dto.address.AddressResponseDTO;
import com.bluecake.dto.order.DeliveryResponseDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.Order;
import com.bluecake.entity.User;
import com.bluecake.enums.Role;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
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

    @Test
    void shouldResolveOwnedCucutaDeliveryAddressAndRejectInvalidCases() {
        Address valid = address(1L, owner, "Calle 10 # 3-25", "Centro", " Cúcuta ", "Casa blanca");
        Address foreign = address(2L, other, "Av. 0 # 15-40", "Caobos", "Cúcuta", null);
        Address otherCity = address(3L, owner, "Cra 7 # 12-30", "Chapinero", "Bogotá", null);
        Address nullCity = address(4L, owner, "Calle 5 # 1-10", "Centro", null, null);

        when(addressRepository.findById(1L)).thenReturn(Optional.of(valid));
        when(addressRepository.findById(2L)).thenReturn(Optional.of(foreign));
        when(addressRepository.findById(3L)).thenReturn(Optional.of(otherCity));
        when(addressRepository.findById(4L)).thenReturn(Optional.of(nullCity));
        when(addressRepository.findById(999L)).thenReturn(Optional.empty());
        doNothing().when(currentUserProvider).assertOwner(10L);
        doThrow(new AccessDeniedException("denied")).when(currentUserProvider).assertOwner(20L);

        assertSame(valid, service.resolveDeliveryAddress(1L));
        verify(currentUserProvider).assertOwner(10L);

        assertThrows(BadRequestException.class, () -> service.resolveDeliveryAddress(null));
        assertThrows(BadRequestException.class, () -> service.resolveDeliveryAddress(0L));
        assertThrows(BadRequestException.class, () -> service.resolveDeliveryAddress(-5L));
        assertThrows(ResourceNotFoundException.class, () -> service.resolveDeliveryAddress(999L));
        assertThrows(AccessDeniedException.class, () -> service.resolveDeliveryAddress(2L));
        assertThrows(BadRequestException.class, () -> service.resolveDeliveryAddress(3L));
        assertThrows(BadRequestException.class, () -> service.resolveDeliveryAddress(4L));
    }

    @Test
    void shouldValidateDeliveryDateForCreationAndConfirmation() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 8, 10, 0, 0);
        LocalDateTime exact48h = now.plusHours(48);
        LocalDateTime under48h = exact48h.minusSeconds(1);

        assertDoesNotThrow(() -> service.validateDeliveryDateForCreation(exact48h, now));
        assertThrows(BadRequestException.class, () -> service.validateDeliveryDateForCreation(under48h, now));
        assertThrows(BadRequestException.class, () -> service.validateDeliveryDateForCreation(null, now));

        assertDoesNotThrow(() -> service.validateDeliveryDateForConfirmation(exact48h, now));
        assertThrows(ConflictException.class, () -> service.validateDeliveryDateForConfirmation(under48h, now));
        assertThrows(BadRequestException.class, () -> service.validateDeliveryDateForConfirmation(null, now));

        LocalDateTime futureBogota = LocalDateTime.now(AddressService.BOGOTA_ZONE).plusHours(72);
        LocalDateTime pastBogota = LocalDateTime.now(AddressService.BOGOTA_ZONE).minusHours(1);
        assertDoesNotThrow(() -> service.validateDeliveryDateForCreation(futureBogota));
        assertThrows(BadRequestException.class, () -> service.validateDeliveryDateForCreation(pastBogota));
        assertDoesNotThrow(() -> service.validateDeliveryDateForConfirmation(futureBogota));
        assertThrows(ConflictException.class, () -> service.validateDeliveryDateForConfirmation(pastBogota));
    }

    @Test
    void shouldApplyImmutableDeliverySnapshotAndCapRecipientNameAt120Chars() {
        owner.setFirstName("  Laura  ");
        owner.setLastName("  Torres  ");
        owner.setPhone("3001234567");
        Address addr = address(3L, owner, "Calle 10 # 3-25", "Centro", "Cúcuta", "Casa blanca");
        LocalDateTime deliveryDate = LocalDateTime.of(2026, 12, 10, 15, 0);
        Order order = new Order();

        service.applyDeliverySnapshot(order, owner, addr, deliveryDate);

        assertEquals("Laura Torres", order.getRecipientName());
        assertEquals("3001234567", order.getRecipientPhone());
        assertEquals("Calle 10 # 3-25", order.getDeliveryAddress());
        assertEquals("Centro", order.getDeliveryNeighborhood());
        assertEquals("Cúcuta", order.getDeliveryCity());
        assertEquals("Casa blanca", order.getDeliveryReference());
        assertEquals(deliveryDate, order.getDeliveryDate());
        assertEquals(new BigDecimal("5000.00"), order.getDeliveryFee());

        owner.setFirstName("Changed");
        owner.setPhone("3999999999");
        addr.setStreetAddress("New Street 99");
        addr.setNeighborhood("New Barrio");
        addr.setReference("New Ref");

        assertEquals("Laura Torres", order.getRecipientName());
        assertEquals("3001234567", order.getRecipientPhone());
        assertEquals("Calle 10 # 3-25", order.getDeliveryAddress());
        assertEquals("Centro", order.getDeliveryNeighborhood());
        assertEquals("Casa blanca", order.getDeliveryReference());

        User longNameUser = user(30L, "long@example.com");
        longNameUser.setFirstName("A".repeat(60));
        longNameUser.setLastName("B".repeat(60));
        longNameUser.setPhone("3000000000");
        Order longOrder = new Order();
        service.applyDeliverySnapshot(longOrder, longNameUser, addr, deliveryDate);
        assertEquals(120, longOrder.getRecipientName().length());
        assertEquals("A".repeat(60) + " " + "B".repeat(59), longOrder.getRecipientName());

        assertThrows(BadRequestException.class, () -> service.applyDeliverySnapshot(null, owner, addr, deliveryDate));
        assertThrows(BadRequestException.class, () -> service.applyDeliverySnapshot(order, null, addr, deliveryDate));
        assertThrows(BadRequestException.class, () -> service.applyDeliverySnapshot(order, owner, null, deliveryDate));
        assertThrows(BadRequestException.class, () -> service.applyDeliverySnapshot(order, owner, addr, null));
    }

    @Test
    void shouldMapOrderToDeliveryResponseWithAndWithoutReference() {
        LocalDateTime deliveryDate = LocalDateTime.of(2026, 12, 10, 15, 0);
        owner.setFirstName("Laura");
        owner.setLastName("Torres");
        owner.setPhone("3001234567");

        Order withRef = new Order();
        service.applyDeliverySnapshot(withRef, owner,
                address(1L, owner, "Calle 10 # 3-25", "Centro", "Cúcuta", "Portón azul"), deliveryDate);
        DeliveryResponseDTO dtoWithRef = service.toDeliveryResponse(withRef);
        assertEquals("Laura Torres", dtoWithRef.recipientName());
        assertEquals("3001234567", dtoWithRef.recipientPhone());
        assertEquals("Calle 10 # 3-25", dtoWithRef.deliveryAddress());
        assertEquals("Centro", dtoWithRef.deliveryNeighborhood());
        assertEquals("Cúcuta", dtoWithRef.deliveryCity());
        assertEquals("Portón azul", dtoWithRef.deliveryReference());
        assertEquals(deliveryDate, dtoWithRef.deliveryDate());

        Order withoutRef = new Order();
        service.applyDeliverySnapshot(withoutRef, owner,
                address(2L, owner, "Av. 0 # 15-40", "Caobos", "Cúcuta", null), deliveryDate);
        DeliveryResponseDTO dtoWithoutRef = service.toDeliveryResponse(withoutRef);
        assertNull(dtoWithoutRef.deliveryReference());
        assertEquals("Av. 0 # 15-40", dtoWithoutRef.deliveryAddress());

        assertThrows(BadRequestException.class, () -> service.toDeliveryResponse(null));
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
