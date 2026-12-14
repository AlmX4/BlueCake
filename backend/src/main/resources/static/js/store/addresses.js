import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const ADDRESSES_PATH = "/addresses";
const AUTH_OPTIONS = { authenticated: true };
const FIXED_CITY = "Cúcuta";
const byId = (id) => document.getElementById(id);
const addressPath = (id) => `${ADDRESSES_PATH}/${encodeURIComponent(String(id))}`;

const statusBanner = byId("addresses-status");
const errorBanner = byId("addresses-error");
const form = byId("address-form");
const { streetAddress: streetInput, neighborhood: neighborhoodInput, reference: referenceInput } = form.elements;
const inputs = [streetInput, neighborhoodInput, referenceInput];
const submitButton = byId("address-submit");
const cancelButton = byId("address-cancel");
const reloadButton = byId("reload-addresses");
const listStatus = byId("addresses-list-status");
const tableWrap = byId("addresses-table");
const rows = byId("addresses-rows");

let addresses = [];
let editingId = null;
let busy = false;
let redirecting = false;
let loadedOnce = false;

function clearFeedback() {
    inputs.forEach((input) => input.removeAttribute("aria-invalid"));
    [statusBanner, errorBanner].forEach((banner) => {
        banner.hidden = true;
        banner.textContent = "";
        banner.className = "message";
    });
}

function showBanner(banner, text, type = "") {
    clearFeedback();
    banner.textContent = text;
    banner.className = type ? `message message--${type}` : "message";
    banner.hidden = false;
}

function setBusy(value, submitText = null) {
    busy = value;
    for (const control of [...inputs, submitButton, cancelButton, reloadButton, ...rows.querySelectorAll("button")]) {
        control.disabled = value;
    }
    submitButton.textContent = value && submitText ? submitText : (editingId === null ? "Guardar dirección" : "Guardar cambios");
    reloadButton.textContent = loadedOnce ? "Recargar lista" : "Reintentar carga";
}

function setFormMode(address = null) {
    editingId = address?.id ?? null;
    streetInput.value = address?.streetAddress ?? "";
    neighborhoodInput.value = address?.neighborhood ?? "";
    referenceInput.value = address?.reference ?? "";
    inputs.forEach((input) => input.removeAttribute("aria-invalid"));
    byId("address-form-heading").textContent = address ? "Editar dirección" : "Nueva dirección";
    submitButton.textContent = address ? "Guardar cambios" : "Guardar dirección";
    cancelButton.hidden = !address;
}

function upsertAddress(address) {
    addresses = addresses.some((item) => item.id === address.id)
        ? addresses.map((item) => (item.id === address.id ? address : item))
        : [...addresses, address];
}

function validateForm() {
    const streetAddress = streetInput.value.trim();
    const neighborhood = neighborhoodInput.value.trim();
    const reference = referenceInput.value.trim();
    const rules = [
        [streetInput, !streetAddress, "Ingresa la dirección de entrega."],
        [streetInput, streetAddress.length > 200, "La dirección no debe superar los 200 caracteres."],
        [neighborhoodInput, !neighborhood, "Ingresa el barrio."],
        [neighborhoodInput, neighborhood.length > 100, "El barrio no debe superar los 100 caracteres."],
        [referenceInput, reference.length > 255, "La referencia no debe superar los 255 caracteres."]
    ];
    for (const [field, invalid, message] of rules) {
        if (!invalid) continue;
        showBanner(errorBanner, message, "error");
        field.setAttribute("aria-invalid", "true");
        field.focus();
        return null;
    }
    return { streetAddress, neighborhood, reference: reference || null };
}

async function runAction(action, context, submitText = null) {
    if (busy || redirecting) return false;
    clearFeedback();
    setBusy(true, submitText);
    try {
        await action();
        return true;
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) redirecting = true;
        const messages = {
            0: error.message,
            400: "Revisa los datos de la dirección. Dirección y barrio son obligatorios y deben respetar las longitudes permitidas.",
            401: "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...",
            403: "No tienes permiso para gestionar direcciones con esta cuenta.",
            404: context === "load" ? "No se encontró la dirección solicitada." : "La dirección ya no existe. Recarga la lista.",
            409: "La operación entra en conflicto con el estado actual. Recarga la lista e inténtalo de nuevo."
        };
        showBanner(errorBanner, messages[status] ?? "No se pudo completar la operación. Inténtalo más tarde.", "error");
        return false;
    } finally {
        if (!redirecting) setBusy(false);
    }
}

function actionButton(label, street, onClick) {
    const button = document.createElement("button");
    button.className = "button button--secondary";
    button.type = "button";
    button.textContent = label;
    button.setAttribute("aria-label", `${label} dirección ${street}`);
    button.addEventListener("click", onClick);
    return button;
}

