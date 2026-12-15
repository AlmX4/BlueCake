import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { bindOrderCancellation } from "../common/order-cancellation.js";
import { renderAdminLayout } from "../common/layout.js";
import { formatCop, formatDate, statusLabel } from "../common/utils.js";

const heading = document.getElementById("order-heading");
const feedback = document.getElementById("order-feedback");
const statusMessage = document.getElementById("order-status");
let updateCancellation;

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
    heading.textContent = `Pedido #${order.id}`;
    const state = order.status === "CONFIRMED" ? "Confirmado · Por preparar" : statusLabel(order.status);
    renderValues("order-summary-values", [
        ["Cliente", `#${order.userId}`],
        ["Estado", state],
        ["Creado", formatDate(order.createdAt)],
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
}

function showError(message) {
    feedback.textContent = message;
    feedback.hidden = false;
}

async function loadOrder() {
    const id = new URLSearchParams(window.location.search).get("id");
    if (!/^[1-9]\d{0,18}$/u.test(id ?? "") || BigInt(id) > 9223372036854775807n) {
        showError("El número del pedido no es válido.");
        return;
    }

    const orderPath = `/admin/orders/${id}`;
    updateCancellation = bindOrderCancellation({
        button: document.getElementById("cancel-order"),
        statusMessage: document.getElementById("order-cancel-status"),
        errorMessage: feedback,
        orderPath,
        renderOrder
    });
    statusMessage.textContent = "Cargando pedido...";
    try {
        renderOrder(await request(orderPath, { authenticated: true }));
    } catch (error) {
        const messages = {
            400: "El número del pedido no es válido.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta consulta requiere una cuenta de administrador.",
            404: "No se encontró el pedido solicitado."
        };
        showError((error instanceof ApiError && messages[error.status]) || "No se pudo cargar el pedido. Recarga la página para reintentar.");
    } finally {
        statusMessage.textContent = "";
    }
}

if (requireRole("ADMIN")) {
    renderAdminLayout(document.getElementById("admin-header"), document.getElementById("admin-sidebar"));
    document.getElementById("order-workspace").hidden = false;
    void loadOrder();
} else {
    document.getElementById("access-error").hidden = false;
}
