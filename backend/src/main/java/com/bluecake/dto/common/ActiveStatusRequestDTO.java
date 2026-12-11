package com.bluecake.dto.common;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload used to activate or deactivate a catalog or inventory resource.
 */
public class ActiveStatusRequestDTO {

    @NotNull(message = "Active status is required")
    private Boolean active;

    public ActiveStatusRequestDTO() {
    }

    public ActiveStatusRequestDTO(Boolean active) {
        this.active = active;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
