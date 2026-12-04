-- Run once as the MySQL administrator:   mysql -u root -p < docs/mysql-setup.sql
-- Then put the same password in backend-java/.env (DB_PASSWORD). The tables are created automatically by Flyway.
CREATE DATABASE IF NOT EXISTS smartbus CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'smartbus'@'localhost' IDENTIFIED BY 'change-me';
GRANT ALL PRIVILEGES ON smartbus.* TO 'smartbus'@'localhost';
FLUSH PRIVILEGES;
