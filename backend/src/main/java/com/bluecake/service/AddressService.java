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

@Service
public class AddressService {

    public static final String FIXED_CITY = "Cúcuta";

    private static final int MAX_STREET_LENGTH = 200;
    private static final int MAX_NEIGHBORHOOD_LENGTH = 100;
    private static final int MAX_REFERENCE_LENGTH = 255;

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;

    public AddressService(AddressRepository addressRepository, UserRepository userRepository,
                          CurrentUserProvider currentUserProvider) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional(readOnly = true)
    public List<AddressResponseDTO> listMyAddresses() {
        return addressRepository.findByUserIdOrderByIdAsc(currentUserProvider.getCurrentUserId())
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AddressResponseDTO getMyAddress(Long id) {
        return toResponse(findOwnedAddress(id));
    }

    @Transactional
    public AddressResponseDTO createAddress(AddressRequestDTO request) {
        AddressRequestDTO clean = normalizeAndValidate(request);
        User owner = userRepository.findById(currentUserProvider.getCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Address address = new Address();
        address.setUser(owner);
        applyFields(address, clean);
        return toResponse(addressRepository.saveAndFlush(address));
    }

    @Transactional
    public AddressResponseDTO updateAddress(Long id, AddressRequestDTO request) {
        validatePositiveId(id);
        AddressRequestDTO clean = normalizeAndValidate(request);
        Address address = findOwnedAddress(id);
        applyFields(address, clean);
        return toResponse(addressRepository.saveAndFlush(address));
    }

    @Transactional
    public void deleteAddress(Long id) {
        Address address = findOwnedAddress(id);
        addressRepository.delete(address);
        addressRepository.flush();
    }

    private Address findOwnedAddress(Long id) {
        validatePositiveId(id);
        Address address = addressRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));
        currentUserProvider.assertOwner(address.getUser() != null ? address.getUser().getId() : null);
        return address;
    }

    private void validatePositiveId(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Address id must be a positive number");
        }
    }

    private AddressRequestDTO normalizeAndValidate(AddressRequestDTO request) {
        if (request == null) {
            throw new BadRequestException("Address request is required");
        }
        String street = requireText(request.streetAddress(), "Street address", MAX_STREET_LENGTH);
        String neighborhood = requireText(request.neighborhood(), "Neighborhood", MAX_NEIGHBORHOOD_LENGTH);
        String ref = request.reference() == null ? "" : request.reference().strip();
        if (ref.length() > MAX_REFERENCE_LENGTH) {
            throw new BadRequestException("Reference must not exceed " + MAX_REFERENCE_LENGTH + " characters");
        }
        return new AddressRequestDTO(street, neighborhood, ref.isEmpty() ? null : ref);
    }

    private String requireText(String value, String field, int max) {
        String trimmed = value == null ? "" : value.strip();
        if (trimmed.isEmpty()) {
            throw new BadRequestException(field + " is required");
        }
        if (trimmed.length() > max) {
            throw new BadRequestException(field + " must not exceed " + max + " characters");
        }
        return trimmed;
    }

    private void applyFields(Address address, AddressRequestDTO clean) {
        address.setStreetAddress(clean.streetAddress());
        address.setNeighborhood(clean.neighborhood());
        address.setReference(clean.reference());
        address.setCity(FIXED_CITY);
    }

    private AddressResponseDTO toResponse(Address a) {
        return new AddressResponseDTO(a.getId(), a.getStreetAddress(), a.getNeighborhood(), a.getCity(), a.getReference());
    }
}
