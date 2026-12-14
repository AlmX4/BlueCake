import { ApiError, request } from "../common/api.js";
import { getSession, requireRole } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, isPositiveInteger } from "../common/utils.js";
import { createProductImage } from "./product-image.js";

const CART_PATH = "/cart";
const CART_ITEMS_PATH = "/cart/items";
const AUTH_OPTIONS = { authenticated: true };
const ESTIMATED_DELIVERY_FEE = 5000;

const byId = (id) => document.getElementById(id);
const cartItemPath = (id) => `${CART_ITEMS_PATH}/${encodeURIComponent(String(id))}`;

const workspace = byId("cart-workspace");
const statusBanner = byId("cart-status");
const errorBanner = byId("cart-error");
const lockedBanner = byId("cart-locked-banner");
const lockedMessage = byId("cart-locked-message");
const pendingOrderLink = byId("pending-order-link");
const availabilityBanner = byId("cart-availability-banner");
const retryPanel = byId("cart-retry-panel");
const retryButton = byId("retry-cart");
const retryCatalogLink = byId("retry-catalog-link");
const emptyState = byId("cart-empty");
const emptyCatalogLink = byId("empty-catalog-link");
const emptyReloadButton = byId("empty-reload-cart");
const cartContent = byId("cart-content");
const itemsList = byId("cart-items-list");
const summarySubtotal = byId("summary-subtotal");
const summaryDeliveryRow = byId("summary-delivery-row");
const summaryDelivery = byId("summary-delivery");
const summaryTotalRow = byId("summary-total-row");
const summaryTotal = byId("summary-total");
const summaryAvailability = byId("summary-availability");
const checkoutLink = byId("checkout-link");
const continueShoppingLink = byId("continue-shopping-link");
const reloadButton = byId("reload-cart");

let busy = false;
let redirecting = false;
let loadedOnce = false;

function isPositiveLongId(value) {
    const text = String(value ?? "").trim();
    return /^[1-9]\d{0,18}$/u.test(text) && BigInt(text) <= 9223372036854775807n;
}

function parseMoney(value) {
    if (value === null || value === undefined || value === "") {
        return Number.NaN;
    }
    return Number(value);
}

function formatPresentation(item) {
    const size = item?.size ?? "";
    const flavor = item?.flavor ?? "";
    if (size && flavor) {
        return `${size} · ${flavor}`;
    }
    return size || flavor || "Presentación estándar";
}

function clearFeedback() {
    for (const input of itemsList.querySelectorAll("input[aria-invalid='true']")) {
        input.removeAttribute("aria-invalid");
    }
    for (const banner of [statusBanner, errorBanner]) {
        banner.hidden = true;
        banner.textContent = "";
        banner.className = "message";
    }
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
    for (const control of workspace.querySelectorAll("button, input")) {
        control.disabled = value || control.dataset.keepDisabled === "true";
    }
}

function createPriceDetail(label, value, isHighlight = false) {
    const wrapper = document.createElement("div");
    wrapper.className = isHighlight ? "cart-item__price cart-item__price--subtotal" : "cart-item__price";

    const dt = document.createElement("dt");
    dt.textContent = label;

    const dd = document.createElement("dd");
    dd.textContent = value;

    wrapper.append(dt, dd);
    return wrapper;
}

