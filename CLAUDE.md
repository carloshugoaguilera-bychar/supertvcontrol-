# Control TV (memoria del proyecto)

App Android (Kotlin + Compose) de control remoto por IR: TVs y aires. Repo sin Android Studio: se compila en GitHub Actions.

## Estructura
- `app/src/main/java/com/claudia/controltv/`: `IrEngine` (protocolos), `Data` (modelos, descarga, guardados), `Ui` (botones),
  `MainActivity` (inicio y botonera TV), `SearchScreen`, `ScanDialog`, `ManualDialog` (TV), `AcSearch` (aire),
  `BeepAnalyzer` (reconoce el pitido, sin Android) y `BeepDetector` (microfono).
- `brands/` (TV) y `brands/ac/` (aire): los generan `tools/build_brands.py` y `tools/build_ac.py`.

## Decisiones
- El numero de codigo es el orden del perfil dentro de su marca; no reordenar (hay TVs guardados).
- Firma fija `app/debug.keystore` y versionCode = numero de compilacion, para actualizar sin desinstalar.
- APK solo en Releases (tag `apk-latest`), sin upload-artifact.
- Guardados en SharedPreferences: `tvs` y `acs`.

## Bugs resueltos
- No se podia actualizar: cada compilacion firmaba distinto -> firma fija.
- Simbolos como el de encendido salian como cuadrado en el celular -> usar texto.
- El TV del usuario (BGH) traia pocos botones -> "Buscar comando de un boton".

## Pendiente
- Cajas de TV. Importar senales capturadas. Logo nuevo (control universal).
- Probar en celular real la escucha del pitido.
- Por confirmar: los botones envian al tocar, tambien al deslizar la pantalla (`IrKey` usa onPress).

## Convenciones
- Commits como Carlos Hugo Aguilera. No compilar sin que lo pidan. Pedir confirmacion antes de programar.
- Pie "Desarrollado por TicsSolutions" + telefono. Falta un dato: hacer parpadear el lugar, no mensaje rojo.
