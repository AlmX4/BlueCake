import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, isPositiveDecimal, isPositiveInteger } from "../common/utils.js";

const ADMIN_REQUEST = { authenticated: true };
const UNIT_LABELS = new Map([
    ["GRAM", "Gramos"],
    ["MILLILITER", "Mililitros"],
    ["UNIT", "Unidades"]
]);
const QUANTITY_FORMAT = new Intl.NumberFormat("es-CO", {
    minimumFractionDigits: 0,
    maximumFractionDigits: 3
});

const variantIdParam = new URLSearchParams(window.location.search).get("variantId");
const header = document.getElementById("admin-header");
const sidebar = document.getElementById("admin-sidebar");
const accessMessage = document.getElementById("access-message");
const content = document.getElementById("recipe-content");
const variantLabel = document.getElementById("variant-label");
const feedback = document.getElementById("recipe-feedback");
const warning = document.getElementById("recipe-warning");
const form = document.getElementById("recipe-form");
const fields = document.getElementById("recipe-fields");
const formTitle = document.getElementById("recipe-form-title");
const ingredientSelect = document.getElementById("recipe-ingredient");
const quantityInput = document.getElementById("recipe-quantity");
const quantityHint = document.getElementById("quantity-hint");
const saveButton = document.getElementById("save-recipe");
const cancelButton = document.getElementById("cancel-edit");
const reloadButton = document.getElementById("reload-recipe");
const emptyMessage = document.getElementById("recipe-empty");
const table = document.getElementById("recipe-table");
const rows = document.getElementById("recipe-rows");

let variantId = null;
let ingredients = [];
let recipe = [];
let editingDetailId = null;
let busy = false;

function isValidVariantId(value) {
    return /^[1-9]\d{0,18}$/u.test(value ?? "")
        && BigInt(value) <= 9223372036854775807n;
}

function showFeedback(message, type = "") {
    feedback.textContent = message;
    feedback.className = type ? `message message--${type}` : "message";
    feedback.hidden = false;
}

function hideFeedback() {
    feedback.hidden = true;
    feedback.textContent = "";
}

function showAccessDenied(message) {
    const link = document.createElement("a");
    link.href = appPath("/");
    link.textContent = "Volver al catálogo";
    accessMessage.replaceChildren(`${message} `, link);
    accessMessage.hidden = false;
}

function unitLabel(unitOfMeasure) {
    return UNIT_LABELS.get(unitOfMeasure) ?? unitOfMeasure;
}

function formatQuantity(quantity) {
    return Number.isFinite(quantity) ? QUANTITY_FORMAT.format(quantity) : "—";
}

function ingredientById(id) {
    return ingredients.find((ingredient) => String(ingredient.id) === String(id)) ?? null;
}

function detailBeingEdited() {
    return recipe.find((detail) => detail.id === editingDetailId) ?? null;
}

function availableIngredients() {
    const used = new Set(recipe.map((detail) => detail.ingredientId));
    return ingredients.filter((ingredient) => ingredient.active && !used.has(ingredient.id));
}

function updateQuantityHint() {
    const detail = detailBeingEdited();
    const ingredient = detail
        ? ingredientById(detail.ingredientId)
        : ingredientById(ingredientSelect.value);

    if (!ingredient) {
        quantityHint.textContent = "Cantidad positiva según la unidad del ingrediente.";
    } else if (ingredient.unitOfMeasure === "UNIT") {
        quantityHint.textContent = "Esta unidad solo admite cantidades enteras positivas.";
    } else {
        quantityHint.textContent = "Cantidad positiva con hasta 3 decimales.";
    }
}

function applyControls() {
    const noAvailableIngredients = editingDetailId === null && availableIngredients().length === 0;
    ingredientSelect.disabled = busy || editingDetailId !== null;
    quantityInput.disabled = busy;
    saveButton.disabled = busy || noAvailableIngredients;
    cancelButton.disabled = busy;
    reloadButton.disabled = busy;
    for (const button of rows.querySelectorAll("button")) {
        button.disabled = busy;
    }
}

function setBusy(value) {
    busy = value;
    fields.disabled = value;
    applyControls();
}

