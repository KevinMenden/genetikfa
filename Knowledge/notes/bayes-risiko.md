---
id: bayes-risiko
title: Bayes-Risikoberechnung
status: entwurf
sources: []
---
## Vorgehen
1. Hypothesen festlegen (meist: Konduktorin ja / nein).
2. **A-priori**-Wahrscheinlichkeit aus dem Stammbaum.
3. **Bedingte** Wahrscheinlichkeit jeder Beobachtung unter jeder Hypothese (z. B. gesunde Söhne, Testergebnis).
4. **Gemeinsame** Wahrscheinlichkeit = A-priori × bedingt.
5. **A-posteriori** = gemeinsame / Summe aller gemeinsamen.

## Klassisches Beispiel (XLR)
- Mutter eines betroffenen Bruders ist obligate Konduktorin. Ihre Tochter: a priori 1/2 Konduktorin.
- Die Tochter hat zwei gesunde Söhne. Bedingt: (1/2)² = 1/4 wenn Konduktorin, 1 wenn nicht.
- Gemeinsam: 1/2 × 1/4 = 1/8 gegen 1/2 × 1 = 1/2. A-posteriori: (1/8) / (1/8 + 1/2) = **1/5**.

## Merkregeln
- Isolierter XLR-Fall ohne Familienanamnese, letale Erkrankung, gleiche Mutationsraten: Mutter ist mit **2/3** Konduktorin (Haldane).
- Bei AR: gesundes Geschwister eines Betroffenen 2/3 Anlageträger; ein negativer Test mit Detektionsrate D senkt das Restrisiko auf (1 − D) × Ausgangswert, anschließend normieren.
- Altersabhängige Penetranz (z. B. Huntington) geht als bedingte Wahrscheinlichkeit „bisher gesund im Alter X“ ein.
