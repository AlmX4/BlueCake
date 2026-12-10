import { ApiError, request } from "../common/api.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, isValidEmail, isValidPassword } from "../common/utils.js";

const MAX_NAME_LENGTH = 60;
const MAX_PHONE_LENGTH = 20;
const MIN_PASSWORD_LENGTH = 8;
const REDIRECT_DELAY_MS = 1500;
const SUBMIT_LABEL = "Crear cuenta";
const SUBMITTING_LABEL = "Registrando...";

const header = document.getElementById("store-header");
const footer = document.getElementById("store-footer");
const form = document.getElementById("register-form");
const messageElement = document.getElementById("register-message");
const submitButton = document.getElementById("register-submit");
const loginLink = document.getElementById("login-link");

const fields = {
    firstName: document.getElementById("firstName"),
    lastName: document.getElementById("lastName"),
    email: document.getElementById("email"),
    phone: document.getElementById("phone"),
    password: document.getElementById("password"),
    confirmPassword: document.getElementById("confirmPassword")
};

renderStoreHeader(header);
renderStoreFooter(footer);
loginLink.href = appPath("/pages/login.html");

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

function handleSubmitError(error) {
    if (error instanceof ApiError) {
        if (error.status === 409) {
            markInvalid(
                fields.email,
                "Ya existe una cuenta registrada con ese correo electrónico. (409)"
            );
            return;
        }
        if (error.status === 400) {
            showMessage(
                "Revisa los datos ingresados. Todos los campos son obligatorios y la contraseña debe tener mínimo 8 caracteres. (400)",
                "error"
            );
            return;
        }
        if (error.status === 0) {
            showMessage(error.message, "error");
            return;
        }
        if (error.status > 0) {
            showMessage(
                `No se pudo completar el registro. Inténtalo más tarde. (${error.status})`,
                "error"
            );
            return;
        }
    }

    showMessage("No se pudo completar el registro. Inténtalo más tarde.", "error");
}

function validateForm() {
    const firstName = fields.firstName.value.trim();
    const lastName = fields.lastName.value.trim();
    const email = fields.email.value.trim();
    const phone = fields.phone.value.trim();
    const password = fields.password.value;
    const confirmPassword = fields.confirmPassword.value;

    if (!firstName || firstName.length > MAX_NAME_LENGTH) {
        markInvalid(fields.firstName, "Ingresa tus nombres (máximo 60 caracteres).");
        return null;
    }

    if (!lastName || lastName.length > MAX_NAME_LENGTH) {
        markInvalid(fields.lastName, "Ingresa tus apellidos (máximo 60 caracteres).");
        return null;
    }

    if (!isValidEmail(email)) {
        markInvalid(fields.email, "Ingresa un correo electrónico válido (máximo 150 caracteres).");
        return null;
    }

    if (!phone || phone.length > MAX_PHONE_LENGTH) {
        markInvalid(fields.phone, "Ingresa un teléfono válido (máximo 20 caracteres).");
        return null;
    }

    if (!password.trim() || [...password].length < MIN_PASSWORD_LENGTH) {
        markInvalid(fields.password, "La contraseña debe tener mínimo 8 caracteres.");
        return null;
    }

    if (!isValidPassword(password)) {
        markInvalid(fields.password, "La contraseña es demasiado larga.");
        return null;
    }

    if (confirmPassword !== password) {
        markInvalid(fields.confirmPassword, "Las contraseñas no coinciden.");
        return null;
    }

    return {
        firstName,
        lastName,
        email: email.toLowerCase(),
        phone,
        password
    };
}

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
        await request("/auth/register", {
            method: "POST",
            body: payload
        });
        form.reset();
        showMessage(
            "Cuenta registrada correctamente. Redirigiendo al inicio de sesión...",
            "success"
        );
        window.setTimeout(() => {
            window.location.assign(appPath("/pages/login.html?registered=1"));
        }, REDIRECT_DELAY_MS);
    } catch (error) {
        submitButton.disabled = false;
        submitButton.textContent = SUBMIT_LABEL;
        handleSubmitError(error);
    }
});
