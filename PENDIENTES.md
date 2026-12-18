# Pendientes

Lista de pendientes del sistema. Cuando preguntes "¿tenemos pendientes?", se revisa este archivo.

## Pedidos por Ely

- [ ] **Revisar las cuotas sin usar** (depurar el catálogo de cuotas).
  - Correr la consulta de uso por cuota (cuántos usuarios tiene cada una) y ver cuáles quedan en cero.
  - Revisar montos duplicados por año en `cuota_monto`.
  - Revisar usuarios con cuota pero sin monto del año actual (su luz no genera adeudo sin avisar).
  - Revisar usuarios sin cuota asignada.
  - Mover usuarios de cuotas repetidas a una sola, dar de baja (`estatus = 0`) las que no se usen y aclarar cada una en `observaciones`.
  - Negocios: van por niveles (0 a 5 y Especial); confirmar que el usuario de cada negocio tenga la cuota correcta con monto en cada año.
  - Opcional: pantalla de auditoría de cuotas dentro del sistema (uso por cuota, cuotas sin usuarios, usuarios sin monto del año, duplicados).

## Abiertos de esta sesión (mencionados, sin cerrar)

- [ ] Mantenimiento de red: definir a quién aplica. Hoy se calcula para todos los usuarios con luz de 2024 y 2025. Si se decide que no aplica a algunos, agregar una opción "aplica mantenimiento" en la ficha del usuario (sin definir la regla no se agrega el campo).
- [ ] Cartas no entregadas: si el usuario llega a pagar la multa de una carta que no se entregó, decidir si siempre se condona o depende del caso (propuesta: alerta en el recibo con "Cobrar" o "Condonar").
- [ ] Usuario 745: confirmar por qué la luz de 2025 y 2026 no aparece como pendiente (falta cuota capturada de esos años o ya está pagada). Hay dos consultas para revisarlo.
- [ ] Carta de adeudo: los cargos con concepto "Mtto" también se suman a la multa acumulada además del mantenimiento calculado; puede estar duplicando ahí.
- [ ] Renuncia temporal: decidir si también debe frenar el cálculo de la cuota (hoy solo pausa las cartas).
- [ ] Impresión directa de tickets por Ethernet (sin diálogo de impresión), si se quiere evitar la configuración de papel.
- [ ] Convertir las marcas de "Años pagados" 2021 a 2023 del usuario 745 a condonación (dar de baja la marca y registrar la condonación).
- [ ] Compilar y probar el backend (cobro por monto, cortes y condonaciones, ingresos por concepto, mapeo de domicilio): no se ha podido compilar en el entorno de trabajo.
- [ ] Probar en papel el ticket con densidad +3, corte por página y tamaño 72 x 2000 mm.
