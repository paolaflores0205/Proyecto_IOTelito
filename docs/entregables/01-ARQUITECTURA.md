# Arquitectura del sistema — IoTelito

Sistema para la gestión de reservas de alojamiento en hoteles vía aplicación móvil
(1TEL05 – Servicios y Aplicaciones para IoT, 2026-2).

## 1. Estilo arquitectónico y modularidad

IoTelito adopta una **arquitectura distribuida de Estilo Basado en Servicios (*Service-Based Architecture*)** con partición por dominio, capa de entrada **API Gateway** y bases de datos separadas por dominio (Firestore NoSQL para el ecosistema hotelero y MySQL relacional para el ecosistema de taxistas). Internamente, cada unidad desplegable (*quanta*) aplica una estructura monolítica modular:

1. **Quanta 1 — Aplicación móvil principal** (Android nativo, Java, API 34+): monolito modular por rol y dominio (`superadmin`, `hoteladmin`, `taxista` y cliente) organizado en capas internas (`ui` → `data`/repositorios → `model` + caché local `Room`), aplicando **MVVM (`ViewModel` + `LiveData`)** en los módulos Superadmin y Taxista.
2. **Quanta 2 — Aplicación web de gestión de taxistas** (Spring Boot 3.5 + RDS MySQL): monolito modular en capas (`Controller` → `Service` → `Repository`) para autoregistro de taxistas, aprobación por el Superadmin y exposición de la **API REST (`/api/v1`)**.
3. **Servicios gestionados de soporte:** Firebase (Authentication, Cloud Firestore y Cloud Messaging) y funciones serverless en AWS (Lambda + API Gateway + S3 privado para fotos; EventBridge + Lambda + Secrets Manager para avisos push).

**Modularidad (cohesión, acoplamiento y connascencia):**
- **Alta cohesión** al agrupar paquetes móviles y subcolecciones de Firestore por dominio (`hotels/{id}/rooms`, `hotels/{id}/services`, `reservations/{id}/consumptions`, `reservations/{id}/messages`).
- **Bajo acoplamiento entre dominios** mediante contrato explícito **OpenAPI 3.0.3** (`docs/api-taxis-v1.yaml`) y URLs firmadas temporales para S3 (sin credenciales AWS en el APK ni acceso directo a MySQL).
- **Compromiso (*trade-off*) explícito:** existe **connascencia dinámica de datos** entre Firestore y MySQL sobre los identificadores lógicos (`reservaId`, `clienteUid`, `hotelId`), mitigada con validaciones en el backend REST contra Firestore antes de registrar traslados y alta atómica del taxista en Firebase al aprobar su solicitud.

---

## 2. Vistas arquitectónicas

### 2.1. Vista de Contexto (Modelo C4 — Nivel 1)

```mermaid
flowchart TB
    CL["Cliente<br/>[Persona]"]
    AD["Administrador de Hotel<br/>[Persona]"]
    TX["Taxista<br/>[Persona]"]
    SA["Superadmin<br/>[Persona]"]

    SYS["Sistema IoTelito<br/>[Sistema de Software · Basado en Servicios]<br/>App Android nativa (4 roles) + Web/API REST de taxistas"]

    FB["Google Firebase<br/>[Sistema Externo · BaaS]<br/>Auth (JWT), Firestore (NoSQL), FCM"]
    AWS["Amazon Web Services<br/>[Sistema Externo · Cloud]<br/>S3 privado, Lambda, EventBridge, API Gateway, EC2, RDS MySQL"]
    OSM["OpenStreetMap / OSRM<br/>[Sistema Externo · Mapas]<br/>Cartografía osmdroid y enrutamiento vial"]

    CL -- "App Android [HTTPS]" --> SYS
    AD -- "App Android [HTTPS]" --> SYS
    TX -- "Web + App Android [HTTPS/REST]" --> SYS
    SA -- "App + Panel Web [HTTPS/REST]" --> SYS

    SYS -- "Auth, NoSQL y Push [HTTPS/TLS]" --> FB
    SYS -- "URLs firmadas, API /api/v1 y RDS [HTTPS / JDBC+TLS]" --> AWS
    SYS -- "Tiles y rutas por calles [HTTPS/JSON]" --> OSM
```

