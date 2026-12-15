import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, formatCop, formatDate } from "../common/utils.js";

const REPORT_SUMMARY_PATH = "/admin/reports/summary";
const REPORT_TOP_PRODUCTS_PATH = "/admin/reports/top-products";
const EMPTY_VALUE = "—";
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/u;
const INTEGER_FORMAT = new Intl.NumberFormat("es-CO", {
    maximumFractionDigits: 0
});
const SUMMARY_FALLBACK_ERROR = "No se pudieron cargar los indicadores de ventas. Inténtalo de nuevo más tarde.";
const TOP_PRODUCTS_FALLBACK_ERROR = "No se pudieron cargar los productos más vendidos. Inténtalo de nuevo más tarde.";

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
const filterError = document.getElementById("filter-error");
const summarySection = document.getElementById("report-summary-section");
const summaryError = document.getElementById("summary-error");
const summaryStatus = document.getElementById("summary-status");
const totalSalesValue = document.getElementById("total-sales-value");
const totalOrdersValue = document.getElementById("total-orders-value");
const topProductsSection = document.getElementById("top-products-section");
const topProductsError = document.getElementById("top-products-error");
const topProductsStatus = document.getElementById("top-products-status");
const topProductsTableWrapper = document.getElementById("top-products-table-wrapper");
const topProductsBody = document.getElementById("top-products-body");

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

function showError(element, message) {
    element.textContent = message;
    element.hidden = false;
}

function hideError(element) {
    element.hidden = true;
    element.textContent = "";
}

function clearValidationState() {
    startDateInput.removeAttribute("aria-invalid");
    endDateInput.removeAttribute("aria-invalid");
}

function resetMetrics() {
    totalSalesValue.textContent = EMPTY_VALUE;
    totalOrdersValue.textContent = EMPTY_VALUE;
}

function resetTopProducts() {
    topProductsBody.replaceChildren();
    topProductsTableWrapper.hidden = true;
}

function setSectionBusy(section, isBusy) {
    if (isBusy) {
        section.setAttribute("aria-busy", "true");
    } else {
        section.removeAttribute("aria-busy");
    }
}

