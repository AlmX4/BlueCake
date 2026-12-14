import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const ADDRESSES_PATH = "/addresses";
const AUTHENTICATED_REQUEST = { authenticated: true };
const MAX_STREET_LENGTH = 200;
const MAX_NEIGHBORHOOD_LENGTH = 100;
const MAX_REFERENCE_LENGTH = 255;
const FIXED_CITY = "Cúcuta";

const CREATE_HEADING = "Nueva dirección";
const EDIT_HEADING = "Editar dirección";
const CREATE_SUBMIT_LABEL = "Guardar dirección";
const EDIT_SUBMIT_LABEL = "Guardar cambios";
const SAVING_LABEL = "Guardando...";
const RELOAD_LABEL = "Recargar lista";
const RETRY_LABEL = "Reintentar carga";
const LOADING_LABEL = "Cargando...";

const header = document.getElementById("store-header");
const footer = document.getElementById("store-footer");
const accessErrorSection = document.getElementById("access-error");
const accessAdminLink = document.getElementById("access-admin-link");
const accessCatalogLink = document.getElementById("access-catalog-link");
const managementContainer = document.getElementById("addresses-management");
const statusElement = document.getElementById("addresses-status");
const errorElement = document.getElementById("addresses-error");
const formHeading = document.getElementById("address-form-heading");
const form = document.getElementById("address-form");
const submitButton = document.getElementById("address-submit");
const cancelButton = document.getElementById("address-cancel");
const reloadButton = document.getElementById("reload-addresses");
const listStatusElement = document.getElementById("addresses-list-status");
const listElement = document.getElementById("addresses-list");

const fields = {
    streetAddress: document.getElementById("streetAddress"),
    neighborhood: document.getElementById("neighborhood"),
    reference: document.getElementById("reference")
};

let addresses = [];
let editingId = null;
let isBusy = false;
let isRedirecting = false;
let hasLoadedOnce = false;

function addressPath(id) {
    return `${ADDRESSES_PATH}/${encodeURIComponent(String(id))}`;
}

function clearValidationState() {
    for (const field of Object.values(fields)) {
        field.removeAttribute("aria-invalid");
    }
}

function clearFeedback() {
    clearValidationState();
    statusElement.hidden = true;
    statusElement.textContent = "";
    statusElement.className = "message";
    errorElement.hidden = true;
    errorElement.textContent = "";
    errorElement.className = "message";
}

function showStatus(text, type = "") {
    errorElement.hidden = true;
    errorElement.textContent = "";
    errorElement.className = "message";

    statusElement.textContent = text;
    statusElement.className = type ? `message message--${type}` : "message";
    statusElement.hidden = false;
}

function showError(text) {
    statusElement.hidden = true;
    statusElement.textContent = "";
    statusElement.className = "message";

    errorElement.textContent = text;
    errorElement.className = "message message--error";
    errorElement.hidden = false;
}

function markInvalid(field, message) {
    field.setAttribute("aria-invalid", "true");
    showError(message);
    field.focus();
}

function currentSubmitLabel() {
    return editingId === null ? CREATE_SUBMIT_LABEL : EDIT_SUBMIT_LABEL;
}

function currentReloadLabel() {
    return hasLoadedOnce ? RELOAD_LABEL : RETRY_LABEL;
}

function setBusy(busy, { submitText = null, reloadText = null } = {}) {
    isBusy = busy;
    const controls = [
        fields.streetAddress,
        fields.neighborhood,
        fields.reference,
        submitButton,
        cancelButton,
        reloadButton,
        ...listElement.querySelectorAll("button")
    ];

    for (const control of controls) {
        control.disabled = busy;
    }

    submitButton.textContent = busy && submitText ? submitText : currentSubmitLabel();
    reloadButton.textContent = busy && reloadText ? reloadText : currentReloadLabel();
}

function setFormMode(address = null) {
    editingId = address?.id ?? null;
    fields.streetAddress.value = typeof address?.streetAddress === "string" ? address.streetAddress : "";
    fields.neighborhood.value = typeof address?.neighborhood === "string" ? address.neighborhood : "";
    fields.reference.value = typeof address?.reference === "string" ? address.reference : "";
    clearValidationState();

    formHeading.textContent = address ? EDIT_HEADING : CREATE_HEADING;
    submitButton.textContent = currentSubmitLabel();
    cancelButton.hidden = !address;
}