function createQuantityControls(item, productName, presentation) {
    const controls = document.createElement("div");
    controls.className = "cart-item__controls";

    const form = document.createElement("form");
    form.className = "cart-item__quantity-form";
    form.method = "post";
    form.noValidate = true;

    const inputId = `cart-item-quantity-${item.id}`;
    const label = document.createElement("label");
    label.className = "cart-item__quantity-label";
    label.htmlFor = inputId;
    label.textContent = "Cantidad";

    const stepper = document.createElement("div");
    stepper.className = "cart-stepper";

    const decreaseButton = document.createElement("button");
    decreaseButton.className = "button button--secondary cart-stepper__button";
    decreaseButton.type = "button";
    decreaseButton.textContent = "−";
    decreaseButton.setAttribute("aria-label", `Disminuir cantidad de ${productName} (${presentation})`);
    const minReached = Number(item.quantity) <= 1;
    if (minReached) {
        decreaseButton.dataset.keepDisabled = "true";
    }
    decreaseButton.disabled = busy || minReached;

    const quantityInput = document.createElement("input");
    quantityInput.id = inputId;
    quantityInput.className = "cart-stepper__input";
    quantityInput.name = "quantity";
    quantityInput.type = "number";
    quantityInput.min = "1";
    quantityInput.step = "1";
    quantityInput.inputMode = "numeric";
    quantityInput.required = true;
    quantityInput.value = String(item.quantity);
    quantityInput.disabled = busy;
    quantityInput.addEventListener("input", () => {
        quantityInput.removeAttribute("aria-invalid");
    });

    const increaseButton = document.createElement("button");
    increaseButton.className = "button button--secondary cart-stepper__button";
    increaseButton.type = "button";
    increaseButton.textContent = "+";
    increaseButton.setAttribute("aria-label", `Aumentar cantidad de ${productName} (${presentation})`);
    increaseButton.disabled = busy;

    decreaseButton.addEventListener("click", () => {
        if (busy || redirecting) {
            return;
        }
        const nextQuantity = Number(item.quantity) - 1;
        if (!isPositiveInteger(String(nextQuantity))) {
            return;
        }
        void updateItemQuantity(item, nextQuantity, quantityInput);
    });

    increaseButton.addEventListener("click", () => {
        if (busy || redirecting) {
            return;
        }
        const nextQuantity = Number(item.quantity) + 1;
        if (!isPositiveInteger(String(nextQuantity))) {
            showBanner(errorBanner, "La cantidad supera el límite permitido.", "error");
            return;
        }
        void updateItemQuantity(item, nextQuantity, quantityInput);
    });

    stepper.append(decreaseButton, quantityInput, increaseButton);

    const updateButton = document.createElement("button");
    updateButton.className = "button button--secondary cart-item__update";
    updateButton.type = "submit";
    updateButton.textContent = "Actualizar";
    updateButton.setAttribute("aria-label", `Actualizar cantidad de ${productName} (${presentation})`);
    updateButton.disabled = true;

    form.append(label, stepper, updateButton);

    form.addEventListener("submit", (event) => {
        event.preventDefault();
        if (busy || redirecting || updateButton.disabled) {
            return;
        }
        const rawValue = quantityInput.value.trim();
        if (!isPositiveInteger(rawValue)) {
            showBanner(errorBanner, "Ingresa una cantidad entera positiva válida.", "error");
            quantityInput.setAttribute("aria-invalid", "true");
            quantityInput.focus();
            return;
        }
        quantityInput.removeAttribute("aria-invalid");
        void updateItemQuantity(item, Number(rawValue), quantityInput);
    });

    // Enable submit only after attaching the submit listener (no-JS safety guardrail).
    updateButton.disabled = busy;

    const deleteButton = document.createElement("button");
    deleteButton.className = "button button--secondary cart-item__delete";
    deleteButton.type = "button";
    deleteButton.textContent = "Eliminar";
    deleteButton.setAttribute("aria-label", `Eliminar ${productName} (${presentation}) del carrito`);
    deleteButton.disabled = busy;
    deleteButton.addEventListener("click", () => {
        if (busy || redirecting) {
            return;
        }
        void deleteCartItem(item);
    });

    controls.append(form, deleteButton);
    return controls;
}

function createCartItemElement(item, locked) {
    const productName = item.productName || "Postre";
    const presentation = formatPresentation(item);

    const listItem = document.createElement("li");
    listItem.className = "cart-items-list__entry";

    const card = document.createElement("article");
    card.className = "card cart-item";

    const imageBox = document.createElement("div");
    imageBox.className = "cart-item__image";
    imageBox.append(createProductImage({ name: productName, imageUrl: item.imageUrl }));

    const body = document.createElement("div");
    body.className = "cart-item__body";

    const header = document.createElement("div");
    header.className = "cart-item__header";

    const title = document.createElement("h3");
    title.className = "cart-item__title";
    title.textContent = productName;

    const variantText = document.createElement("p");
    variantText.className = "cart-item__presentation";
    variantText.textContent = presentation;

    header.append(title, variantText);

    const pricing = document.createElement("dl");
    pricing.className = "cart-item__pricing";
    pricing.append(
        createPriceDetail("Precio unitario", formatCop(parseMoney(item.unitPrice))),
        createPriceDetail("Subtotal", formatCop(parseMoney(item.subtotal)), true)
    );

    body.append(header, pricing);

    if (locked) {
        const readOnlyQty = document.createElement("p");
        readOnlyQty.className = "cart-item__readonly-qty";
        const quantityNumber = Number(item.quantity);
        const unitWord = quantityNumber === 1 ? "unidad" : "unidades";
        readOnlyQty.textContent = `Cantidad (solo lectura): ${item.quantity} ${unitWord}`;
        body.append(readOnlyQty);
    } else {
        body.append(createQuantityControls(item, productName, presentation));
    }

    card.append(imageBox, body);
    listItem.append(card);
    return listItem;
}

