import { ApiError, request } from "../common/api.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, isValidEmail, isValidPassword } from "../common/utils.js";

const MAX_NAME_LENGTH = 60;
const MAX_EMAIL_LENGTH = 150;
const MAX_PHONE_LENGTH = 20;
const MIN_PHONE_DIGITS = 7;
const MIN_PASSWORD_LENGTH = 8;
const NAME_ALLOWED_PATTERN = /^[\p{L}\s'-]+$/u;
const HAS_LETTER_PATTERN = /\p{L}/u;
const HAS_DIGIT_PATTERN = /\d/u;
const HAS_WHITESPACE_PATTERN = /\s/u;
const PHONE_ALLOWED_PATTERN = /^[0-9+\-\s]+$/u;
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

function validateName(value, label, emptyMessage) {
    if (!value) {
        return emptyMessage;
    }
    if (value.length > MAX_NAME_LENGTH) {
        return `Los ${label} no deben superar los ${MAX_NAME_LENGTH} caracteres.`;
    }
    if (HAS_DIGIT_PATTERN.test(value)) {
        return `Los ${label} no pueden contener números.`;
    }
    if (!NAME_ALLOWED_PATTERN.test(value) || !HAS_LETTER_PATTERN.test(value)) {
        return `Los ${label} solo pueden contener letras, espacios, guiones o apóstrofes.`;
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
    if (atParts.length === 1) {
        return "El correo electrónico debe incluir el símbolo @.";
    }
    if (atParts.length > 2) {
        return "El correo electrónico solo puede incluir un símbolo @.";
    }

    const [localPart, domain] = atParts;
    if (!localPart) {
        return "El correo electrónico debe incluir un nombre antes de @.";
    }
    if (!domain) {
        return "El correo electrónico debe incluir un dominio después de @.";
    }
    if (!domain.includes(".") || domain.startsWith(".") || domain.endsWith(".") || domain.includes("..")) {
        return "El correo electrónico debe incluir un punto (.) válido en el dominio, por ejemplo usuario@dominio.com.";
    }
    if (!isValidEmail(value)) {
        return "El formato del correo electrónico no es válido.";
    }
    return null;
}

function validatePhone(value) {
    if (!value) {
        return "Ingresa tu teléfono.";
    }
    if (value.length > MAX_PHONE_LENGTH) {
        return `El teléfono no debe superar los ${MAX_PHONE_LENGTH} caracteres.`;
    }
    if (HAS_LETTER_PATTERN.test(value)) {
        return "El teléfono no puede contener letras.";
    }
    if (!PHONE_ALLOWED_PATTERN.test(value)) {
        return "El teléfono solo puede contener números, espacios, + o -.";
    }
    if ((value.match(/\d/gu)?.length ?? 0) < MIN_PHONE_DIGITS) {
        return `El teléfono debe contener al menos ${MIN_PHONE_DIGITS} dígitos.`;
    }
    return null;
}

function validateForm() {
    const firstName = fields.firstName.value.trim();
    const lastName = fields.lastName.value.trim();
    const email = fields.email.value.trim();
    const phone = fields.phone.value.trim();
    const password = fields.password.value;
    const confirmPassword = fields.confirmPassword.value;

    const firstNameError = validateName(firstName, "nombres", "Ingresa tus nombres.");
    if (firstNameError) {
        markInvalid(fields.firstName, firstNameError);
        return null;
    }

    const lastNameError = validateName(lastName, "apellidos", "Ingresa tus apellidos.");
    if (lastNameError) {
        markInvalid(fields.lastName, lastNameError);
        return null;
    }

    const emailError = validateEmail(email);
    if (emailError) {
        markInvalid(fields.email, emailError);
        return null;
    }

    const phoneError = validatePhone(phone);
    if (phoneError) {
        markInvalid(fields.phone, phoneError);
        return null;
    }

    if (!password.trim()) {
        markInvalid(fields.password, "Ingresa una contraseña.");
        return null;
    }

    if ([...password].length < MIN_PASSWORD_LENGTH) {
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

submitButton.disabled = false;