function renderAddresses() {
    rows.replaceChildren();
    for (const address of addresses) {
        const street = address.streetAddress ?? "";
        const row = rows.insertRow();
        row.insertCell().textContent = street;
        row.insertCell().textContent = address.neighborhood || "—";
        row.insertCell().textContent = address.city || FIXED_CITY;
        row.insertCell().textContent = address.reference?.trim() || "Sin referencia";
        const actions = document.createElement("div");
        actions.className = "addresses-actions";
        actions.append(
            actionButton("Editar", street, () => void editAddress(address.id)),
            actionButton("Eliminar", street, () => deleteAddress(address))
        );
        row.insertCell().append(actions);
    }
    tableWrap.hidden = addresses.length === 0;
    listStatus.textContent = tableWrap.hidden ? "Aún no tienes direcciones registradas." : "";
}

async function loadAddresses(isReload = false) {
    listStatus.textContent = isReload ? "Recargando tus direcciones..." : "Cargando tus direcciones...";
    const ok = await runAction(async () => {
        const result = await request(ADDRESSES_PATH, AUTH_OPTIONS);
        addresses = Array.isArray(result) ? result : [];
        loadedOnce = true;
        if (editingId !== null && !addresses.some((item) => item.id === editingId)) setFormMode();
        renderAddresses();
        if (isReload) showBanner(statusBanner, "Lista de direcciones actualizada.");
    }, "load");
    if (!ok && !redirecting) {
        if (loadedOnce) renderAddresses();
        else listStatus.textContent = "No se pudieron cargar tus direcciones.";
    }
}

async function editAddress(id) {
    const ok = await runAction(async () => {
        const address = await request(addressPath(id), AUTH_OPTIONS);
        upsertAddress(address);
        setFormMode(address);
        renderAddresses();
    }, "edit");
    if (ok && editingId === id && !redirecting) streetInput.focus();
}

function deleteAddress(address) {
    if (busy || redirecting || !window.confirm(`¿Eliminar la dirección «${address.streetAddress}»?`)) return;
    void runAction(async () => {
        await request(addressPath(address.id), { ...AUTH_OPTIONS, method: "DELETE" });
        addresses = addresses.filter((item) => item.id !== address.id);
        if (editingId === address.id) setFormMode();
        renderAddresses();
        showBanner(statusBanner, "Dirección eliminada correctamente.", "success");
    }, "delete");
}

function handleSubmit(event) {
    event.preventDefault();
    if (busy || redirecting || submitButton.disabled) return;
    const payload = validateForm();
    if (!payload) return;
    const isEdit = editingId !== null;
    const target = isEdit ? addressPath(editingId) : ADDRESSES_PATH;
    void runAction(async () => {
        const saved = await request(target, { ...AUTH_OPTIONS, method: isEdit ? "PUT" : "POST", body: payload });
        const savedLabel = isEdit ? "Dirección actualizada correctamente." : "Dirección guardada correctamente.";
        try {
            const list = await request(ADDRESSES_PATH, AUTH_OPTIONS);
            if (!Array.isArray(list)) throw new Error("Invalid address list");
            addresses = list;
            loadedOnce = true;
            setFormMode();
            renderAddresses();
            showBanner(statusBanner, savedLabel, "success");
        } catch (refreshError) {
            if (refreshError instanceof ApiError && refreshError.status === 401) throw refreshError;
            setFormMode();
            if (!loadedOnce) {
                addresses = [];
                rows.replaceChildren();
                tableWrap.hidden = true;
                listStatus.textContent = "No se pudieron cargar tus direcciones. Usa «Reintentar carga» para ver la lista completa.";
                showBanner(
                    statusBanner,
                    `${savedLabel.slice(0, -1)}, pero no se pudo cargar la lista de direcciones. Usa «Reintentar carga» para ver todas tus direcciones.`,
                    "warning"
                );
            } else {
                upsertAddress(saved);
                renderAddresses();
                showBanner(
                    statusBanner,
                    `${savedLabel.slice(0, -1)}, pero no se pudo recargar la lista completa. Intenta recargar la lista.`,
                    "warning"
                );
            }
        }
    }, "save", "Guardando...");
}

renderStoreHeader(byId("store-header"));
renderStoreFooter(byId("store-footer"));

if (!requireRole("CLIENT")) {
    if (getSession()) {
        byId("access-admin-link").href = appPath("/admin/index.html");
        byId("access-catalog-link").href = appPath("/");
        byId("access-error").hidden = false;
    }
} else {
    byId("addresses-management").hidden = false;
    form.addEventListener("input", (e) => { if (e.target instanceof HTMLElement) e.target.removeAttribute("aria-invalid"); });
    form.addEventListener("submit", handleSubmit);
    cancelButton.addEventListener("click", () => { if (!busy && !redirecting) { setFormMode(); clearFeedback(); streetInput.focus(); } });
    reloadButton.addEventListener("click", () => void loadAddresses(loadedOnce));
    setFormMode();
    setBusy(false);
    void loadAddresses();
}
