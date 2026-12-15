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
let updateCancellation;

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
        renderOrder
    });
    statusMessage.textContent = "Cargando pedido...";
    statusMessage.hidden = false;
    try {
        renderOrder(await request(orderPath, { authenticated: true }));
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
    } finally {
        statusMessage.hidden = true;
        statusMessage.textContent = "";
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
} else {
    workspace.hidden = false;
    void loadOrder();
}
