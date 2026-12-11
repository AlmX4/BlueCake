import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath } from "../common/utils.js";

const UNIT_LABELS = new Map([
    ["GRAM", "Gramos"],
    ["MILLILITER", "Mililitros"],
    ["UNIT", "Unidades"]
]);

const NUMBER_FORMAT = new Intl.NumberFormat("es-CO", {
    minimumFractionDigits: 0,
    maximumFractionDigits: 3
});

const header = document.getElementById("admin-header");
const sidebar = document.getElementById("admin-sidebar");
const accessMessage = document.getElementById("access-message");
const content = document.getElementById("ingredients-content");
const form = document.getElementById("ingredient-form");
const formTitle = document.getElementById("form-title");
const formMessage = document.getElementById("form-message");
const nameInput = document.getElementById("ingredient-name");
const unitSelect = document.getElementById("ingredient-unit");
const submitButton = document.getElementById("submit-button");
const cancelEditButton = document.getElementById("cancel-edit");
const listMessage = document.getElementById("list-message");
const tableBody = document.getElementById("ingredients-body");

let editingId = null;
let submitting = false;

function showMessage(element, text, variant = "") {
    element.textContent = text;
    element.className = variant ? `message message--${variant}` : "message";
    element.hidden = false;
}

function hideMessage(element) {
    element.hidden = true;
    element.textContent = "";
}

function formatStock(stock) {
    return Number.isFinite(stock) ? NUMBER_FORMAT.format(stock) : "0";
}

function resetForm() {
    editingId = null;
    formTitle.textContent = "Nuevo ingrediente";
    submitButton.textContent = "Crear ingrediente";
    cancelEditButton.hidden = true;
    form.reset();
    nameInput.removeAttribute("aria-invalid");
    unitSelect.removeAttribute("aria-invalid");
}

function startEdit(ingredient) {
    editingId = ingredient.id;
    formTitle.textContent = "Editar ingrediente";
    submitButton.textContent = "Guardar cambios";
    cancelEditButton.hidden = false;
    nameInput.value = ingredient.name;
    unitSelect.value = ingredient.unitOfMeasure;
    hideMessage(formMessage);
    nameInput.focus();
}

function createActionButton(label, onClick, secondary = false) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = secondary ? "button button--secondary" : "button";
    button.textContent = label;
    button.addEventListener("click", onClick);
    return button;
}

function renderIngredients(ingredients) {
    tableBody.replaceChildren();
    if (!ingredients.length) {
        showMessage(listMessage, "No hay ingredientes registrados.");
        return;
    }

    hideMessage(listMessage);
    for (const ingredient of ingredients) {
        const row = document.createElement("tr");

        const nameCell = document.createElement("td");
        nameCell.textContent = ingredient.name;

        const unitCell = document.createElement("td");
        unitCell.textContent = UNIT_LABELS.get(ingredient.unitOfMeasure) ?? ingredient.unitOfMeasure;

        const stockCell = document.createElement("td");
        stockCell.textContent = formatStock(ingredient.stock);

        const statusCell = document.createElement("td");
        statusCell.textContent = ingredient.active ? "Activo" : "Inactivo";

        const actionsCell = document.createElement("td");
        const editButton = createActionButton("Editar", () => startEdit(ingredient), true);
        const toggleButton = createActionButton(
            ingredient.active ? "Desactivar" : "Activar",
            () => toggleStatus(ingredient, toggleButton),
            true
        );

        const movementLink = document.createElement("a");
        movementLink.className = "button button--secondary";
        movementLink.href = `${appPath("/admin/inventory.html")}?ingredientId=${encodeURIComponent(String(ingredient.id))}`;
        movementLink.textContent = "Movimiento";

        actionsCell.append(editButton, " ", toggleButton, " ", movementLink);
        row.append(nameCell, unitCell, stockCell, statusCell, actionsCell);
        tableBody.append(row);
    }
}

async function loadIngredients() {
    showMessage(listMessage, "Cargando ingredientes...");
    try {
        const ingredients = await request("/admin/ingredients", { authenticated: true });
        renderIngredients(ingredients);
    } catch (error) {
        const text = error instanceof ApiError ? error.message : "No fue posible cargar los ingredientes.";
        showMessage(listMessage, text, "error");
    }
}

async function toggleStatus(ingredient, button) {
    hideMessage(formMessage);
    button.disabled = true;
    try {
        await request(`/admin/ingredients/${ingredient.id}/status`, {
            method: "PATCH",
            body: { active: !ingredient.active },
            authenticated: true
        });
        showMessage(
            formMessage,
            `Ingrediente ${!ingredient.active ? "activado" : "desactivado"} correctamente.`,
            "success"
        );
        await loadIngredients();
    } catch (error) {
        const text = error instanceof ApiError ? error.message : "No fue posible actualizar el estado.";
        showMessage(formMessage, text, "error");
    } finally {
        button.disabled = false;
    }
}

function validateForm() {
    const name = nameInput.value.trim();
    const unitOfMeasure = unitSelect.value;
    let valid = true;

    if (!name || name.length > 100) {
        nameInput.setAttribute("aria-invalid", "true");
        valid = false;
    } else {
        nameInput.removeAttribute("aria-invalid");
    }

    if (!UNIT_LABELS.has(unitOfMeasure)) {
        unitSelect.setAttribute("aria-invalid", "true");
        valid = false;
    } else {
        unitSelect.removeAttribute("aria-invalid");
    }

    if (!valid) {
        showMessage(formMessage, "Ingresa un nombre válido (máx. 100 caracteres) y selecciona una unidad.", "error");
        return null;
    }

    return { name, unitOfMeasure };
}

async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) {
        return;
    }

    hideMessage(formMessage);
    const payload = validateForm();
    if (!payload) {
        return;
    }

    submitting = true;
    submitButton.disabled = true;
    try {
        const isEditing = editingId !== null;
        await request(isEditing ? `/admin/ingredients/${editingId}` : "/admin/ingredients", {
            method: isEditing ? "PUT" : "POST",
            body: payload,
            authenticated: true
        });
        resetForm();
        showMessage(
            formMessage,
            isEditing ? "Ingrediente actualizado correctamente." : "Ingrediente creado correctamente.",
            "success"
        );
        await loadIngredients();
    } catch (error) {
        const text = error instanceof ApiError ? error.message : "No fue posible guardar el ingrediente.";
        showMessage(formMessage, text, "error");
    } finally {
        submitting = false;
        submitButton.disabled = false;
    }
}

function initialize() {
    renderAdminLayout(header, sidebar);

    if (!requireRole("ADMIN")) {
        const link = document.createElement("a");
        link.href = appPath("/");
        link.textContent = "Volver al catálogo";
        accessMessage.replaceChildren("No tienes permiso para gestionar ingredientes. ", link);
        accessMessage.hidden = false;
        return;
    }

    content.hidden = false;
    form.addEventListener("submit", handleSubmit);
    cancelEditButton.addEventListener("click", () => {
        resetForm();
        hideMessage(formMessage);
    });

    loadIngredients();
}

initialize();
