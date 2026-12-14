package com.bluecake.service;

import com.bluecake.dto.address.AddressRequestDTO;
import com.bluecake.dto.address.AddressResponseDTO;
import com.bluecake.entity.Address;
import com.bluecake.entity.User;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.repository.AddressRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Service handling CRUD operations for client delivery addresses (HU-029, MOD-08).
 * Enforces ownership via security context and fixes city to Cúcuta.
 */
@Service
public class AddressService {

    public static final String FIXED_CITY = "Cúcuta";

    private static final int MAX_STREET_ADDRESS_LENGTH = 200;
    private static final int MAX_NEIGHBORHOOD_LENGTH = 100;
    private static final int MAX_REFERENCE_LENGTH = 255;
    private static final String ADDRESS_NOT_FOUND_MESSAGE = "Address not found";
    private static final String USER_NOT_FOUND_MESSAGE = "User not found";

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;

    public AddressService(
            AddressRepository addressRepository,
            UserRepository userRepository,
            CurrentUserProvider currentUserProvider) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public List<AddressResponseDTO> listMyAddresses() {
        Long userId = currentUserProvider.getCurrentUserId();
        return addressRepository.findByUserIdOrderByIdAsc(userId).stream()
                .map(this::toAddressResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public AddressResponseDTO getMyAddress(Long id) {
        validatePositiveId(id);
        Address address = findAddressById(id);
        assertAddressOwner(address);
        return toAddressResponseDTO(address);
    }

    @Transactional
    public AddressResponseDTO createAddress(AddressRequestDTO request) {
        validateRequestNotNull(request);
        String streetAddress = normalizeAndValidateRequiredText(
                request.getStreetAddress(), "Street address", MAX_STREET_ADDRESS_LENGTH);
        String neighborhood = normalizeAndValidateRequiredText(
                request.getNeighborhood(), "Neighborhood", MAX_NEIGHBORHOOD_LENGTH);
        String reference = normalizeAndValidateOptionalReference(request.getReference());

        Long userId = currentUserProvider.getCurrentUserId();
        User owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MESSAGE));

        Address address = new Address();
        address.setUser(owner);
        address.setStreetAddress(streetAddress);
        address.setNeighborhood(neighborhood);
        address.setCity(FIXED_CITY);
        address.setReference(reference);

        Address savedAddress = addressRepository.saveAndFlush(address);
        return toAddressResponseDTO(savedAddress);
    }

    @Transactional
    public AddressResponseDTO updateAddress(Long id, AddressRequestDTO request) {
        validatePositiveId(id);
        validateRequestNotNull(request);
        String streetAddress = normalizeAndValidateRequiredText(
                request.getStreetAddress(), "Street address", MAX_STREET_ADDRESS_LENGTH);
        String neighborhood = normalizeAndValidateRequiredText(
                request.getNeighborhood(), "Neighborhood", MAX_NEIGHBORHOOD_LENGTH);
        String reference = normalizeAndValidateOptionalReference(request.getReference());

        Address address = findAddressById(id);
        assertAddressOwner(address);

        address.setStreetAddress(streetAddress);
        address.setNeighborhood(neighborhood);
        address.setReference(reference);
        address.setCity(FIXED_CITY);

        Address savedAddress = addressRepository.saveAndFlush(address);
        return toAddressResponseDTO(savedAddress);
    }

    @Transactional
    public void deleteAddress(Long id) {
        validatePositiveId(id);
        Address address = findAddressById(id);
        assertAddressOwner(address);
        addressRepository.delete(address);
        addressRepository.flush();
    }

    private Address findAddressById(Long id) {
        return addressRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ADDRESS_NOT_FOUND_MESSAGE));
    }

    private void assertAddressOwner(Address address) {
        Long ownerId = address.getUser() != null ? address.getUser().getId() : null;
        currentUserProvider.assertOwner(ownerId);
    }

    private void validatePositiveId(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Address id must be a positive number");
        }
    }

    private void validateRequestNotNull(AddressRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Address request is required");
        }
    }

    private String normalizeAndValidateRequiredText(String value, String fieldName, int maxLength) {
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

    private String normalizeAndValidateOptionalReference(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_REFERENCE_LENGTH) {
            throw new BadRequestException("Reference must not exceed " + MAX_REFERENCE_LENGTH + " characters");
        }
        return trimmed;
    }

    private AddressResponseDTO toAddressResponseDTO(Address address) {
        return new AddressResponseDTO(
                address.getId(),
                address.getStreetAddress(),
                address.getNeighborhood(),
                address.getCity(),
                address.getReference()
        );
    }
}
