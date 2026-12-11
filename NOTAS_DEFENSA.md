# Notas de defensa

- **Arquitectura:** MVVM + Repository. La UI (`RobotScreen`) solo recibe `RobotUiState` y lambdas; `RobotViewModel` expone `StateFlow`; `RobotRepository` es el único que conoce Retrofit y Room. Room es la fuente de verdad: la UI muestra siempre lo guardado y nunca la respuesta HTTP.
- **Flota:** un GET exitoso reemplaza todo en una transacción (`reemplazarTodos`, junto con `sync_state.lastSuccessAt`); un error no toca Room.
- **4 estados:** (1) Carga inicial: sin robots, sin `lastSuccessAt` y con la consulta en curso. (2) Vacía confirmada: sin robots pero con `lastSuccessAt`. (3) Error sin datos: sin robots, sin `lastSuccessAt` y consulta fallida. (4) Error con datos: hay robots y la consulta falló, con aviso.
- **Crítico** (`Robot.isCritical`): `status == "ERROR"` o `battery < 20` (20% no es crítico). El filtro está en `SavedStateHandle`.
- **Solicitud permitida** (`validarSolicitud`): IDLE, batería >= 20, telemetría <= 30 s (`now - updatedAt`) y sin solicitud en curso para ese robot. Se valida en el botón y de nuevo en el ViewModel; un reloj en el ViewModel recalcula la antigüedad cada segundo.
- **Resultados:** EnCurso, Aceptada (no confirma ejecución física), Rechazada (`accepted == false`, con detalle) y Desconocida (falla de comunicación). Nunca se reenvía solo.
- **Pruebas** (verificadas en emulador; el comportamiento coincide con lo indicado):
  1. `fetchMode` NORMAL, luego `HTTP_ERROR`, tocar Actualizar → siguen R01-R03 con "No se pudo actualizar. Se muestran los últimos datos guardados" (caso 4).
  2. `THRESHOLD`, activar "Solo críticos" → solo R03 (ERROR); R02 con 20% no aparece y su botón sigue habilitado.
  3. `operationMode` TIMEOUT, solicitar en R01 y rotar → "Resultado desconocido…", sin segundo POST (el log `RobotMock` no suma POST).
- **Escenarios para demostrar:** `http_error`/`timeout` (datos conservados), `empty` (flota vacía confirmada), `http_error` + `adb shell am kill` (Room tras muerte del proceso), `normal` + "Solo críticos" (R02 y R03), `threshold` (20% no es crítico), `operation_rejected` (rechazo), `operation_timeout` (desconocido), `stale` (bloqueo por telemetría de 60 s).
- **Limitaciones declaradas:** las solicitudes operativas no se persisten ante muerte del proceso (la consigna no lo exige); el directorio de operadores no se persiste. Release usa R8 y `proguard-rules.pro` mantiene los DTO que Gson lee por reflexión.