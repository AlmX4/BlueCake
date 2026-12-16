import { ApiError, request } from "../common/api.js";
import { requireRole } from "../common/auth.js";
import { renderAdminLayout } from "../common/layout.js";
import { appPath, formatDate, isPositiveDecimal, isPositiveInteger } from "../common/utils.js";

const UNIT_LABELS = new Map([
    ["GRAM", "Gramos"],
    ["MILLILITER", "Mililitros"],
    ["UNIT", "Unidades"]
]);

const REASONS_BY_TYPE = new Map([
    ["IN", [["RESTOCK", "Reposición"], ["ADJUSTMENT", "Ajuste"]]],
    ["OUT", [["ADJUSTMENT", "Ajuste"], ["WASTE", "Pérdida o desperdicio"]]]
]);

const TYPE_LABELS = new Map([
    ["IN", "Entrada"],
    ["OUT", "Salida"]
]);

const INGREDIENT_REASON_LABELS = new Map([
    ["RESTOCK", "Reposición"],
    ["ADJUSTMENT", "Ajuste"],
    ["WASTE", "Pérdida o desperdicio"],
    ["ORDER_CONFIRMATION", "Confirmación de pedido"],
    ["ORDER_CANCELLATION", "Cancelación de pedido"]
]);

const PRODUCT_REASON_LABELS = new Map([
    ["PRODUCTION_COMPLETED", "Producción completada"],
    ["ORDER_SHIPMENT", "Envío de pedido"]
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
const finishedMessage = document.getElementById("finished-message");
const finishedBody = document.getElementById("finished-body");
const ingredientHistoryMessage = document.getElementById("ingredient-history-message");
const ingredientHistoryBody = document.getElementById("ingredient-history-body");
const productHistoryMessage = document.getElementById("product-history-message");
const productHistoryBody = document.getElementById("product-history-body");
const tabButtons = Array.from(document.querySelectorAll(".inventory-tab"));

let ingredients = [];
let requestedIngredientId = readRequestedIngredientId();
let submitting = false;
let activeTabId = "tab-ingredients";
let finishedRequestSequence = 0;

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

function formatUnit(unit) {
    return UNIT_LABELS.get(unit) ?? unit ?? "—";
}

function unitLabel(ingredient) {
    return formatUnit(ingredient?.unitOfMeasure);
}

function typeLabel(type) {
    return TYPE_LABELS.get(type) ?? type ?? "—";
}

function ingredientReasonLabel(reason) {
    return INGREDIENT_REASON_LABELS.get(reason) ?? reason ?? "—";
}

function productReasonLabel(reason) {
    return PRODUCT_REASON_LABELS.get(reason) ?? reason ?? "—";
}

function appendCell(row, value) {
    const cell = document.createElement("td");
    cell.textContent = value;
    row.append(cell);
}

function activateTab(tabId, focus = false) {
    const selected = tabButtons.find((button) => button.id === tabId);
    if (!selected) {
        return;
    }

    for (const button of tabButtons) {
        const active = button === selected;
        button.setAttribute("aria-selected", active ? "true" : "false");
        button.tabIndex = active ? 0 : -1;
        const panel = document.getElementById(button.getAttribute("aria-controls"));
        if (panel) {
            panel.hidden = !active;
        }
    }

    activeTabId = tabId;
    if (focus) {
        selected.focus();
    }
}

function selectTab(tabId, focus = false) {
    activateTab(tabId, focus);
    if (tabId === "tab-finished") {
        loadFinishedProducts();
    }
}

function initializeTabs() {
    tabButtons.forEach((button, index) => {
        button.addEventListener("click", () => selectTab(button.id));
        button.addEventListener("keydown", (event) => {
            let targetIndex = null;
            if (event.key === "ArrowRight") {
                targetIndex = (index + 1) % tabButtons.length;
            } else if (event.key === "ArrowLeft") {
                targetIndex = (index - 1 + tabButtons.length) % tabButtons.length;
            } else if (event.key === "Home") {
                targetIndex = 0;
            } else if (event.key === "End") {
                targetIndex = tabButtons.length - 1;
            }
            if (targetIndex !== null) {
                event.preventDefault();
                selectTab(tabButtons[targetIndex].id, true);
            }
        });
    });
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
    activateTab("tab-manual");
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

async function loadFinishedProducts() {
    const requestSequence = ++finishedRequestSequence;
    showMessage(finishedMessage, "Cargando postres terminados...");
    try {
        const data = await request("/admin/inventory/finished-products", { authenticated: true });
        if (requestSequence !== finishedRequestSequence) {
            return;
        }
        const items = Array.isArray(data) ? data : [];
        finishedBody.replaceChildren();
        if (!items.length) {
            showMessage(finishedMessage, "No hay variantes registradas.");
            return;
        }

        hideMessage(finishedMessage);
        for (const item of items) {
            const row = document.createElement("tr");
            const orders = Array.isArray(item.orders) ? item.orders : [];
            const orderSummary = orders.length
                ? orders.map((order) => `Pedido #${order.orderId}: ${order.quantity}`).join(" · ")
                : "Sin pedidos listos";
            appendCell(row, item.productName);
            appendCell(row, item.size);
            appendCell(row, item.flavor);
            appendCell(row, formatStock(item.finishedStock));
            appendCell(row, orderSummary);
            finishedBody.append(row);
        }
    } catch (error) {
        if (requestSequence !== finishedRequestSequence) {
            return;
        }
        finishedBody.replaceChildren();
        const text = error instanceof ApiError ? error.message : "No fue posible cargar los postres terminados.";
        showMessage(finishedMessage, text, "error");
    }
}

async function loadIngredientHistory() {
    showMessage(ingredientHistoryMessage, "Cargando historial de ingredientes...");
    try {
        const data = await request("/admin/inventory/ingredient-movements", { authenticated: true });
        const items = Array.isArray(data) ? data : [];
        ingredientHistoryBody.replaceChildren();
        if (!items.length) {
            showMessage(ingredientHistoryMessage, "Aún no hay movimientos de ingredientes.");
            return;
        }

        hideMessage(ingredientHistoryMessage);
        for (const item of items) {
            const row = document.createElement("tr");
            appendCell(row, formatDate(item.createdAt));
            appendCell(row, item.ingredientName);
            appendCell(row, typeLabel(item.type));
            appendCell(row, ingredientReasonLabel(item.reason));
            appendCell(row, formatStock(item.quantity));
            appendCell(row, formatUnit(item.unitOfMeasure));
            appendCell(row, item.orderId ? `#${item.orderId}` : "—");
            appendCell(row, item.description);
            ingredientHistoryBody.append(row);
        }
    } catch (error) {
        ingredientHistoryBody.replaceChildren();
        const text = error instanceof ApiError ? error.message : "No fue posible cargar el historial de ingredientes.";
        showMessage(ingredientHistoryMessage, text, "error");
    }
}

async function loadProductHistory() {
    showMessage(productHistoryMessage, "Cargando historial de productos...");
    try {
        const data = await request("/admin/inventory/product-movements", { authenticated: true });
        const items = Array.isArray(data) ? data : [];
        productHistoryBody.replaceChildren();
        if (!items.length) {
            showMessage(productHistoryMessage, "Aún no hay movimientos de productos.");
            return;
        }

        hideMessage(productHistoryMessage);
        for (const item of items) {
            const row = document.createElement("tr");
            appendCell(row, formatDate(item.createdAt));
            appendCell(row, `#${item.orderId}`);
            appendCell(row, item.productName);
            appendCell(row, item.size);
            appendCell(row, item.flavor);
            appendCell(row, typeLabel(item.type));
            appendCell(row, productReasonLabel(item.reason));
            appendCell(row, formatStock(item.quantity));
            appendCell(row, item.description);
            productHistoryBody.append(row);
        }
    } catch (error) {
        productHistoryBody.replaceChildren();
        const text = error instanceof ApiError ? error.message : "No fue posible cargar el historial de productos.";
        showMessage(productHistoryMessage, text, "error");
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
        await Promise.all([loadIngredients(), loadIngredientHistory()]);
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
    initializeTabs();
    renderReasons();
    form.addEventListener("submit", handleSubmit);
    typeSelect.addEventListener("change", renderReasons);
    ingredientSelect.addEventListener("change", updateIngredientHint);
    quantityInput.addEventListener("input", () => markInvalid(quantityInput, false));
    descriptionInput.addEventListener("input", () => markInvalid(descriptionInput, false));

    document.addEventListener("visibilitychange", () => {
        if (document.visibilityState === "visible" && activeTabId === "tab-finished") {
            loadFinishedProducts();
        }
    });

    if (requestedIngredientId) {
        activateTab("tab-manual");
    }

    loadIngredients();
    loadFinishedProducts();
    loadIngredientHistory();
    loadProductHistory();
}

initialize();
