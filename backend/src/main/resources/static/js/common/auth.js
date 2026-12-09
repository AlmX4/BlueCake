import { appPath } from "./utils.js";

const SESSION_KEY = "bluecake.session";
const LOGIN_PATH = "/pages/login.html";
const CLIENT_RETURN_PATHS = [
    "/", "/index.html", "/pages/product.html", "/pages/cart.html", "/pages/checkout.html",
    "/pages/payment.html", "/pages/orders.html", "/pages/order-detail.html",
    "/pages/profile.html", "/pages/addresses.html"
];

function sessionData({ token, user }) {
    if (typeof token !== "string" || !token.trim()
        || !["CLIENT", "ADMIN"].includes(user?.role)) {
        throw new TypeError("Invalid login response");
    }

    const { id, firstName, lastName, role } = user;
    return { token, user: { id, firstName, lastName, role } };
}

// Accepts LoginResponseDTO. The stored identity only controls presentation.
export function setSession(loginResponse) {
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(sessionData(loginResponse)));
}

export function getSession() {
    const stored = sessionStorage.getItem(SESSION_KEY);
    if (!stored) {
        return null;
    }

    try {
        return sessionData(JSON.parse(stored));
    } catch {
        clearSession();
        return null;
    }
}

export function updateSessionUser(user) {
    const session = getSession();
    if (session) {
        setSession({ token: session.token, user });
    }
}

export function clearSession() {
    sessionStorage.removeItem(SESSION_KEY);
}

export function logout() {
    clearSession();
    window.location.assign(appPath("/"));
}

function clientReturnPath(target) {
    if (!target?.startsWith("/") || target.startsWith("//") || /[\\\s]/u.test(target)) {
        return null;
    }

    const url = new URL(target, window.location.origin);
    return url.origin === window.location.origin
        && CLIENT_RETURN_PATHS.some((path) => appPath(path) === url.pathname)
        ? url.pathname + url.search + url.hash
        : null;
}

export function redirectToLogin() {
    const { pathname, search, hash } = window.location;
    const login = appPath(LOGIN_PATH);
    if (pathname === login) {
        return;
    }

    const target = clientReturnPath(pathname + search + hash);
    const query = target ? `?${new URLSearchParams({ returnTo: target })}` : "";
    window.location.assign(login + query);
}

export function postLoginPath() {
    if (getSession()?.user.role === "ADMIN") {
        return appPath("/admin/index.html");
    }

    const returnTo = new URLSearchParams(window.location.search).get("returnTo");
    return clientReturnPath(returnTo) ?? appPath("/");
}

// Call before rendering a protected page. A signed-in user with a different role
// gets false so the page can show an access-denied message or an authorized link.
export function requireRole(...allowedRoles) {
    const session = getSession();
    if (!session) {
        redirectToLogin();
        return false;
    }

    return allowedRoles.includes(session.user.role);
}
