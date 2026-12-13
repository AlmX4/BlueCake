import { request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, formatCop } from "../common/utils.js";

const ADMIN_REQUEST = { authenticated: true };
const PRODUCT_ID = new URLSearchParams(window.location.search).get("productId");
const heading = document.querySelector("main h1");
const form = document.querySelector("#variant-form");
const editor = document.querySelector("#variant-editor");
const list = document.querySelector("#variant-list");
const fields = document.querySelector("#variant-fields");
const sizeInput = document.querySelector("#variant-size");
const flavorInput = document.querySelector("#variant-flavor");
const priceInput = document.querySelector("#variant-price");
const formTitle = document.querySelector("#variant-form-title");
const saveButton = document.querySelector("#save-variant");
const cancelButton = document.querySelector("#cancel-edit");
const reloadButton = document.querySelector("#reload-variants");
const listStatus = document.querySelector("#variant-list-status");
const table = document.querySelector("#variant-table");
const rows = document.querySelector("#variant-rows");
const feedback = document.querySelector("#variant-feedback");

let product = null;
let variants = [];
let editingId = null;
let busy = false;

function showFeedback(message, type) {
    feedback.textContent = message;
    feedback.className = `message message--${type}`;
    feedback.hidden = false;
}

function setBusy(value) {
    busy = value;
    fields.disabled = busy || !product;
    reloadButton.disabled = busy;
    for (const button of rows.querySelectorAll("button")) {
        button.disabled = busy;
    }
}

async function runAction(action) {
    if (busy) {
        return;
    }
    feedback.hidden = true;
    setBusy(true);

    try {
        await action();
    } catch (error) {
        const messages = {
            0: "No se pudo conectar. Intenta de nuevo.",
            400: "Revisa el tamaño, el sabor y el precio.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta acción requiere una cuenta de administrador.",
            404: "El producto o la variante ya no existe.",
            409: "Ya existe una variante con ese tamaño y sabor para este producto."
        };
        showFeedback(messages[error.status] ?? "No se pudo completar la operación.", "error");
    } finally {
        setBusy(false);
    }
}

function setFormMode(variant = null) {
    editingId = variant?.id ?? null;
    sizeInput.value = variant?.size ?? "";
    flavorInput.value = variant?.flavor ?? "";
    priceInput.value = variant?.price ?? "";
    priceInput.setCustomValidity("");
    formTitle.textContent = variant ? "Editar variante" : "Crear variante";
    saveButton.textContent = variant ? "Guardar cambios" : "Crear variante";
    cancelButton.hidden = !variant;
}

function actionButton(label, variant, action) {
    const button = document.createElement("button");
    button.className = "button button--secondary";
    button.type = "button";
    button.textContent = label;
    button.setAttribute("aria-label", `${label} ${variant.size}, ${variant.flavor}`);
    button.disabled = busy;
    button.addEventListener("click", action);
    return button;
}

function recipeLink(variant) {
    const link = document.createElement("a");
    link.className = "button button--secondary";
    link.href = `${appPath("/admin/recipe.html")}?variantId=${encodeURIComponent(String(variant.id))}`;
    link.textContent = "Receta";
    link.setAttribute("aria-label", `Configurar receta de ${variant.size}, ${variant.flavor}`);
    return link;
}

function renderVariants() {
    rows.replaceChildren();
    for (const variant of variants) {
        const row = rows.insertRow();
        row.insertCell().textContent = variant.size;
        row.insertCell().textContent = variant.flavor;
        row.insertCell().textContent = formatCop(variant.price);
        row.insertCell().textContent = variant.active ? "Activa" : "Inactiva";
        row.insertCell().textContent = variant.available
            ? `${variant.availableQuantity} disponibles`
            : "No disponible";
        row.insertCell().append(
            actionButton("Editar", variant, () => {
                setFormMode(variant);
                feedback.hidden = true;
                sizeInput.focus();
            }),
            " ",
            actionButton(variant.active ? "Desactivar" : "Activar", variant, () => toggleVariant(variant)),
            " ",
            recipeLink(variant)
        );
    }
    table.hidden = variants.length === 0;
    listStatus.textContent = variants.length ? "" : "Este producto aún no tiene variantes.";
}

async function loadVariants() {
    [product, variants] = await Promise.all([
        request(`/admin/products/${PRODUCT_ID}`, ADMIN_REQUEST),
        request(`/admin/products/${PRODUCT_ID}/variants`, ADMIN_REQUEST)
    ]);
    heading.textContent = `Variantes de ${product.name}`;
    const selected = variants.find(({ id }) => id === editingId);
    if (editingId !== null) {
        setFormMode(selected);
    }
    editor.hidden = false;
    list.hidden = false;
    renderVariants();
}

function updateList(variant) {
    variants = [...variants.filter(({ id }) => id !== variant.id), variant].sort((a, b) => a.id - b.id);
    renderVariants();
}

function toggleVariant(variant) {
    return runAction(async () => {
        const active = !variant.active;
        const updated = await request(`/admin/variants/${variant.id}/status`, {
            ...ADMIN_REQUEST,
            method: "PATCH",
            body: { active }
        });
        updateList(updated);
        showFeedback(active ? "Variante activada." : "Variante desactivada.", "success");
    });
}

function saveVariant(event) {
    event.preventDefault();
    if (busy) {
        return;
    }

    const size = sizeInput.value.trim();
    const flavor = flavorInput.value.trim();
    const priceText = priceInput.value.trim().replace(",", ".");
    if (!size || !flavor) {
        showFeedback("Ingresa el tamaño y el sabor.", "error");
        (size ? flavorInput : sizeInput).focus();
        return;
    }
    if (!/^\d{1,10}(?:\.\d{1,2})?$/u.test(priceText) || Number(priceText) <= 0) {
        priceInput.setCustomValidity("Ingresa un precio positivo con hasta dos decimales.");
        priceInput.reportValidity();
        return;
    }

    const id = editingId;
    void runAction(async () => {
        const path = id === null ? `/admin/products/${PRODUCT_ID}/variants` : `/admin/variants/${id}`;
        const variant = await request(path, {
            ...ADMIN_REQUEST,
            method: id === null ? "POST" : "PUT",
            body: { size, flavor, price: Number(priceText) }
        });
        updateList(variant);
        setFormMode();
        showFeedback(id === null ? "Variante creada." : "Variante actualizada.", "success");
    });
}

if (requireRole("ADMIN")) {
    renderAdminLayout(document.querySelector("#admin-header"), document.querySelector("#admin-sidebar"));
    document.querySelector("#variant-management").hidden = false;

    if (!/^[1-9]\d{0,18}$/u.test(PRODUCT_ID ?? "") || BigInt(PRODUCT_ID) > 9223372036854775807n) {
        reloadButton.hidden = true;
        showFeedback("Selecciona un producto válido desde el listado de productos.", "error");
    } else {
        reloadButton.addEventListener("click", () => runAction(loadVariants));
        cancelButton.addEventListener("click", () => {
            setFormMode();
            feedback.hidden = true;
            sizeInput.focus();
        });
        priceInput.addEventListener("input", () => priceInput.setCustomValidity(""));
        form.addEventListener("submit", saveVariant);
        void runAction(loadVariants);
    }
} else {
    document.querySelector("#access-error").hidden = false;
}