function renderLockedBanner(cart) {
    const locked = cart?.locked === true;
    lockedBanner.hidden = !locked;
    if (!locked) {
        lockedMessage.textContent = "";
        pendingOrderLink.hidden = true;
        return;
    }

    if (isPositiveLongId(cart.pendingOrderId)) {
        const orderIdText = String(cart.pendingOrderId);
        lockedMessage.textContent = `Tu carrito está en modo de solo lectura porque tienes el pedido pendiente #${orderIdText}. Mientras exista este pedido no puedes modificar ni eliminar productos.`;
        pendingOrderLink.href = appPath(`/pages/order-detail.html?id=${encodeURIComponent(orderIdText)}`);
        pendingOrderLink.hidden = false;
    } else {
        lockedMessage.textContent = "Tu carrito está en modo de solo lectura porque tienes un pedido pendiente. Mientras exista este pedido no puedes modificar ni eliminar productos.";
        pendingOrderLink.hidden = true;
    }
}

function renderCart(cart) {
    const items = Array.isArray(cart?.items) ? cart.items : [];
    const hasItems = items.length > 0;
    const locked = cart?.locked === true;
    const available = cart?.available === true;

    retryPanel.hidden = true;
    renderLockedBanner(cart);

    availabilityBanner.hidden = !hasItems || locked || available;
    emptyState.hidden = hasItems;
    cartContent.hidden = !hasItems;

    itemsList.replaceChildren();
    if (!hasItems) {
        checkoutLink.hidden = true;
        summarySubtotal.textContent = formatCop(0);
        summaryDeliveryRow.hidden = true;
        summaryTotalRow.hidden = true;
        summaryAvailability.textContent = "";
        summaryAvailability.className = "message";
        return;
    }

    for (const item of items) {
        itemsList.append(createCartItemElement(item, locked));
    }

    const subtotalValue = parseMoney(cart.subtotal);
    summarySubtotal.textContent = formatCop(subtotalValue);
    summaryDeliveryRow.hidden = false;
    summaryDelivery.textContent = formatCop(ESTIMATED_DELIVERY_FEE);
    summaryTotalRow.hidden = false;
    summaryTotal.textContent = formatCop(
        Number.isFinite(subtotalValue) ? subtotalValue + ESTIMATED_DELIVERY_FEE : Number.NaN
    );

    if (locked) {
        summaryAvailability.textContent = "Carrito bloqueado por un pedido pendiente. Resuelve el pedido actual antes de crear otro.";
        summaryAvailability.className = "message message--warning";
        checkoutLink.hidden = true;
    } else if (!available) {
        summaryAvailability.textContent = "No disponible para realizar pedido. Ajusta cantidades o elimina productos no disponibles.";
        summaryAvailability.className = "message message--warning";
        checkoutLink.hidden = true;
    } else {
        summaryAvailability.textContent = "Disponible para realizar pedido.";
        summaryAvailability.className = "message message--success";
        checkoutLink.href = appPath("/pages/checkout.html");
        checkoutLink.hidden = false;
    }
}

async function fetchCart() {
    return request(CART_PATH, AUTH_OPTIONS);
}

async function refreshCartAfterConflict(buildMessage) {
    try {
        const refreshed = await fetchCart();
        loadedOnce = true;
        renderCart(refreshed);
        showBanner(errorBanner, buildMessage(refreshed), "warning");
    } catch (refreshError) {
        if (refreshError instanceof ApiError && refreshError.status === 401) {
            redirecting = true;
            showBanner(errorBanner, "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...", "error");
            return;
        }
        showBanner(
            errorBanner,
            "El estado del carrito cambió y no se pudo recargar automáticamente. Usa «Recargar carrito» para actualizar.",
            "warning"
        );
    }
}

async function loadCart(isManualReload = false) {
    if (busy || redirecting) {
        return;
    }
    clearFeedback();
    if (!loadedOnce) {
        retryPanel.hidden = true;
    }
    showBanner(statusBanner, isManualReload ? "Actualizando tu carrito..." : "Cargando tu carrito...");
    setBusy(true);
    try {
        const cart = await fetchCart();
        loadedOnce = true;
        renderCart(cart);
        if (isManualReload) {
            showBanner(statusBanner, "Carrito actualizado.", "success");
        } else {
            clearFeedback();
        }
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) {
            redirecting = true;
            showBanner(errorBanner, "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...", "error");
            return;
        }
        if (!loadedOnce) {
            cartContent.hidden = true;
            emptyState.hidden = true;
            lockedBanner.hidden = true;
            availabilityBanner.hidden = true;
            retryPanel.hidden = false;
        }
        if (status === 0) {
            showBanner(errorBanner, error.message, "error");
        } else if (status === 403) {
            showBanner(errorBanner, "No tienes permiso para consultar este carrito.", "error");
        } else if (status === 404) {
            showBanner(errorBanner, "No se encontró tu carrito de compras. Intenta recargar o iniciar sesión nuevamente.", "error");
        } else if (status === 409) {
            showBanner(errorBanner, "El carrito presentó un conflicto temporal. Intenta recargar.", "warning");
        } else {
            showBanner(errorBanner, "No se pudo cargar tu carrito. Inténtalo de nuevo más tarde.", "error");
        }
    } finally {
        if (!redirecting) {
            setBusy(false);
        }
    }
}

