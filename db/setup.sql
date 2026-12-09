-- Βάση δεδομένων του EscapeHub (MySQL 8+).
-- Την τρέχει ΜΙΑ φορά ο root (MySQL Workbench ή «mysql -u root -p < db/setup.sql»).
-- Φτιάχνει τη βάση και έναν χρήστη μόνο για το παιχνίδι.
-- Τους ΠΙΝΑΚΕΣ τους φτιάχνει μόνο του το πρόγραμμα (MySqlStore) την πρώτη φορά που συνδέεται.
-- Ο κωδικός 'escape123' είναι για τον υπολογιστή σας μόνο. Αν τον αλλάξετε, αλλάξτε και το db.properties.
CREATE DATABASE IF NOT EXISTS escapehub CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'escapehub'@'localhost' IDENTIFIED BY 'escape123';
GRANT ALL PRIVILEGES ON escapehub.* TO 'escapehub'@'localhost';
FLUSH PRIVILEGES;
-- Δεύτερη, ξεχωριστή βάση ΜΟΝΟ για τα tests (StorageTests): τα tests τη σβήνουν και την ξαναγράφουν,-- οπότε δεν πρέπει ποτέ να είναι η βάση με τα πραγματικά δεδομένα του παιχνιδιού.
CREATE DATABASE IF NOT EXISTS escapehub_test CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
GRANT ALL PRIVILEGES ON escapehub_test.* TO 'escapehub'@'localhost';
FLUSH PRIVILEGES;