function renderIngredientOptions() {
    const detail = detailBeingEdited();
    const candidates = detail
        ? [ingredientById(detail.ingredientId)].filter(Boolean)
        : availableIngredients();
    const desired = detail ? String(detail.ingredientId) : ingredientSelect.value;
    ingredientSelect.replaceChildren();

    const placeholder = document.createElement("option");
    placeholder.value = "";
    placeholder.textContent = candidates.length
        ? "Selecciona un ingrediente"
        : "No hay ingredientes activos disponibles";
    ingredientSelect.append(placeholder);

    for (const ingredient of candidates) {
        const option = document.createElement("option");
        option.value = String(ingredient.id);
        const state = ingredient.active ? "" : " — Inactivo";
        option.textContent = `${ingredient.name} (${unitLabel(ingredient.unitOfMeasure)})${state}`;
        ingredientSelect.append(option);
    }

    if (desired && candidates.some((ingredient) => String(ingredient.id) === desired)) {
        ingredientSelect.value = desired;
    } else {
        ingredientSelect.value = "";
    }

    updateQuantityHint();
    applyControls();
}

function createActionButton(label, onClick) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "button button--secondary";
    button.textContent = label;
    button.addEventListener("click", onClick);
    return button;
}

function renderRecipe() {
    rows.replaceChildren();
    const isEmpty = recipe.length === 0;
    emptyMessage.hidden = !isEmpty;
    table.hidden = isEmpty;

    if (isEmpty) {
        warning.textContent = "La receta está vacía; la variante no es comercializable.";
        warning.hidden = false;
    } else {
        const hasInactive = recipe.some((detail) => {
            const ingredient = ingredientById(detail.ingredientId);
            return !ingredient || !ingredient.active;
        });
        warning.textContent = "La receta contiene ingredientes inactivos; no es comercializable.";
        warning.hidden = !hasInactive;
    }

    for (const detail of recipe) {
        const ingredient = ingredientById(detail.ingredientId);
        const row = document.createElement("tr");

        const nameCell = document.createElement("td");
        nameCell.textContent = detail.ingredientName;

        const unitCell = document.createElement("td");
        unitCell.textContent = unitLabel(detail.unitOfMeasure);

        const quantityCell = document.createElement("td");
        quantityCell.textContent = formatQuantity(detail.quantity);

        const statusCell = document.createElement("td");
        statusCell.textContent = ingredient ? (ingredient.active ? "Activo" : "Inactivo") : "—";

        const actionsCell = document.createElement("td");
        actionsCell.append(
            createActionButton("Editar", () => startEdit(detail)),
            " ",
            createActionButton("Retirar", () => removeDetail(detail))
        );

        row.append(nameCell, unitCell, quantityCell, statusCell, actionsCell);
        rows.append(row);
    }

    applyControls();
}

function startEdit(detail) {
    editingDetailId = detail.id;
    formTitle.textContent = "Editar cantidad";
    saveButton.textContent = "Guardar cantidad";
    cancelButton.hidden = false;
    hideFeedback();
    renderIngredientOptions();
    quantityInput.value = String(detail.quantity);
    updateQuantityHint();
    quantityInput.focus();
}

function resetForm() {
    editingDetailId = null;
    form.reset();
    formTitle.textContent = "Agregar ingrediente";
    saveButton.textContent = "Agregar ingrediente";
    cancelButton.hidden = true;
    quantityInput.removeAttribute("aria-invalid");
    renderIngredientOptions();
}

function validateForm() {
    const detail = detailBeingEdited();
    const ingredient = detail
        ? ingredientById(detail.ingredientId)
        : ingredientById(ingredientSelect.value);

    if (!ingredient) {
        showFeedback("Selecciona un ingrediente activo para agregar a la receta.", "error");
        ingredientSelect.focus();
        return null;
    }

    const quantityText = quantityInput.value.trim();
    const validQuantity = ingredient.unitOfMeasure === "UNIT"
        ? isPositiveInteger(quantityText)
        : isPositiveDecimal(quantityText, 3);

    if (!validQuantity) {
        quantityInput.setAttribute("aria-invalid", "true");
        quantityInput.focus();
        showFeedback(
            ingredient.unitOfMeasure === "UNIT"
                ? "La cantidad debe ser un número entero positivo."
                : "La cantidad debe ser un número positivo con hasta 3 decimales.",
            "error"
        );
        return null;
    }

    quantityInput.removeAttribute("aria-invalid");
    return editingDetailId === null
        ? { ingredientId: ingredient.id, quantity: Number(quantityText) }
        : { quantity: Number(quantityText) };
}

