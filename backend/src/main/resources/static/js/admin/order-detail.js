import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { bindOrderCancellation } from "../common/order-cancellation.js";
import { renderAdminLayout } from "../common/layout.js";
import { formatCop, formatDate, statusLabel } from "../common/utils.js";

const heading = document.getElementById("order-heading");
const feedback = document.getElementById("order-feedback");
const statusMessage = document.getElementById("order-status");
const advanceButton = document.getElementById("advance-order");
const cancelButton = document.getElementById("cancel-order");
const paymentsStatus = document.getElementById("order-payments-status");
const paymentsError = document.getElementById("order-payments-error");
const paymentsEmpty = document.getElementById("order-payments-empty");
const paymentsTable = document.getElementById("order-payments-table");
const paymentRows = document.getElementById("order-payment-rows");
const productionActions = new Map([
    ["CONFIRMED", { status: "IN_PREPARATION", label: "Iniciar preparación" }],
    ["IN_PREPARATION", { status: "READY", label: "Marcar como listo" }],
    ["READY", { status: "SHIPPED", label: "Registrar despacho" }],
    ["SHIPPED", { status: "DELIVERED", label: "Registrar entrega" }]
]);
let currentOrder;
let updating = false;
let needsReload = false;
let updateCancellation;
let paymentsRequestId = 0;
let paymentsController = null;

function resetPaymentsSection() {
    paymentsStatus.hidden = true;
    paymentsStatus.textContent = "";
    paymentsError.hidden = true;
    paymentsError.textContent = "";
    paymentsEmpty.hidden = true;
    paymentsTable.hidden = true;
    paymentRows.replaceChildren();
}

function showPaymentsError(message) {
    paymentsEmpty.hidden = true;
    paymentsTable.hidden = true;
    paymentRows.replaceChildren();
    paymentsError.textContent = message;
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
        const payments = await request(`/admin/orders/${id}/payments`, {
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
            0: "No se pudo conectar para cargar el historial de pagos. Recarga la página para reintentar.",
            400: "El número del pedido no es válido.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta consulta requiere una cuenta de administrador.",
            404: "No se encontró el pedido solicitado."
        };
        showPaymentsError((error instanceof ApiError && messages[error.status])
            || "No se pudo cargar el historial de pagos. Recarga la página para reintentar.");
    } finally {
        if (requestId === paymentsRequestId) {
            paymentsController = null;
            paymentsStatus.hidden = true;
            paymentsStatus.textContent = "";
        }
    }
}

function renderValues(id, entries) {
    const list = document.getElementById(id);
    list.replaceChildren();
    for (const [label, value] of entries) {
        const term = document.createElement("dt");
        const description = document.createElement("dd");
        term.textContent = label;
        description.textContent = value ?? "—";
        list.append(term, description);
    }
}

function renderOrder(order) {
    currentOrder = order;
    heading.textContent = `Pedido #${order.id}`;
    const state = order.status === "CONFIRMED" ? "Confirmado · Por preparar" : statusLabel(order.status);
    renderValues("order-summary-values", [
        ["Cliente", `#${order.userId}`],
        ["Estado", state],
        ["Creado", formatDate(order.createdAt)],
        ...(order.deliveredAt ? [["Entrega efectiva", formatDate(order.deliveredAt)]] : []),
        ...(order.cancelledAt ? [["Cancelado", formatDate(order.cancelledAt)]] : []),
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

    const rows = document.getElementById("order-item-rows");
    rows.replaceChildren();
    for (const item of order.items) {
        const row = rows.insertRow();
        for (const value of [item.productName, item.size, item.flavor, item.quantity, formatCop(item.unitPrice), formatCop(item.subtotal)]) {
            row.insertCell().textContent = value;
        }
    }
    document.getElementById("order-content").hidden = false;
    updateCancellation(order);
    updateProductionAction();
}

function updateProductionAction() {
    const action = productionActions.get(currentOrder?.status);
    advanceButton.hidden = !action;
    advanceButton.disabled = !action || updating || needsReload;
    advanceButton.textContent = action?.label ?? "";
}

function showError(message) {
    feedback.textContent = message;
    feedback.hidden = false;
}

async function advanceOrder(orderPath) {
    const action = productionActions.get(currentOrder?.status);
    if (!action || advanceButton.disabled || (!cancelButton.hidden && cancelButton.disabled)) return;
    if (!window.confirm(`¿${action.label} para el pedido #${currentOrder.id}?`)) return;

    updating = true;
    updateProductionAction();
    cancelButton.disabled = true;
    feedback.hidden = true;
    document.getElementById("order-cancel-status").hidden = true;
    statusMessage.textContent = "Registrando el cambio...";

    try {
        const order = await request(`${orderPath}/status`, {
            method: "PATCH",
            authenticated: true,
            body: { status: action.status }
        });
        renderOrder(order);
        statusMessage.textContent = `Estado actualizado: ${statusLabel(order.status)}.`;
    } catch (error) {
        statusMessage.textContent = "";
        if (error instanceof ApiError && [401, 403].includes(error.status)) {
            needsReload = true;
            showError("No tienes permiso para actualizar este pedido. Verifica tu sesión.");
            return;
        }
        try {
            const order = await request(orderPath, { authenticated: true });
            renderOrder(order);
            if (order.status === action.status) {
                statusMessage.textContent = `Estado actual: ${statusLabel(order.status)}.`;
            } else {
                showError("No se completó el cambio. Revisa el estado actual y los movimientos de postres del pedido.");
            }
        } catch {
            needsReload = true;
            showError("No se pudo confirmar el estado del pedido. Recarga la página antes de volver a intentar.");
        }
    } finally {
        updating = false;
        updateProductionAction();
    }
}

async function loadOrder() {
    const id = new URLSearchParams(window.location.search).get("id");
    if (!/^[1-9]\d{0,18}$/u.test(id ?? "") || BigInt(id) > 9223372036854775807n) {
        showError("El número del pedido no es válido.");
        return;
    }

    const orderPath = `/admin/orders/${id}`;
    updateCancellation = bindOrderCancellation({
        button: cancelButton,
        statusMessage: document.getElementById("order-cancel-status"),
        errorMessage: feedback,
        orderPath,
        renderOrder: (nextOrder) => {
            renderOrder(nextOrder);
            void loadPayments(nextOrder.id);
        }
    });
    advanceButton.addEventListener("click", () => void advanceOrder(orderPath));
    statusMessage.textContent = "Cargando pedido...";
    let order;
    try {
        order = await request(orderPath, { authenticated: true });
    } catch (error) {
        const messages = {
            400: "El número del pedido no es válido.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta consulta requiere una cuenta de administrador.",
            404: "No se encontró el pedido solicitado."
        };
        showError((error instanceof ApiError && messages[error.status]) || "No se pudo cargar el pedido. Recarga la página para reintentar.");
        return;
    } finally {
        statusMessage.textContent = "";
    }

    renderOrder(order);
    await loadPayments(id);
}

if (requireRole("ADMIN")) {
    renderAdminLayout(document.getElementById("admin-header"), document.getElementById("admin-sidebar"));
    document.getElementById("order-workspace").hidden = false;
    void loadOrder();
} else {
    document.getElementById("access-error").hidden = false;
}
