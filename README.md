# PersonalBank — ERP Financiero Personal Offline-First (Java 21 Desktop + Flutter Android)

> **🤖 Proyecto 100% hecho con Inteligencia Artificial (IA)**  
> Toda la arquitectura, diseño visual, código fuente (**Java 21** y **Flutter/Dart**), pruebas automatizadas y empaquetado de **PersonalBank** fueron creados **100% con IA**.  
> *(Nota sobre privacidad: la aplicación en ejecución es **100% determinista y offline-first**, no envía tus datos financieros a ningún servidor ni utiliza modelos de IA en tiempo de ejecución).*

---

## ¿Qué es PersonalBank?

**PersonalBank** es un sistema de finanzas personales con estética limpia tipo Apple Wallet y rigor contable bancario, diseñado para controlar flujo de caja real en ciclos **mensuales, quincenales (incluso asimétricos) o catorcenales**, aislar **gastos hormiga**, gestionar **Metas de ahorro** con múltiples objetivos dentro de una sola cuenta y comparar precios de canasta básica en supermercados locales.

- **Escritorio Nativo PC (`desktop-java/`)**: **Java 21 LTS** + Swing (tema Apple Soft-White) + **SQLite JDBC** (modo WAL) + servidor embebido LAN HTTP y descubrimiento UDP (`8788`). Empaquetable a ejecutable nativo `PersonalBank.exe` sin ventana de consola (`jpackage`).
- **Móvil Android (`mobile-flutter/`)**: **Flutter + SQLite (`sqflite`)** con diseño minimalista estilo iOS, operación **100% offline-first** y sincronización delta en red local (Wi-Fi de casa) usando `UUIDv7 + HLC + tombstones`.

---

## Módulos principales

1. **Perfil Financiero y Salarios Flexibles (160+ monedas ISO 4217)**:
   - Soporte para ciclos **mensual**, **quincenal** (incluyendo quincenas desiguales) y **catorcenal (14 días)**.
   - Historial de salario base editable + **Bonos / Ingresos Extraordinarios** auditados.
   - Conversor multimoneda con caché offline en SQLite.
2. **Cuentas Separadas y Libro Mayor (Ledger)**:
   - Separación estricta entre **Efectivo**, **Débito**, **Crédito** (límite, deuda y disponible aparte) y **Ahorros**.
   - Transferencias internas (retiros de efectivo / pagos de tarjeta) que no inflan el gasto real.
   - Etiqueta explícita de **Gasto Hormiga** y desglose por ítem.
3. **Metas (Cuentas de Ahorro con Múltiples Objetivos)**:
   - Lleva tus cuentas de ahorro aparte de tu efectivo/débito diario.
   - Crea **múltiples metas dentro de una misma cuenta de ahorro**, asignando aportes a cada objetivo y viendo siempre tu saldo libre sin asignar.
4. **Análisis Determinista**:
   - Capacidad de ahorro semanal y mensual, **ahorro neto proyectado**, **Top 3 categorías excedidas** contra presupuesto y listado candidato de gastos a recortar.
5. **Catálogo Manual de Productos (CRUD) y Comparador de Canasta**:
   - Registro manual de productos, precios, supermercados y respaldo/importación **CSV** (sin web scraping).
6. **Sincronización LAN Privada (PC ↔ Android) y Multi-Perfil en Android**:
   - Sin nube ni cuentas externas: sincronización directa en tu Wi-Fi doméstico protegida por **PIN de 6 dígitos**, con visor humano de diferencias ante ediciones simultáneas.
   - **Perfiles independientes en el mismo celular**: permite crear y alternar entre perfiles de distintas personas con bases SQLite y configuraciones 100% aisladas.

---

## Privacidad y Seguridad del Repositorio

Este repositorio incluye un `.gitignore` estricto que excluye automáticamente cualquier base de datos local (`*.db`, `data/`, `desktop-java/data/`), configuración de dispositivo (`device_config.json`), rutas locales (`local.properties`, `.idea/`), llaves/credenciales y binarios compilados (`release/`).

---

## Compilar y ejecutar desde código fuente

### 1. App de Escritorio PC (`desktop-java/`)
Requisitos: **JDK 21 LTS**.

```powershell
# Compilar y ejecutar las 12 pruebas automatizadas
.\desktop-java\build.bat

# Ejecutar en modo desarrollo
.\desktop-java\run-desktop.bat

# Generar ejecutable nativo Windows (sin terminal): release\PersonalBank\PersonalBank.exe
.\desktop-java\package-exe.bat
```

### 2. App Móvil Android (`mobile-flutter/`)
Requisitos: **Flutter SDK** + **Android SDK**.

```powershell
cd mobile-flutter
flutter pub get
flutter test
flutter build apk --release
```

---

## Cómo sincronizar PC y Android en tu Wi-Fi

1. Abre **PersonalBank** en tu PC (inicia automáticamente el servidor LAN y el beacon UDP `8788`).
2. En **PersonalBank Android** (en el mismo Wi-Fi), ve a **Sync y Perfil** → **Descubrir PC en Wi-Fi** → escribe el **PIN de 6 dígitos** que aparece en tu PC → **Sincronizar Ahora**.
