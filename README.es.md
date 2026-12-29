<p align="right">
  <a href="README.md">🇺🇸 English</a> | <strong>🇪🇸 Español</strong>
</p>

# PersonalBank — Finanzas Personales Offline-First (PC + Android)

![Release](https://img.shields.io/badge/release-v2.2.1-0071E3?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-248A3D?style=flat-square)
![Idiomas](https://img.shields.io/badge/idiomas-Espa%C3%B1ol%20%7C%20English-0071E3?style=flat-square)
![100%25%20IA](https://img.shields.io/badge/desarrollado-100%25%20con%20IA-5856D6?style=flat-square)
![Sin%20Fines%20de%20Lucro](https://img.shields.io/badge/proyecto-personal%20sin%20fines%20de%20lucro-1C1C1E?style=flat-square)
![Offline--First](https://img.shields.io/badge/privacidad-100%25%20offline%20%7C%20sin%20nube-248A3D?style=flat-square)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-Apoyo%20Opcional-FF5E5B?style=flat-square&logo=ko-fi&logoColor=white)](https://ko-fi.com/srmochi)

> **Proyecto personal sin fines de lucro · Creado 100% con Inteligencia Artificial (IA)**  
> **PersonalBank** es una iniciativa personal, gratuita y de código abierto (Licencia MIT), sin fines comerciales, sin anuncios y sin suscripciones. Todo el diseño, arquitectura, código fuente (**Java 21** y **Flutter/Dart**), pruebas automatizadas y empaquetado fueron construidos **100% con IA**.  
> *(En tiempo de ejecución, la aplicación es **100% determinista y offline-first**: no utiliza IA ni envía tus datos financieros a internet ni a servidores externos).*

---

## ¿Para qué sirve PersonalBank? (Qué uso le puedes dar)

Cualquier persona puede usar **PersonalBank** en su PC con Windows y en su teléfono Android para:

1. **Controlar su quincena, catorcena o mes real:** registrar cuánto cobra en cada pago (incluso si una quincena es diferente a la otra), cuánto lleva gastado y cuánto le queda realmente disponible cada día.
2. **Detectar y frenar gastos hormiga:** marcar y aislar pequeñas compras repetitivas (cafés, snacks, antojos) que silenciosamente consumen una gran parte del ingreso.
3. **Separar cuentas con rigor bancario:** llevar aparte **Efectivo**, **Débito**, **Tarjeta de Crédito** (límite, deuda y disponible) y **Ahorros**, de modo que sacar efectivo de tu tarjeta o pagar tu crédito no distorsione tus gastos reales.
4. **Ahorrar para múltiples metas en una misma cuenta:** crear varias metas (emergencias, tecnología, estudios, viajes) dentro de una sola cuenta de ahorro y ver el porcentaje real de cumplimiento de cada meta por separado al depositarle.
5. **Analizar sus gastos y saber exactamente qué recortar:** ejecutar en cualquier momento (recomendado al cierre de quincena o fin de mes) un análisis determinista que revisa todos tus gastos y te muestra en qué rubros puedes reducir consumo y cuánto ahorro extra lograrías.
6. **Comparar precios de supermercado:** llevar tu propio catálogo manual de productos y precios por tienda (con respaldo CSV) para saber dónde te sale más barata tu compra antes de ir al súper.
7. **Llevar finanzas de más de una persona en el mismo celular:** crear perfiles independientes en Android (por ejemplo, personal, pareja, familiar o negocio) con bases de datos 100% separadas.
8. **Cambiar entre Español e Inglés al instante:** cambia el idioma en vivo en PC o Android sin reiniciar la app, sin dividir categorías y sin romper la sincronización LAN.
9. **Modo Oscuro estilo Apple iOS / macOS y pantalla de Ajustes:** alterna en vivo entre Modo Claro, Modo Oscuro OLED puro y Automático; personaliza tu foto de perfil local, nombre completo, edad y fecha de nacimiento.
10. **Proteger cada perfil y recibir avisos de tus gastos del día:** bloquea perfiles individuales con **biometría (huella/rostro), el mismo PIN/contraseña de tu celular** o un PIN propio de PersonalBank (ideal si otra persona o un niño usa tu teléfono), y activa notificaciones periódicas en Android (cada 4h, 6h, 8h o diario) con el resumen de tus gastos de hoy.

---

## ¿Qué beneficios obtienes?

- **100% gratis y sin fines de lucro:** sin planes premium, sin muros de pago, sin publicidad y sin recopilar tu información.
- **Privacidad total (cero nube):** tus finanzas viven únicamente en SQLite dentro de tu PC y tu teléfono. Nadie más tiene acceso a tus cuentas, ingresos ni gastos.
- **Funciona sin internet:** registra gastos en la calle sin datos móviles y sin tener la PC encendida.
- **Sincronización privada en tu Wi-Fi (LAN):** al volver a casa, sincroniza tu Android y tu PC directamente por tu red local con PIN de 6 dígitos (cero duplicados y visor humano si editaste lo mismo en ambos lados).
- **Ahorro real, sin cifras infladas:** el cálculo de ahorro se basa en lo que de verdad apartas en tus **Metas / Ahorros**, no en suponer que todo el dinero sin gastar del mes es ahorro.
- **Multimoneda global (160+ monedas ISO 4217):** funciona con la moneda de tu país e incluye conversor con tasas en caché offline.
- **Bilingüe (Español e Inglés) y extensible:** detecta automáticamente el idioma de tu sistema la primera vez, cambia en vivo con un clic y mantiene las claves de SQLite independientes del idioma para que PC en Inglés y Android en Español sincronicen sin conflictos.

---

## Arquitectura y estructura del proyecto

```text
PersonalBank/
├── desktop-java/            # App nativa Windows/Escritorio (Java 21 LTS + Swing + SQLite + LAN HTTP/UDP)
│   ├── src/main/java/       # Núcleo financiero, SQLite WAL, Sync LAN, motor i18n y UI Apple Soft-White
│   ├── src/main/resources/  # Diccionarios bilingües (messages_es.properties, messages_en.properties)
│   ├── src/test/java/       # 14 pruebas automatizadas deterministas
│   ├── lib/                 # SQLite JDBC + SLF4J
│   ├── build.bat            # Compila y ejecuta todas las pruebas
│   ├── run-desktop.bat      # Ejecuta la app de escritorio en desarrollo
│   └── package-exe.bat      # Empaqueta PersonalBank.exe nativo (sin terminal) vía jpackage
├── mobile-flutter/          # App nativa Android (Flutter + Dart + SQLite sqflite)
│   ├── lib/                 # Modelos, SQLite multi-perfil, servicios offline-first, i18n y UI estilo iOS
│   └── test/                # Pruebas de arranque, navegación, multi-perfil y cambio ES/EN en vivo
├── assets/branding/         # Íconos vectoriales y multi-resolución (Windows, Android, iOS)
├── Abrir-PersonalBank.bat   # Acceso directo local para abrir release/PersonalBank/PersonalBank.exe
├── CHANGELOG.md             # Historial de versiones
├── LICENSE                  # Licencia MIT
├── README.md                # Documentación en Inglés
└── README.es.md             # Documentación en Español
```

---

## Descarga rápida (Release Oficial v2.1.0)

Si solo quieres usar **PersonalBank** sin compilar código, descarga los archivos de la pestaña [**Releases**](https://github.com/SrMochi02/PersonalBank/releases):

- **Windows (PC):** descarga `PersonalBank-v2.1.0-Windows-x64.zip`, descomprímelo y abre `PersonalBank.exe` *(no requiere instalar Java ni abre ventanas de consola)*.
- **Android:** descarga e instala `PersonalBank-v2.1.0-Android.apk`.

---

## Compilar desde código fuente

### 1. App de Escritorio PC (`desktop-java/`)
Requisitos: **JDK 21 LTS**.

```powershell
# Compilar y ejecutar las 14 pruebas automatizadas
.\desktop-java\build.bat

# Ejecutar en modo desarrollo
.\desktop-java\run-desktop.bat

# Generar ejecutable nativo Windows (sin consola): release\PersonalBank\PersonalBank.exe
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

## Sincronización LAN (PC ↔ Android)

1. Abre **PersonalBank** en tu PC (inicia automáticamente el servidor LAN y el descubrimiento UDP `8788`).
2. En **PersonalBank Android** conectado al mismo Wi-Fi, abre **Sync y Perfil** → **Descubrir PC en mi Wi-Fi** → ingresa el **PIN de 6 dígitos** que aparece en tu PC → **Sincronizar Ahora**.

---

## Próximas actualizaciones (Roadmap)

- Exportación de reportes mensuales a PDF / Excel.
- Plantillas de gastos fijos recurrentes (alquiler, servicios, transporte).
- Más idiomas (Portugués, Francés, etc.) sobre la arquitectura i18n introducida en v1.8.0.
- Mejoras continuas en el motor determinista de recomendaciones de ahorro y UX móvil/escritorio.

---

## Apoya el Proyecto (100% Opcional)

**PersonalBank es y siempre será 100% gratuito, código abierto (MIT), sin anuncios y sin suscripciones.**  
Si la app te ayudó a ordenar tus finanzas o ahorrar dinero y te nace invitarme un café (o apoyar el pago único de $25 para publicarla gratis en Google Play Store), cualquier apoyo voluntario se agradece muchísimo — sin ningún compromiso:

[![Apoyar en Ko-fi](https://img.shields.io/badge/Inv%C3%ADtame%20un%20caf%C3%A9%20en-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/srmochi)

---

## Licencia

Distribuido bajo la licencia **MIT** — consulta [LICENSE](LICENSE). Uso libre, gratuito y sin fines de lucro.
