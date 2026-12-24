# Control Universal (memoria del proyecto)

App Android (Kotlin + Compose) de control remoto por IR: TVs, cajas de TV y aires. Repo sin Android Studio: se compila en GitHub Actions.

## Estructura
- `app/src/main/java/com/claudia/controltv/`: `IrEngine` (protocolos), `Data` (modelos, descarga, guardados), `Ui` (botones),
  `MainActivity` (inicio y botonera TV), `SearchScreen`, `ScanDialog`, `ManualDialog` (TV), `AcSearch` (aire),
  `BeepAnalyzer` (reconoce el pitido, sin Android) y `BeepDetector` (microfono).
- `AcProtocols` (genera Coolix, Midea, Gree y LG; sin Android), `AcPanel` (control completo del aire), `Popular` (orden por ventas).
- `brands/` (TV), `brands/box/` (cajas) y `brands/ac/` (aire): los generan `tools/build_brands.py` y `tools/build_ac.py`.

## Decisiones
- El numero de codigo es el orden del perfil dentro de su marca; no reordenar (hay TVs guardados).
- Colores en `Theme.kt`, tomados del icono. Botoneras: cabecera fija, cruz redonda, balancines de volumen y canal.
- El APK sigue llamandose `ControlTV.apk` y el applicationId no cambia (se actualiza sin desinstalar).
- Firma fija `app/debug.keystore` y versionCode = numero de compilacion, para actualizar sin desinstalar.
- APK solo en Releases (tag `apk-latest`), sin upload-artifact.
- Guardados en SharedPreferences: `tvs`, `acs`, `boxes` y `acstate` (grados/modo).
- Inicio por secciones (TV, Caja TV, Aire); renombrar/borrar en el menu de cada equipo. Piezas comunes en `Layout.kt`.
- En las busquedas, con la marca elegida el buscador se oculta y queda "Cambiar".
- "Todas las marcas" prueba primero las mas vendidas (`Popular`); los numeros no cambian.

## Bugs resueltos
- No se podia actualizar: cada compilacion firmaba distinto -> firma fija.
- Simbolos como el de encendido salian como cuadrado en el celular -> usar texto.
- El TV del usuario (BGH) traia pocos botones -> "Buscar comando de un boton".
- Al deslizar la pantalla se enviaban senales: `IrKey` envia al soltar (onTap), no al tocar (onPress).

## Pendiente
- Importar senales capturadas. 
- Probar en celular real la escucha del pitido y el control completo del aire.

## Convenciones
- Commits como Carlos Hugo Aguilera. No compilar sin que lo pidan. Pedir confirmacion antes de programar.
- Pie "Desarrollado por TicsSolutions" + telefono. Falta un dato: hacer parpadear el lugar, no mensaje rojo.
