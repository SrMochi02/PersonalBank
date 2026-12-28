# Changelog — PersonalBank

Todos los cambios relevantes de **PersonalBank** (proyecto personal sin fines de lucro creado 100% con IA).

## [1.7.0] — Release Oficial Inicial

### PC Desktop (Java 21 LTS + Swing + SQLite)
- Interfaz minimalista Apple Soft-White sin ventana de consola (`PersonalBank.exe` vía `jpackage`).
- Control de flujo de caja por ciclo **mensual**, **quincenal** (incluyendo quincenas desiguales) o **catorcenal (14 días)** con títulos dinámicos (`Ingresos Mensuales / Quincenales / Catorcenales`).
- Separación estricta entre **Efectivo**, **Débito**, **Crédito** (límite, deuda y disponible) y **Ahorros**, más retiros/transferencias internas que no inflan el gasto.
- **Edición completa de movimientos** (tipo, categoría, subcategoría, monto, cuenta origen/destino, fecha/hora, nota y marca de gasto hormiga) con doble clic desde **Resumen** o **Libro Mayor**.
- **Metas de ahorro:** múltiples metas independientes dentro de una misma cuenta de ahorro, aportes dirigidos a una meta específica (con porcentaje 100% independiente por meta) y asignación de saldo libre.
- **Análisis determinista (sin IA en ejecución):** ejecutable en cualquier momento (recomendado al fin de quincena/mes), cálculo de **Ahorro Real** apartado en Metas/Ahorros y plan concreto de qué gastos recortar para ahorrar más.
- **Catálogo manual de productos (CRUD)**, comparador de canasta básica y exportación/importación **CSV**.
- Soporte para **160+ monedas ISO 4217** con conversor y caché offline de tasas.
- **Sincronización LAN (Wi-Fi local):** servidor embebido HTTP + descubrimiento automático UDP `8788`, PIN de 6 dígitos y visor humano de diferencias.

### Android (Flutter + SQLite)
- App nativa minimalista estilo iOS con paridad funcional offline-first (funciona sin Wi-Fi y sin PC encendida).
- **Multi-perfil en un mismo celular:** permite crear y alternar perfiles independientes para distintas personas (bases SQLite y configuraciones 100% aisladas).
- Edición completa de movimientos (incluyendo categoría y fecha) desde **Resumen** y **Libro Mayor**.
- Metas independientes por cuenta con avance por meta, Análisis de recortes determinista, Catálogo/Comparador y Sync LAN con la PC.
