import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, formatDate, statusLabel } from "../common/utils.js";

const byId = (id) => document.getElementById(id);
const orderIdParam = new URLSearchParams(window.location.search).get("id");
const workspace = byId("payment-workspace");
const statusMessage = byId("payment-status");
const errorMessage = byId("payment-error");
const historyErrorMessage = byId("payment-history-error");
const content = byId("payment-content");
const orderNumber = byId("payment-order-number");
const summaryValues = byId("payment-summary-values");
const notPendingMessage = byId("payment-not-pending");
const actions = byId("payment-actions");
const approveButton = byId("approve-payment");
const rejectButton = byId("reject-payment");
const paymentsEmpty = byId("payments-empty");
const paymentTable = byId("payment-table");
const paymentRows = byId("payment-rows");

let orderId = null;
let order = null;
let payments = [];
let busy = false;
let requiresNewOrder = false;

function isValidOrderId(value) {
    return /^[1-9]\d{0,18}$/u.test(value ?? "")
        && BigInt(value) <= 9223372036854775807n;
}

function clearStatus() {
    statusMessage.hidden = true;
    statusMessage.textContent = "";
    statusMessage.className = "message";
}

function showStatus(text, type = "") {
    statusMessage.textContent = text;
    statusMessage.className = type ? `message message--${type}` : "message";
    statusMessage.hidden = false;
}

function clearError() {
    errorMessage.hidden = true;
    errorMessage.textContent = "";
}

function showError(text) {
    errorMessage.textContent = text;
    errorMessage.hidden = false;
}

function clearHistoryError() {
    historyErrorMessage.hidden = true;
    historyErrorMessage.textContent = "";
}

function showHistoryError(text) {
    historyErrorMessage.textContent = text;
    historyErrorMessage.hidden = false;
}

function errorMessageText(error) {
    if (!(error instanceof ApiError)) {
        return "No se pudo completar la operación. Inténtalo más tarde.";
    }
    const messages = {
        0: "No se pudo conectar. Comprueba tu conexión e inténtalo de nuevo.",
        400: "Revisa el pedido e inténtalo de nuevo.",
        401: "Tu sesión expiró. Inicia sesión de nuevo.",
        403: "No tienes permiso para pagar este pedido.",
        404: "No se encontró el pedido solicitado.",
        409: "No se pudo procesar el pago: el pedido ya no está pendiente, venció el plazo de entrega o no hay stock suficiente.",
        500: "No se pudo procesar el pago. Inténtalo más tarde."
    };
    return messages[error.status] ?? "No se pudo procesar el pago. Inténtalo más tarde.";
}

function renderValues(entries) {
    summaryValues.replaceChildren();
    for (const [label, value] of entries) {
        const row = document.createElement("div");
        row.className = "cart-summary-row";
        const term = document.createElement("dt");
        term.textContent = label;
        const description = document.createElement("dd");
        description.textContent = value ?? "—";
        row.append(term, description);
        summaryValues.append(row);
    }
}

function updateActions() {
    const pending = order?.status === "PENDING";
    notPendingMessage.hidden = pending;
    actions.hidden = !pending;
    approveButton.disabled = busy || !pending || requiresNewOrder;
    rejectButton.disabled = busy || !pending || requiresNewOrder;
}

function renderOrder() {
    orderNumber.textContent = `#${order.id}`;
    byId("payment-order-detail-link").href =
        `${appPath("/pages/order-detail.html")}?${new URLSearchParams({ id: order.id })}`;
    renderValues([
        ["Estado", statusLabel(order.status)],
        ["Total", formatCop(order.total)],
        ["Creado", formatDate(order.createdAt)],
        ["Entrega programada", formatDate(order.delivery?.deliveryDate)]
    ]);
    updateActions();
}

function renderPayments() {
    paymentRows.replaceChildren();
    const isEmpty = payments.length === 0;
    paymentsEmpty.hidden = !isEmpty;
    paymentTable.hidden = isEmpty;

    for (const payment of payments) {
        const row = document.createElement("tr");
        const values = [
            formatDate(payment.createdAt),
            statusLabel(payment.status),
            formatCop(payment.amount),
            formatDate(payment.refundedAt)
        ];
        for (const value of values) {
            const cell = document.createElement("td");
            cell.textContent = value;
            row.append(cell);
        }
        paymentRows.append(row);
    }
}

