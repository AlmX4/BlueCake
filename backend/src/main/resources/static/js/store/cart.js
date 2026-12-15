import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, isPositiveInteger } from "../common/utils.js";
import { createProductImage } from "./product-image.js";

const CART_PATH = "/cart";
const CART_ITEMS_PATH = "/cart/items";
const AUTH_OPTIONS = { authenticated: true };
const ESTIMATED_DELIVERY_FEE = 5000;
const SESSION_EXPIRED = "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...";
const byId = (id) => document.getElementById(id);
const itemPath = (id) => `${CART_ITEMS_PATH}/${encodeURIComponent(String(id))}`;
const parseMoney = (v) => (v === null || v === undefined || v === "" ? Number.NaN : Number(v));
const formatPresentation = (item) => [item?.size, item?.flavor].filter(Boolean).join(" · ") || "Presentación estándar";
const isPositiveLongId = (v) => /^[1-9]\d{0,18}$/u.test(String(v ?? "").trim()) && BigInt(String(v).trim()) <= 9223372036854775807n;

const workspace = byId("cart-workspace");
const statusBanner = byId("cart-status");
const errorBanner = byId("cart-error");
const itemsList = byId("cart-items-list");
const clearCartButton = byId("clear-cart");
let busy = false;
let redirecting = false;
let loadedOnce = false;

function el(tag, props = {}, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(props)) {
        if (value === undefined || value === null) continue;
        if (key.startsWith("aria-") || key === "inputmode") node.setAttribute(key, String(value));
        else if (key === "dataset") Object.assign(node.dataset, value);
        else node[key] = value;
    }
    node.append(...children);
    return node;
}

const secBtn = (cls, text, ariaLabel, props = {}) => el("button", {
    className: `button button--secondary ${cls}`, type: "button", textContent: text, "aria-label": ariaLabel, ...props
});

function clearFeedback() {
    itemsList.querySelectorAll("input[aria-invalid='true']").forEach((input) => input.removeAttribute("aria-invalid"));
    [statusBanner, errorBanner].forEach((b) => { b.hidden = true; b.textContent = ""; b.className = "message"; });
}

function showBanner(banner, text, type = "") {
    clearFeedback();
    banner.textContent = text;
    banner.className = type ? `message message--${type}` : "message";
    banner.hidden = false;
}

function setBusy(value) {
    busy = value;
    workspace.setAttribute("aria-busy", String(value));
    workspace.querySelectorAll("button, input").forEach((c) => { c.disabled = value || c.dataset.keepDisabled === "true"; });
}

function createQuantityControls(item, itemLabel) {
    const inputId = `cart-item-quantity-${item.id}`;
    const minReached = Number(item.quantity) <= 1;
    const input = el("input", {
        id: inputId, className: "cart-stepper__input", name: "quantity", type: "number",
        min: "1", step: "1", inputmode: "numeric", required: true, value: String(item.quantity), disabled: busy
    });
    input.addEventListener("input", () => input.removeAttribute("aria-invalid"));

    const stepButton = (text, action, delta, disabled) => {
        const btn = secBtn("cart-stepper__button", text, `${action} cantidad de ${itemLabel}`, {
            dataset: delta < 0 && minReached ? { keepDisabled: "true" } : undefined, disabled
        });
        btn.addEventListener("click", () => {
            if (busy || redirecting) return;
            const next = Number(item.quantity) + delta;
            if (isPositiveInteger(String(next))) void mutateCartItem(item, "PUT", { quantity: next, inputElement: input });
            else if (delta > 0) showBanner(errorBanner, "La cantidad supera el límite permitido.", "error");
        });
        return btn;
    };

    const updateButton = secBtn("cart-item__update", "Actualizar", `Actualizar cantidad de ${itemLabel}`, { type: "submit", disabled: true });
    const form = el("form", { className: "cart-item__quantity-form", method: "post", noValidate: true },
        el("label", { className: "cart-item__quantity-label", htmlFor: inputId, textContent: "Cantidad" }),
        el("div", { className: "cart-stepper" }, stepButton("−", "Disminuir", -1, busy || minReached), input, stepButton("+", "Aumentar", 1, busy)),
        updateButton);
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        if (busy || redirecting || updateButton.disabled) return;
        const raw = input.value.trim();
        if (!isPositiveInteger(raw)) {
            showBanner(errorBanner, "Ingresa una cantidad entera positiva válida.", "error");
            input.setAttribute("aria-invalid", "true");
            input.focus();
            return;
        }
        input.removeAttribute("aria-invalid");
        void mutateCartItem(item, "PUT", { quantity: Number(raw), inputElement: input });
    });
    updateButton.disabled = busy;

    const deleteButton = secBtn("cart-item__delete", "Eliminar", `Eliminar ${itemLabel} del carrito`, { disabled: busy });
    deleteButton.addEventListener("click", () => { if (!busy && !redirecting) void mutateCartItem(item, "DELETE"); });
    return el("div", { className: "cart-item__controls" }, form, deleteButton);
}

