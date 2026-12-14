import { ApiError, request } from "../common/api.js";
import { getSession } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, isPositiveInteger } from "../common/utils.js";
import { createProductImage } from "./product-image.js";

const SUBMIT_LABEL = "Agregar al carrito";
const SUBMITTING_LABEL = "Agregando...";

const id = new URLSearchParams(window.location.search).get("id");
const article = document.querySelector("#product-detail");
const name = document.querySelector("#product-name");
const category = document.querySelector("#product-category");
const description = document.querySelector("#product-description");
const image = document.querySelector("#product-image");
const loadFeedback = document.querySelector("#load-feedback");
const retryButton = document.querySelector("#retry-product");
const form = document.querySelector("#product-variant-form");
const variantField = document.querySelector("#variant-field");
const select = document.querySelector("#product-variant");
const price = document.querySelector("#variant-price");
const availability = document.querySelector("#variant-availability");
const quantityField = document.querySelector("#quantity-field");
const quantity = document.querySelector("#product-quantity");
const addButton = document.querySelector("#add-to-cart");
const loginLink = document.querySelector("#login-to-purchase");
const cartFeedback = document.querySelector("#cart-feedback");

let variants = [];
let submitting = false;
let redirecting = false;
let submitReady = false;

function feedback(element, text, type = "") {
    element.textContent = text;
    element.className = type ? `message message--${type}` : "message";
    element.hidden = !text;
}

function selectedVariant() {
    return variants.find((variant) => String(variant.id) === select.value);
}

function formatVariantLabel(variant) {
    return `${variant.size} · ${variant.flavor}`;
}

function buildAddedCartMessage(cart, variant) {
    const label = formatVariantLabel(variant);
    const cartItem = Array.isArray(cart?.items)
        ? cart.items.find((item) => Number(item.variantId) === Number(variant.id))
        : null;
    const itemQuantity = Number.isInteger(cartItem?.quantity) && cartItem.quantity > 0
        ? cartItem.quantity
        : null;
    const subtotalNumber = cart?.subtotal === null || cart?.subtotal === undefined
        ? Number.NaN
        : Number(cart.subtotal);
    const formattedSubtotal = Number.isFinite(subtotalNumber)
        ? formatCop(subtotalNumber)
        : null;

    const parts = [`Presentación ${label} agregada al carrito.`];
    if (itemQuantity !== null) {
        const unitLabel = itemQuantity === 1 ? "unidad" : "unidades";
        parts.push(`Ahora tienes ${itemQuantity} ${unitLabel} de esta presentación en tu carrito.`);
    }
    if (formattedSubtotal !== null) {
        parts.push(`Subtotal actual del carrito: ${formattedSubtotal}.`);
    }
    return parts.join(" ");
}

function updateVariant() {
    const variant = selectedVariant();
    const available = variant?.available === true && variant.availableQuantity > 0;
    const role = getSession()?.user.role;
    const isClient = role === "CLIENT";
    const canBuy = isClient && available;

    price.hidden = !variant;
    price.textContent = variant ? formatCop(Number(variant.price)) : "";
    availability.textContent = variant
        ? (available ? `Disponibles para preparar: ${variant.availableQuantity}` : "No disponible")
        : "Este postre aún no tiene presentaciones disponibles.";

    quantityField.hidden = !canBuy;
    quantity.disabled = submitting || !canBuy;
    quantity.max = available ? String(variant.availableQuantity) : "1";
    if (Number(quantity.value) > Number(quantity.max)) {
        quantity.value = "1";
    }

    addButton.hidden = !isClient || !variant;
    addButton.disabled = !submitReady || submitting || !canBuy;
    addButton.textContent = submitting ? SUBMITTING_LABEL : SUBMIT_LABEL;
    loginLink.hidden = Boolean(role) || !available;
    select.disabled = submitting || !variant;
    form.setAttribute("aria-busy", String(submitting));
}

function renderProduct(product) {
    name.textContent = product.name ?? "";
    document.title = product.name ? `${product.name} | BlueCake` : "Detalle del postre | BlueCake";
    category.textContent = product.categoryName ?? "";
    description.textContent = product.description ?? "";
    image.replaceChildren(createProductImage(product));

    const previousSelection = select.value;
    variants = Array.isArray(product.variants) ? product.variants : [];
    select.replaceChildren();
    for (const variant of variants) {
        const suffix = variant.available ? "" : " (no disponible)";
        select.add(new Option(`${formatVariantLabel(variant)}${suffix}`, String(variant.id)));
    }
    const preferred = variants.find((variant) => String(variant.id) === previousSelection)
        ?? variants.find((variant) => variant.available) ?? variants[0];
    select.value = preferred ? String(preferred.id) : "";
    variantField.hidden = variants.length === 0;
    updateVariant();
    article.hidden = false;
}

