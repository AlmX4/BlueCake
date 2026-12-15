import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, formatDate } from "../common/utils.js";

const AUTH = { authenticated: true };
const DELIVERY_FEE = 5000;
const MIN_LEAD_MS = 48 * 60 * 60 * 1000;
const DATETIME_RE = /^\d{4}-\d{2}-\d{2}T(?:[01]\d|2[0-3]):[0-5]\d$/u;
const BOGOTA_FMT = new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Bogota", year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", hourCycle: "h23"
});

const byId = (id) => document.getElementById(id);
const parseMoney = (v) => (v === null || v === undefined || v === "" ? Number.NaN : Number(v));
const isPositiveLongId = (v) => /^[1-9]\d{0,18}$/u.test(String(v ?? "").trim()) && BigInt(String(v).trim()) <= 9223372036854775807n;
const el = (tag, props = {}, ...children) => { const n = Object.assign(document.createElement(tag), props); n.append(...children); return n; };

const [workspace, statusBanner, errorBanner, form, submitButton, retryButton, itemsList] = [
    "checkout-workspace", "checkout-status", "checkout-error", "checkout-form", "checkout-submit", "retry-checkout", "checkout-items-list"
].map(byId);
const { addressId: addressSelect, deliveryDate: deliveryInput } = form.elements;
let addresses = [], canConfigure = false, busy = false, redirecting = false, loadedOnce = false;
let orderCreated = false;

function minBogotaDateTime() {
    const targetMs = Math.ceil(Date.now() / 60000) * 60000 + MIN_LEAD_MS;
    const p = Object.fromEntries(BOGOTA_FMT.formatToParts(new Date(targetMs)).map(({ type, value }) => [type, value]));
    return `${p.year}-${p.month}-${p.day}T${p.hour === "24" ? "00" : p.hour}:${p.minute}`;
}

function syncDeliveryMin() {
    const minValue = minBogotaDateTime();
    const formatted = formatDate(`${minValue}:00`);
    deliveryInput.min = minValue;
    byId("delivery-date-hint").textContent = `Mínimo permitido (hora Colombia): ${formatted}${formatted.endsWith(".") ? "" : "."}`;
    return minValue;
}

function clearFeedback() {
    [addressSelect, deliveryInput].forEach((f) => f.removeAttribute("aria-invalid"));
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
    const disabled = value || !canConfigure;
    addressSelect.disabled = disabled;
    deliveryInput.disabled = disabled;
    submitButton.disabled = disabled || orderCreated;
    retryButton.disabled = value;
}

function renderSummary(items, subtotal, deliveryFee, total) {
    itemsList.replaceChildren(...items.map((item) => {
        const presentation = [item.size, item.flavor].filter(Boolean).join(" · ") || "Presentación estándar";
        const units = `${item.quantity} ${Number(item.quantity) === 1 ? "unidad" : "unidades"}`;
        return el("li", { className: "checkout-item" },
            el("div", {},
                el("p", { className: "checkout-item__name", textContent: item.productName || "Postre" }),
                el("p", { className: "checkout-item__meta", textContent: `${presentation} · ${units}` })),
            el("span", { className: "checkout-item__price", textContent: formatCop(parseMoney(item.subtotal)) }));
    }));
    byId("summary-subtotal").textContent = formatCop(subtotal);
    byId("summary-delivery").textContent = formatCop(deliveryFee);
    byId("summary-total").textContent = formatCop(total);
}

function renderAddresses() {
    const previous = addressSelect.value;
    const label = (a) => {
        const base = [a.streetAddress, a.neighborhood, a.city].filter(Boolean).join(", ");
        return a.reference?.trim() ? `${base} (${a.reference.trim()})` : base;
    };
    addressSelect.replaceChildren(
        el("option", { value: "", textContent: addresses.length > 0 ? "Selecciona una dirección" : "No tienes direcciones registradas" }),
        ...addresses.map((a) => el("option", { value: String(a.id), textContent: label(a) }))
    );
    if (previous && addresses.some((a) => String(a.id) === previous)) addressSelect.value = previous;
}