function createCartItemElement(item, locked) {
    const productName = item.productName || "Postre";
    const presentation = formatPresentation(item);
    const price = (label, amount, highlight = false) => el("div",
        { className: highlight ? "cart-item__price cart-item__price--subtotal" : "cart-item__price" },
        el("dt", { textContent: label }), el("dd", { textContent: formatCop(parseMoney(amount)) }));
    const qtySection = locked
        ? el("p", { className: "cart-item__readonly-qty", textContent: `Cantidad (solo lectura): ${item.quantity} ${Number(item.quantity) === 1 ? "unidad" : "unidades"}` })
        : createQuantityControls(item, `${productName} (${presentation})`);

    return el("li", { className: "cart-items-list__entry" },
        el("article", { className: "card cart-item" },
            el("div", { className: "cart-item__image" }, createProductImage({ name: productName, imageUrl: item.imageUrl })),
            el("div", { className: "cart-item__body" },
                el("div", { className: "cart-item__header" },
                    el("h3", { className: "cart-item__title", textContent: productName }),
                    el("p", { className: "cart-item__presentation", textContent: presentation })),
                el("dl", { className: "cart-item__pricing" }, price("Precio unitario", item.unitPrice), price("Subtotal", item.subtotal, true)),
                qtySection)));
}

function applyCart(cart) {
    loadedOnce = true;
    const items = Array.isArray(cart?.items) ? cart.items : [];
    const hasItems = items.length > 0;
    const locked = cart?.locked === true;
    const available = cart?.available === true;
    const canClear = hasItems && !locked;
    const pendingOrderId = isPositiveLongId(cart?.pendingOrderId) ? String(cart.pendingOrderId) : null;
    const orderRef = pendingOrderId ? `el pedido pendiente #${pendingOrderId}` : "un pedido pendiente";

    for (const [id, hidden] of [
        ["cart-retry-panel", true], ["cart-locked-banner", !locked], ["cart-availability-banner", !hasItems || locked || available],
        ["cart-empty", hasItems], ["cart-content", !hasItems], ["summary-delivery-row", !hasItems], ["summary-total-row", !hasItems],
        ["checkout-link", !(hasItems && !locked && available)], ["clear-cart", !canClear]
    ]) byId(id).hidden = hidden;
    if (canClear) delete clearCartButton.dataset.keepDisabled;
    else clearCartButton.dataset.keepDisabled = "true";
    clearCartButton.disabled = busy || !canClear;
    byId("cart-locked-message").textContent = locked
        ? `Tu carrito está en modo de solo lectura porque tienes ${orderRef}. Mientras exista este pedido no puedes modificar ni eliminar productos.` : "";

    const pendingOrderLink = byId("cart-pending-order-link");
    if (locked && pendingOrderId) {
        pendingOrderLink.href = `${appPath("/pages/order-detail.html")}?${new URLSearchParams({ id: pendingOrderId })}`;
        pendingOrderLink.hidden = false;
    } else {
        pendingOrderLink.removeAttribute("href");
        pendingOrderLink.hidden = true;
    }

    itemsList.replaceChildren();

    const summaryAvailability = byId("summary-availability");
    if (!hasItems) {
        byId("summary-subtotal").textContent = formatCop(0);
        summaryAvailability.textContent = "";
        summaryAvailability.className = "message";
        return;
    }

    items.forEach((item) => itemsList.append(createCartItemElement(item, locked)));
    const subtotalValue = parseMoney(cart.subtotal);
    byId("summary-subtotal").textContent = formatCop(subtotalValue);
    byId("summary-delivery").textContent = formatCop(ESTIMATED_DELIVERY_FEE);
    byId("summary-total").textContent = formatCop(Number.isFinite(subtotalValue) ? subtotalValue + ESTIMATED_DELIVERY_FEE : Number.NaN);

    const [text, type] = locked
        ? ["Carrito bloqueado por un pedido pendiente. Resuelve el pedido actual antes de crear otro.", "warning"]
        : !available
            ? ["No disponible para realizar pedido. Ajusta cantidades o elimina productos no disponibles.", "warning"]
            : ["Disponible para realizar pedido.", "success"];
    summaryAvailability.textContent = text;
    summaryAvailability.className = `message message--${type}`;
}

function handleUnauthorized() {
    redirecting = true;
    showBanner(errorBanner, SESSION_EXPIRED, "error");
}

async function refreshCartAfterConflict(buildMessage) {
    try {
        const refreshed = await request(CART_PATH, AUTH_OPTIONS);
        applyCart(refreshed);
        showBanner(errorBanner, buildMessage(refreshed), "warning");
    } catch (error) {
        if (error instanceof ApiError && error.status === 401) handleUnauthorized();
        else showBanner(errorBanner, "El estado del carrito cambió y no se pudo recargar automáticamente. Usa «Recargar carrito» para actualizar.", "warning");
    }
}

async function runCartAction(action, { statusMessage, onError, afterFinally } = {}) {
    if (busy || redirecting) return;
    clearFeedback();
    if (statusMessage) showBanner(statusBanner, statusMessage);
    setBusy(true);
    try {
        await action();
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) { handleUnauthorized(); return; }
        await onError(status, error);
    } finally {
        if (!redirecting) { setBusy(false); afterFinally?.(); }
    }
}

