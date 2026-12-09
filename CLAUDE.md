# AI Image Lab — guía para Claude

App Android (laboratorio) para editar y generar imágenes con modelos de IA **locales, en el dispositivo**.

## Reglas

- Responder y documentar en español.
- Todo el procesamiento de IA debe ser on-device. No agregar llamadas a APIs de IA en la nube sin que se pida.
- Los modelos no se versionan: van en `models/` (ignorado) y se documentan en `models/README.md` con su licencia.
- Las decisiones de arquitectura relevantes se registran como ADR en `docs/adr/NNNN-titulo.md`.
- Stack previsto: Kotlin + Jetpack Compose. Para diseño de capas/módulos usar el skill android-software-architect; para código, android-kotlin-expert.

## Entorno local

- `ANDROID_HOME=~/Android/Sdk` (platforms 34 y 36; build-tools 34.0.0 y 36.0.0; NDK 29.0.14206865 y CMake 3.31.6, que usa `:ai:mnn`)
- Compilar y probar: `./gradlew assembleDebug testDebugUnitTest`
- Gradle corre con JDK 21 (el Java del sistema no trae compilador)
- El Note 20 Ultra puede aparecer varias veces en `adb devices` (USB + Wi-Fi): usar `adb -s <serial>`
- Nuevas herramientas de IA: implementar `ImageTool` y registrarlas con `@Binds @IntoSet`; los generadores de texto a imagen implementan `ImageGenerator`
- MNN se compila desde el código en `.mnn/` (ignorado); SDXS se copia al teléfono con `./gradlew :ai:mnn:pushSdxsInt8` (int8, la que usa la app al empezar; se cuantiza en la computadora con el conversor de MNN parchado en `ai/mnn/patches/`) o `pushSdxs` (fp16)
- GFPGAN (corregir rostros) se copia al teléfono con `./gradlew :ai:litert:pushGfpgan`
- `adb` disponible en `platform-tools`