function setControlsDisabled(isDisabled) {
    applyFilterButton.disabled = isDisabled;
    clearFilterButton.disabled = isDisabled;
    reloadReportButton.disabled = isDisabled;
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

function buildReportPath(basePath, { startDate, endDate }) {
    const params = new URLSearchParams();
    if (startDate) {
        params.set("startDate", startDate);
    }
    if (endDate) {
        params.set("endDate", endDate);
    }
    const query = params.toString();
    return query ? `${basePath}?${query}` : basePath;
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

function getLoadErrorMessage(error, fallbackMessage) {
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

    return fallbackMessage;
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
        summaryStatus.textContent = rangeText
            ? `No hay ventas efectivas ni pedidos registrados ${rangeText}.`
            : "Aún no hay ventas efectivas ni pedidos registrados en el historial.";
        return;
    }

    summaryStatus.textContent = rangeText
        ? `Mostrando indicadores ${rangeText}.`
        : "Mostrando indicadores de todo el historial.";
}

function normalizeTopProducts(items) {
    if (!Array.isArray(items)) {
        throw new ApiError(500, "La respuesta del servidor no es válida.");
    }

    return items.map((item) => {
        const productId = parseFiniteNumber(item?.productId);
        const productName = typeof item?.productName === "string" ? item.productName.trim() : "";
        const unitsSold = parseFiniteNumber(item?.unitsSold);

        if (productId === null || !Number.isSafeInteger(productId) || productId <= 0
            || !productName
            || unitsSold === null || !Number.isSafeInteger(unitsSold) || unitsSold < 0) {
            throw new ApiError(500, "La respuesta del servidor no es válida.");
        }

        return { productId, productName, unitsSold };
    });
}

function createTopProductRow(item, rank, maxUnits) {
    const row = document.createElement("tr");

    const rankCell = document.createElement("td");
    rankCell.className = "top-product-rank";
    rankCell.textContent = `#${rank}`;

    const nameCell = document.createElement("td");
    nameCell.textContent = item.productName;

    const unitsCell = document.createElement("td");
    unitsCell.className = "top-product-units";
    unitsCell.textContent = INTEGER_FORMAT.format(item.unitsSold);

    const percentage = Math.round((item.unitsSold / maxUnits) * 100);
    const barCell = document.createElement("td");
    barCell.className = "top-product-bar-cell";

    const barWrap = document.createElement("div");
    barWrap.className = "top-product-bar-wrap";

    const barTrack = document.createElement("div");
    barTrack.className = "top-product-bar-track";
    barTrack.setAttribute("aria-hidden", "true");

    const barFill = document.createElement("div");
    barFill.className = "top-product-bar-fill";
    barFill.style.width = `${percentage}%`;
    barTrack.append(barFill);

    const barLabel = document.createElement("span");
    barLabel.className = "top-product-bar-label";
    barLabel.textContent = `${percentage}%`;

    barWrap.append(barTrack, barLabel);
    barCell.append(barWrap);

    row.append(rankCell, nameCell, unitsCell, barCell);
    return row;
}

function renderTopProducts(items, filters) {
    const normalizedItems = normalizeTopProducts(items);
    const rangeText = describeDateRange(filters);

    if (normalizedItems.length === 0) {
        resetTopProducts();
        topProductsStatus.textContent = rangeText
            ? `No hay productos vendidos registrados ${rangeText}.`
            : "Aún no hay productos vendidos registrados en el historial.";
        return;
    }

    const maxUnits = Math.max(...normalizedItems.map((item) => item.unitsSold), 1);
    const fragment = document.createDocumentFragment();
    normalizedItems.forEach((item, index) => {
        fragment.append(createTopProductRow(item, index + 1, maxUnits));
    });

    topProductsBody.replaceChildren(fragment);
    topProductsTableWrapper.hidden = false;

    const count = normalizedItems.length;
    const countLabel = count === 1
        ? "el producto más vendido"
        : `los ${count} productos más vendidos`;
    topProductsStatus.textContent = rangeText
        ? `Mostrando ${countLabel} ${rangeText}.`
        : `Mostrando ${countLabel} de todo el historial.`;
}

async function loadSummarySection(filters, signal, requestId) {
    setSectionBusy(summarySection, true);
    hideError(summaryError);
    summaryStatus.textContent = "Cargando indicadores de ventas...";

    try {
        const summary = await request(buildReportPath(REPORT_SUMMARY_PATH, filters), {
            authenticated: true,
            signal
        });
        if (requestId !== latestRequestId) {
            return;
        }
        renderSummary(summary, filters);
    } catch (error) {
        if (signal.aborted || error?.name === "AbortError" || requestId !== latestRequestId) {
            return;
        }
        resetMetrics();
        summaryStatus.textContent = "";
        showError(summaryError, getLoadErrorMessage(error, SUMMARY_FALLBACK_ERROR));
    } finally {
        if (requestId === latestRequestId) {
            setSectionBusy(summarySection, false);
        }
    }
}

async function loadTopProductsSection(filters, signal, requestId) {
    setSectionBusy(topProductsSection, true);
    hideError(topProductsError);
    topProductsStatus.textContent = "Cargando productos más vendidos...";

    try {
        const topProducts = await request(buildReportPath(REPORT_TOP_PRODUCTS_PATH, filters), {
            authenticated: true,
            signal
        });
        if (requestId !== latestRequestId) {
            return;
        }
        renderTopProducts(topProducts, filters);
    } catch (error) {
        if (signal.aborted || error?.name === "AbortError" || requestId !== latestRequestId) {
            return;
        }
        resetTopProducts();
        topProductsStatus.textContent = "";
        showError(topProductsError, getLoadErrorMessage(error, TOP_PRODUCTS_FALLBACK_ERROR));
    } finally {
        if (requestId === latestRequestId) {
            setSectionBusy(topProductsSection, false);
        }
    }
}

async function loadReports(filters) {
    activeController?.abort();
    const controller = new AbortController();
    activeController = controller;
    const currentRequestId = ++latestRequestId;

    setControlsDisabled(true);

    try {
        await Promise.allSettled([
            loadSummarySection(filters, controller.signal, currentRequestId),
            loadTopProductsSection(filters, controller.signal, currentRequestId)
        ]);
    } finally {
        if (currentRequestId === latestRequestId) {
            activeController = null;
            setControlsDisabled(false);
        }
    }
}

function handleFilterSubmit(event) {
    event.preventDefault();
    clearValidationState();
    hideError(filterError);

    const startDate = startDateInput.value.trim();
    const endDate = endDateInput.value.trim();

    if (startDateInput.validity?.badInput || (startDate && !ISO_DATE_PATTERN.test(startDate))) {
        startDateInput.setAttribute("aria-invalid", "true");
        showError(filterError, "Ingresa una fecha inicial válida.");
        return;
    }

    if (endDateInput.validity?.badInput || (endDate && !ISO_DATE_PATTERN.test(endDate))) {
        endDateInput.setAttribute("aria-invalid", "true");
        showError(filterError, "Ingresa una fecha final válida.");
        return;
    }

    if (startDate && endDate && startDate > endDate) {
        startDateInput.setAttribute("aria-invalid", "true");
        endDateInput.setAttribute("aria-invalid", "true");
        showError(filterError, "La fecha inicial no puede ser posterior a la fecha final.");
        return;
    }

    activeFilters = { startDate, endDate };
    void loadReports(activeFilters);
}

function handleClearFilters() {
    filterForm.reset();
    startDateInput.value = "";
    endDateInput.value = "";
    clearValidationState();
    hideError(filterError);
    activeFilters = { startDate: "", endDate: "" };
    void loadReports(activeFilters);
}

function handleReloadReport() {
    startDateInput.value = activeFilters.startDate;
    endDateInput.value = activeFilters.endDate;
    clearValidationState();
    hideError(filterError);
    void loadReports(activeFilters);
}

function handleDateInputChange() {
    clearValidationState();
    hideError(filterError);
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

    void loadReports(activeFilters);
}

initialize();