function applyCheckoutState(cart, addressList) {
    loadedOnce = true;
    addresses = Array.isArray(addressList) ? addressList : [];
    const items = Array.isArray(cart?.items) ? cart.items : [];
    const hasItems = items.length > 0;
    const locked = cart?.locked === true;
    const available = cart?.available === true;
    const hasAddresses = addresses.length > 0;
    canConfigure = hasItems && !locked && available && hasAddresses;

    for (const [id, hidden] of [
        ["checkout-retry-panel", true], ["checkout-empty", hasItems], ["checkout-content", !hasItems],
        ["checkout-locked-banner", !locked], ["checkout-availability-banner", !hasItems || locked || available],
        ["checkout-no-addresses", hasAddresses]
    ]) byId(id).hidden = hidden;

    const orderRef = isPositiveLongId(cart?.pendingOrderId) ? `el pedido pendiente #${String(cart.pendingOrderId)}` : "un pedido pendiente";
    byId("checkout-locked-message").textContent = locked
        ? `No puedes crear un nuevo pedido porque ya tienes ${orderRef}. Resuélvelo antes de continuar.` : "";

    if (hasItems) {
        const subtotal = parseMoney(cart.subtotal);
        renderSummary(items, subtotal, DELIVERY_FEE, subtotal + DELIVERY_FEE);
        renderAddresses();
        syncDeliveryMin();
    } else {
        itemsList.replaceChildren();
    }
}

function getDeliveryDateError(rawDate) {
    const minDate = syncDeliveryMin();
    if (!DATETIME_RE.test(rawDate) || formatDate(`${rawDate}:00`) === "—") {
        return "Ingresa una fecha y hora de entrega válidas.";
    }
    return rawDate < minDate ? "La fecha de entrega debe tener al menos 48 horas de anticipación (hora Colombia)." : null;
}

function validateDeliveryDate() {
    const rawDate = deliveryInput.value.trim();
    if (!rawDate) { clearFeedback(); return; }
    const message = getDeliveryDateError(rawDate);
    if (message) {
        showBanner(errorBanner, message, "error");
        deliveryInput.setAttribute("aria-invalid", "true");
    } else {
        clearFeedback();
    }
}

async function refreshCheckout() {
    const [cart, addressList] = await Promise.all([request("/cart", AUTH), request("/addresses", AUTH)]);
    applyCheckoutState(cart, addressList);
    return cart;
}

function handleUnauthorized() {
    redirecting = true;
    showBanner(errorBanner, "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...", "error");
}

async function loadCheckout() {
    if (busy || redirecting) return;
    if (!loadedOnce) byId("checkout-retry-panel").hidden = true;
    showBanner(statusBanner, "Cargando datos de entrega...");
    setBusy(true);
    try {
        await refreshCheckout();
        clearFeedback();
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) {
            handleUnauthorized();
            return;
        }
        if (!loadedOnce) {
            ["checkout-content", "checkout-empty", "checkout-locked-banner", "checkout-availability-banner"].forEach((id) => { byId(id).hidden = true; });
            byId("checkout-retry-panel").hidden = false;
        }
        const messages = {
            0: error.message, 403: "No tienes permiso para acceder al checkout con esta cuenta.",
            404: "No se encontraron los datos necesarios para cargar el checkout.", 409: "Ocurrió un conflicto al consultar tu carrito. Intenta nuevamente."
        };
        showBanner(errorBanner, messages[status] ?? "No se pudo cargar el checkout. Inténtalo más tarde.", "error");
    } finally { if (!redirecting) setBusy(false); }
}

function markInvalid(field, message) {
    showBanner(errorBanner, message, "error");
    field.setAttribute("aria-invalid", "true");
    field.focus();
}

