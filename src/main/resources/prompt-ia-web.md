# Prompt para generar UI web del Dummy Credit Web - OpenFGA y ReBAC

Quiero que generes una única página HTML (incluye CSS y JavaScript embebidos) que proporcione una interfaz sencilla para ejecutar el flujo completo de la API **Dummy Credit** con los ocho pasos que describí. La página debe cumplir los siguientes requisitos:

## Diseño general
- La página está compuesta por un **sidebar** a la izquierda que lista, en orden, las opciones correspondientes a cada **rol** del proceso:
  1. **Asesor – Crear solicitud de crédito**
  2. **Asesor – Enviar documentos**
  3. **Operaciones – Asignar Analista de Riesgo**
  4. **Operaciones – Validar documentos**
  5. **Risk Assessment – Evaluar riesgo / Aprobar‑Rechazar**
  6. **Gerente – Aprobación del Gerente**
  7. **Operaciones – Desembolso**
  8. **Asesor y supervisor – Consultar solicitud**
- Cada ítem del sidebar debe ser clickeable y, al seleccionarlo, cargar en la zona principal de la página un **formulario** específico para ese paso.
- En la zona principal se muestra el título del paso, los campos necesarios y dos botones: **Ejecutar** y **Reset** (el reset limpia los campos de ese formulario y cualquier estado interno asociado).

## Credenciales y usuarios
- Cada formulario debe solicitar **usuario** y **clave** (Basic Auth) de forma independiente, porque pueden requerirse diferentes credenciales para distintos roles.
- Los campos de credenciales deben estar en el propio formulario del paso, no en un bloque global.
- El usuario podrá ingresar varios usuarios a lo largo del flujo; el código generado debe tomar las credenciales del formulario activo al hacer la petición.

## Detalles de los 8 pasos
Para cada paso, incluye los campos de solicitud que la API espera. Usa placeholders (p.ej. `/* TODO: rellenar */`) para que el generador de código los reemplace fácilmente.

1. **Crear solicitud de crédito** (POST `/api/requests`)
   - `clientId` (string)
   - `productId` (string)
   - `amount` (number)
   - `termMonths` (number)
   - ... cualquier otro campo que el endpoint requiera.
   - La respuesta contiene un `id`; este `id` debe guardarse en una variable JavaScript (`requestId`) para ser reutilizado en los pasos posteriores.

2. **Enviar documentos** (POST `/api/requests/{requestId}/documents`)
   - `documentType` (string)
   - `contentBase64` (string) – contenido del documento codificado en Base64.

3. **Asignar Analista de Riesgo** (POST `/api/requests/{requestId}/assign`)
   - `analystId` (string)

4. **Validar documentos** (POST `/api/requests/{requestId}/validate`)
   - No requiere payload adicional, solo la autorización.

5. **Evaluar riesgo / Aprobar‑Rechazar** (POST `/api/requests/{requestId}/risk-assessment`)
   - `decision` (string, valores posibles: `APPROVED` o `REJECTED`)
   - `comments` (string, opcional)

6. **Aprobación del Gerente** (POST `/api/requests/{requestId}/manager-approval`)
   - `approved` (boolean)
   - `managerId` (string)

7. **Desembolso** (POST `/api/requests/{requestId}/disbursement`)
   - `amount` (number)
   - `bankAccount` (string)

8. **Consultar solicitud** (GET `/api/requests/{requestId}`)
   - No necesita payload.

## Lógica de petición
- Cada petición se ejecuta con `fetch` usando el **header** `Authorization: Basic <base64(usuario:clave)>` que provenga de los campos del formulario activo.
- Los endpoints deben construirse a partir de la variable `requestId` obtenida en el paso 1.
- Después de cada llamada, muestra la respuesta JSON en un área de **log** bajo la forma:
  - Texto verde para respuestas exitosas.
  - Texto rojo para errores.
- El botón **Reset** debe limpiar los campos del formulario y, si corresponde, eliminar el `requestId` almacenado.

## Estilo y dependencias
- La página debe ser **autocontenida**: todo el CSS y JavaScript dentro del mismo archivo HTML.
- No se deben usar librerías externas (ni CDNs, ni npm). Sólo HTML5, CSS simple y JavaScript vanilla.
- El sidebar debe ser visible y fijo, con una lista ordenada y estilo minimalista.
- Los formularios pueden usar `<input>`, `<textarea>` o `<select>` según corresponda.
- Proporciona comentarios claros en el código indicando dónde completar los campos de payload.
- se adjunta collection Postman de guia de consumo de API.
## Comentario final
Al final del archivo, incluye un breve comentario (en español) indicando que este HTML es la UI generada a partir del prompt y que puede ser ajustado fácilmente.

---
**Instrucciones para el generador de código**: a partir de este prompt, produce un único archivo `index.html` (o cualquier nombre que elijas) que cumpla exactamente con lo descrito. No incluyas texto adicional fuera del código HTML.
