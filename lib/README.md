# lib
Εδώ μπαίνει ο JDBC driver της MySQL: **mysql-connector-j-<έκδοση>.jar**.

Πού τον βρίσκετε: dev.mysql.com/downloads/connector/j → Select Operating System: **Platform Independent**
→ ZIP Archive → Download (No thanks, just start my download) → αποσυμπίεση → μέσα υπάρχει το `.jar`.
Το αντιγράφετε εδώ και το κάνετε commit (ένα αρχείο ~2.5 MB), ώστε να το έχουν όλοι.
Στο IntelliJ: File → Project Structure → Libraries → + → Java → διάλεξε το jar → OK.
Χρειάζεται μόνο για να τρέξει το παιχνίδι με MySQL. Το compile και το CI δεν το χρειάζονται.