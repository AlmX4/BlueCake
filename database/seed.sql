-- BlueCake | seed v1.0 | TT-003
-- Initial coherent development/test data for MySQL 8.0.16+.
-- Execute on a fresh `bluecake` database right after `database/schema.sql`.
-- Test credentials (dev only, never use real credentials):
--   ADMIN : admin@bluecake.local / Admin123!
--   CLIENT: laura.torres@example.com / Client123!

USE `bluecake`;

START TRANSACTION;

-- 1. Users (BCrypt hashes generated with Spring Security BCrypt, cost 10)
INSERT INTO `users` (`id`, `first_name`, `last_name`, `email`, `password`, `phone`, `role`) VALUES
    (1, 'BlueCake', 'Admin', 'admin@bluecake.local', '$2a$10$RGpQxkjM0NfFwi4sKb7ZDuLnjiZadtleDgWNkZoaJO.YWdC8.VDJC', '3000000001', 'ADMIN'),
    (2, 'Laura', 'Torres', 'laura.torres@example.com', '$2a$10$pam1T.R4f8zRz3jwh.Uq.OnM4XQxwRKE02leE0XeCjKz/PFhyFIEW', '3001234567', 'CLIENT');

-- 2. Cart for CLIENT user (DD-011 / RN-039)
INSERT INTO `carts` (`id`, `user_id`) VALUES
    (1, 2);

-- 3. Address for CLIENT user (RN-085: Cúcuta)
INSERT INTO `addresses` (`id`, `user_id`, `street_address`, `neighborhood`, `city`, `reference`) VALUES
    (1, 2, 'Calle 10 # 4-25', 'Caobos', 'Cúcuta', 'Portón blanco');

-- 4. Categories (no active column)
INSERT INTO `categories` (`id`, `name`, `description`) VALUES
    (1, 'Tortas', 'Tortas artesanales preparadas bajo pedido'),
    (2, 'Postres Fríos', 'Cheesecakes y postres refrigerados');

-- 5. Products (image_url via HTTP/HTTPS, active = TRUE)
INSERT INTO `products` (`id`, `category_id`, `name`, `description`, `image_url`, `active`) VALUES
    (1, 1, 'Torta Clásica de Chocolate', 'Bizcocho húmedo de cacao con cobertura artesanal de chocolate.', 'https://images.example.com/bluecake/chocolate-cake.jpg', TRUE),
    (2, 2, 'Cheesecake de Frutos Rojos', 'Base crocante de galleta con crema de queso y salsa de frutos rojos.', 'https://images.example.com/bluecake/berry-cheesecake.jpg', TRUE);

-- 6. Product variants (finished_stock = 0 per RN-026 / RN-037)
INSERT INTO `product_variants` (`id`, `product_id`, `size`, `flavor`, `price`, `finished_stock`, `active`) VALUES
    (1, 1, 'Mediana (8 porciones)', 'Chocolate Oscuro', 65000.00, 0, TRUE),
    (2, 1, 'Grande (16 porciones)', 'Chocolate Oscuro', 115000.00, 0, TRUE),
    (3, 2, 'Mediana (8 porciones)', 'Frutos Rojos', 72000.00, 0, TRUE);

-- 7. Ingredients (stock matches initial RESTOCK movements below)
INSERT INTO `ingredients` (`id`, `name`, `unit_of_measure`, `stock`, `active`) VALUES
    (1, 'Harina de trigo', 'GRAM', 5000, TRUE),
    (2, 'Azúcar blanca', 'GRAM', 4000, TRUE),
    (3, 'Cacao en polvo', 'GRAM', 2000, TRUE),
    (4, 'Leche entera', 'MILLILITER', 6000, TRUE),
    (5, 'Huevo', 'UNIT', 60, TRUE),
    (6, 'Queso crema', 'GRAM', 3000, TRUE),
    (7, 'Frutos rojos', 'GRAM', 2500, TRUE);

-- 8. Recipe details (every marketable variant has at least one ingredient)
INSERT INTO `recipe_details` (`product_variant_id`, `ingredient_id`, `quantity`) VALUES
    (1, 1, 350),
    (1, 2, 250),
    (1, 3, 100),
    (1, 4, 250),
    (1, 5, 4),
    (2, 1, 700),
    (2, 2, 500),
    (2, 3, 200),
    (2, 4, 500),
    (2, 5, 8),
    (3, 6, 500),
    (3, 2, 180),
    (3, 7, 250),
    (3, 5, 3);

-- 9. Initial ingredient movements (order_id = NULL, IN + RESTOCK, consistent with ingredients.stock)
INSERT INTO `ingredient_movements` (`ingredient_id`, `order_id`, `type`, `reason`, `quantity`, `description`, `created_at`) VALUES
    (1, NULL, 'IN', 'RESTOCK', 5000, 'Initial inventory restock', '2026-12-09 09:00:00'),
    (2, NULL, 'IN', 'RESTOCK', 4000, 'Initial inventory restock', '2026-12-09 09:00:00'),
    (3, NULL, 'IN', 'RESTOCK', 2000, 'Initial inventory restock', '2026-12-09 09:00:00'),
    (4, NULL, 'IN', 'RESTOCK', 6000, 'Initial inventory restock', '2026-12-09 09:00:00'),
    (5, NULL, 'IN', 'RESTOCK', 60, 'Initial inventory restock', '2026-12-09 09:00:00'),
    (6, NULL, 'IN', 'RESTOCK', 3000, 'Initial inventory restock', '2026-12-09 09:00:00'),
    (7, NULL, 'IN', 'RESTOCK', 2500, 'Initial inventory restock', '2026-12-09 09:00:00');

COMMIT;