async function updateItemQuantity(item, newQuantity, inputElement) {
    if (busy || redirecting) {
        return;
    }
    clearFeedback();
    setBusy(true);
    const productName = item.productName || "Postre";
    const presentation = formatPresentation(item);
    let focusInvalidInput = false;

    try {
        const updatedCart = await request(cartItemPath(item.id), {
            ...AUTH_OPTIONS,
            method: "PUT",
            body: { quantity: newQuantity }
        });
        loadedOnce = true;
        renderCart(updatedCart);
        showBanner(
            statusBanner,
            `Cantidad de ${productName} (${presentation}) actualizada a ${newQuantity}.`,
            "success"
        );
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) {
            redirecting = true;
            showBanner(errorBanner, "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...", "error");
            return;
        }
        if (status === 400) {
            showBanner(errorBanner, "La cantidad ingresada no es válida. Debe ser un número entero positivo.", "error");
            if (inputElement) {
                inputElement.setAttribute("aria-invalid", "true");
                focusInvalidInput = true;
            }
        } else if (status === 403) {
            showBanner(errorBanner, "No tienes permiso para modificar este elemento del carrito.", "error");
        } else if (status === 404) {
            await refreshCartAfterConflict(
                () => "El producto seleccionado ya no está en tu carrito. Se actualizó la vista del carrito."
            );
        } else if (status === 409) {
            await refreshCartAfterConflict((refreshed) => (
                refreshed?.locked === true
                    ? "No se pudo actualizar la cantidad porque tienes un pedido pendiente. El carrito pasó a modo de solo lectura."
                    : "No se pudo actualizar la cantidad. Verifica la disponibilidad acumulada de ingredientes y que la presentación siga disponible. Se actualizó el carrito."
            ));
        } else if (status === 0) {
            showBanner(errorBanner, error.message, "error");
        } else {
            showBanner(errorBanner, "No se pudo actualizar la cantidad. Inténtalo más tarde.", "error");
        }
    } finally {
        if (!redirecting) {
            setBusy(false);
            if (focusInvalidInput && inputElement && inputElement.isConnected && !inputElement.disabled) {
                inputElement.focus();
            }
        }
    }
}

async function deleteCartItem(item) {
    if (busy || redirecting) {
        return;
    }
    clearFeedback();
    setBusy(true);
    const productName = item.productName || "Postre";
    const presentation = formatPresentation(item);

    try {
        const updatedCart = await request(cartItemPath(item.id), {
            ...AUTH_OPTIONS,
            method: "DELETE"
        });
        loadedOnce = true;
        renderCart(updatedCart);
        showBanner(statusBanner, `${productName} (${presentation}) eliminado del carrito.`, "success");
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) {
            redirecting = true;
            showBanner(errorBanner, "Tu sesión no es válida o ha expirado. Redirigiendo al inicio de sesión...", "error");
            return;
        }
        if (status === 400) {
            showBanner(errorBanner, "La solicitud para eliminar el producto no es válida.", "error");
        } else if (status === 403) {
            showBanner(errorBanner, "No tienes permiso para eliminar este elemento del carrito.", "error");
        } else if (status === 404) {
            await refreshCartAfterConflict(
                () => "El producto seleccionado ya no está en tu carrito. Se actualizó la vista del carrito."
            );
        } else if (status === 409) {
            await refreshCartAfterConflict((refreshed) => (
                refreshed?.locked === true
                    ? "No se pudo eliminar el producto porque tienes un pedido pendiente. El carrito pasó a modo de solo lectura."
                    : "No se pudo eliminar el producto por un conflicto con el estado actual. Se actualizó el carrito."
            ));
        } else if (status === 0) {
            showBanner(errorBanner, error.message, "error");
        } else {
            showBanner(errorBanner, "No se pudo eliminar el producto del carrito. Inténtalo más tarde.", "error");
        }
    } finally {
        if (!redirecting) {
            setBusy(false);
        }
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
    retryCatalogLink.href = appPath("/");
    emptyCatalogLink.href = appPath("/");
    continueShoppingLink.href = appPath("/");
    checkoutLink.href = appPath("/pages/checkout.html");

    retryButton.addEventListener("click", () => void loadCart(false));
    emptyReloadButton.addEventListener("click", () => void loadCart(true));
    reloadButton.addEventListener("click", () => void loadCart(true));

    void loadCart(false);
}