### 2.2. Vista de Contenedores y Despliegue (C4 Nivel 2 / Despliegue)

```mermaid
flowchart LR
    subgraph Dispositivos
        APP["App Android<br/>(cliente, admin de hotel,<br/>taxista, superadmin)"]
        NAV["Navegador<br/>(taxista y superadmin)"]
    end

    subgraph Firebase["Firebase · proyecto iot-telito"]
        AUTH["Authentication<br/>(correo y contraseña · JWT)"]
        FS[("Cloud Firestore<br/>NoSQL")]
        FCM["Cloud Messaging<br/>(notificaciones push)"]
    end

    subgraph AWS1["AWS · cuenta de fotos y avisos"]
        APIF["API Gateway HTTP<br/>iot-telito-imagenes"]
        LF["Lambda<br/>iot-telito-imagenes-api"]
        S3F[("S3 iot-telito-imagenes<br/>fotos de perfil y hoteles")]
        EB["EventBridge<br/>cada 1 minuto"]
        LN["Lambda<br/>iot-telito-notificaciones"]
        SM["Secrets Manager<br/>cuenta de servicio Firebase"]
    end

    subgraph AWS2["AWS · cuenta de la web de taxistas"]
        APIT["API Gateway HTTP<br/>iot-telito-taxiweb (HTTPS)"]
        EC2["EC2 t3.micro<br/>Spring Boot 'taxiweb' :8081"]
        RDS[("RDS MySQL 8.4<br/>base iotelito_taxis")]
        S3T[("S3 iotelito-taxiweb<br/>documentos del taxista")]
        SSM["Parameter Store<br/>secretos de la web"]
    end

    APP -- "login (token JWT)" --> AUTH
    APP -- "hoteles, reservas, consumos, chat,<br/>checkout (reglas de seguridad)" --> FS
    APP -- "URL firmada para subir/leer fotos" --> APIF --> LF --> S3F
    LF -- "valida token" --> AUTH
    EB --> LN -- "lee eventos" --> FS
    LN -- "envía avisos" --> FCM --> APP
    LN --> SM

    APP -- "API REST /api/v1 (token Firebase)" --> APIT --> EC2
    NAV -- "registro y panel" --> APIT
    EC2 -- "JDBC + TLS" --> RDS
    EC2 -- "documentos" --> S3T
    EC2 -- "lee secretos" --> SSM
    EC2 -- "verifica token (JWKS)<br/>crea cuenta del taxista aprobado" --> AUTH
    EC2 -- "perfil del taxista y datos<br/>de la reserva (REST)" --> FS
    EC2 -- "avisos de taxi y chat" --> FCM
```

### 2.3. Vista de Tiempo de Ejecución (Estados y Secuencia UML)

#### Ciclo de estados — Reserva (Firestore) y Servicio de Taxi (MySQL / API REST)

```mermaid
stateDiagram-v2
    direction LR
    [*] --> CONFIRMADA
    CONFIRMADA --> EN_CHECKOUT : solicita checkout + valoración
    EN_CHECKOUT --> FINALIZADA : transacción hotelCheckouts
    FINALIZADA --> [*]
```

```mermaid
stateDiagram-v2
    direction LR
    [*] --> SOLICITADO
    SOLICITADO --> ASIGNADO : POST /aceptar (exclusivo)
    ASIGNADO --> EN_CAMINO : POST /estado
    EN_CAMINO --> EN_TRASLADO : POST /estado
    EN_TRASLADO --> FINALIZADO : POST /finalizar (QR)
    FINALIZADO --> [*]
```

#### Secuencia — Taxi gratuito al aeropuerto

```mermaid
sequenceDiagram
    participant C as Cliente (app)
    participant API as Web de taxistas (API REST)
    participant T as Taxista (app)
    C->>API: POST /servicios (reserva, aeropuerto) — si alcanza el monto mínimo del hotel
    T->>API: GET /servicios/disponibles (polling cada 10 s)
    T->>API: POST /servicios/{id}/aceptar → ASIGNADO (solo un taxista gana)
    loop Durante el servicio activo
        T->>API: PUT /servicios/{id}/ubicacion (GPS cada 15 s)
        C->>API: GET /servicios/{id} (datos, vehículo, valoración y mapa)
    end
    T->>API: POST /servicios/{id}/estado → EN_CAMINO → EN_TRASLADO
    C->>API: GET /servicios/{id}/qr (muestra el QR)
    T->>API: POST /servicios/{id}/finalizar (lee el QR) → FINALIZADO
    C->>API: POST /servicios/{id}/calificacion
```

