# Facturación electrónica DIAN

Bookflow envía a la DIAN la factura de cada cita a nombre del negocio que la presta.
Cada negocio factura con **su propio NIT**, su certificado y su resolución de numeración.
Bookflow no se conecta directo a la DIAN: lo hace a través de un proveedor con API,
detrás de la interfaz `ElectronicInvoiceProvider`. Hoy el proveedor es **MATIAS API**
en modalidad "casa de software".

## Qué documentos emite

| Tipo | Código | Cuándo usarlo |
|---|---|---|
| Factura electrónica de venta | CUFE | Sirve siempre, también a "consumidor final" (222222222222). |
| Documento equivalente POS electrónico | CUDE | Reemplaza al tiquete POS de papel (Res. DIAN 165 de 2023). |

El negocio elige uno en **Configuración del negocio → Facturación electrónica DIAN**. Cada
tipo usa su propia resolución de numeración.

## Lo que hace el administrador de Bookflow (una sola vez)

1. Crear la cuenta de casa de software en MATIAS API y un token de acceso personal (PAT).
   Para pruebas hay sandbox gratis: `https://sandbox-api.matias-api.com/api/ubl2.1`.
2. En Render, definir las variables:

   | Variable | Valor |
   |---|---|
   | `MATIAS_API_URL` | URL del sandbox o la de producción que entrega MATIAS |
   | `MATIAS_API_TOKEN` | El PAT (nunca en el repositorio) |
   | `EINVOICE_SOFTWARE_OWNER` | Nombre del dueño del software (sale en el POS) |
   | `EINVOICE_SOFTWARE_COMPANY` | Razón social del fabricante del software |
   | `EINVOICE_PROVIDER` | Opcional. `matias` (por defecto) o `none` para apagarlo |
   | `MATIAS_INVOICE_TYPE_ID` / `MATIAS_POS_TYPE_ID` | Opcional. Ids de tipo de documento de MATIAS (7 y 20) |

Sin `MATIAS_API_URL` y `MATIAS_API_TOKEN` la sección se ve pero no envía nada.

## Lo que hace cada negocio

1. **Habilitarse ante la DIAN** como facturador electrónico: RUT con correo, registro en el
   portal de habilitación eligiendo "software propio", y el set de pruebas. Con MATIAS el set
   se corre desde su panel. Cada NIT necesita su certificado de firma digital.
2. **Pedir la resolución de numeración** en MUISCA y asociar el prefijo.
3. El equipo de Bookflow crea el negocio en el panel de MATIAS y le entrega su identificador
   (`client_uuid`).
4. En **Configuración del negocio → Facturación electrónica DIAN**: pegar el identificador,
   el número de resolución, el prefijo, el rango autorizado, la fecha de vigencia y si es
   responsable de IVA. Encender "Emitir facturas electrónicas".

## Cómo funciona al facturar

- En la factura de la cita aparece **Enviar a la DIAN**. Bookflow toma el siguiente número
  de la resolución (con la fila bloqueada, para que dos cajas no usen el mismo), arma el
  documento y lo envía.
- **IVA:** los precios del catálogo se toman como precio final. Si el negocio es responsable
  de IVA, el impuesto se saca del precio y el total queda igual a lo cobrado.
- **Cupones:** el descuento se reparte entre los servicios en proporción a su precio.
- **Cliente sin documento:** sale como consumidor final; el correo cae al del negocio.
- **Rechazos y caídas:** si la DIAN rechaza o el proveedor no responde, la factura guarda el
  motivo y conserva su número; **Reintentar envío** usa ese mismo número.
- Una factura validada por la DIAN ya no se puede anular desde Bookflow: necesita una nota
  crédito (pendiente).

## Pendiente

- Notas crédito y débito.
- Probar el adaptador contra el sandbox de MATIAS con una cuenta real antes de producción:
  los ids de sus tablas (tipo de documento, tipo de identificación, medio de pago) se tomaron
  de su documentación pública y pueden necesitar ajuste.
- Otro proveedor (p. ej. Factus) es una clase más que implemente `ElectronicInvoiceProvider`.
