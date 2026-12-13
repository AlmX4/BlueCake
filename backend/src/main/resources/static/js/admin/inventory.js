import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, isPositiveDecimal, isPositiveInteger } from "../common/utils.js";

const UNIT_LABELS = new Map([
    ["GRAM", "Gramos"],
    ["MILLILITER", "Mililitros"],
    ["UNIT", "Unidades"]
]);

const REASONS_BY_TYPE = new Map([
    ["IN", [["RESTOCK", "Reposición"], ["ADJUSTMENT", "Ajuste"]]],
    ["OUT", [["ADJUSTMENT", "Ajuste"], ["WASTE", "Pérdida o desperdicio"]]]
]);

const NUMBER_FORMAT = new Intl.NumberFormat("es-CO", {
    minimumFractionDigits: 0,
    maximumFractionDigits: 3
});

const header = document.getElementById("admin-header");
const sidebar = document.getElementById("admin-sidebar");
const accessMessage = document.getElementById("access-message");
const content = document.getElementById("inventory-content");
const form = document.getElementById("movement-form");
const formMessage = document.getElementById("form-message");
const ingredientSelect = document.getElementById("movement-ingredient");
const ingredientHint = document.getElementById("ingredient-hint");
const typeSelect = document.getElementById("movement-type");
const reasonSelect = document.getElementById("movement-reason");
const quantityInput = document.getElementById("movement-quantity");
const quantityHint = document.getElementById("quantity-hint");
const descriptionInput = document.getElementById("movement-description");
const submitButton = document.getElementById("submit-button");
const listMessage = document.getElementById("list-message");
const tableBody = document.getElementById("ingredients-body");

let ingredients = [];
let requestedIngredientId = readRequestedIngredientId();
let submitting = false;

function readRequestedIngredientId() {
    const value = new URLSearchParams(window.location.search).get("ingredientId");
    return value && /^\d+$/u.test(value) ? value : null;
}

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

function unitLabel(ingredient) {
    return UNIT_LABELS.get(ingredient.unitOfMeasure) ?? ingredient.unitOfMeasure;
}

function selectedIngredient() {
    return ingredients.find((ingredient) => String(ingredient.id) === ingredientSelect.value) ?? null;
}

function renderReasons() {
    const previous = reasonSelect.value;
    const reasons = REASONS_BY_TYPE.get(typeSelect.value) ?? [];
    reasonSelect.replaceChildren();

    for (const [value, label] of reasons) {
        const option = document.createElement("option");
        option.value = value;
        option.textContent = label;
        reasonSelect.append(option);
    }

    if (reasons.some(([value]) => value === previous)) {
        reasonSelect.value = previous;
    }
}

function updateIngredientHint() {
    const ingredient = selectedIngredient();
    if (!ingredient) {
        ingredientHint.textContent = "Stock actual del ingrediente seleccionado.";
        quantityHint.textContent = "Selecciona un ingrediente para validar la cantidad.";
        return;
    }

    ingredientHint.textContent = `Stock actual: ${formatStock(ingredient.stock)} ${unitLabel(ingredient).toLowerCase()}.`;
    quantityHint.textContent = ingredient.unitOfMeasure === "UNIT"
        ? "Esta unidad solo admite cantidades enteras positivas."
        : "Cantidad positiva con hasta 3 decimales.";
}

function renderIngredientOptions() {
    const previous = ingredientSelect.value || requestedIngredientId;
    ingredientSelect.replaceChildren();

    const placeholder = document.createElement("option");
    placeholder.value = "";
    placeholder.textContent = "Selecciona un ingrediente";
    ingredientSelect.append(placeholder);

    for (const ingredient of ingredients) {
        const option = document.createElement("option");
        option.value = String(ingredient.id);
        option.textContent = `${ingredient.name} (${unitLabel(ingredient)})`;
        ingredientSelect.append(option);
    }

    if (previous && ingredients.some((ingredient) => String(ingredient.id) === previous)) {
        ingredientSelect.value = previous;
    }
    requestedIngredientId = null;
    updateIngredientHint();
}

function createActionButton(label, onClick) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "button button--secondary";
    button.textContent = label;
    button.addEventListener("click", onClick);
    return button;
}

function selectForMovement(ingredient) {
    ingredientSelect.value = String(ingredient.id);
    updateIngredientHint();
    hideMessage(formMessage);
    quantityInput.focus();
}

