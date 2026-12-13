import { request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const PRODUCTS_PATH = "/admin/products";
const ADMIN_REQUEST = { authenticated: true };
const form = document.querySelector("#product-form");
const fields = document.querySelector("#product-fields");
const nameInput = document.querySelector("#product-name");
const descriptionInput = document.querySelector("#product-description");
const categorySelect = document.querySelector("#product-category");
const imageInput = document.querySelector("#product-image");
const formTitle = document.querySelector("#product-form-title");
const saveButton = document.querySelector("#save-product");
const cancelButton = document.querySelector("#cancel-edit");
const reloadButton = document.querySelector("#reload-products");
const categoryNotice = document.querySelector("#category-notice");
const searchInput = document.querySelector("#product-search");
const listStatus = document.querySelector("#product-list-status");
const table = document.querySelector("#product-table");
const rows = document.querySelector("#product-rows");
const feedback = document.querySelector("#product-feedback");
const nameCollator = new Intl.Collator("es-CO");

let products = [];
let categories = [];
let editingId = null;
let busy = false;
let loaded = false;

function showFeedback(message, type) {
    feedback.textContent = message;
    feedback.className = `message message--${type}`;
    feedback.hidden = false;
}

function imageLink(url) {
    const link = document.createElement("a");
    link.textContent = "Ver imagen";
    link.href = url;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    return link;
}

function isImageUrl(value) {
    if (!/^https?:\/\//i.test(value) || /\s/u.test(value)) {
        return false;
    }

    try {
        return Boolean(new URL(value).hostname);
    } catch {
        return false;
    }
}

function actionButton(label, product, action) {
    const button = document.createElement("button");
    button.className = "button button--secondary";
    button.type = "button";
    button.textContent = label;
    button.setAttribute("aria-label", `${label} ${product.name}`);
    button.disabled = busy;
    button.addEventListener("click", action);
    return button;
}

function setBusy(value) {
    busy = value;
    fields.disabled = busy || categories.length === 0;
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
            400: "Revisa el nombre, la descripción, la categoría y la URL.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta acción requiere una cuenta de administrador.",
            404: "El producto o la categoría ya no existe. Recarga la lista."
        };
        showFeedback(messages[error.status] ?? "No se pudo completar la operación.", "error");
    } finally {
        setBusy(false);
    }
}

function setFormMode(product = null) {
    editingId = product?.id ?? null;
    nameInput.value = product?.name ?? "";
    descriptionInput.value = product?.description ?? "";
    categorySelect.value = String(product?.categoryId ?? "");
    imageInput.value = product?.imageUrl ?? "";
    imageInput.setCustomValidity("");
    formTitle.textContent = product ? "Editar producto" : "Crear producto";
    saveButton.textContent = product ? "Guardar cambios" : "Crear producto";
    cancelButton.hidden = !product;
}

function renderProducts() {
    const query = searchInput.value.trim().toLocaleLowerCase("es-CO");
    const visible = products.filter(({ name }) => name.toLocaleLowerCase("es-CO").includes(query))
        .sort((a, b) => nameCollator.compare(a.name, b.name) || a.id - b.id);
    rows.replaceChildren();

    for (const product of visible) {
        const row = rows.insertRow();
        row.insertCell().textContent = product.name;
        row.insertCell().textContent = product.description;
        row.insertCell().textContent = product.categoryName;
        row.insertCell().append(isImageUrl(product.imageUrl) ? imageLink(product.imageUrl) : "—");
        row.insertCell().textContent = product.active ? "Activo" : "Inactivo";
        const variantsLink = document.createElement("a");
        variantsLink.className = "button button--secondary";
        variantsLink.href = appPath(`/admin/variants.html?productId=${product.id}`);
        variantsLink.textContent = "Variantes";
        variantsLink.setAttribute("aria-label", `Variantes de ${product.name}`);

        row.insertCell().append(
            variantsLink,
            " ",
            actionButton("Editar", product, () => editProduct(product.id)),
            " ",
            actionButton(product.active ? "Desactivar" : "Activar", product, () => toggleProduct(product))
        );
    }

    table.hidden = visible.length === 0;
    listStatus.textContent = !loaded || visible.length ? ""
        : products.length ? "No hay productos con ese nombre." : "No hay productos registrados.";
}

async function loadProducts() {
    listStatus.textContent = "Cargando productos…";
    try {
        [categories, products] = await Promise.all([request("/categories"), request(PRODUCTS_PATH, ADMIN_REQUEST)]);
        const selectedId = categorySelect.value;
        categorySelect.replaceChildren(new Option("Selecciona una categoría", ""));
        for (const category of categories) {
            categorySelect.add(new Option(category.name, String(category.id)));
        }
        categorySelect.value = selectedId;
        categoryNotice.hidden = categories.length > 0;
        loaded = true;
        renderProducts();
    } catch (error) {
        listStatus.textContent = "";
        throw error;
    }
}

function upsertProduct(product) {
    products = [...products.filter(({ id }) => id !== product.id), product];
    renderProducts();
}

async function editProduct(id) {
    await runAction(async () => {
        const product = await request(`${PRODUCTS_PATH}/${id}`, ADMIN_REQUEST);
        if (!categories.some((category) => category.id === product.categoryId)) {
            await loadProducts();
        }
        setFormMode(product);
    });
    if (editingId === id) {
        nameInput.focus();
    }
}

function toggleProduct(product) {
    const active = !product.active;
    return runAction(async () => {
        const updated = await request(`${PRODUCTS_PATH}/${product.id}/status`, {
            ...ADMIN_REQUEST,
            method: "PATCH",
            body: { active }
        });
        upsertProduct(updated);
        showFeedback(active ? "Producto activado." : "Producto desactivado.", "success");
    });
}

function saveProduct(event) {
    event.preventDefault();
    if (busy) {
        return;
    }

    const name = nameInput.value.trim();
    const description = descriptionInput.value.trim();
    const imageUrl = imageInput.value.trim();
    if (!name || !description) {
        showFeedback("Ingresa el nombre y la descripción del producto.", "error");
        (name ? descriptionInput : nameInput).focus();
        return;
    }
    if (!isImageUrl(imageUrl)) {
        imageInput.setCustomValidity("Ingresa una URL válida que empiece por http:// o https://.");
        imageInput.reportValidity();
        return;
    }

    const id = editingId;
    const categoryId = Number(categorySelect.value);
    void runAction(async () => {
        const product = await request(id === null ? PRODUCTS_PATH : `${PRODUCTS_PATH}/${id}`, {
            ...ADMIN_REQUEST,
            method: id === null ? "POST" : "PUT",
            body: { categoryId, name, description, imageUrl }
        });
        upsertProduct(product);
        setFormMode();
        showFeedback(id === null ? "Producto creado." : "Producto actualizado.", "success");
    });
}

if (requireRole("ADMIN")) {
    renderAdminLayout(document.querySelector("#admin-header"), document.querySelector("#admin-sidebar"));
    document.querySelector("#product-management").hidden = false;
    searchInput.addEventListener("input", renderProducts);
    imageInput.addEventListener("input", () => imageInput.setCustomValidity(""));
    reloadButton.addEventListener("click", () => runAction(loadProducts));
    cancelButton.addEventListener("click", () => {
        setFormMode();
        feedback.hidden = true;
        nameInput.focus();
    });
    form.addEventListener("submit", saveProduct);
    void runAction(loadProducts);
} else {
    document.querySelector("#access-error").hidden = false;
}
