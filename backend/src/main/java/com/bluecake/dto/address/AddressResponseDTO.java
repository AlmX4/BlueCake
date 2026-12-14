package com.bluecake.dto.address;

/**
 * Delivery address representation returned by address endpoints (MOD-08).
 * Excludes internal owner entity references and user credentials.
 */
public class AddressResponseDTO {

    private Long id;
    private String streetAddress;
    private String neighborhood;
    private String city;
    private String reference;

    public AddressResponseDTO() {
    }

    public AddressResponseDTO(Long id, String streetAddress, String neighborhood, String city, String reference) {
        this.id = id;
        this.streetAddress = streetAddress;
        this.neighborhood = neighborhood;
        this.city = city;
        this.reference = reference;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStreetAddress() {
        return streetAddress;
    }

    public void setStreetAddress(String streetAddress) {
        this.streetAddress = streetAddress;
    }

    public String getNeighborhood() {
        return neighborhood;
    }

    public void setNeighborhood(String neighborhood) {
        this.neighborhood = neighborhood;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }
}
