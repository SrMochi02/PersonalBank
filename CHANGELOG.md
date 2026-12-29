# Changelog — PersonalBank

Todos los cambios relevantes de **PersonalBank** (proyecto personal sin fines de lucro creado 100% con IA).

## [2.2.1] — Ajuste Sin Duplicar Saldo al Actualizar y Eliminación de Falsa Alarma Roja

- **Nueva opción en `+ Recibí mi Pago` (PC y Android):** **`Este dinero ya estaba incluido en mi saldo actual (no sumar doble)`** — perfecta si actualizas desde v2.1.0 o ya habías anotado tu dinero en tu cuenta: registra el pago real en el ciclo sin alterar el saldo real de Débito o Efectivo.
- **Sin falsa alarma roja antes de registrar el pago:** si aún no registras el pago del ciclo pero tienes saldo líquido real positivo, el Resumen muestra tu saldo líquido real con un aviso neutro en lugar de un saldo negativo rojo o barra al 100%.

## [2.2.0] — Ingresos Reales (`+ Recibí mi Pago`), Ciclos Flexibles, Bono Adelantado y Nuevo Onboarding Limpio

### PC Desktop (Java 21 + Swing + SQLite) y Android (Flutter + SQLite)
- **Cero ingresos fantasma (Opción A):** el salario configurado pasa a ser únicamente una **referencia editable**. Tu ciclo activo nunca suma dinero que aún no has recibido; si todavía no cobras, muestra el ingreso en `$0.00` con un aviso limpio **`¿Ya recibiste tu pago de este ciclo? → + Recibí mi Pago`**, manteniendo visibles tus saldos reales de **Efectivo** y **Débito**.
- **Nuevo botón y flujo `+ Recibí mi Pago`:** acredita el monto exacto que realmente te depositaron en **Débito** o **Efectivo**, con fecha real editable y la opción **`Iniciar nuevo ciclo desde esta fecha`** — perfecto para catorcenas o pagos en fechas irregulares.
- **Soporte para bonos adelantados (1 día antes del pago):** en **`+ Bono`** ahora puedes activar **`Este bono es para mi próximo ciclo`**, abriendo el nuevo ciclo en la fecha del bono para que al día siguiente tu pago real se sume junto al bono en el mismo ciclo.
- **Onboarding limpio y sin valores falsos pre-llenados (Android y PC):** se eliminaron los montos de ejemplo pre-escritos (`600.00`, `500.00`, `0.00`), reemplazados por campos vacíos con texto guía (`hintText`), y se añadió el interruptor **`¿Tu saldo de arriba ya incluye el pago de este ciclo?`** para evitar duplicar tu saldo inicial.
- **Pruebas automatizadas:** **17 / 17 PC Java OK** + **7 / 7 Android Flutter OK**.

## [2.1.0] — Gastos Rápidos (`+`), Gráficos Nativos, Ajustes en Sub-pantallas, Buscador/Filtros, Papelera, Backup y Sesión de 15 Minutos

### Android (Flutter + SQLite) y PC (Java 21 + Swing + SQLite)
- **Gastos Rápidos (plantillas recurrentes en 1 toque con `+`):** crea tus pagos frecuentes (luz, agua, vivienda, comida, transporte) y regístralos al instante tocando **`+`** en el Resumen (con botón **Deshacer** inmediato en Android y sincronizados por LAN entre PC y móvil).
- **Gráficos visuales reales (100% nativos y deterministas):** nueva **Gráfica de Dona** de distribución por categoría y **Gráfica de Barras de Gasto Diario (últimos 7 días)** en Análisis, adaptadas a Modo Claro y Modo Oscuro.
- **Registro rápido de gastos en 3 segundos (Android):** selección visual con chips de cuenta e íconos de categoría sin dropdowns lentos.
- **Ajustes divididos en sub-pantallas limpias (Android):** menú agrupado minimalista con pantallas independientes para Mi Perfil, Apariencia e Idioma, Seguridad, Recordatorios, Perfiles, Backup/Papelera y Sync LAN.
- **Sesión abierta de 15 minutos (Android):** al apagarse la pantalla o cambiar de app brevemente, ya no vuelve a pedir clave cada segundo (configurable: Inmediato, 5 min, 15 min o 30 min).
- **Buscador y filtros en Libro Mayor (Android):** búsqueda instantánea por concepto/categoría/nota + filtros por tipo (Todos, Gastos, Hormiga, Ingresos, Movimientos), categoría y cuenta.
- **Papelera de eliminados (Undo / Restaurar):** recupera movimientos, productos, metas o plantillas borradas por error tanto en Android como en PC, o vacía la papelera cuando quieras.
- **Copia de Seguridad y Restauración local (JSON):** exporta, comparte y restaura copias de seguridad completas de tu perfil en PC y Android.
- **Pruebas automatizadas:** **16 / 16 PC Java OK** + **6 / 6 Android Flutter OK**.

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
