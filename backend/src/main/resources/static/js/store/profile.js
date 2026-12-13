import { ApiError, request } from "../common/api.js";
import { clearSession, requireRole, updateSessionUser } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const MAX_NAME_LENGTH = 60;
const MAX_EMAIL_LENGTH = 150;
const MAX_PHONE_LENGTH = 20;
const HAS_WHITESPACE_PATTERN = /\s/u;
const REDIRECT_DELAY_MS = 1500;
const SUBMIT_LABEL = "Guardar cambios";
const SUBMITTING_LABEL = "Guardando cambios...";
const RELOAD_LABEL = "Restaurar datos";
const RETRY_LABEL = "Reintentar carga";
const LOADING_LABEL = "Cargando...";
const ROLE_LABELS = new Map([
    ["CLIENT", "Cliente"],
    ["ADMIN", "Administrador"]
]);

const header = document.getElementById("store-header");
const footer = document.getElementById("store-footer");
const roleElement = document.getElementById("profile-role");
const statusElement = document.getElementById("profile-status");
const errorElement = document.getElementById("profile-message");
const form = document.getElementById("profile-form");
const submitButton = document.getElementById("profile-submit");
const reloadButton = document.getElementById("profile-reload");

const fields = {
    firstName: document.getElementById("firstName"),
    lastName: document.getElementById("lastName"),
    email: document.getElementById("email"),
    phone: document.getElementById("phone")
};

let loadedProfile = null;
let isBusy = false;
let isRedirecting = false;

function normalizeEmail(value) {
    return typeof value === "string" ? value.trim().toLowerCase() : "";
}

function setEditableInputsDisabled(disabled) {
    for (const input of Object.values(fields)) {
        input.disabled = disabled;
    }
}

