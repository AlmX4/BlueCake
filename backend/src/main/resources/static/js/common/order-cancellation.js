import { ApiError, request } from "./api.js";
import { formatCop } from "./utils.js";

export function bindOrderCancellation({ button, statusMessage, errorMessage, orderPath, renderOrder }) {
    const auth = { authenticated: true };
    let order;
    let busy = false;
    let needsReload = false;

    function updateOrder(nextOrder) {
        order = nextOrder;
        button.hidden = order?.status !== "PENDING" && order?.status !== "CONFIRMED";
        button.disabled = button.hidden || busy || needsReload;
    }

    function showError(text) {
        errorMessage.textContent = text;
        errorMessage.hidden = false;
    }

    function showCancelled(cancelledOrder) {
        statusMessage.textContent = cancelledOrder.confirmedAt
            ? `Pedido cancelado. Se reembolsó el total de ${formatCop(cancelledOrder.total)}.`
            : "Pedido cancelado. Los productos siguen en el carrito.";
        statusMessage.hidden = false;
    }

    async function cancel() {
        if (button.disabled || button.hidden) return;
        if (!window.confirm("¿Cancelar este pedido? Si tiene un pago aprobado, se reembolsará el total.")) return;

        busy = true;
        updateOrder(order);
        statusMessage.hidden = true;
        errorMessage.hidden = true;
        try {
            const cancelledOrder = await request(`${orderPath}/cancel`, { ...auth, method: "POST" });
            renderOrder(cancelledOrder);
            showCancelled(cancelledOrder);
        } catch (error) {
            const status = error instanceof ApiError ? error.status : null;
            if (status === 401 || status === 403) {
                needsReload = true;
                showError(status === 401 ? "Tu sesión expiró." : "No tienes permiso para cancelar este pedido.");
                return;
            }

            try {
                const currentOrder = await request(orderPath, auth);
                renderOrder(currentOrder);
                if (currentOrder.status === "CANCELLED") {
                    showCancelled(currentOrder);
                } else if (currentOrder.status !== "PENDING" && currentOrder.status !== "CONFIRMED") {
                    showError("El pedido cambió de estado y ya no se puede cancelar.");
                } else {
                    showError("No se completó la cancelación. El pedido sigue en el estado mostrado.");
                }
            } catch {
                needsReload = true;
                showError("No se pudo confirmar el estado del pedido. Recarga la página antes de volver a intentar.");
            }
        } finally {
            busy = false;
            updateOrder(order);
        }
    }

    button.addEventListener("click", cancel);
    return updateOrder;
}
