# Actualizacion de la web de taxistas

Alcance: Spring Boot y vistas web de `feat/taxi-api-web`. No incluye Android.

- Login Superadmin con Firebase Auth y perfil SUPERADMIN activo en Firestore.
- Vinculacion SQL para conservar el panel y la auditoria.
- Recordar sesion por 14 dias con cookie segura (HTTPS). Configurar
  `IOTELITO_REMEMBER_KEY` con una clave aleatoria privada persistente en el servidor.
- Renovacion CSRF antes del registro para conservar los datos tras caducar la sesion.
- Validaciones de domicilio y vencimiento, formato automatico de placa y documentos
  obligatorios en Java (identidad, licencia, SOAT y tarjeta de propiedad).
- Flota limitada a aprobados habilitados, separada por disponibilidad. No se permite
  activar solicitudes pendientes o rechazadas.
- Reportes calculados desde RDS: servicios, valoraciones, fechas y destinos. Se excluyen
  correos `.demo@iotelito.com` y viajes con cliente UID `demo-`, sin borrarlos.
  Otras cuentas de pruebas sin esas convenciones pueden seguir contando.
- Menu plegable movil, fechas sin superposicion, tablas desplazables,
  checkbox visible y un solo control para mostrar contrasena.

## Pruebas

`./mvnw test` ejecuta las pruebas Java con H2 y dobles de Firebase/S3.
Las pruebas visuales opcionales `src/test/*.cjs` requieren Node, Playwright y Edge.
`PLAYWRIGHT_MODULE` permite usar una instalacion existente de Playwright.
Ejecutar las pruebas de vistas Java antes de `node src/test/responsive-audit.cjs`.
Las vistas autenticadas usan fixtures; login y registro se leen de la URL HTTPS del script.
`node src/test/csrf-live.cjs URL` prueba formularios vacios sin crear usuarios.

Los cuatro PDF y dos JPG en `output/pdf/adjuntos-prueba` son ficticios y sin validez.
Para regenerarlos: Python con reportlab, Pillow y Poppler (`pdftoppm` en PATH o
variable `PDFTOPPM`). Capturas y compilaciones no se incluyen en Git.

No se incluyen claves AWS ni cuentas de servicio Firebase.
Consultar `FIREBASE_SUPERADMIN_LOGIN.md` para la configuracion del login.