function validateForm() {
    const streetAddress = fields.streetAddress.value.trim();
    const neighborhood = fields.neighborhood.value.trim();
    const reference = fields.reference.value.trim();

    if (!streetAddress) {
        markInvalid(fields.streetAddress, "Ingresa la dirección de entrega.");
        return null;
    }
    if (streetAddress.length > MAX_STREET_LENGTH) {
        markInvalid(
            fields.streetAddress,
            `La dirección no debe superar los ${MAX_STREET_LENGTH} caracteres.`
        );
        return null;
    }

    if (!neighborhood) {
        markInvalid(fields.neighborhood, "Ingresa el barrio.");
        return null;
    }
    if (neighborhood.length > MAX_NEIGHBORHOOD_LENGTH) {
        markInvalid(
            fields.neighborhood,
            `El barrio no debe superar los ${MAX_NEIGHBORHOOD_LENGTH} caracteres.`
        );
        return null;
    }

    if (reference.length > MAX_REFERENCE_LENGTH) {
        markInvalid(
            fields.reference,
            `La referencia complementaria no debe superar los ${MAX_REFERENCE_LENGTH} caracteres.`
        );
        return null;
    }

    return {
        streetAddress,
        neighborhood,
        reference: reference || null
    };
}

function createDetailRow(label, value) {
    const row = document.createElement("div");
    row.className = "addresses-item__detail";

    const term = document.createElement("dt");
    term.textContent = label;

    const definition = document.createElement("dd");
    definition.textContent = value;

    row.append(term, definition);
    return row;
}

function createActionButton(label, streetAddress, extraClass, onClick) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = extraClass
        ? `button button--secondary ${extraClass}`
        : "button button--secondary";
    button.textContent = label;
    button.setAttribute("aria-label", `${label} dirección ${streetAddress}`);
    button.disabled = isBusy;
    button.addEventListener("click", onClick);
    return button;
}

function createAddressCard(address) {
    const item = document.createElement("li");
    item.className = address.id === editingId
        ? "addresses-item addresses-item--editing"
        : "addresses-item";

    const street = document.createElement("h3");
    street.className = "addresses-item__street";
    street.textContent = typeof address.streetAddress === "string" ? address.streetAddress : "";

    const details = document.createElement("dl");
    details.className = "addresses-item__details";

    const neighborhood = typeof address.neighborhood === "string" && address.neighborhood.trim()
        ? address.neighborhood
        : "—";
    const city = typeof address.city === "string" && address.city.trim()
        ? address.city
        : FIXED_CITY;
    const reference = typeof address.reference === "string" && address.reference.trim()
        ? address.reference
        : "Sin referencia";

    details.append(
        createDetailRow("Barrio", neighborhood),
        createDetailRow("Ciudad", city),
        createDetailRow("Referencia", reference)
    );

    const actions = document.createElement("div");
    actions.className = "addresses-item__actions";
    actions.append(
        createActionButton("Editar", street.textContent, "", () => editAddress(address.id)),
        createActionButton(
            "Eliminar",
            street.textContent,
            "addresses-delete-button",
            () => deleteAddress(address)
        )
    );

    item.append(street, details, actions);
    return item;
}

function renderAddresses() {
    listElement.replaceChildren();

    if (addresses.length === 0) {
        listElement.hidden = true;
        listStatusElement.textContent = "Aún no tienes direcciones registradas. Agrega tu primera dirección en el formulario.";
        return;
    }

    for (const address of addresses) {
        listElement.append(createAddressCard(address));
    }

    listElement.hidden = false;
    listStatusElement.textContent = addresses.length === 1
        ? "Tienes 1 dirección registrada."
        : `Tienes ${addresses.length} direcciones registradas.`;
}

function handleApiError(error, context) {
    if (error instanceof ApiError && error.status === 401) {
        isRedirecting = true;
        showError("Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...");
        return;
    }

    if (error instanceof ApiError) {
        if (error.status === 0) {
            showError(error.message);
            return;
        }
        if (error.status === 400) {
            showError("Revisa los datos de la dirección. Dirección y barrio son obligatorios y deben respetar las longitudes permitidas.");
            return;
        }
        if (error.status === 403) {
            showError("No tienes permiso para gestionar direcciones con esta cuenta.");
            return;
        }
        if (error.status === 404) {
            if (context === "edit") {
                showError("La dirección seleccionada ya no existe. Recarga la lista.");
                return;
            }
            if (context === "save") {
                showError("La dirección que intentas actualizar ya no existe. Recarga la lista.");
                return;
            }
            if (context === "delete") {
                showError("La dirección ya no existe. Recarga la lista.");
                return;
            }
            showError("No se encontró la dirección solicitada.");
            return;
        }
        if (error.status === 409) {
            showError("La operación entra en conflicto con el estado actual. Recarga la lista e inténtalo de nuevo.");
            return;
        }
        if (error.status >= 500) {
            showError("No se pudo completar la operación en este momento. Inténtalo más tarde.");
            return;
        }
    }

    showError("No se pudo completar la operación. Inténtalo nuevamente.");
}

