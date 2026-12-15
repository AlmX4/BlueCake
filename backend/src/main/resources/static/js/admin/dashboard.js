import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, formatCop, formatDate } from "../common/utils.js";

const REPORT_SUMMARY_PATH = "/admin/reports/summary";
const EMPTY_VALUE = "—";
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/u;
const INTEGER_FORMAT = new Intl.NumberFormat("es-CO", {
    maximumFractionDigits: 0
});

const header = document.getElementById("admin-header");
const sidebar = document.getElementById("admin-sidebar");
const accessError = document.getElementById("access-error");
const dashboardContent = document.getElementById("dashboard-content");
const filterForm = document.getElementById("report-filter-form");
const startDateInput = document.getElementById("start-date");
const endDateInput = document.getElementById("end-date");
const applyFilterButton = document.getElementById("apply-filter-button");
const clearFilterButton = document.getElementById("clear-filter-button");
const reloadReportButton = document.getElementById("reload-report-button");
const errorElement = document.getElementById("report-error");
const statusElement = document.getElementById("report-status");
const totalSalesValue = document.getElementById("total-sales-value");
const totalOrdersValue = document.getElementById("total-orders-value");

let activeFilters = { startDate: "", endDate: "" };
let activeController = null;
let latestRequestId = 0;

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
    errorElement.textContent = message;
    errorElement.hidden = false;
}

function hideError() {
    errorElement.hidden = true;
    errorElement.textContent = "";
}

function clearValidationState() {
    startDateInput.removeAttribute("aria-invalid");
    endDateInput.removeAttribute("aria-invalid");
}

function resetMetrics() {
    totalSalesValue.textContent = EMPTY_VALUE;
    totalOrdersValue.textContent = EMPTY_VALUE;
}

function setLoading(isLoading) {
    applyFilterButton.disabled = isLoading;
    clearFilterButton.disabled = isLoading;
    reloadReportButton.disabled = isLoading;
    if (isLoading) {
        dashboardContent.setAttribute("aria-busy", "true");
    } else {
        dashboardContent.removeAttribute("aria-busy");
    }
}

function parseFiniteNumber(value) {
    if (typeof value === "number") {
        return Number.isFinite(value) ? value : null;
    }
    if (typeof value === "string" && value.trim() !== "") {
        const parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : null;
    }
    return null;
}

function buildSummaryPath({ startDate, endDate }) {
    const params = new URLSearchParams();
    if (startDate) {
        params.set("startDate", startDate);
    }
    if (endDate) {
        params.set("endDate", endDate);
    }
    const query = params.toString();
    return query ? `${REPORT_SUMMARY_PATH}?${query}` : REPORT_SUMMARY_PATH;
}

function describeDateRange({ startDate, endDate }) {
    if (startDate && endDate) {
        return `del ${formatDate(startDate)} al ${formatDate(endDate)}`;
    }
    if (startDate) {
        return `desde el ${formatDate(startDate)}`;
    }
    if (endDate) {
        return `hasta el ${formatDate(endDate)}`;
    }
    return "";
}

function getLoadErrorMessage(error) {
    if (error instanceof ApiError) {
        if (error.status === 0) {
            return "No se pudo conectar con el servidor. Comprueba tu conexión e inténtalo de nuevo.";
        }
        if (error.status === 400) {
            return error.message;
        }
        if (error.status === 401) {
            return "Tu sesión expiró. Inicia sesión de nuevo.";
        }
        if (error.status === 403) {
            return "Esta consulta requiere una cuenta de administrador.";
        }
    }

    return "No se pudieron cargar los indicadores de ventas. Inténtalo de nuevo más tarde.";
}

function renderSummary(summary, filters) {
    const totalSales = parseFiniteNumber(summary?.totalSales);
    const totalOrders = parseFiniteNumber(summary?.totalOrders);
    if (totalSales === null || totalSales < 0
        || totalOrders === null || !Number.isInteger(totalOrders) || totalOrders < 0) {
        throw new ApiError(500, "La respuesta del servidor no es válida.");
    }

    totalSalesValue.textContent = formatCop(totalSales);
    totalOrdersValue.textContent = INTEGER_FORMAT.format(totalOrders);

    const rangeText = describeDateRange(filters);
    if (totalOrders === 0 && totalSales === 0) {
        statusElement.textContent = rangeText
            ? `No hay ventas efectivas ni pedidos registrados ${rangeText}.`
            : "Aún no hay ventas efectivas ni pedidos registrados en el historial.";
        return;
    }

    statusElement.textContent = rangeText
        ? `Mostrando indicadores ${rangeText}.`
        : "Mostrando indicadores de todo el historial.";
}

async function loadSummary(filters) {
    activeController?.abort();
    const controller = new AbortController();
    activeController = controller;
    const currentRequestId = ++latestRequestId;

    setLoading(true);
    hideError();
    statusElement.textContent = "Cargando indicadores de ventas...";

    try {
        const summary = await request(buildSummaryPath(filters), {
            authenticated: true,
            signal: controller.signal
        });
        if (currentRequestId !== latestRequestId) {
            return;
        }
        renderSummary(summary, filters);
    } catch (error) {
        if (controller.signal.aborted || error?.name === "AbortError" || currentRequestId !== latestRequestId) {
            return;
        }
        resetMetrics();
        statusElement.textContent = "";
        showError(getLoadErrorMessage(error));
    } finally {
        if (currentRequestId === latestRequestId) {
            activeController = null;
            setLoading(false);
        }
    }
}

function handleFilterSubmit(event) {
    event.preventDefault();
    clearValidationState();
    hideError();

    const startDate = startDateInput.value.trim();
    const endDate = endDateInput.value.trim();

    if (startDateInput.validity?.badInput || (startDate && !ISO_DATE_PATTERN.test(startDate))) {
        startDateInput.setAttribute("aria-invalid", "true");
        showError("Ingresa una fecha inicial válida.");
        return;
    }

    if (endDateInput.validity?.badInput || (endDate && !ISO_DATE_PATTERN.test(endDate))) {
        endDateInput.setAttribute("aria-invalid", "true");
        showError("Ingresa una fecha final válida.");
        return;
    }

    if (startDate && endDate && startDate > endDate) {
        startDateInput.setAttribute("aria-invalid", "true");
        endDateInput.setAttribute("aria-invalid", "true");
        showError("La fecha inicial no puede ser posterior a la fecha final.");
        return;
    }

    activeFilters = { startDate, endDate };
    void loadSummary(activeFilters);
}

function handleClearFilters() {
    filterForm.reset();
    startDateInput.value = "";
    endDateInput.value = "";
    clearValidationState();
    hideError();
    activeFilters = { startDate: "", endDate: "" };
    void loadSummary(activeFilters);
}

function handleReloadReport() {
    startDateInput.value = activeFilters.startDate;
    endDateInput.value = activeFilters.endDate;
    clearValidationState();
    void loadSummary(activeFilters);
}

function handleDateInputChange() {
    clearValidationState();
    hideError();
}

function initialize() {
    if (!requireRole("ADMIN")) {
        showAccessDenied();
        return;
    }

    renderAdminLayout(header, sidebar);
    dashboardContent.hidden = false;

    filterForm.addEventListener("submit", handleFilterSubmit);
    startDateInput.addEventListener("input", handleDateInputChange);
    endDateInput.addEventListener("input", handleDateInputChange);
    clearFilterButton.addEventListener("click", handleClearFilters);
    reloadReportButton.addEventListener("click", handleReloadReport);
    applyFilterButton.disabled = false;

    void loadSummary(activeFilters);
}

initialize();
