# Aves de Chile — Guía del Proyecto (Para Kiro / Android Studio)

## Resumen del Proyecto
Aplicación Android en **Kotlin + Jetpack Compose (Material 3)** para explorar más de 520 especies de aves silvestres de Chile, identificar aves por foto o canto mediante **Firebase AI Logic (Gemini)**, gestionar un álbum personal offline, explorar un mapa interactivo con las **5 Macrozonas de Chile** (*Norte Grande*, *Norte Chico*, *Zona Central*, *Zona Sur* y *Zona Austral*), y registrar puntos seguros y accesibles de avistamiento.

## Estado Actual y Arquitectura
- **Modo Personal Offline (`LocalGuestStore.kt`)**: Todos los datos del usuario (álbum de fotos, avatares desbloqueados, bitácora de campo y puntos de avistamiento recomendados) se guardan en la memoria del dispositivo (`SharedPreferences` + almacenamiento interno), entrando de inmediato con **"Entrar como Invitado"** sin requerir correo ni nube.
- **Firestore Cerrado (`firestore.rules`)**: Las reglas en la nube están configuradas en bloqueo total (`allow read, write: if false;`) para proteger el proyecto en repositorios públicos.
- **Identificación con IA (`GeminiBirdIdentifier.kt`)**: Utiliza `Firebase.ai` (`gemini-3.8-flash`) junto con **Firebase App Check** (`AppCheckInit.kt`).

## Solución al error `Default FirebaseApp is not initialized`
Cuando el proyecto se compila fuera de AI Studio (por ejemplo en GitHub Actions o Kiro) **sin el archivo `app/google-services.json`**, Gradle omite los recursos de Firebase (`google_app_id`, `google_api_key`, `project_id`), provocando que `FirebaseApp.initializeApp(context)` no inicialice la app y falle la IA.

Para que la IA funcione al compilar en Kiro / Android Studio o GitHub Actions:
1. Asegúrate de mantener `app/google-services.json` dentro de `app/`.
2. En GitHub Actions (`.github/workflows/build-apk.yml`), si `app/google-services.json` no se sube al repositorio, pega su contenido en **Settings → Secrets and variables → Actions → `GOOGLE_SERVICES_JSON`**.
3. En `MainActivity.onCreate()`, `configureAppCheck(this, intent)` inicializa `FirebaseApp` y `FirebaseAppCheck` antes de montar la UI.

## Estructura Principal
- `app/src/main/java/com/example/MainActivity.kt` — Punto de entrada, barra de navegación adaptativa, permisos y estado raíz.
- `app/src/main/java/com/example/model/Models.kt` — Modelos (`BirdSpecies`, `ChileMacrozone`, `BirdHotspot`, `RecommendedSpot`, `AlbumPhoto`, etc.).
- `app/src/main/java/com/example/data/BirdCatalogRepository.kt` — Carga de las +520 especies (`.tsv` en `assets/`) y puntos emblemáticos de las 5 macrozonas.
- `app/src/main/java/com/example/data/LocalGuestStore.kt` — Persistencia local en el teléfono.
- `app/src/main/java/com/example/ai/GeminiBirdIdentifier.kt` — Identificación multimodal (foto y audio WAV) con `Firebase.ai`.
- `app/src/main/java/com/example/ui/screens/` — Pantallas principales (`CatalogoScreen`, `IdentificadorScreen`, `AlbumPerfilScreen`, `MapaGuiaScreen`, `ForoScreen`, `AuthGateScreen`).
- `app/src/main/java/com/example/ui/components/DistributionMapCanvas.kt` — Mapa interactivo con las 5 macrozonas de Chile, islas Chiloé y Tierra del Fuego.