async function loadAndRender() {
    const [ingredientData, recipeData] = await Promise.all([
        request("/admin/ingredients", ADMIN_REQUEST),
        request(`/admin/variants/${variantId}/recipe`, ADMIN_REQUEST)
    ]);

    ingredients = Array.isArray(ingredientData) ? ingredientData : [];
    recipe = Array.isArray(recipeData?.ingredients) ? recipeData.ingredients : [];
    renderRecipe();
    renderIngredientOptions();
}

function errorMessage(error) {
    if (!(error instanceof ApiError)) {
        return "No se pudo completar la operación.";
    }

    const messages = {
        0: "No se pudo conectar. Comprueba tu conexión e inténtalo de nuevo.",
        400: "Revisa el ingrediente y la cantidad ingresados.",
        401: "Tu sesión expiró. Inicia sesión de nuevo.",
        403: "Esta acción requiere una cuenta de administrador.",
        404: "La variante o el ingrediente ya no existe. Recarga la página.",
        409: "Ese ingrediente ya está en la receta."
    };
    return messages[error.status] ?? "No se pudo completar la operación.";
}

async function handleSubmit(event) {
    event.preventDefault();
    if (busy) {
        return;
    }

    const payload = validateForm();
    if (!payload) {
        return;
    }

    const isEditing = editingDetailId !== null;
    const detailId = editingDetailId;
    hideFeedback();
    setBusy(true);
    try {
        if (isEditing) {
            await request(`/admin/recipe-details/${detailId}`, {
                method: "PUT",
                body: payload,
                authenticated: true
            });
        } else {
            await request(`/admin/variants/${variantId}/recipe`, {
                method: "POST",
                body: payload,
                authenticated: true
            });
        }
        resetForm();
        await loadAndRender();
        showFeedback(isEditing ? "Cantidad actualizada." : "Ingrediente agregado.", "success");
    } catch (error) {
        showFeedback(errorMessage(error), "error");
    } finally {
        setBusy(false);
    }
}

async function removeDetail(detail) {
    if (!window.confirm(`¿Retirar ${detail.ingredientName} de la receta?`)) {
        return;
    }

    hideFeedback();
    setBusy(true);
    try {
        await request(`/admin/recipe-details/${detail.id}`, {
            method: "DELETE",
            authenticated: true
        });
        if (editingDetailId === detail.id) {
            resetForm();
        }
        await loadAndRender();
        showFeedback("Ingrediente retirado de la receta.", "success");
    } catch (error) {
        showFeedback(errorMessage(error), "error");
    } finally {
        setBusy(false);
    }
}

async function reloadRecipe() {
    if (busy) {
        return;
    }

    hideFeedback();
    setBusy(true);
    try {
        await loadAndRender();
    } catch (error) {
        showFeedback(errorMessage(error), "error");
    } finally {
        setBusy(false);
    }
}

function initialize() {
    if (!requireRole("ADMIN")) {
        showAccessDenied("No tienes permiso para configurar recetas.");
        return;
    }

    renderAdminLayout(header, sidebar);

    if (!isValidVariantId(variantIdParam)) {
        accessMessage.textContent = "Selecciona una variante válida desde el listado de variantes.";
        accessMessage.hidden = false;
        return;
    }

    variantId = variantIdParam;
    variantLabel.textContent = `#${variantId}`;
    content.hidden = false;

    form.addEventListener("submit", handleSubmit);
    ingredientSelect.addEventListener("change", updateQuantityHint);
    quantityInput.addEventListener("input", () => quantityInput.removeAttribute("aria-invalid"));
    cancelButton.addEventListener("click", () => {
        resetForm();
        hideFeedback();
    });
    reloadButton.addEventListener("click", reloadRecipe);

    showFeedback("Cargando receta…");
    void loadAndRender()
        .then(hideFeedback)
        .catch((error) => showFeedback(errorMessage(error), "error"));
}

initialize();
