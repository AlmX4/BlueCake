import { clearSession, getSession, redirectToLogin } from "./auth.js";
import { appPath } from "./utils.js";

const ERROR_MESSAGES = new Map([
    [400, "Revisa los datos de la solicitud."],
    [401, "Debes iniciar sesión."],
    [403, "No tienes permiso para realizar esta acción."],
    [404, "No se encontró el recurso solicitado."],
    [409, "La operación entra en conflicto con el estado actual. Actualiza los datos e inténtalo de nuevo."]
]);
const SERVER_ERROR_MESSAGE = "Ocurrió un error. Inténtalo más tarde.";

export class ApiError extends Error {
    constructor(status, message) {
        super(message);
        this.name = "ApiError";
        this.status = status;
    }
}

// Paths are relative to /api, for example "/users/me".
export async function request(path, { method = "GET", body, authenticated = false, signal } = {}) {
    if (!path.startsWith("/") || path.startsWith("//") || path.includes("#")) {
        throw new TypeError("Expected an API path");
    }

    const url = appPath(`/api${path}`);
    if (!url.startsWith(appPath("/api/"))) {
        throw new TypeError("Path outside the API");
    }

    const headers = new Headers({ Accept: "application/json" });
    const token = authenticated ? getSession()?.token : undefined;
    if (token) {
        headers.set("Authorization", `Bearer ${token}`);
    }
    if (body !== undefined) {
        headers.set("Content-Type", "application/json");
    }

    const options = {
        method,
        body: body === undefined ? undefined : JSON.stringify(body),
        headers,
        mode: "same-origin",
        redirect: "error",
        signal
    };

    let response;
    try {
        response = await fetch(url, options);
    } catch (error) {
        if (signal?.aborted || error.name === "AbortError") {
            throw error;
        }
        throw new ApiError(0, "No se pudo conectar. Comprueba tu conexión e inténtalo de nuevo.");
    }

    if (response.status === 204) {
        return undefined;
    }

    if (response.status === 401 && authenticated && getSession()?.token === token) {
        clearSession();
        redirectToLogin();
    }

    let data;
    try {
        data = await response.json();
    } catch (error) {
        if (signal?.aborted || error.name === "AbortError") {
            throw error;
        }
        if (response.ok) {
            throw new ApiError(response.status, "La respuesta del servidor no es válida.");
        }
    }

    if (!response.ok) {
        const status = response.status;
        const fallback = status === 401 && path === "/auth/login"
            ? "Correo o contraseña incorrectos."
            : ERROR_MESSAGES.get(status) ?? SERVER_ERROR_MESSAGE;
        const message = status < 500 && typeof data?.message === "string" && data.message.trim()
            ? data.message
            : fallback;
        throw new ApiError(status, message);
    }

    return data;
}
