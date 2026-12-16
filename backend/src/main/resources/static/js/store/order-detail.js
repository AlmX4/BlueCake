import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { bindOrderCancellation } from "../common/order-cancellation.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, formatDate, statusLabel } from "../common/utils.js";

const byId = (id) => document.getElementById(id);
const workspace = byId("order-workspace");
const statusMessage = byId("order-status");
const errorMessage = byId("order-error");
const content = byId("order-content");
const orderNumber = byId("order-number");
const paymentsStatus = byId("order-payments-status");
const paymentsError = byId("order-payments-error");
const paymentsEmpty = byId("order-payments-empty");
const paymentsTable = byId("order-payments-table");
const paymentRows = byId("order-payment-rows");
let updateCancellation;
let paymentsRequestId = 0;
let paymentsController = null;

function clearError() {
    errorMessage.hidden = true;
    errorMessage.textContent = "";
    statusMessage.hidden = true;
    statusMessage.textContent = "";
}

function showError(text) {
    statusMessage.hidden = true;
    statusMessage.textContent = "";
    errorMessage.textContent = text;
    errorMessage.hidden = false;
}

function resetPaymentsSection() {
    paymentsStatus.hidden = true;
    paymentsStatus.textContent = "";
    paymentsError.hidden = true;
    paymentsError.textContent = "";
    paymentsEmpty.hidden = true;
    paymentsTable.hidden = true;
    paymentRows.replaceChildren();
}

function showPaymentsError(text) {
    paymentsEmpty.hidden = true;
    paymentsTable.hidden = true;
    paymentRows.replaceChildren();
    paymentsError.textContent = text;
    paymentsError.hidden = false;
}

function renderPayments(payments) {
    const list = Array.isArray(payments) ? payments : [];
    paymentRows.replaceChildren();
    const isEmpty = list.length === 0;
    paymentsEmpty.hidden = !isEmpty;
    paymentsTable.hidden = isEmpty;

    for (const payment of list) {
        const row = document.createElement("tr");
        for (const value of [
            formatDate(payment.createdAt),
            statusLabel(payment.status),
            formatCop(payment.amount),
            formatDate(payment.refundedAt)
        ]) {
            const cell = document.createElement("td");
            cell.textContent = value;
            row.append(cell);
        }
        paymentRows.append(row);
    }
}

async function loadPayments(id) {
    paymentsController?.abort();
    const controller = new AbortController();
    paymentsController = controller;
    const requestId = ++paymentsRequestId;

    resetPaymentsSection();
    paymentsStatus.textContent = "Cargando historial de pagos...";
    paymentsStatus.hidden = false;
    try {
        const payments = await request(`/orders/${id}/payments`, {
            authenticated: true,
            signal: controller.signal
        });
        if (requestId !== paymentsRequestId || controller.signal.aborted) {
            return;
        }
        renderPayments(payments);
    } catch (error) {
        if (requestId !== paymentsRequestId || controller.signal.aborted || error?.name === "AbortError") {
            return;
        }
        const messages = {
            0: "No se pudo conectar para cargar el historial de pagos. Inténtalo de nuevo.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "No tienes permiso para consultar el historial de pagos de este pedido.",
            404: "No se encontró el pedido solicitado.",
            500: "No se pudo cargar el historial de pagos. Inténtalo más tarde."
        };
        const text = error instanceof ApiError
            ? (messages[error.status] ?? "No se pudo cargar el historial de pagos. Inténtalo más tarde.")
            : "No se pudo cargar el historial de pagos. Inténtalo más tarde.";
        showPaymentsError(text);
    } finally {
        if (requestId === paymentsRequestId) {
            paymentsController = null;
            paymentsStatus.hidden = true;
            paymentsStatus.textContent = "";
        }
    }
}

function renderValues(containerId, entries) {
    const container = byId(containerId);
    container.replaceChildren();
    for (const [label, value] of entries) {
        const row = document.createElement("div");
        row.className = "cart-summary-row";
        const term = document.createElement("dt");
        term.textContent = label;
        const description = document.createElement("dd");
        description.textContent = value ?? "—";
        row.append(term, description);
        container.append(row);
    }
}

function renderOrder(order) {
    orderNumber.textContent = `#${order.id}`;

    renderValues("order-summary-values", [
        ["Estado", statusLabel(order.status)],
        ["Creado", formatDate(order.createdAt)],
        ["Confirmado", formatDate(order.confirmedAt)],
        ["Entregado", formatDate(order.deliveredAt)],
        ["Cancelado", formatDate(order.cancelledAt)],
        ["Subtotal", formatCop(order.subtotal)],
        ["Domicilio", formatCop(order.deliveryFee)],
        ["Total", formatCop(order.total)]
    ]);

    const { delivery } = order;
    renderValues("order-delivery-values", [
        ["Destinatario", delivery.recipientName],
        ["Teléfono", delivery.recipientPhone],
        ["Dirección", delivery.deliveryAddress],
        ["Barrio", delivery.deliveryNeighborhood],
        ["Ciudad", delivery.deliveryCity],
        ["Referencia", delivery.deliveryReference],
        ["Entrega programada", formatDate(delivery.deliveryDate)]
    ]);

    const rows = byId("order-item-rows");
    rows.replaceChildren();
    for (const item of order.items) {
        const row = document.createElement("tr");
        for (const value of [
            item.productName,
            item.size,
            item.flavor,
            String(item.quantity),
            formatCop(item.unitPrice),
            formatCop(item.subtotal)
        ]) {
            const cell = document.createElement("td");
            cell.textContent = value;
            row.append(cell);
        }
        rows.append(row);
    }

    const paymentLink = byId("order-payment-link");
    paymentLink.href = `${appPath("/pages/payment.html")}?${new URLSearchParams({ id: order.id })}`;
    const refunded = order.status === "CANCELLED" && Boolean(order.confirmedAt);
    paymentLink.textContent = refunded ? "Ver reembolso" : "Pagar pedido";
    paymentLink.hidden = order.status !== "PENDING" && !refunded;
    updateCancellation(order);

    content.hidden = false;
}

function isValidOrderId(value) {
    return /^[1-9]\d{0,18}$/u.test(value ?? "")
        && BigInt(value) <= 9223372036854775807n;
}

async function loadOrder() {
    const id = new URLSearchParams(window.location.search).get("id");
    if (!isValidOrderId(id)) {
        showError("El número del pedido no es válido.");
        return;
    }

    clearError();
    const orderPath = `/orders/${id}`;
    updateCancellation = bindOrderCancellation({
        button: byId("cancel-order"),
        statusMessage: byId("order-cancel-status"),
        errorMessage,
        orderPath,
        renderOrder: (nextOrder) => {
            renderOrder(nextOrder);
            void loadPayments(nextOrder.id);
        }
    });
    statusMessage.textContent = "Cargando pedido...";
    statusMessage.hidden = false;
    let order;
    try {
        order = await request(orderPath, { authenticated: true });
    } catch (error) {
        const messages = {
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "No tienes permiso para consultar este pedido.",
            404: "No se encontró el pedido solicitado.",
            500: "No se pudo cargar el pedido. Inténtalo más tarde."
        };
        const text = error instanceof ApiError
            ? (messages[error.status] ?? "No se pudo cargar el pedido. Inténtalo más tarde.")
            : "No se pudo cargar el pedido. Inténtalo más tarde.";
        showError(text);
        return;
    } finally {
        statusMessage.hidden = true;
        statusMessage.textContent = "";
    }

    renderOrder(order);
    await loadPayments(id);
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
    workspace.hidden = false;
    void loadOrder();
}
