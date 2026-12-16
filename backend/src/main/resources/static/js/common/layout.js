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
const SVG_NS = "http://www.w3.org/2000/svg";
const pendingReveal = new Set();
let revealObserver = null;
let revealRafId = 0;
let revealListenersAttached = false;

function markRevealed(element) {
    element.classList.remove("reveal--pending");
    element.classList.add("reveal--visible");
    revealObserver?.unobserve(element);
    pendingReveal.delete(element);
}

function detachRevealListenersIfEmpty() {
    if (pendingReveal.size || !revealListenersAttached) {
        return;
    }
    window.removeEventListener("scroll", scheduleRevealSweep);
    window.removeEventListener("hashchange", scheduleRevealSweep);
    if (revealRafId && typeof window.cancelAnimationFrame === "function") {
        window.cancelAnimationFrame(revealRafId);
        revealRafId = 0;
    }
    revealListenersAttached = false;
}

function revealVisibleOrPassed() {
    for (const element of [...pendingReveal]) {
        if (!element.isConnected) {
            revealObserver?.unobserve(element);
            pendingReveal.delete(element);
            continue;
        }
        if (element.getBoundingClientRect().top < window.innerHeight) {
            markRevealed(element);
        }
    }
    detachRevealListenersIfEmpty();
}

function scheduleRevealSweep() {
    if (revealRafId || !pendingReveal.size) {
        return;
    }
    if (typeof window.requestAnimationFrame !== "function") {
        revealVisibleOrPassed();
        return;
    }
    revealRafId = window.requestAnimationFrame(() => {
        revealRafId = 0;
        revealVisibleOrPassed();
    });
}

function attachRevealListeners() {
    if (!pendingReveal.size || revealListenersAttached) {
        return;
    }
    window.addEventListener("scroll", scheduleRevealSweep, { passive: true });
    window.addEventListener("hashchange", scheduleRevealSweep, { passive: true });
    revealListenersAttached = true;
}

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

function svgElement(tag, attributes) {
    const element = document.createElementNS(SVG_NS, tag);
    for (const [name, value] of Object.entries(attributes)) {
        element.setAttribute(name, value);
    }
    return element;
}

function createBrandMark() {
    const svg = svgElement("svg", {
        class: "brand__mark",
        viewBox: "0 0 32 32",
        "aria-hidden": "true",
        focusable: "false"
    });
    svg.append(
        svgElement("rect", { width: "32", height: "32", rx: "8", fill: "#FFE2D4" }),
        svgElement("path", {
            d: "M7 24h18M9 22v-6a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v6M9.5 18c1.6 0 1.6 1.5 3.25 1.5s1.65-1.5 3.25-1.5 1.65 1.5 3.25 1.5 1.65-1.5 3.25-1.5M16 14v-3",
            fill: "none",
            stroke: "#1F565A",
            "stroke-width": "2",
            "stroke-linecap": "round",
            "stroke-linejoin": "round"
        }),
        svgElement("path", {
            d: "M16 6.2c-.9 1.4-2 2.3-2 3.4a2 2 0 0 0 4 0c0-1.1-1.1-2-2-3.4z",
            fill: "#D95A3A"
        })
    );
    return svg;
}

function brand(path, badgeText = "") {
    const logo = document.createElement("a");
    const href = appPath(path);
    logo.href = href;
    logo.className = "brand";
    if (window.location.pathname === href) {
        logo.setAttribute("aria-current", "page");
    }
    const name = document.createElement("span");
    name.className = "brand__name";
    name.textContent = "BlueCake";
    logo.append(createBrandMark(), name);
    if (badgeText) {
        const badge = document.createElement("span");
        badge.className = "brand__badge";
        badge.textContent = badgeText;
        logo.append(badge);
    }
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
    const inner = document.createElement("div");
    inner.className = "store-footer__inner";
    const title = document.createElement("p");
    title.className = "store-footer__brand";
    title.textContent = "BlueCake · Pastelería artesanal";
    const policy = document.createElement("p");
    policy.className = "store-footer__policy";
    policy.textContent = "Domicilios en Cúcuta con al menos 48 horas de anticipación.";
    inner.append(title, policy);
    footer.replaceChildren(inner);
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

    header.replaceChildren(brand("/admin/index.html", "Administración"), toggle);
    sidebar.replaceChildren(nav("Administración", ADMIN_LINKS, true));
}

export function initScrollReveal(root = document) {
    for (const element of [...pendingReveal]) {
        if (!element.isConnected) {
            revealObserver?.unobserve(element);
            pendingReveal.delete(element);
        }
    }

    const targets = root?.querySelectorAll ? [...root.querySelectorAll("[data-reveal]")] : [];
    if (!targets.length) {
        detachRevealListenersIfEmpty();
        return;
    }

    const reducedMotion = typeof window.matchMedia === "function"
        && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (reducedMotion || typeof window.IntersectionObserver !== "function") {
        for (const el of targets) {
            markRevealed(el);
        }
        detachRevealListenersIfEmpty();
        return;
    }

    if (!revealObserver) {
        revealObserver = new IntersectionObserver((entries) => {
            for (const entry of entries) {
                if (!entry.isIntersecting) {
                    continue;
                }
                markRevealed(entry.target);
            }
            revealVisibleOrPassed();
        }, { threshold: 0.01, rootMargin: "0px" });
    }

    for (const el of targets) {
        if (el.classList.contains("reveal--visible")) {
            pendingReveal.delete(el);
            continue;
        }
        if (el.getBoundingClientRect().top < window.innerHeight) {
            markRevealed(el);
        } else {
            el.classList.add("reveal--pending");
            pendingReveal.add(el);
            revealObserver.observe(el);
        }
    }

    revealVisibleOrPassed();
    attachRevealListeners();
}