function loadCart(isManualReload = false) {
    if (!loadedOnce) byId("cart-retry-panel").hidden = true;
    return runCartAction(async () => {
        applyCart(await request(CART_PATH, AUTH_OPTIONS));
        if (isManualReload) showBanner(statusBanner, "Carrito actualizado.", "success");
        else clearFeedback();
    }, {
        statusMessage: isManualReload ? "Actualizando tu carrito..." : "Cargando tu carrito...",
        onError: (status, error) => {
            if (!loadedOnce) {
                ["cart-content", "cart-empty", "cart-locked-banner", "cart-availability-banner"].forEach((id) => { byId(id).hidden = true; });
                byId("cart-retry-panel").hidden = false;
            }
            const messages = {
                0: [error.message, "error"],
                403: ["No tienes permiso para consultar este carrito.", "error"],
                404: ["No se encontró tu carrito de compras. Intenta recargar o iniciar sesión nuevamente.", "error"],
                409: ["El carrito presentó un conflicto temporal. Intenta recargar.", "warning"]
            };
            showBanner(errorBanner, ...(messages[status] ?? ["No se pudo cargar tu carrito. Inténtalo de nuevo más tarde.", "error"]));
        }
    });
}

function mutateCartItem(item, method, { quantity, inputElement } = {}) {
    const isUpdate = method === "PUT";
    const verb = isUpdate ? "actualizar" : "eliminar";
    const label = `${item.productName || "Postre"} (${formatPresentation(item)})`;
    let focusInvalid = false;

    return runCartAction(async () => {
        applyCart(await request(itemPath(item.id), { ...AUTH_OPTIONS, method, body: isUpdate ? { quantity } : undefined }));
        showBanner(statusBanner, isUpdate ? `Cantidad de ${label} actualizada a ${quantity}.` : `${label} eliminado del carrito.`, "success");
    }, {
        onError: async (status, error) => {
            if (status === 404 || status === 409) {
                const defaultConflict = isUpdate
                    ? "No se pudo actualizar la cantidad. Verifica la disponibilidad acumulada de ingredientes y que la presentación siga disponible. Se actualizó el carrito."
                    : "No se pudo eliminar el producto por un conflicto con el estado actual. Se actualizó el carrito.";
                await refreshCartAfterConflict((c) => (status === 404
                    ? "El producto seleccionado ya no está en tu carrito. Se actualizó la vista del carrito."
                    : c?.locked === true
                        ? `No se pudo ${verb} el carrito porque tienes un pedido pendiente. El carrito pasó a modo de solo lectura.`
                        : defaultConflict));
                return;
            }
            const messages = {
                0: error.message,
                400: isUpdate ? "La cantidad ingresada no es válida. Debe ser un número entero positivo." : "La solicitud para eliminar el producto no es válida.",
                403: `No tienes permiso para ${verb} este elemento del carrito.`
            };
            showBanner(errorBanner, messages[status] ?? `No se pudo ${verb} este elemento del carrito. Inténtalo más tarde.`, "error");
            if (status === 400 && inputElement) { inputElement.setAttribute("aria-invalid", "true"); focusInvalid = true; }
        },
        afterFinally: () => { if (focusInvalid && inputElement?.isConnected && !inputElement.disabled) inputElement.focus(); }
    });
}

function clearCart() {
    if (busy || redirecting || clearCartButton.hidden || clearCartButton.disabled
        || !window.confirm("¿Seguro que deseas vaciar todos los productos de tu carrito?")) return;

    return runCartAction(async () => {
        applyCart(await request(CART_ITEMS_PATH, { ...AUTH_OPTIONS, method: "DELETE" }));
        showBanner(statusBanner, "Tu carrito se vació correctamente.", "success");
    }, {
        onError: async (status, error) => {
            if (status === 409) {
                await refreshCartAfterConflict((c) => (c?.locked === true
                    ? "No se pudo vaciar el carrito porque tienes un pedido pendiente. El carrito pasó a modo de solo lectura."
                    : "No se pudo vaciar el carrito por un conflicto con el estado actual. Se actualizó el carrito."));
                return;
            }
            const messages = {
                0: error.message,
                403: "No tienes permiso para vaciar este carrito.",
                404: "No se encontró tu carrito de compras. Intenta recargar o iniciar sesión nuevamente."
            };
            showBanner(errorBanner, messages[status] ?? "No se pudo vaciar tu carrito. Inténtalo más tarde.", "error");
        }
    });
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
    clearCartButton.dataset.keepDisabled = "true";
    byId("checkout-link").href = appPath("/pages/checkout.html");
    ["retry-catalog-link", "empty-catalog-link", "continue-shopping-link"].forEach((id) => { byId(id).href = appPath("/"); });
    byId("retry-cart").addEventListener("click", () => void loadCart(false));
    byId("empty-reload-cart").addEventListener("click", () => void loadCart(true));
    byId("reload-cart").addEventListener("click", () => void loadCart(true));
    clearCartButton.addEventListener("click", () => void clearCart());
    void loadCart(false);
}
