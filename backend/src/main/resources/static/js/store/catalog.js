import { request } from "../common/api.js";
import { renderStoreFooter, renderStoreHeader } from "../common/layout.js";
import { appPath, formatCop } from "../common/utils.js";

const PLACEHOLDER = appPath("/assets/images/dessert-placeholder.svg");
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

function productImage(product) {
    const image = document.createElement("img");
    image.loading = "lazy";
    image.referrerPolicy = "no-referrer";
    image.alt = product.name;
    image.width = 640;
    image.height = 400;

    function showPlaceholder() {
        image.alt = `Imagen no disponible de ${product.name}`;
        image.src = PLACEHOLDER;
    }

    image.addEventListener("error", showPlaceholder, { once: true });
    try {
        const url = new URL(product.imageUrl);
        if (!["https:", "http:"].includes(url.protocol)) {
            showPlaceholder();
        } else {
            image.src = url.href;
        }
    } catch {
        showPlaceholder();
    }
    return image;
}

function renderProducts(products) {
    results.replaceChildren();
    for (const product of products) {
        const card = document.createElement("article");
        card.className = "card catalog-card";
        const heading = document.createElement("h2");
        const category = document.createElement("p");
        const price = document.createElement("p");
        const availability = document.createElement("p");
        heading.textContent = product.name;
        category.textContent = product.categoryName;
        price.textContent = product.minPrice === null ? "Precio no disponible" : `Desde ${formatCop(product.minPrice)}`;
        availability.textContent = product.available ? "Disponible" : "No disponible";
        card.append(productImage(product), heading, category, price, availability);
        results.append(card);
    }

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
nameInput.value = (initialFilters.get("name") ?? "").slice(0, 120);
showFeedback("Cargando postres…");
await loadCategories();
form.addEventListener("submit", (event) => {
    event.preventDefault();
    void searchProducts();
});
categorySelect.addEventListener("change", () => void searchProducts());
form.hidden = false;
void searchProducts();
