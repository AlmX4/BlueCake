import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const ADMIN_USERS_PATH = "/admin/users";
const EMPTY_VALUE = "—";

const header = document.getElementById("admin-header");
const sidebar = document.getElementById("admin-sidebar");
const accessError = document.getElementById("access-error");
const customersContent = document.getElementById("customers-content");
const feedbackElement = document.getElementById("customers-feedback");
const statusElement = document.getElementById("customers-status");
const tableContainer = document.getElementById("customers-table");
const tableBody = document.getElementById("customers-rows");
const reloadButton = document.getElementById("reload-customers");

let loading = false;

function showAccessDenied() {
    const catalogLink = document.createElement("a");
    catalogLink.href = appPath("/");
    catalogLink.textContent = "Volver al catálogo";
    accessError.replaceChildren(
        document.createTextNode("Esta página requiere una cuenta de administrador. "),
        catalogLink
    );
    accessError.hidden = false;
}

function showError(message) {
    feedbackElement.textContent = message;
    feedbackElement.hidden = false;
}

function hideError() {
    feedbackElement.hidden = true;
    feedbackElement.textContent = "";
}

function formatId(value) {
    if (typeof value === "number" && Number.isFinite(value)) {
        return String(value);
    }
    if (typeof value === "string" && value.trim()) {
        return value.trim();
    }
    return EMPTY_VALUE;
}

function formatText(value) {
    if (typeof value === "string" && value.trim()) {
        return value.trim();
    }
    return EMPTY_VALUE;
}

function getLoadErrorMessage(error) {
    if (error instanceof ApiError) {
        if (error.status === 0) {
            return "No se pudo conectar con el servidor. Comprueba tu conexión e inténtalo de nuevo.";
        }
        if (error.status === 401) {
            return "Tu sesión expiró. Inicia sesión de nuevo.";
        }
        if (error.status === 403) {
            return "Esta consulta requiere una cuenta de administrador.";
        }
    }

    return "No se pudo cargar la lista de clientes. Inténtalo de nuevo más tarde.";
}

function renderCustomers(customers) {
    tableBody.replaceChildren();

    if (customers.length === 0) {
        tableContainer.hidden = true;
        statusElement.textContent = "No hay clientes registrados.";
        return;
    }

    for (const customer of customers) {
        const row = tableBody.insertRow();
        row.insertCell().textContent = formatId(customer?.id);
        row.insertCell().textContent = formatText(customer?.firstName);
        row.insertCell().textContent = formatText(customer?.lastName);
        row.insertCell().textContent = formatText(customer?.email);
        row.insertCell().textContent = formatText(customer?.phone);
    }

    tableContainer.hidden = false;
    statusElement.textContent = customers.length === 1
        ? "1 cliente registrado."
        : `${customers.length} clientes registrados.`;
}

async function loadCustomers() {
    if (loading) {
        return;
    }

    loading = true;
    reloadButton.disabled = true;
    hideError();
    statusElement.textContent = "Cargando clientes registrados...";

    try {
        const customers = await request(ADMIN_USERS_PATH, { authenticated: true });
        if (!Array.isArray(customers)) {
            throw new ApiError(500, "La respuesta del servidor no es válida.");
        }
        renderCustomers(customers);
    } catch (error) {
        tableBody.replaceChildren();
        tableContainer.hidden = true;
        statusElement.textContent = "";
        showError(getLoadErrorMessage(error));
    } finally {
        loading = false;
        reloadButton.disabled = false;
    }
}

function initialize() {
    if (!requireRole("ADMIN")) {
        showAccessDenied();
        return;
    }

    renderAdminLayout(header, sidebar);
    customersContent.hidden = false;
    reloadButton.addEventListener("click", () => {
        void loadCustomers();
    });

    void loadCustomers();
}

initialize();