---

## 3. Componentes e interfaces

| Componente | Tecnología | Responsabilidad |
|---|---|---|
| App móvil | Android nativo, Java, minSdk 34, View Binding, Navigation, RecyclerView, Room, OSMDroid, ZXing / ML Kit | Interfaz de los 4 roles. Habla con Firebase, la API de fotos y la API REST de taxis. |
| Firebase Authentication | Correo y contraseña (JWT) | Identidad de todos los usuarios. La web de taxistas también valida estos tokens. |
| Cloud Firestore | NoSQL de documentos | Persistencia principal: usuarios, hoteles, habitaciones, servicios, reservas, consumos, chat cliente–hotel, comprobantes, bloqueos y logs. Protegido por `firestore.rules`. |
| Firebase Cloud Messaging | Push | Avisos de checkout, cobro y taxi al celular. |
| API de fotos | API Gateway HTTP + Lambda Node.js + S3 | Entrega URLs firmadas para subir y ver fotos de perfil y hoteles, validando rol/propiedad. |
| Emisor de avisos | EventBridge (cada minuto) + Lambda Node.js + Secrets Manager | Revisa cambios en reservas/comprobantes y despacha push sin duplicados (`pushDeliveries`). |
| Web de gestión de taxistas | Spring Boot 3.5, Thymeleaf, Spring Security, JPA | Autoregistro con documentos, panel del Superadmin (aprobar/rechazar/flota/reportes), logs y API REST `/api/v1`. |
| Base de la web | Amazon RDS MySQL 8.4 (`iotelito_taxis`) | Taxistas, documentos, pedidos, servicios, ubicaciones, calificaciones, chat de taxi y logs. |
| Documentos del taxista | Amazon S3 privado | Fotos y documentos subidos al registrarse; el panel los muestra con URLs firmadas temporales. |
| Entrada HTTPS | Amazon API Gateway (HTTP API) | Expone en HTTPS la web y la API REST que corren en la EC2. |

### Contrato API REST (`docs/api-taxis-v1.yaml` — OpenAPI 3.0.3, 20 operaciones)
Base: `https://bkmx72ue4k.execute-api.us-east-1.amazonaws.com/api/v1`

| Grupo | Operaciones |
|---|---|
| Públicas | `GET /health`, `GET /aeropuertos` |
| Taxista | `GET /taxistas/me`, `PUT /taxistas/me/disponibilidad`, `GET /taxistas/me/servicio-activo`, `GET /taxistas/me/servicios`, `GET /servicios/disponibles`, `POST /servicios/{id}/aceptar`, `POST /servicios/{id}/estado`, `PUT /servicios/{id}/ubicacion`, `POST /servicios/{id}/finalizar` (con QR) |
| Cliente | `POST /servicios`, `GET /servicios/{id}`, `GET /servicios/{id}/qr`, `POST /servicios/{id}/calificacion` |
| Ambos | `GET/POST /servicios/{id}/mensajes`, `PUT /notificaciones/dispositivo` |
| Superadmin | `GET /taxistas`, `PATCH /taxistas/{id}/activo` |

---

## 4. Registro de Decisiones Arquitectónicas (ADRs)