function clearFeedback() {
    for (const input of Object.values(fields)) {
        input.removeAttribute("aria-invalid");
    }
    statusElement.hidden = true;
    statusElement.replaceChildren();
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

function showStatusNodes(nodes, type = "") {
    errorElement.hidden = true;
    errorElement.textContent = "";
    errorElement.className = "message";

    statusElement.replaceChildren(...nodes);
    statusElement.className = type ? `message message--${type}` : "message";
    statusElement.hidden = false;
}

function showError(text) {
    statusElement.hidden = true;
    statusElement.replaceChildren();
    statusElement.className = "message";

    errorElement.textContent = text;
    errorElement.className = "message message--error";
    errorElement.hidden = false;
}

function markInvalid(input, text) {
    input.setAttribute("aria-invalid", "true");
    showError(text);
    input.focus();
}

function populateForm(profile) {
    fields.firstName.value = typeof profile?.firstName === "string" ? profile.firstName : "";
    fields.lastName.value = typeof profile?.lastName === "string" ? profile.lastName : "";
    fields.email.value = typeof profile?.email === "string" ? profile.email : "";
    fields.phone.value = typeof profile?.phone === "string" ? profile.phone : "";
    roleElement.textContent = ROLE_LABELS.get(profile?.role) ?? "—";
}

function storeLoadedProfile(profile) {
    loadedProfile = {
        id: profile.id,
        firstName: typeof profile.firstName === "string" ? profile.firstName : "",
        lastName: typeof profile.lastName === "string" ? profile.lastName : "",
        email: normalizeEmail(profile.email),
        phone: typeof profile.phone === "string" ? profile.phone : "",
        role: profile.role
    };
}

function validateRequiredText(value, maxLength, emptyMessage, maxLengthMessage) {
    if (!value) {
        return emptyMessage;
    }
    if (value.length > maxLength) {
        return maxLengthMessage;
    }
    return null;
}

function validateEmail(value) {
    if (!value) {
        return "Ingresa tu correo electrónico.";
    }
    if (value.length > MAX_EMAIL_LENGTH) {
        return `El correo electrónico no debe superar los ${MAX_EMAIL_LENGTH} caracteres.`;
    }
    if (HAS_WHITESPACE_PATTERN.test(value)) {
        return "El correo electrónico no debe contener espacios.";
    }

    const atParts = value.split("@");
    if (atParts.length !== 2 || !atParts[0] || !atParts[1]) {
        return "Ingresa un correo electrónico válido.";
    }

    const domain = atParts[1];
    if (domain.startsWith(".") || domain.endsWith(".") || domain.includes("..")) {
        return "Ingresa un correo electrónico válido.";
    }

    return null;
}

function validateForm() {
    const firstName = fields.firstName.value.trim();
    const lastName = fields.lastName.value.trim();
    const email = fields.email.value.trim();
    const phone = fields.phone.value.trim();

    const firstNameError = validateRequiredText(
        firstName,
        MAX_NAME_LENGTH,
        "Ingresa tus nombres.",
        `Los nombres no deben superar los ${MAX_NAME_LENGTH} caracteres.`
    );
    if (firstNameError) {
        markInvalid(fields.firstName, firstNameError);
        return null;
    }

    const lastNameError = validateRequiredText(
        lastName,
        MAX_NAME_LENGTH,
        "Ingresa tus apellidos.",
        `Los apellidos no deben superar los ${MAX_NAME_LENGTH} caracteres.`
    );
    if (lastNameError) {
        markInvalid(fields.lastName, lastNameError);
        return null;
    }

    const emailError = validateEmail(email);
    if (emailError) {
        markInvalid(fields.email, emailError);
        return null;
    }

    const phoneError = validateRequiredText(
        phone,
        MAX_PHONE_LENGTH,
        "Ingresa tu teléfono.",
        `El teléfono no debe superar los ${MAX_PHONE_LENGTH} caracteres.`
    );
    if (phoneError) {
        markInvalid(fields.phone, phoneError);
        return null;
    }

    return {
        firstName,
        lastName,
        email: email.toLowerCase(),
        phone
    };
}

function handleLoadError(error) {
    if (error instanceof ApiError) {
        if (error.status === 0) {
            showError(error.message);
            return;
        }
        if (error.status === 404) {
            showError("No se encontró el perfil del usuario autenticado.");
            return;
        }
        if (error.status === 403) {
            showError("No tienes permiso para consultar este perfil.");
            return;
        }
        if (error.status >= 500) {
            showError("No se pudo cargar tu perfil en este momento. Inténtalo nuevamente.");
            return;
        }
    }

    showError("No se pudo cargar tu perfil. Inténtalo nuevamente.");
}

function handleSubmitError(error) {
    if (error instanceof ApiError) {
        if (error.status === 409) {
            markInvalid(
                fields.email,
                "Ese correo electrónico ya está registrado en otra cuenta."
            );
            return;
        }
        if (error.status === 400) {
            showError("Revisa los datos ingresados. Todos los campos son obligatorios y el correo electrónico debe ser válido.");
            return;
        }
        if (error.status === 404) {
            showError("No se encontró el perfil del usuario autenticado.");
            return;
        }
        if (error.status === 403) {
            showError("No tienes permiso para actualizar este perfil.");
            return;
        }
        if (error.status === 0) {
            showError(error.message);
            return;
        }
        if (error.status >= 500) {
            showError("No se pudo actualizar tu perfil. Inténtalo más tarde.");
            return;
        }
    }

    showError("No se pudo actualizar tu perfil. Inténtalo más tarde.");
}

async function loadProfile({ isReload = false } = {}) {
    if (isBusy || isRedirecting) {
        return;
    }

    isBusy = true;
    clearFeedback();
    setEditableInputsDisabled(true);
    submitButton.disabled = true;
    reloadButton.disabled = true;
    reloadButton.textContent = LOADING_LABEL;
    if (!loadedProfile) {
        roleElement.textContent = LOADING_LABEL;
    }
    showStatus(isReload ? "Recargando los datos de tu perfil..." : "Cargando tu perfil...");

    try {
        const profile = await request("/users/me", { authenticated: true });
        updateSessionUser(profile);
        storeLoadedProfile(profile);
        populateForm(profile);
        renderStoreHeader(header);

        setEditableInputsDisabled(false);
        submitButton.disabled = false;
        submitButton.textContent = SUBMIT_LABEL;
        reloadButton.disabled = false;
        reloadButton.textContent = RELOAD_LABEL;

        if (isReload) {
            showStatus("Se restauraron los datos guardados de tu perfil.");
        } else {
            clearFeedback();
        }
    } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
            showError("Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...");
            return;
        }

        if (loadedProfile) {
            setEditableInputsDisabled(false);
            submitButton.disabled = false;
            submitButton.textContent = SUBMIT_LABEL;
            reloadButton.disabled = false;
            reloadButton.textContent = RELOAD_LABEL;
        } else {
            roleElement.textContent = "—";
            setEditableInputsDisabled(true);
            submitButton.disabled = true;
            reloadButton.disabled = false;
            reloadButton.textContent = RETRY_LABEL;
        }

        handleLoadError(error);
    } finally {
        isBusy = false;
    }
}

