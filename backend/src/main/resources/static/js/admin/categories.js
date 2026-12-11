import { request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";

const ADMIN_CATEGORIES = "/admin/categories";
const ADMIN_REQUEST = { authenticated: true };
const form = document.querySelector("#category-form");
const nameInput = document.querySelector("#category-name");
const descriptionInput = document.querySelector("#category-description");
const formHeading = document.querySelector("#form-heading");
const saveButton = document.querySelector("#save-category");
const cancelButton = document.querySelector("#cancel-edit");
const reloadButton = document.querySelector("#reload-categories");
const table = document.querySelector("#category-table");
const rows = document.querySelector("#category-rows");
const listStatus = document.querySelector("#list-status");
const feedback = document.querySelector("#feedback");
const nameCollator = new Intl.Collator("es-CO");

let categories = [];
let editingId = null;
let busy = false;

function showFeedback(message, type) {
    feedback.textContent = message;
    feedback.className = `message message--${type}`;
    feedback.hidden = false;
}

function categoryPath(id) {
    return `${ADMIN_CATEGORIES}/${id}`;
}

function setBusy(value) {
    busy = value;
    for (const control of [nameInput, descriptionInput, saveButton, cancelButton,
        reloadButton, ...rows.querySelectorAll("button")]) {
        control.disabled = value;
    }
}

async function runAction(action, conflictMessage) {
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
            400: "Revisa el nombre y la descripción de la categoría.",
            401: "Tu sesión expiró. Inicia sesión de nuevo.",
            403: "Esta acción requiere una cuenta de administrador.",
            404: "La categoría ya no existe. Recarga la lista.",
            409: conflictMessage
        };
        showFeedback(messages[error.status] ?? "No se pudo completar la operación.", "error");
    } finally {
        setBusy(false);
    }
}

function setFormMode(category = null) {
    editingId = category?.id ?? null;
    nameInput.value = category?.name ?? "";
    descriptionInput.value = category?.description ?? "";
    nameInput.removeAttribute("aria-invalid");
    formHeading.textContent = category ? "Editar categoría" : "Crear categoría";
    saveButton.textContent = category ? "Guardar cambios" : "Crear categoría";
    cancelButton.hidden = !category;
}

function actionButton(label, name, onClick) {
    const button = document.createElement("button");
    button.className = "button button--secondary";
    button.type = "button";
    button.textContent = label;
    button.setAttribute("aria-label", `${label} ${name}`);
    button.addEventListener("click", onClick);
    return button;
}

function renderCategories() {
    const ordered = categories.toSorted((left, right) => nameCollator.compare(left.name, right.name));
    rows.replaceChildren();

    for (const category of ordered) {
        const row = rows.insertRow();
        row.insertCell().textContent = category.name;
        row.insertCell().textContent = category.description ?? "—";
        row.insertCell().append(
            actionButton("Editar", category.name, () => editCategory(category.id)),
            " ",
            actionButton("Eliminar", category.name, () => deleteCategory(category))
        );
    }

    table.hidden = ordered.length === 0;
    listStatus.textContent = table.hidden ? "No hay categorías registradas." : "";
}

async function reloadCategories() {
    listStatus.textContent = "Cargando categorías…";
    try {
        categories = await request("/categories");
        renderCategories();
    } catch (error) {
        listStatus.textContent = "";
        throw error;
    }
}

async function editCategory(id) {
    await runAction(async () => {
        const category = await request(categoryPath(id), ADMIN_REQUEST);
        setFormMode(category);
    });
    if (editingId === id) {
        nameInput.focus();
    }
}

function deleteCategory(category) {
    if (busy || !window.confirm(`¿Eliminar la categoría «${category.name}»?`)) {
        return;
    }

    return runAction(async () => {
        await request(categoryPath(category.id), { ...ADMIN_REQUEST, method: "DELETE" });
        categories = categories.filter(({ id }) => id !== category.id);
        if (editingId === category.id) {
            setFormMode();
        }
        renderCategories();
        showFeedback("Categoría eliminada.", "success");
    }, "La categoría tiene productos asociados y no se puede eliminar.");
}

if (requireRole("ADMIN")) {
    renderAdminLayout(document.querySelector("#admin-header"), document.querySelector("#admin-sidebar"));
    document.querySelector("#category-management").hidden = false;

    reloadButton.addEventListener("click", () => runAction(reloadCategories));
    cancelButton.addEventListener("click", () => {
        setFormMode();
        feedback.hidden = true;
        nameInput.focus();
    });
    nameInput.addEventListener("input", () => nameInput.removeAttribute("aria-invalid"));

    form.addEventListener("submit", (event) => {
        event.preventDefault();
        if (busy) {
            return;
        }

        const name = nameInput.value.trim();
        if (!name) {
            nameInput.setAttribute("aria-invalid", "true");
            showFeedback("Ingresa el nombre de la categoría.", "error");
            nameInput.focus();
            return;
        }

        const id = editingId;
        const description = descriptionInput.value.trim() || null;
        void runAction(async () => {
            const category = await request(id === null ? ADMIN_CATEGORIES : categoryPath(id), {
                ...ADMIN_REQUEST,
                method: id === null ? "POST" : "PUT",
                body: { name, description }
            });
            categories = [...categories.filter((entry) => entry.id !== category.id), category];
            setFormMode();
            renderCategories();
            showFeedback(id === null ? "Categoría creada." : "Categoría actualizada.", "success");
        }, "Ya existe una categoría con ese nombre.");
    });

    void runAction(reloadCategories);
} else {
    document.querySelector("#access-error").hidden = false;
}
