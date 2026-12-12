# Εβδομάδα 5
**Scrum Master:** Μέλος Ε (GiorgosMakris) · **Περίοδος:** [ 3/12/2026 - 9/12/2026 ] · **Έκδοση:** `v0.5.0`
## Στόχος
Τα δεδομένα των παικτών (χρήστες, ομάδες, πρόοδος) αποθηκεύονται σε **βάση MySQL**, χωρίς αλλαγή στον υπόλοιπο
κώδικα.
Αν δεν υπάρχει MySQL, το παιχνίδι συνεχίζει με αρχείο. Νέα: προφίλ παίκτη, αποχώρηση από ομάδα, δυσκολία
αποστολών,
tests για τα νέα της εβδ. 4 και για την αποθήκευση, και τεκμηρίωση αρχιτεκτονικής.
## Τι έκανε κάθε μέλος
| Μέλος | Issue | Branch | Pull Request |
|---|---|---|---|
| Α – ChristosSoupiadis | Tests για υποδείξεις, κατάταξη, επανεκκίνηση | `w5-a-tests` | #… |
| Α – ChristosSoupiadis | Tests αποθήκευσης (αρχείο και MySQL) | `w5-a-storage-tests` | #… |
| Β – cctsl | MySQL: εγκατάσταση, βάση, οδηγός | `w5-b-mysql-setup` | #… |
| Β – cctsl | MySqlStore: αποθήκευση/φόρτωση με JDBC | `w5-b-mysqlstore` | #… |
| Β – cctsl | DataStore: MySQL ή αρχείο, μεταφορά παλιών δεδομένων | `w5-b-datastore` | #… |
| Γ – KYRIAKIDIMITRIADOU | Στατιστικά παίκτη (`PlayerStats`) | `w5-g-stats` | #… |
| Γ – KYRIAKIDIMITRIADOU | Αποχώρηση από ομάδα | `w5-g-leave` | #… |
| Δ – gvitaskos | Δυσκολία αποστολών | `w5-d-difficulty` | #… |
| Δ – gvitaskos | Τεκμηρίωση αρχιτεκτονικής | `w5-d-architecture` | #… |
| Ε – GiorgosMakris | Browser: προφίλ, αποχώρηση, δυσκολία | `w5-e-web` | #… |
| Ε – GiorgosMakris | Κονσόλα: προφίλ, αποχώρηση, πού αποθηκεύει | `w5-e-console` | #… |
| Ε – GiorgosMakris | Merge, αναφορά, release | `w5-e-report` | #… |
