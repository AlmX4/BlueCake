import { ApiError, request } from "../common/api.js";
import { getSession, postLoginPath, setSession } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const MAX_EMAIL_LENGTH = 150;
const HAS_WHITESPACE_PATTERN = /\s/u;
const SUBMIT_LABEL = "Iniciar sesión";
const SUBMITTING_LABEL = "Iniciando sesión...";

const header = document.getElementById("store-header");
const footer = document.getElementById("store-footer");
const sessionBanner = document.getElementById("session-banner");
const messageElement = document.getElementById("login-message");
const form = document.getElementById("login-form");
const submitButton = document.getElementById("login-submit");
const registerLink = document.getElementById("register-link");

const fields = {
    email: document.getElementById("email"),
    password: document.getElementById("password")
};

renderStoreHeader(header);
renderStoreFooter(footer);
registerLink.href = appPath("/pages/register.html");

function clearFeedback() {
    for (const input of Object.values(fields)) {
        input.removeAttribute("aria-invalid");
    }
    messageElement.hidden = true;
    messageElement.textContent = "";
    messageElement.className = "message";
}

function showMessage(text, type) {
    messageElement.textContent = text;
    messageElement.className = `message message--${type}`;
    messageElement.hidden = false;
}

function markInvalid(input, text) {
    input.setAttribute("aria-invalid", "true");
    showMessage(text, "error");
    input.focus();
}

function renderActiveSessionBanner() {
    const session = getSession();
    if (!session) {
        return;
    }

    const fullName = [session.user.firstName, session.user.lastName]
        .filter((part) => typeof part === "string" && part.trim())
        .join(" ")
        .trim();

    const prefix = fullName
        ? `Ya tienes una sesión activa como ${fullName}. Puedes `
        : "Ya tienes una sesión activa. Puedes ";

    const destinationLink = document.createElement("a");
    destinationLink.href = postLoginPath();
    destinationLink.textContent = session.user.role === "ADMIN"
        ? "ir al panel de administración"
        : "continuar a la tienda";

    const suffix = " o usar «Cerrar sesión» en el encabezado.";

    sessionBanner.className = "message";
    sessionBanner.replaceChildren(
        document.createTextNode(prefix),
        destinationLink,
        document.createTextNode(suffix)
    );
    sessionBanner.hidden = false;
}

function showLoginNoticeIfPresent() {
    const params = new URLSearchParams(window.location.search);
    if (params.get("registered") === "1") {
        showMessage("Cuenta creada correctamente. Ahora puedes iniciar sesión.", "success");
        return;
    }
    if (params.get("emailChanged") === "1") {
        showMessage(
            "Tu correo electrónico fue actualizado. Inicia sesión nuevamente con tu nuevo correo.",
            "success"
        );
    }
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
    const email = fields.email.value.trim();
    const password = fields.password.value;

    const emailError = validateEmail(email);
    if (emailError) {
        markInvalid(fields.email, emailError);
        return null;
    }

    if (!password.trim()) {
        markInvalid(fields.password, "Ingresa tu contraseña.");
        return null;
    }

    return {
        email: email.toLowerCase(),
        password
    };
}

function handleSubmitError(error) {
    if (error instanceof ApiError) {
        if (error.status === 401) {
            fields.password.value = "";
            showMessage("Correo o contraseña incorrectos.", "error");
            fields.password.focus();
            return;
        }
        if (error.status === 400) {
            showMessage("Revisa el correo y la contraseña ingresados.", "error");
            return;
        }
        if (error.status === 0) {
            showMessage(error.message, "error");
            return;
        }
        if (error.status >= 500) {
            showMessage("No se pudo iniciar sesión. Inténtalo más tarde.", "error");
            return;
        }
    }

    showMessage("No se pudo iniciar sesión. Inténtalo más tarde.", "error");
}

renderActiveSessionBanner();
showLoginNoticeIfPresent();

form.addEventListener("input", (event) => {
    if (event.target instanceof HTMLInputElement && event.target.hasAttribute("aria-invalid")) {
        event.target.removeAttribute("aria-invalid");
    }
});

form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (submitButton.disabled) {
        return;
    }

    clearFeedback();
    const payload = validateForm();
    if (!payload) {
        return;
    }

    submitButton.disabled = true;
    submitButton.textContent = SUBMITTING_LABEL;

    try {
        const loginResponse = await request("/auth/login", {
            method: "POST",
            body: payload
        });
        setSession(loginResponse);
        fields.password.value = "";
        showMessage("Inicio de sesión exitoso. Redirigiendo...", "success");
        window.location.assign(postLoginPath());
    } catch (error) {
        submitButton.disabled = false;
        submitButton.textContent = SUBMIT_LABEL;
        handleSubmitError(error);
    }
});

submitButton.disabled = false;