function showCreatedOrder(order) {
    orderCreated = true;
    canConfigure = false;
    byId("checkout-delivery-card").hidden = true;
    byId("checkout-summary-heading").textContent = "Resumen del pedido";
    byId("checkout-estimate-hint").hidden = true;
    renderSummary(order.items, parseMoney(order.subtotal), parseMoney(order.deliveryFee), parseMoney(order.total));
    byId("created-order-message").textContent = `Pedido #${order.id} en estado pendiente. Total: ${formatCop(parseMoney(order.total))}.`;
    byId("created-order-payment-link").href = `${appPath("/pages/payment.html")}?${new URLSearchParams({ id: order.id })}`;
    byId("checkout-created").hidden = false;
    byId("checkout-created-title").focus();
    clearFeedback();
}

async function recoverAfterOrderAttempt() {
    try {
        const cart = await refreshCheckout();
        return cart?.locked
            ? "Ya tienes un pedido pendiente. Consulta su número arriba."
            : "Se actualizó el carrito. Revisa la disponibilidad y la dirección antes de volver a intentar.";
    } catch (error) {
        if (error instanceof ApiError && error.status === 401) {
            handleUnauthorized();
            return null;
        }
        canConfigure = false;
        byId("checkout-retry-panel").hidden = false;
        return "No se pudo comprobar si se creó el pedido. Recarga el checkout antes de volver a intentarlo.";
    }
}

async function createOrder(event) {
    event.preventDefault();
    if (busy || redirecting || !canConfigure || orderCreated) return;

    const addressId = addressSelect.value;
    if (!isPositiveLongId(addressId) || !addresses.some((address) => String(address.id) === addressId)) {
        markInvalid(addressSelect, "Selecciona una dirección de entrega.");
        return;
    }

    const rawDate = deliveryInput.value.trim();
    const dateError = rawDate ? getDeliveryDateError(rawDate) : "Selecciona la fecha y hora de entrega.";
    if (dateError) {
        markInvalid(deliveryInput, dateError);
        return;
    }

    showBanner(statusBanner, "Creando tu pedido...");
    setBusy(true);
    try {
        const order = await request("/orders", {
            ...AUTH,
            method: "POST",
            body: { addressId: Number(addressId), deliveryDate: `${rawDate}:00` }
        });
        if (!isPositiveLongId(order?.id) || !Array.isArray(order.items)) {
            throw new ApiError(201, "La respuesta del pedido no es válida.");
        }
        showCreatedOrder(order);
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) {
            handleUnauthorized();
        } else if (status === 400) {
            const dateMessage = getDeliveryDateError(rawDate);
            if (dateMessage) showBanner(errorBanner, dateMessage, "error");
            else showBanner(errorBanner, "Revisa la dirección y la fecha de entrega en Cúcuta.", "error");
        } else if (status === 403) {
            showBanner(errorBanner, "No tienes permiso para usar esta dirección o crear el pedido.", "error");
        } else {
            const warning = await recoverAfterOrderAttempt();
            if (warning) showBanner(errorBanner, warning, "warning");
        }
    } finally {
        if (!redirecting) setBusy(false);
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
    ["retry-catalog-link", "empty-catalog-link"].forEach((id) => { byId(id).href = appPath("/"); });
    ["availability-cart-link", "back-to-cart-link"].forEach((id) => { byId(id).href = appPath("/pages/cart.html"); });
    byId("created-order-cart-link").href = appPath("/pages/cart.html");
    ["no-addresses-link", "manage-addresses-link"].forEach((id) => { byId(id).href = appPath("/pages/addresses.html"); });
    ["input", "change"].forEach((ev) => deliveryInput.addEventListener(ev, validateDeliveryDate));
    form.addEventListener("submit", createOrder);
    retryButton.addEventListener("click", () => void loadCheckout());
    void loadCheckout();
}
