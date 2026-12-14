# Verificacion Web / API

Base de trabajo: `2898251`, rama `feat/taxi-api-web`. Solo modulo web.

## Cobertura

La suite usa H2 en modo MySQL, MockMvc, JWT de prueba y dobles de
Firestore/Firebase/S3. Una prueba automatizada aprobada no certifica el
inicio de sesion con tokens Firebase reales ni la entrega de correos.

| Caso | Evidencia automatizada | Verificacion externa restante |
| --- | --- | --- |
| WB-01/02 | Registro, adjuntos, duplicados, formatos y rollback | Fotografias reales en S3 segun entorno |
| WB-03 | Aprobacion y vinculacion; error Firebase revierte | Entrega efectiva de correo |
| WB-04 | Edicion web y lectura API; identidad inmutable; CSRF; placa duplicada | Repetir con sesion real tras despliegue |
| WB-05/06 | Health, aeropuertos, errores 401; comprobados tambien en AWS | Ninguna para las peticiones publicas comprobadas |
| WB-07 | Rol CLIENT rechazado en rutas TAXISTA y viceversa | Ambos tokens reales |
| WB-08 | Pedido, aceptacion, estados, ubicacion, QR, fin y calificacion | Ciclo E2E con reserva y tokens reales |
| WB-09 | Dos workers simultaneos, HTTP 200/409, una sola fila | Repetir carrera en MySQL para certificar ese motor |
| WB-10 | Cinco y tres dan 4.0; segunda calificacion rechazada | Repetir con tokens reales si se exige E2E |
| WB-11 | Codigos 400/401/403/404/409, esquema Error y fecha UTC | Auditoria exhaustiva de todos los timestamps en AWS |
| WB-12 | Prueba preparada para MySQL 8 local desechable | Ejecutar con Docker operativo |

## Ejecucion

Desde la raiz de este modulo, en PowerShell:

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
.\deploy\comprobar-api.ps1
.\deploy\comprobar-mysql.ps1
```

El ultimo comando necesita Docker iniciado y crea un contenedor MySQL 8.4
aislado, expuesto solo en loopback. Lo elimina al terminar. Nunca apunta
al RDS existente. La prueba se omite en la suite normal si no se configura
`IOTELITO_TEST_MYSQL_URL` con la base local permitida.

Para comprobaciones de rol reales, el script API recibe los tokens por
`TAXI_CLIENT_TOKEN` y `TAXI_DRIVER_TOKEN` del entorno. No los imprime ni los
guarda. Sin ellos informa PENDIENTE; no inventa credenciales. No crea
servicios con esos tokens: la peticion de creacion usa el rol incorrecto
y debe ser rechazada.

## Edicion limitada

En el detalle de un taxista APROBADO, la seccion Actualizar datos permite
telefono, domicilio, categoria/vencimiento de licencia y datos del vehiculo.
Nombres, apellidos, correo de acceso, documento, nacimiento, numero de
licencia, rol, UID y estados no se asignan desde este formulario. La
restriccion se aplica en binding y en la lista de asignaciones del servicio.
Las decisiones y el cambio de disponibilidad conservan sus flujos propios.
Los documentos adjuntos existentes no se reemplazan desde este editor.

La API tampoco permite activar una solicitud pendiente o rechazada.
Cada actualizacion valida los mismos formatos del registro y registra al
administrador responsable en logs_sistema.

## Despliegue

`deploy/actualizar-web-seguro.sh` recibe el JAR previamente transferido a
`/tmp/taxiweb-verificado.jar`, respalda el artefacto anterior, reinicia
taxiweb y comprueba health. Si falla, restaura el respaldo. No ejecuta
DDL/DML ni modifica las credenciales de la instancia.
