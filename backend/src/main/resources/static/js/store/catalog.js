import { request } from "../common/api.js";
import { initScrollReveal, renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop } from "../common/utils.js";

import { createProductImage } from "./product-image.js";

const form = document.querySelector("#catalog-filters");
const nameInput = document.querySelector("#catalog-name");
const categorySelect = document.querySelector("#catalog-category");
const categoryFeedback = document.querySelector("#category-feedback");
const feedback = document.querySelector("#catalog-feedback");
const results = document.querySelector("#catalog-results");
const initialFilters = new URLSearchParams(window.location.search);
let pendingSearch = null;

function showFeedback(message, isError = false) {
    feedback.textContent = message;
    feedback.classList.toggle("message--error", isError);
    feedback.hidden = !message;
}

function renderProducts(products) {
    results.replaceChildren();
    products.forEach((product, index) => {
        const card = document.createElement("article");
        card.className = "card catalog-card";
        card.setAttribute("data-reveal", "");
        card.style.setProperty("--reveal-delay", `${(index % 4) * 60}ms`);

        const media = document.createElement("div");
        media.className = "catalog-card__media";
        const availability = document.createElement("p");
        availability.className = `status-pill catalog-card__status ${
            product.available ? "catalog-card__status--available" : "catalog-card__status--unavailable"
        }`;
        availability.textContent = product.available ? "Disponible" : "No disponible";
        media.append(createProductImage(product), availability);

        const body = document.createElement("div");
        body.className = "catalog-card__body";
        const category = document.createElement("p");
        category.className = "catalog-card__category";
        category.textContent = product.categoryName;

        const heading = document.createElement("h3");
        heading.className = "catalog-card__title";
        const detailLink = document.createElement("a");
        detailLink.className = "catalog-card__link";
        detailLink.href = appPath(`/pages/product.html?id=${product.id}`);
        detailLink.textContent = product.name;
        heading.append(detailLink);

        const footer = document.createElement("div");
        footer.className = "catalog-card__footer";
        const price = document.createElement("p");
        price.className = "catalog-card__price";
        price.textContent = product.minPrice === null ? "Precio no disponible" : `Desde ${formatCop(product.minPrice)}`;
        const cue = document.createElement("span");
        cue.className = "catalog-card__cue";
        cue.setAttribute("aria-hidden", "true");
        cue.textContent = "Ver opciones →";
        footer.append(price, cue);

        body.append(category, heading, footer);
        card.append(media, body);
        results.append(card);
    });

    initScrollReveal(results);
    showFeedback(products.length ? "" : "No se encontraron postres con esos filtros.");
}

async function loadCategories() {
    try {
        const categories = await request("/categories");
        for (const category of categories) {
            categorySelect.add(new Option(category.name, String(category.id)));
        }
        categorySelect.value = initialFilters.get("categoryId") ?? "";
        if (categorySelect.selectedIndex < 0) {
            categorySelect.value = "";
        }
    } catch {
        categorySelect.disabled = true;
        categoryFeedback.textContent = "No se pudieron cargar las categorías. Puedes buscar por nombre.";
        categoryFeedback.hidden = false;
    }
}

async function searchProducts() {
    pendingSearch?.abort();
    const search = new AbortController();
    pendingSearch = search;
    const params = new URLSearchParams();
    const name = nameInput.value.trim();
    if (name) {
        params.set("name", name);
    }
    if (categorySelect.value) {
        params.set("categoryId", categorySelect.value);
    }

    const query = params.size ? `?${params}` : "";
    const url = new URL(window.location.href);
    url.search = query;
    window.history.replaceState(null, "", url);

    results.replaceChildren();
    results.setAttribute("aria-busy", "true");
    showFeedback("Cargando postres…");
    try {
        const products = await request(`/products${query}`, { signal: search.signal });
        if (!search.signal.aborted) {
            renderProducts(products);
        }
    } catch {
        if (!search.signal.aborted) {
            showFeedback("No se pudo cargar el catálogo. Intenta buscar de nuevo.", true);
        }
    } finally {
        if (pendingSearch === search) {
            pendingSearch = null;
            results.setAttribute("aria-busy", "false");
        }
    }
}

renderStoreHeader(document.querySelector("#store-header"));
renderStoreFooter(document.querySelector("#store-footer"));
initScrollReveal(document);
nameInput.value = (initialFilters.get("name") ?? "").slice(0, 120);
showFeedback("Cargando postres…");
await loadCategories();
form.addEventListener("submit", (event) => {
    event.preventDefault();
    void searchProducts();
});
categorySelect.addEventListener("change", () => void searchProducts());
form.hidden = false;
initScrollReveal(form.parentElement ?? document);
void searchProducts();