async function loadAddresses({ isReload = false } = {}) {
    if (isBusy || isRedirecting) {
        return;
    }

    clearFeedback();
    setBusy(true, { reloadText: LOADING_LABEL });
    listStatusElement.textContent = isReload
        ? "Recargando tus direcciones..."
        : "Cargando tus direcciones...";

    try {
        const result = await request(ADDRESSES_PATH, AUTHENTICATED_REQUEST);
        addresses = Array.isArray(result) ? result : [];
        hasLoadedOnce = true;

        if (editingId !== null && !addresses.some((item) => item.id === editingId)) {
            setFormMode(null);
        }

        renderAddresses();
        if (isReload) {
            showStatus("Lista de direcciones actualizada.");
        }
    } catch (error) {
        if (!hasLoadedOnce) {
            listElement.hidden = true;
            listStatusElement.textContent = "No se pudieron cargar tus direcciones.";
        } else {
            renderAddresses();
        }
        handleApiError(error, "load");
    } finally {
        if (!isRedirecting) {
            setBusy(false);
        }
    }
}

async function editAddress(id) {
    if (isBusy || isRedirecting) {
        return;
    }

    clearFeedback();
    setBusy(true);

    let loadedForEdit = false;
    try {
        const address = await request(addressPath(id), AUTHENTICATED_REQUEST);
        const existingIndex = addresses.findIndex((item) => item.id === address.id);
        if (existingIndex >= 0) {
            addresses = addresses.map((item) => (item.id === address.id ? address : item));
        } else {
            addresses = [...addresses, address];
        }

        setFormMode(address);
        renderAddresses();
        loadedForEdit = true;
    } catch (error) {
        handleApiError(error, "edit");
    } finally {
        if (!isRedirecting) {
            setBusy(false);
        }
    }

    if (loadedForEdit && !isRedirecting) {
        fields.streetAddress.focus();
    }
}

async function handleSubmit(event) {
    event.preventDefault();
    if (isBusy || isRedirecting || submitButton.disabled) {
        return;
    }

    clearFeedback();
    const payload = validateForm();
    if (!payload) {
        return;
    }

    const currentEditingId = editingId;
    const isEditing = currentEditingId !== null;
    setBusy(true, { submitText: SAVING_LABEL });

    try {
        const savedAddress = await request(
            isEditing ? addressPath(currentEditingId) : ADDRESSES_PATH,
            {
                ...AUTHENTICATED_REQUEST,
                method: isEditing ? "PUT" : "POST",
                body: payload
            }
        );

        hasLoadedOnce = true;
        if (isEditing && addresses.some((item) => item.id === savedAddress.id)) {
            addresses = addresses.map((item) => (item.id === savedAddress.id ? savedAddress : item));
        } else {
            addresses = [...addresses.filter((item) => item.id !== savedAddress.id), savedAddress];
        }

        setFormMode(null);
        renderAddresses();
        showStatus(
            isEditing ? "Dirección actualizada correctamente." : "Dirección guardada correctamente.",
            "success"
        );
    } catch (error) {
        handleApiError(error, "save");
    } finally {
        if (!isRedirecting) {
            setBusy(false);
        }
    }
}

async function deleteAddress(address) {
    if (isBusy || isRedirecting) {
        return;
    }

    if (!window.confirm(`¿Eliminar la dirección «${address.streetAddress}»?`)) {
        return;
    }

    clearFeedback();
    setBusy(true);

    try {
        await request(addressPath(address.id), {
            ...AUTHENTICATED_REQUEST,
            method: "DELETE"
        });

        addresses = addresses.filter((item) => item.id !== address.id);
        if (editingId === address.id) {
            setFormMode(null);
        }

        renderAddresses();
        showStatus("Dirección eliminada correctamente.", "success");
    } catch (error) {
        handleApiError(error, "delete");
    } finally {
        if (!isRedirecting) {
            setBusy(false);
        }
    }
}

function handleCancelEdit() {
    if (isBusy || isRedirecting) {
        return;
    }

    setFormMode(null);
    clearFeedback();
    renderAddresses();
    fields.streetAddress.focus();
}

function showUnauthorizedRoleView() {
    accessAdminLink.href = appPath("/admin/index.html");
    accessCatalogLink.href = appPath("/");
    accessErrorSection.hidden = false;
}

function init() {
    renderStoreHeader(header);
    renderStoreFooter(footer);

    if (!requireRole("CLIENT")) {
        if (getSession()) {
            showUnauthorizedRoleView();
        }
        return;
    }

    managementContainer.hidden = false;

    form.addEventListener("input", (event) => {
        if (
            (event.target instanceof HTMLInputElement || event.target instanceof HTMLTextAreaElement)
            && event.target.hasAttribute("aria-invalid")
        ) {
            event.target.removeAttribute("aria-invalid");
        }
    });

    form.addEventListener("submit", handleSubmit);
    cancelButton.addEventListener("click", handleCancelEdit);
    reloadButton.addEventListener("click", () => {
        loadAddresses({ isReload: hasLoadedOnce });
    });

    setFormMode(null);
    setBusy(false);
    loadAddresses();
}

init();
