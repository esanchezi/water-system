// Única fuente de estilos del ticket de 80 mm: la usa la vista previa del
// diálogo y también el iframe de impresión, para que lo que se ve en pantalla
// sea exactamente lo que sale en la impresora.
//
// Papel de 80 mm = ~72 mm imprimibles. Sin márgenes de página (@page margin 0)
// y alto automático, para que la térmica corte justo al terminar el ticket.
export const ESTILO_TICKET = `
  /* 72 x 2000 mm = "Roll paper 80 x 2000 mm" del driver de la Epson: Chrome lo elige solo y
     la reducción de papel del driver recorta el blanco del final. */
  @page { size: 72mm 2000mm; margin: 0; }
  .ticket-80 {
    width: 72mm;
    margin: 0 auto;
    /* 2 mm a los lados: con márgenes en Ninguno el texto pegaba al borde del papel. */
    padding: 3mm 2mm;
    box-sizing: border-box;
    background: #fff;
    color: #000;
    font-family: 'Courier New', Courier, monospace;
    font-size: 12px;
    line-height: 1.35;
    /* Todo en negritas: la térmica (203 dpi, 1 bit) casi no marca los trazos
       delgados del texto normal y salían muy claros. */
    font-weight: bold;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
  .ticket-80 .centro { text-align: center; }
  .ticket-80 .logo { display: block; height: 22mm; width: auto; margin: 0 auto 1mm; image-rendering: pixelated; }
  .ticket-80 .titulo { font-size: 14px; font-weight: bold; text-transform: uppercase; }
  .ticket-80 .subtitulo { font-size: 11px; }
  .ticket-80 .folio { font-size: 16px; font-weight: bold; margin: 2mm 0; }
  .ticket-80 .copia { border: 1px solid #000; display: inline-block; padding: 0 3mm; margin: 1mm 0; font-weight: bold; }
  .ticket-80 hr { border: 0; border-top: 1px dashed #000; margin: 2mm 0; }
  .ticket-80 .fila { display: flex; justify-content: space-between; gap: 2mm; }
  .ticket-80 .fila .valor { text-align: right; white-space: nowrap; }
  .ticket-80 .etiqueta { font-weight: bold; }
  .ticket-80 .linea { margin-bottom: 1mm; }
  .ticket-80 .linea .detalle { font-size: 11px; padding-left: 2mm; }
  .ticket-80 .total { font-size: 15px; font-weight: bold; }
  .ticket-80 .aviso-texto { font-size: 11px; white-space: pre-line; text-align: justify; margin-top: 1mm; }
  .ticket-80 .pie { font-size: 11px; margin-top: 2mm; }
`;
