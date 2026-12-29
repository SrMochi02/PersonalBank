# Changelog — PersonalBank

Todos los cambios relevantes de **PersonalBank** (proyecto personal sin fines de lucro creado 100% con IA).

## [2.0.0] — Modo Oscuro estilo Apple iOS/macOS, Ajustes, Perfil Extendido, Notificaciones y Seguridad Biométrica/PIN

### Android (Flutter + SQLite)
- **Modo Oscuro OLED estilo iOS (`Claro | Oscuro | Auto`):** paleta fiel a Apple iOS Dark Mode (`#000000` fondo puro, `#1C1C1E` tarjetas, `#2C2C2E` superficies elevadas, acentos `#0A84FF` / `#30D158` / `#FF9F0A` / `#FF453A`) con cambio instantáneo en vivo.
- **Sección dedicada de Ajustes organizada estilo iOS Settings:** Mi Perfil, Apariencia e Idioma, Seguridad y Privacidad, Recordatorios de Gastos, Perfiles en este Celular, Ciclo/Salario y Sync LAN.
- **Perfil personal extendido + foto de perfil local:** guarda tu foto desde galería o cámara en almacenamiento privado local (nunca en la nube) + nombre completo, fecha de nacimiento y edad auto-calculada (sincronizable por LAN).
- **Seguridad por perfil (Biometría, PIN/contraseña del celular y PIN propio):** protege cualquier perfil individual usando huella/rostro o el mismo PIN/patrón/contraseña del teléfono (`local_auth`) y/o un PIN propio de PersonalBank (4–6 dígitos con SHA-256). Se bloquea al abrir, al reanudar y al intentar cambiar hacia un perfil protegido.
- **Notificaciones periódicas de gastos en Android:** recordatorios locales configurables (**cada 4h, 6h, 8h o diario**) respetando horario de descanso nocturno, mostrando cuántos gastos y cuánto total llevas hoy + botón de notificación de prueba inmediata.
- Corrección de estabilidad en Metas (`Meter Ahorro` / `+ Ahorrar`) y nuevo botón rápido **`Asignar libre`** en Android.

### PC Desktop (Java 21 LTS + Swing + SQLite)
- **Modo Oscuro estilo macOS** con cambio en vivo desde el panel de **Ajustes** o el acceso rápido del sidebar.
- **Sección dedicada de Ajustes:** foto de perfil local en avatar circular, edición de nombre completo, fecha de nacimiento y edad, selector de tema/idioma y bloqueo opcional con **PIN local SHA-256** al abrir la app.
- **15 / 15 pruebas Java** + **6 / 6 pruebas Flutter** aprobadas.

## [1.8.0] — Soporte Bilingüe Completo (Español / English)

### Internacionalización (i18n) en PC y Android
- **Cambio de idioma en vivo (`Español | English`)** sin reiniciar la app: selector directo en la barra lateral y en **Sync y Perfil** (PC), y selector segmentado en **Sync y Perfil** y en el Onboarding (Android).
- **Detección automática del idioma del sistema** en el primer arranque, guardando la preferencia localmente (`ui_lang.txt` en PC / `SharedPreferences` en Android).
- **Datos 100% compatibles entre idiomas:** las claves internas de SQLite (`tx_type`, `cycle_type`, `account_type` y categorías canónicas) permanecen intactas, por lo que cambiar de idioma o sincronizar una PC en Inglés con un Android en Español **nunca duplica categorías ni genera conflictos LAN**.
- **Arquitectura extensible:** diccionarios separados (`messages_es.properties` / `messages_en.properties` en Java 21 y `lib/core/i18n.dart` en Flutter) listos para sumar nuevos idiomas en futuras versiones.
- Nuevas pruebas automatizadas bilingües: **14/14** en Java PC y **4/4** en Flutter Android.
- **Documentación bilingüe en GitHub:** `README.md` en Inglés (para alcance global) + `README.es.md` en Español con selector superior.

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