function renderIngredients() {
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
        unitCell.textContent = unitLabel(ingredient);

        const stockCell = document.createElement("td");
        stockCell.textContent = formatStock(ingredient.stock);

        const statusCell = document.createElement("td");
        statusCell.textContent = ingredient.active ? "Activo" : "Inactivo";

        const actionsCell = document.createElement("td");
        actionsCell.append(createActionButton("Movimiento", () => selectForMovement(ingredient)));

        row.append(nameCell, unitCell, stockCell, statusCell, actionsCell);
        tableBody.append(row);
    }
}

async function loadIngredients() {
    showMessage(listMessage, "Cargando ingredientes...");
    try {
        const data = await request("/admin/ingredients", { authenticated: true });
        ingredients = Array.isArray(data) ? data : [];
        renderIngredientOptions();
        renderIngredients();
    } catch (error) {
        const text = error instanceof ApiError ? error.message : "No fue posible cargar los ingredientes.";
        showMessage(listMessage, text, "error");
    }
}

function markInvalid(element, invalid) {
    if (invalid) {
        element.setAttribute("aria-invalid", "true");
    } else {
        element.removeAttribute("aria-invalid");
    }
}

function validateForm() {
    const ingredient = selectedIngredient();
    const type = typeSelect.value;
    const allowedReasons = REASONS_BY_TYPE.get(type) ?? [];
    const reason = reasonSelect.value;
    const quantity = quantityInput.value.trim();
    const description = descriptionInput.value.trim();

    let valid = true;
    let errorMessage = "Revisa los campos marcados.";

    markInvalid(ingredientSelect, !ingredient);
    if (!ingredient) {
        valid = false;
        errorMessage = "Selecciona un ingrediente.";
    }

    const validType = REASONS_BY_TYPE.has(type);
    markInvalid(typeSelect, !validType);
    const validReason = allowedReasons.some(([value]) => value === reason);
    markInvalid(reasonSelect, !validReason);
    if (valid && !validReason) {
        valid = false;
        errorMessage = "Selecciona un motivo válido para el tipo de movimiento.";
    }

    const validQuantity = ingredient
        ? (ingredient.unitOfMeasure === "UNIT"
            ? isPositiveInteger(quantity)
            : isPositiveDecimal(quantity, 3))
        : false;
    markInvalid(quantityInput, !validQuantity);
    if (valid && !validQuantity) {
        valid = false;
        errorMessage = ingredient?.unitOfMeasure === "UNIT"
            ? "La cantidad debe ser un número entero positivo."
            : "La cantidad debe ser un número positivo con hasta 3 decimales.";
    }

    const validDescription = description.length > 0 && description.length <= 255;
    markInvalid(descriptionInput, !validDescription);
    if (valid && !validDescription) {
        valid = false;
        errorMessage = "La descripción es obligatoria y admite máximo 255 caracteres.";
    }

    if (!valid) {
        showMessage(formMessage, errorMessage, "error");
        return null;
    }

    return {
        ingredientId: ingredient.id,
        type,
        reason,
        quantity: Number(quantity),
        description
    };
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
    form.setAttribute("aria-busy", "true");
    try {
        const movement = await request("/admin/inventory/ingredient-movements", {
            method: "POST",
            body: payload,
            authenticated: true
        });
        const movementLabel = movement.type === "IN" ? "Entrada" : "Salida";
        showMessage(
            formMessage,
            `${movementLabel} de ${formatStock(movement.quantity)} registrada correctamente para ${movement.ingredientName}.`,
            "success"
        );
        quantityInput.value = "";
        descriptionInput.value = "";
        markInvalid(quantityInput, false);
        markInvalid(descriptionInput, false);
        await loadIngredients();
    } catch (error) {
        const text = error instanceof ApiError ? error.message : "No fue posible registrar el movimiento.";
        showMessage(formMessage, text, "error");
    } finally {
        submitting = false;
        submitButton.disabled = false;
        form.removeAttribute("aria-busy");
    }
}

function initialize() {
    renderAdminLayout(header, sidebar);

    if (!requireRole("ADMIN")) {
        const link = document.createElement("a");
        link.href = appPath("/");
        link.textContent = "Volver al catálogo";
        accessMessage.replaceChildren("No tienes permiso para gestionar el inventario. ", link);
        accessMessage.hidden = false;
        return;
    }

    content.hidden = false;
    renderReasons();
    form.addEventListener("submit", handleSubmit);
    typeSelect.addEventListener("change", renderReasons);
    ingredientSelect.addEventListener("change", updateIngredientHint);
    quantityInput.addEventListener("input", () => markInvalid(quantityInput, false));
    descriptionInput.addEventListener("input", () => markInvalid(descriptionInput, false));

    loadIngredients();
}

initialize();
