-- BlueCake | esquema v1.0 | dominio v1.1 / requisitos v1.3
-- MySQL 8.0.16+ (CHECK efectivo). Ejecutar sobre una base nueva.
-- Sin DROP, datos de prueba ni índices adicionales. No es una migración.
CREATE DATABASE IF NOT EXISTS `bluecake` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `bluecake`;

CREATE TABLE `users` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `first_name` VARCHAR(60) NOT NULL,
    `last_name` VARCHAR(60) NOT NULL,
    `email` VARCHAR(150) NOT NULL,
    `password` VARCHAR(255) NOT NULL,
    `phone` VARCHAR(20) NOT NULL,
    `role` VARCHAR(10) NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_users_1` UNIQUE (`email`),
    CONSTRAINT `ck_users_1` CHECK (role IN ('CLIENT','ADMIN'))
) ENGINE=InnoDB;

CREATE TABLE `addresses` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `street_address` VARCHAR(200) NOT NULL,
    `neighborhood` VARCHAR(100) NOT NULL,
    `city` VARCHAR(60) NOT NULL,
    `reference` VARCHAR(255) NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_addresses_user_id` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE `categories` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `name` VARCHAR(100) NOT NULL,
    `description` VARCHAR(255) NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_categories_1` UNIQUE (`name`)
) ENGINE=InnoDB;

CREATE TABLE `products` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `category_id` BIGINT NOT NULL,
    `name` VARCHAR(120) NOT NULL,
    `description` VARCHAR(1000) NOT NULL,
    `image_url` VARCHAR(2048) NOT NULL,
    `active` BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_products_category_id` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_products_1` CHECK (active IN (0,1))
) ENGINE=InnoDB;

CREATE TABLE `product_variants` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `product_id` BIGINT NOT NULL,
    `size` VARCHAR(60) NOT NULL,
    `flavor` VARCHAR(80) NOT NULL,
    `price` DECIMAL(12,2) NOT NULL,
    `finished_stock` INT NOT NULL DEFAULT 0,
    `active` BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_product_variants_1` UNIQUE (`product_id`, `size`, `flavor`),
    CONSTRAINT `fk_product_variants_product_id` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_product_variants_1` CHECK (price > 0),
    CONSTRAINT `ck_product_variants_2` CHECK (finished_stock >= 0),
    CONSTRAINT `ck_product_variants_3` CHECK (active IN (0,1))
) ENGINE=InnoDB;

CREATE TABLE `ingredients` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `name` VARCHAR(100) NOT NULL,
    `unit_of_measure` VARCHAR(15) NOT NULL,
    `stock` DOUBLE NOT NULL DEFAULT 0,
    `active` BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_ingredients_1` UNIQUE (`name`),
    CONSTRAINT `ck_ingredients_1` CHECK (stock >= 0),
    CONSTRAINT `ck_ingredients_2` CHECK (active IN (0,1)),
    CONSTRAINT `ck_ingredients_3` CHECK (unit_of_measure IN ('GRAM','MILLILITER','UNIT'))
) ENGINE=InnoDB;

