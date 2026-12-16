import { appPath } from "../common/utils.js";

const PLACEHOLDER = appPath("/assets/images/dessert-placeholder.svg");
const SEED_LOCAL_IMAGES = new Map([
    ["images.example.com/bluecake/chocolate-cake.jpg", "/assets/images/chocolate-cake.jpg"],
    ["images.example.com/bluecake/berry-cheesecake.jpg", "/assets/images/berry-cheesecake.jpg"]
]);

export function createProductImage(product) {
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
        const localAsset = SEED_LOCAL_IMAGES.get(`${url.hostname.toLowerCase()}${url.pathname}`);
        if (localAsset) {
            image.src = appPath(localAsset);
        } else if (!["https:", "http:"].includes(url.protocol)) {
            showPlaceholder();
        } else {
            image.src = url.href;
        }
    } catch {
        showPlaceholder();
    }
    return image;
}