| ID y Decisión | Estado | Contexto | Alternativas evaluadas | Consecuencias / Trade-offs |
|---|---|---|---|---|
| **ADR-01** · Estilo Basado en Servicios (Firebase + Spring Boot/MySQL) | Aceptado | App Android con NoSQL y web independiente de taxistas sin acceso directo a MySQL. | Monolito único en Firebase; microservicios puros con Kubernetes. | Aísla dominios y equipos con baja complejidad; introduce connascencia dinámica de IDs entre Firestore y MySQL. |
| **ADR-02** · S3 privado + Lambda + URLs firmadas para imágenes | Aceptado | Guardar fotos sin buckets públicos ni secretos AWS dentro del APK. | Firebase Storage directo; Base64 en Firestore. | Valida rol y hotel en servidor antes de emitir firma; agrega 1 llamada HTTPS previa por subida/lectura. |
| **ADR-03** · EventBridge (1 min) + Lambda + Secrets Manager para FCM | Aceptado | Plan Spark no habilita Cloud Functions con salida externa. | Cloud Functions en Plan Blaze; polling desde la app. | Costo US$ 0 y deduplicación vía `pushDeliveries`; latencia máxima de 60 s en avisos. |
| **ADR-04** · Índices `roomNights` y `clientNights` para reservas | Aceptado | Firestore carece de joins y restricciones `UNIQUE` por rangos de fechas. | Validación solo en cliente; consulta previa no atómica. | Garantiza atomicidad ACID y permite reservas consecutivas `[entrada, salida)`; añade 2 documentos por noche reservada. |
| **ADR-05** · OpenAPI 3.0.3 (`/api/v1`) + JWT Firebase + timeout 10 s | Aceptado | Integración paralela app–web con tolerancia a caídas de red. | Acceso JDBC directo o protocolo propietario sin timeout. | Permite API simulada para pruebas y degradación controlada; exige mantener el contrato YAML al día. |

---

## 5. Seguridad, Escenarios de Calidad y Riesgos

### Escenarios de calidad verificados
| Atributo | Evento / Estímulo | Reacción del sistema | Métrica / Verificación |
|---|---|---|---|
| Integridad y concurrencia | Dos reservas simultáneas sobre la misma habitación y fechas | Transacción sobre `roomNights`/`clientNights` rechaza la segunda | 0 solapamientos (CL-07/CL-08) |
| Tolerancia a fallos | Indisponibilidad de la API REST de taxistas | Timeout de 10 s y aviso al usuario sin afectar reservas/chat/checkout | Timeout ≤ 10 s; 0 % impacto en módulo hotel (SQ-05) |
| Seguridad y control de acceso | Acceso a datos ajenos o escalamiento de rol | `firestore.rules` + validación JWT (emisor, audiencia y firma) en Spring Security | 100 % bloqueado (SQ-01 a SQ-04, WB-06) |
| Desempeño / trazabilidad GPS | Servicio de taxi activo (`ASIGNADO` → `EN_TRASLADO`) | `Foreground Service` envía GPS periódico; mapa `osmdroid` actualiza ruta | Envío GPS cada 15 s; pedidos cada 10 s |
| Mantenibilidad e interoperabilidad | Evolución independiente de app móvil y web | Contrato OpenAPI 3.0.3 y baterías automatizadas | 191 pruebas JVM Android + 59 pruebas Java web |

### Riesgos arquitectónicos identificados
- **Latencia de notificaciones push (hasta 60 s)** por el disparo de EventBridge cada minuto → en producción migrar a disparadores reactivos (Cloud Functions / SQS).
- **Polling cada 10 s de pedidos disponibles** en el módulo taxista → escalar con WebSockets o notificación push al crearse una solicitud.
- **Instancia única EC2 y RDS Single-AZ** en AWS Academy → en producción habilitar RDS Multi-AZ, Auto Scaling y Elastic IP.

---

## 6. Despliegue

| Pieza | Dónde |
|---|---|
| App | APK instalable desde Android Studio (rama `integracion-cliente` / `feat/hotel-admin`). |
| Firebase | Proyecto `iot-telito`; reglas publicadas desde `firestore.rules`. |
| API de fotos y emisor de avisos | Cuenta AWS de laboratorio (`us-east-1`). |
| Web de taxistas | EC2 `servidor-proyecto-web` (servicio `taxiweb`, puerto `8081`) + RDS `iotelito-db` + API Gateway `bkmx72ue4k`, en cuenta AWS de laboratorio. |

Detalle de instalación: [04-MANUAL-INSTALACION.md](04-MANUAL-INSTALACION.md).
Costos: [03-COSTO-OPEX.md](03-COSTO-OPEX.md). Datos: [02-BASE-DE-DATOS.md](02-BASE-DE-DATOS.md).