CREATE TABLE `carts` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_carts_1` UNIQUE (`user_id`),
    CONSTRAINT `fk_carts_user_id` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE `orders` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    `subtotal` DECIMAL(12,2) NOT NULL,
    `delivery_fee` DECIMAL(12,2) NOT NULL DEFAULT 5000.00,
    `total` DECIMAL(12,2) NOT NULL,
    `created_at` DATETIME NOT NULL,
    `confirmed_at` DATETIME NULL,
    `delivery_date` DATETIME NOT NULL,
    `delivered_at` DATETIME NULL,
    `cancelled_at` DATETIME NULL,
    `recipient_name` VARCHAR(120) NOT NULL,
    `recipient_phone` VARCHAR(20) NOT NULL,
    `delivery_address` VARCHAR(200) NOT NULL,
    `delivery_neighborhood` VARCHAR(100) NOT NULL,
    `delivery_city` VARCHAR(60) NOT NULL,
    `delivery_reference` VARCHAR(255) NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_orders_user_id` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_orders_1` CHECK (subtotal > 0),
    CONSTRAINT `ck_orders_2` CHECK (delivery_fee >= 0),
    CONSTRAINT `ck_orders_3` CHECK (total = subtotal + delivery_fee),
    CONSTRAINT `ck_orders_4` CHECK (status IN ('PENDING','CONFIRMED','IN_PREPARATION','READY','SHIPPED','DELIVERED','CANCELLED'))
) ENGINE=InnoDB;

CREATE TABLE `recipe_details` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `product_variant_id` BIGINT NOT NULL,
    `ingredient_id` BIGINT NOT NULL,
    `quantity` DOUBLE NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_recipe_details_1` UNIQUE (`product_variant_id`, `ingredient_id`),
    CONSTRAINT `fk_recipe_details_product_variant_id` FOREIGN KEY (`product_variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_recipe_details_ingredient_id` FOREIGN KEY (`ingredient_id`) REFERENCES `ingredients` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_recipe_details_1` CHECK (quantity > 0)
) ENGINE=InnoDB;

CREATE TABLE `cart_items` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `cart_id` BIGINT NOT NULL,
    `product_variant_id` BIGINT NOT NULL,
    `quantity` INT NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_cart_items_1` UNIQUE (`cart_id`, `product_variant_id`),
    CONSTRAINT `fk_cart_items_cart_id` FOREIGN KEY (`cart_id`) REFERENCES `carts` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_cart_items_product_variant_id` FOREIGN KEY (`product_variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_cart_items_1` CHECK (quantity > 0)
) ENGINE=InnoDB;

CREATE TABLE `order_items` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `order_id` BIGINT NOT NULL,
    `product_variant_id` BIGINT NOT NULL,
    `product_name` VARCHAR(120) NOT NULL,
    `size` VARCHAR(60) NOT NULL,
    `flavor` VARCHAR(80) NOT NULL,
    `quantity` INT NOT NULL,
    `unit_price` DECIMAL(12,2) NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `uk_order_items_1` UNIQUE (`order_id`, `product_variant_id`),
    CONSTRAINT `fk_order_items_order_id` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_order_items_product_variant_id` FOREIGN KEY (`product_variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_order_items_1` CHECK (quantity > 0),
    CONSTRAINT `ck_order_items_2` CHECK (unit_price > 0)
) ENGINE=InnoDB;

CREATE TABLE `payments` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `order_id` BIGINT NOT NULL,
    `amount` DECIMAL(12,2) NOT NULL,
    `status` VARCHAR(15) NOT NULL,
    `created_at` DATETIME NOT NULL,
    `refunded_at` DATETIME NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_payments_order_id` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_payments_1` CHECK (amount > 0),
    CONSTRAINT `ck_payments_2` CHECK (status IN ('APPROVED','REJECTED','REFUNDED'))
) ENGINE=InnoDB;

CREATE TABLE `ingredient_movements` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `ingredient_id` BIGINT NOT NULL,
    `order_id` BIGINT NULL,
    `type` VARCHAR(10) NOT NULL,
    `reason` VARCHAR(30) NOT NULL,
    `quantity` DOUBLE NOT NULL,
    `description` VARCHAR(255) NOT NULL,
    `created_at` DATETIME NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_ingredient_movements_ingredient_id` FOREIGN KEY (`ingredient_id`) REFERENCES `ingredients` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_ingredient_movements_order_id` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_ingredient_movements_1` CHECK (quantity > 0),
    CONSTRAINT `ck_ingredient_movements_2` CHECK (type IN ('IN','OUT')),
    CONSTRAINT `ck_ingredient_movements_3` CHECK (reason IN ('RESTOCK','ADJUSTMENT','WASTE','ORDER_CONFIRMATION','ORDER_CANCELLATION'))
) ENGINE=InnoDB;

CREATE TABLE `product_movements` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `order_item_id` BIGINT NOT NULL,
    `type` VARCHAR(10) NOT NULL,
    `reason` VARCHAR(30) NOT NULL,
    `quantity` INT NOT NULL,
    `description` VARCHAR(255) NOT NULL,
    `created_at` DATETIME NOT NULL,
    PRIMARY KEY (`id`),
    CONSTRAINT `fk_product_movements_order_item_id` FOREIGN KEY (`order_item_id`) REFERENCES `order_items` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `ck_product_movements_1` CHECK (quantity > 0),
    CONSTRAINT `ck_product_movements_2` CHECK (type IN ('IN','OUT')),
    CONSTRAINT `ck_product_movements_3` CHECK (reason IN ('PRODUCTION_COMPLETED','ORDER_SHIPMENT'))
) ENGINE=InnoDB;