async function loadProduct() {
    retryButton.hidden = true;
    feedback(loadFeedback, "Cargando postre…");
    try {
        renderProduct(await request(`/products/${id}`));
        feedback(loadFeedback, "");
        return true;
    } catch (error) {
        variants = [];
        article.hidden = true;
        const status = error instanceof ApiError ? error.status : null;
        if (status === 404) {
            feedback(loadFeedback, "Este postre ya no está disponible en el catálogo.", "warning");
        } else if (status === 0) {
            feedback(loadFeedback, error.message, "error");
            retryButton.hidden = false;
        } else {
            feedback(loadFeedback, "No se pudo cargar el postre. Intenta de nuevo.", "error");
            retryButton.hidden = false;
        }
        return false;
    }
}

async function addToCart(event) {
    event.preventDefault();
    if (submitting || redirecting) {
        return;
    }

    const role = getSession()?.user.role;
    if (role !== "CLIENT") {
        updateVariant();
        if (role === "ADMIN") {
            feedback(cartFeedback, "Solo los clientes pueden agregar postres al carrito.", "error");
        }
        return;
    }

    const variant = selectedVariant();
    if (!variant?.available || variant.availableQuantity <= 0) {
        feedback(cartFeedback, "Selecciona una presentación disponible.", "warning");
        return;
    }

    if (!isPositiveInteger(quantity.value)) {
        quantity.setAttribute("aria-invalid", "true");
        feedback(cartFeedback, "Ingresa una cantidad entera positiva válida.", "error");
        quantity.focus();
        return;
    }

    const requestedQuantity = Number(quantity.value);
    if (requestedQuantity > variant.availableQuantity) {
        quantity.setAttribute("aria-invalid", "true");
        feedback(
            cartFeedback,
            `La cantidad supera la disponibilidad actual (${variant.availableQuantity}).`,
            "error"
        );
        quantity.focus();
        return;
    }

    quantity.removeAttribute("aria-invalid");
    submitting = true;
    feedback(cartFeedback, "");
    updateVariant();

    let focusQuantity = false;
    try {
        const cart = await request("/cart/items", {
            method: "POST",
            authenticated: true,
            body: { variantId: variant.id, quantity: requestedQuantity }
        });
        quantity.value = "1";
        quantity.removeAttribute("aria-invalid");
        feedback(cartFeedback, buildAddedCartMessage(cart, variant), "success");
    } catch (error) {
        const status = error instanceof ApiError ? error.status : null;
        if (status === 401) {
            redirecting = true;
            return;
        }
        if (status === 400) {
            quantity.setAttribute("aria-invalid", "true");
            feedback(
                cartFeedback,
                "La cantidad o la presentación seleccionada no es válida. Ingresa una cantidad entera positiva.",
                "error"
            );
            focusQuantity = true;
        } else if (status === 403) {
            feedback(cartFeedback, "Solo los clientes pueden agregar postres al carrito.", "error");
        } else if (status === 404) {
            const loaded = await loadProduct();
            if (loaded) {
                feedback(cartFeedback, "El postre o la presentación seleccionada ya no está disponible.", "warning");
            }
        } else if (status === 409) {
            const loaded = await loadProduct();
            if (loaded) {
                feedback(
                    cartFeedback,
                    "No se pudo agregar al carrito. Verifica la disponibilidad acumulada de ingredientes, que la presentación siga disponible y que tu carrito no esté bloqueado por un pedido pendiente.",
                    "warning"
                );
            }
        } else if (status === 0) {
            feedback(cartFeedback, error.message, "error");
        } else {
            feedback(cartFeedback, "No se pudo agregar la presentación al carrito. Intenta de nuevo más tarde.", "error");
        }
    } finally {
        if (!redirecting) {
            submitting = false;
            updateVariant();
            if (focusQuantity && !quantityField.hidden && !quantity.disabled) {
                quantity.focus();
            }
        }
    }
}

renderStoreHeader(document.querySelector("#store-header"));
renderStoreFooter(document.querySelector("#store-footer"));

if (!/^[1-9]\d{0,18}$/u.test(id ?? "") || BigInt(id) > 9223372036854775807n) {
    feedback(loadFeedback, "Selecciona un postre válido desde el catálogo.", "error");
} else {
    const returnTo = appPath(`/pages/product.html?id=${id}`);
    loginLink.href = `${appPath("/pages/login.html")}?${new URLSearchParams({ returnTo })}`;
    retryButton.addEventListener("click", () => void loadProduct());
    select.addEventListener("change", () => {
        quantity.value = "1";
        quantity.removeAttribute("aria-invalid");
        feedback(cartFeedback, "");
        updateVariant();
    });
    quantity.addEventListener("input", () => {
        quantity.removeAttribute("aria-invalid");
    });
    form.addEventListener("submit", addToCart);
    submitReady = true;
    void loadProduct();
}