async function handleSubmit(event) {
    event.preventDefault();
    if (isBusy || isRedirecting || submitButton.disabled || !loadedProfile) {
        return;
    }

    clearFeedback();
    const payload = validateForm();
    if (!payload) {
        return;
    }

    const previousEmail = loadedProfile.email;
    isBusy = true;
    setEditableInputsDisabled(true);
    submitButton.disabled = true;
    submitButton.textContent = SUBMITTING_LABEL;
    reloadButton.disabled = true;

    try {
        const updatedUser = await request("/users/me", {
            method: "PUT",
            body: payload,
            authenticated: true
        });
        const updatedEmail = normalizeEmail(updatedUser?.email);
        const emailChanged = updatedEmail !== previousEmail;

        if (emailChanged) {
            isRedirecting = true;
            populateForm(updatedUser);
            clearSession();
            renderStoreHeader(header);
            setEditableInputsDisabled(true);
            submitButton.disabled = true;
            submitButton.textContent = SUBMIT_LABEL;
            reloadButton.disabled = true;

            const loginUrl = appPath("/pages/login.html?emailChanged=1");
            const loginLink = document.createElement("a");
            loginLink.href = loginUrl;
            loginLink.textContent = "Iniciar sesión ahora";

            showStatusNodes(
                [
                    document.createTextNode(
                        "Perfil actualizado correctamente. Como cambiaste tu correo electrónico, debes iniciar sesión nuevamente con tu nuevo correo. "
                    ),
                    loginLink
                ],
                "success"
            );

            window.setTimeout(() => {
                window.location.assign(loginUrl);
            }, REDIRECT_DELAY_MS);
            return;
        }

        updateSessionUser(updatedUser);
        storeLoadedProfile(updatedUser);
        renderStoreHeader(header);
        populateForm(updatedUser);

        setEditableInputsDisabled(false);
        submitButton.disabled = false;
        submitButton.textContent = SUBMIT_LABEL;
        reloadButton.disabled = false;
        reloadButton.textContent = RELOAD_LABEL;
        showStatus("Perfil actualizado correctamente.", "success");
    } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
            showError("Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...");
            return;
        }

        setEditableInputsDisabled(false);
        submitButton.disabled = false;
        submitButton.textContent = SUBMIT_LABEL;
        reloadButton.disabled = false;
        reloadButton.textContent = RELOAD_LABEL;
        handleSubmitError(error);
    } finally {
        isBusy = false;
    }
}

function init() {
    renderStoreHeader(header);
    renderStoreFooter(footer);

    if (!requireRole("CLIENT", "ADMIN")) {
        return;
    }

    form.addEventListener("input", (event) => {
        if (event.target instanceof HTMLInputElement && event.target.hasAttribute("aria-invalid")) {
            event.target.removeAttribute("aria-invalid");
        }
    });

    form.addEventListener("submit", handleSubmit);

    reloadButton.addEventListener("click", () => {
        loadProfile({ isReload: Boolean(loadedProfile) });
    });

    loadProfile();
}

init();
