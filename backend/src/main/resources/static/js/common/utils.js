const APP_BASE = new URL("../../", import.meta.url);
const COP_FORMAT = new Intl.NumberFormat("es-CO", {
    style: "currency",
    currency: "COP",
    minimumFractionDigits: 0,
    maximumFractionDigits: 2
});
const DATE_OPTIONS = { dateStyle: "medium", timeZone: "UTC" };
const DATE_FORMAT = new Intl.DateTimeFormat("es-CO", DATE_OPTIONS);
const DATE_TIME_FORMAT = new Intl.DateTimeFormat("es-CO", { ...DATE_OPTIONS, timeStyle: "short" });
const STATUS_LABELS = new Map(Object.entries({
    PENDING: "Pendiente",
    CONFIRMED: "Confirmado",
    IN_PREPARATION: "En preparación",
    READY: "Listo",
    SHIPPED: "Enviado",
    DELIVERED: "Entregado",
    CANCELLED: "Cancelado",
    APPROVED: "Aprobado",
    REJECTED: "Rechazado",
    REFUNDED: "Reembolsado"
}));

// The module location also supplies the context path for deployments below /.
export function appPath(path) {
    if (!path.startsWith("/") || path.startsWith("//") || /[\\\s]/u.test(path)) {
        throw new TypeError("Expected an absolute path within BlueCake");
    }

    const url = new URL(path.slice(1), APP_BASE);
    if (url.origin !== APP_BASE.origin || !url.pathname.startsWith(APP_BASE.pathname)) {
        throw new TypeError("Path outside BlueCake");
    }

    return url.pathname + url.search + url.hash;
}

export function formatCop(amount) {
    return Number.isFinite(amount) ? COP_FORMAT.format(amount) : "—";
}

export function formatDate(value) {
    if (typeof value !== "string") {
        return "—";
    }

    const match = /^(\d{4}-\d{2}-\d{2})(?:T((?:[01]\d|2[0-3]):[0-5]\d(?::[0-5]\d(?:\.\d{1,9})?)?))?$/u.exec(value);
    if (!match) {
        return "—";
    }

    const [, day, time] = match;
    // API timestamps already represent Bogotá wall time. UTC preserves those clock fields.
    const date = new Date(`${day}T${time ?? "00:00:00"}Z`);
    if (Number.isNaN(date.getTime()) || !date.toISOString().startsWith(day)) {
        return "—";
    }

    return (time ? DATE_TIME_FORMAT : DATE_FORMAT).format(date);
}

export function statusLabel(status) {
    return STATUS_LABELS.get(status) ?? "—";
}

export function isPositiveInteger(value) {
    const text = String(value).trim();
    const number = Number(text);
    return /^\d+$/u.test(text) && number > 0 && number <= 2147483647;
}

export function isPositiveDecimal(value, maxFractionDigits) {
    const text = String(value).trim();
    const match = /^\d+(?:\.(\d+))?$/u.exec(text);
    const number = Number(text);
    return Boolean(match) && (match[1]?.length ?? 0) <= maxFractionDigits
        && Number.isFinite(number) && number > 0;
}

export function isValidEmail(value) {
    return typeof value === "string" && value.trim().length <= 150
        && /^[^\s@]+@[^\s@]+\.[^\s@]+$/u.test(value.trim());
}

export function isValidPassword(value) {
    return typeof value === "string" && [...value].length >= 8
        && new TextEncoder().encode(value).length <= 72;
}
