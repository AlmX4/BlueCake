import { getSession, logout } from "./auth.js";
import { appPath } from "./utils.js";

const PROFILE = ["Perfil", "/pages/profile.html"];
const ADMIN_HOME = ["Panel", "/admin/index.html"];
const STORE_LINKS = {
    CLIENT: [
        PROFILE,
        ["Pedidos", "/pages/orders.html"],
        ["Direcciones", "/pages/addresses.html"],
        ["Carrito", "/pages/cart.html"]
    ],
    ADMIN: [PROFILE, ADMIN_HOME],
    VISITOR: [
        ["Iniciar sesión", "/pages/login.html"],
        ["Registrarse", "/pages/register.html"]
    ]
};
const ADMIN_LINKS = [
    ADMIN_HOME,
    ["Categorías", "/admin/categories.html"],
    ["Productos", "/admin/products.html"],
    ["Ingredientes", "/admin/ingredients.html"],
    ["Inventario", "/admin/inventory.html"],
    ["Pedidos", "/admin/orders.html"],
    ["Clientes", "/admin/customers.html"],
    PROFILE
];

function link(label, path) {
    const anchor = document.createElement("a");
    const href = appPath(path);
    anchor.href = href;
    anchor.textContent = label;
    if (window.location.pathname === href) {
        anchor.setAttribute("aria-current", "page");
    }
    return anchor;
}

function nav(label, links, includeLogout = false) {
    const navigation = document.createElement("nav");
    navigation.setAttribute("aria-label", label);
    const list = document.createElement("ul");
    list.className = "nav-list";

    for (const [text, path] of links) {
        const item = document.createElement("li");
        item.append(link(text, path));
        list.append(item);
    }

    if (includeLogout) {
        const item = document.createElement("li");
        const button = document.createElement("button");
        button.className = "nav-button";
        button.type = "button";
        button.textContent = "Cerrar sesión";
        button.addEventListener("click", logout);
        item.append(button);
        list.append(item);
    }

    navigation.append(list);
    return navigation;
}

function brand(path) {
    const logo = link("BlueCake", path);
    logo.className = "brand";
    return logo;
}

export function renderStoreHeader(header) {
    const role = getSession()?.user.role ?? "VISITOR";
    header.classList.add("store-header");
    header.replaceChildren(
        brand("/"),
        nav("Tienda", [["Catálogo", "/"], ...STORE_LINKS[role]], role !== "VISITOR")
    );
}

export function renderStoreFooter(footer) {
    footer.classList.add("store-footer");
    footer.textContent = "Domicilios en Cúcuta con al menos 48 horas de anticipación.";
}

export function renderAdminLayout(header, sidebar) {
    header.classList.add("admin-header");
    sidebar.classList.add("admin-sidebar");
    sidebar.id ||= "admin-navigation";
    sidebar.dataset.open = "false";

    const toggle = document.createElement("button");
    toggle.className = "button button--secondary admin-menu-toggle";
    toggle.type = "button";
    toggle.textContent = "Menú";
    toggle.setAttribute("aria-controls", sidebar.id);
    toggle.setAttribute("aria-expanded", "false");
    toggle.addEventListener("click", () => {
        const open = toggle.getAttribute("aria-expanded") !== "true";
        toggle.setAttribute("aria-expanded", String(open));
        sidebar.dataset.open = String(open);
    });

    header.replaceChildren(brand("/admin/index.html"), toggle);
    sidebar.replaceChildren(nav("Administración", ADMIN_LINKS, true));
}