async function fetchAndRender() {
    const [orderData, paymentsData] = await Promise.all([
        request(`/orders/${orderId}`, { authenticated: true }),
        request(`/orders/${orderId}/payments`, { authenticated: true })
    ]);
    order = orderData;
    payments = Array.isArray(paymentsData) ? paymentsData : [];
    renderOrder();
    renderPayments();
    content.hidden = false;
    clearHistoryError();
}

function applyRejectedResult(result) {
    const rejected = result?.payment;
    if (!rejected || rejected.status !== "REJECTED") {
        return;
    }

    if (result.orderStatus) {
        order = { ...order, status: result.orderStatus };
    }
    payments = [rejected, ...payments.filter((payment) => String(payment.id) !== String(rejected.id))];
    renderOrder();
    renderPayments();
}

function rejectionMessage(result) {
    const reference = result?.payment?.id ? ` (intento #${result.payment.id})` : "";
    if (order?.status === "PENDING") {
        return `Pago rechazado${reference}. El pedido sigue pendiente; puedes intentarlo nuevamente.`;
    }
    return `Pago rechazado${reference}. El estado actual del pedido es ${statusLabel(order?.status)}.`;
}

async function simulate(approved) {
    if (busy || requiresNewOrder || order?.status !== "PENDING") {
        return;
    }

    busy = true;
    clearError();
    clearHistoryError();
    clearStatus();
    updateActions();
    try {
        const result = await request(`/orders/${orderId}/payments`, {
            method: "POST",
            body: { approved },
            authenticated: true
        });
        if (result?.payment?.status === "APPROVED" || result?.orderStatus === "CONFIRMED") {
            showStatus("Pago aprobado. Redirigiendo al detalle del pedido...", "success");
            window.location.assign(
                `${appPath("/pages/order-detail.html")}?${new URLSearchParams({ id: orderId })}`);
            return;
        }
        if (result?.payment?.status !== "REJECTED") {
            showError("La respuesta del pago no es válida. Recarga la página para ver el estado actual.");
            return;
        }

        // Keep the 201 REJECTED attempt visible even if the later history refresh fails.
        applyRejectedResult(result);
        showStatus(rejectionMessage(result), "warning");
        try {
            await fetchAndRender();
            showStatus(rejectionMessage(result), "warning");
        } catch {
            showHistoryError("El intento de pago quedó registrado como rechazado, pero no se pudo actualizar el historial. Recarga la página para ver los datos actualizados.");
        }
    } catch (error) {
        if (error instanceof ApiError && error.status === 409
                && error.message === "Delivery date must be at least 48 hours before confirmation") {
            requiresNewOrder = true;
            showError("La entrega ya no cumple el mínimo de 48 horas. Abre el detalle, cancela el pedido y crea uno nuevo con otra fecha.");
            return;
        }
        const text = errorMessageText(error);
        try {
            await fetchAndRender();
        } catch {
            // Keep the original payment error visible.
        }
        showError(text);
    } finally {
        busy = false;
        updateActions();
    }
}

async function initializeData() {
    clearError();
    showStatus("Cargando pago...");
    try {
        await fetchAndRender();
        clearStatus();
    } catch (error) {
        clearStatus();
        showError(errorMessageText(error));
    }
}

renderStoreHeader(byId("store-header"));
renderStoreFooter(byId("store-footer"));

if (!requireRole("CLIENT")) {
    if (getSession()) {
        byId("access-admin-link").href = appPath("/admin/index.html");
        byId("access-catalog-link").href = appPath("/");
        byId("access-error").hidden = false;
    }
} else if (!isValidOrderId(orderIdParam)) {
    workspace.hidden = false;
    showError("El número del pedido no es válido.");
} else {
    orderId = orderIdParam;
    workspace.hidden = false;
    approveButton.addEventListener("click", () => void simulate(true));
    rejectButton.addEventListener("click", () => void simulate(false));
    void initializeData();
}
