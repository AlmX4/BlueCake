import { request } from "../common/api.js";
import { getSession } from "../common/auth.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop, isPositiveInteger } from "../common/utils.js";
import { createProductImage } from "./product-image.js";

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

function feedback(element, text, type = "") {
    element.textContent = text;
    element.className = type ? `message message--${type}` : "message";
    element.hidden = !text;
}

function selectedVariant() {
    return variants.find(variant => String(variant.id) === select.value);
}

function updateVariant() {
    const variant = selectedVariant();
    const available = variant?.available === true && variant.availableQuantity > 0;
    const role = getSession()?.user.role;
    price.hidden = !variant;
    price.textContent = variant ? formatCop(variant.price) : "";
    availability.textContent = variant
        ? (available ? `Disponibles para preparar: ${variant.availableQuantity}` : "No disponible")
        : "Este postre aún no tiene presentaciones disponibles.";

    const canBuy = role === "CLIENT" && available;
    quantityField.hidden = !canBuy;
    quantity.disabled = submitting || !canBuy;
    quantity.max = available ? String(variant.availableQuantity) : "1";
    if (Number(quantity.value) > Number(quantity.max)) {
        quantity.value = "1";
    }
    addButton.hidden = role !== "CLIENT" || !variant;
    addButton.disabled = submitting || !canBuy;
    loginLink.hidden = Boolean(role) || !available;
    select.disabled = submitting || !variant;
}

function renderProduct(product) {
    name.textContent = product.name;
    category.textContent = product.categoryName;
    description.textContent = product.description;
    image.replaceChildren(createProductImage(product));

    const previousSelection = select.value;
    variants = product.variants;
    select.replaceChildren();
    for (const variant of variants) {
        const suffix = variant.available ? "" : " (no disponible)";
        select.add(new Option(`${variant.size} · ${variant.flavor}${suffix}`, String(variant.id)));
    }
    const preferred = variants.find(variant => String(variant.id) === previousSelection)
        ?? variants.find(variant => variant.available) ?? variants[0];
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
    } catch (error) {
        variants = [];
        article.hidden = true;
        if (error.status === 404) {
            feedback(loadFeedback, "Este postre ya no está disponible en el catálogo.", "warning");
        } else {
            feedback(loadFeedback, "No se pudo cargar el postre. Intenta de nuevo.", "error");
            retryButton.hidden = false;
        }
    }
}

async function addToCart(event) {
    event.preventDefault();
    if (submitting || getSession()?.user.role !== "CLIENT") {
        return;
    }

    const variant = selectedVariant();
    if (!variant?.available || variant.availableQuantity <= 0) {
        feedback(cartFeedback, "Selecciona una presentación disponible.", "warning");
        return;
    }
    if (!isPositiveInteger(quantity.value) || Number(quantity.value) > variant.availableQuantity) {
        feedback(cartFeedback, "Ingresa una cantidad dentro de la disponibilidad indicada.", "error");
        quantity.focus();
        return;
    }

    submitting = true;
    feedback(cartFeedback, "");
    updateVariant();
    try {
        await request("/cart/items", {
            method: "POST",
            authenticated: true,
            body: { variantId: variant.id, quantity: Number(quantity.value) }
        });
        feedback(cartFeedback, "Presentación agregada al carrito.", "success");
    } catch (error) {
        if (error.status === 409) {
            await loadProduct();
            feedback(cartFeedback, "No se pudo agregar. Revisa la disponibilidad y el estado de tu carrito.", "warning");
        } else if (error.status !== 401) {
            feedback(cartFeedback, "No se pudo agregar la presentación al carrito. Intenta de nuevo.", "error");
        }
    } finally {
        submitting = false;
        updateVariant();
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
        feedback(cartFeedback, "");
        updateVariant();
    });
    form.addEventListener("submit", addToCart);
    void loadProduct();
}
