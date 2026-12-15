import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, formatDate, statusLabel } from "../common/utils.js";

const byId = (id) => document.getElementById(id);
const workspace = byId("orders-workspace");
const statusMessage = byId("orders-status");
const errorMessage = byId("orders-error");
const emptySection = byId("orders-empty");
const content = byId("orders-content");
const tableBody = byId("orders-rows");

function showError(text) {
    statusMessage.hidden = true;
    statusMessage.textContent = "";
    errorMessage.textContent = text;
    errorMessage.hidden = false;
}

function clearError() {
    errorMessage.hidden = true;
    errorMessage.textContent = "";
}

function detailLink(orderId) {
    const link = document.createElement("a");
    link.href = `${appPath("/pages/order-detail.html")}?${new URLSearchParams({ id: orderId })}`;
    link.textContent = "Ver detalle";
    link.setAttribute("aria-label", `Ver detalle del pedido #${orderId}`);
    return link;
}

function renderOrders(orders) {
    tableBody.replaceChildren();
    const isEmpty = orders.length === 0;
    emptySection.hidden = !isEmpty;
    content.hidden = isEmpty;

    for (const order of orders) {
        const row = document.createElement("tr");

        const idCell = document.createElement("td");
        idCell.textContent = `#${order.id}`;

        const dateCell = document.createElement("td");
        dateCell.textContent = formatDate(order.createdAt);

        const statusCell = document.createElement("td");
        statusCell.textContent = statusLabel(order.status);

        const totalCell = document.createElement("td");
        totalCell.textContent = formatCop(order.total);

        const deliveryCell = document.createElement("td");
        deliveryCell.textContent = formatDate(order.deliveryDate);

        const actionsCell = document.createElement("td");
        actionsCell.append(detailLink(order.id));

        row.append(idCell, dateCell, statusCell, totalCell, deliveryCell, actionsCell);
        tableBody.append(row);
    }
}

async function loadOrders() {
    clearError();
    statusMessage.textContent = "Cargando pedidos...";
    statusMessage.hidden = false;
    try {
        const orders = await request("/orders", { authenticated: true });
        renderOrders(Array.isArray(orders) ? orders : []);
        statusMessage.textContent = "";
        statusMessage.hidden = true;
    } catch (error) {
        const messages = {
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "El historial de pedidos es exclusivo para cuentas de cliente.",
            500: "No se pudieron cargar tus pedidos. Inténtalo más tarde."
        };
        const text = error instanceof ApiError
            ? (messages[error.status] ?? "No se pudieron cargar tus pedidos. Inténtalo más tarde.")
            : "No se pudieron cargar tus pedidos. Inténtalo más tarde.";
        showError(text);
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
    byId("empty-catalog-link").href = appPath("/");
    byId("orders-catalog-link").href = appPath("/");
    byId("reload-orders").addEventListener("click", () => void loadOrders());
    void loadOrders();
}
