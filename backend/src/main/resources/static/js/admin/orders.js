import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, formatCop, formatDate, statusLabel } from "../common/utils.js";

const form = document.getElementById("orders-filters");
const fields = document.getElementById("order-filter-fields");
const feedback = document.getElementById("orders-feedback");
const statusMessage = document.getElementById("orders-status");
const table = document.getElementById("orders-table");
const rows = document.getElementById("orders-rows");

function renderOrders(orders) {
    for (const order of orders) {
        const row = rows.insertRow();
        const link = document.createElement("a");
        link.href = appPath(`/admin/order-detail.html?${new URLSearchParams({ id: order.id })}`);
        link.textContent = `#${order.id}`;
        link.setAttribute("aria-label", `Ver pedido #${order.id}`);
        row.insertCell().append(link);
        row.insertCell().textContent = `#${order.userId}`;
        row.insertCell().textContent = order.status === "CONFIRMED" ? "Confirmado · Por preparar" : statusLabel(order.status);
        row.insertCell().textContent = formatDate(order.createdAt);
        row.insertCell().textContent = formatDate(order.deliveryDate);
        row.insertCell().textContent = formatCop(order.total);
    }
    table.hidden = orders.length === 0;
    statusMessage.textContent = orders.length === 0 ? "No hay pedidos para los filtros seleccionados." : `Pedidos encontrados: ${orders.length}.`;
}

function showError(message) {
    feedback.textContent = message;
    feedback.hidden = false;
    statusMessage.textContent = "";
}

async function loadOrders() {
    if (fields.disabled) return;

    const values = new FormData(form);
    const start = values.get("startDate");
    const end = values.get("endDate");
    feedback.hidden = true;
    table.hidden = true;
    rows.replaceChildren();
    if (start && end && start > end) {
        showError("La fecha inicial debe ser anterior o igual a la fecha final.");
        return;
    }

    const filters = new URLSearchParams();
    for (const [name, value] of values) {
        if (value) filters.set(name, value);
    }
    fields.disabled = true;
    statusMessage.textContent = "Cargando pedidos...";
    try {
        const query = filters.size ? `?${filters}` : "";
        renderOrders(await request(`/admin/orders${query}`, { authenticated: true }));
    } catch (error) {
        const messages = {
            400: "Revisa el estado y las fechas seleccionadas.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta consulta requiere una cuenta de administrador."
        };
        showError((error instanceof ApiError && messages[error.status]) || "No se pudieron cargar los pedidos. Vuelve a aplicar los filtros.");
    } finally {
        fields.disabled = false;
    }
}

if (requireRole("ADMIN")) {
    renderAdminLayout(document.getElementById("admin-header"), document.getElementById("admin-sidebar"));
    document.getElementById("orders-content").hidden = false;
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        void loadOrders();
    });
    document.getElementById("orders-clear-filters").addEventListener("click", () => {
        form.reset();
        void loadOrders();
    });
    fields.disabled = false;
    void loadOrders();
} else {
    document.getElementById("access-error").hidden = false;
}
