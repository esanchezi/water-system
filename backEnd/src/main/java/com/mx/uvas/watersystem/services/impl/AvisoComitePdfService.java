package com.mx.uvas.watersystem.services.impl;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

// PDF del "Aviso del Comité" (carta general: revisión de usuario, arreglos
// de toma, etc.) -- mismo estilo visual y misma sección "RAZÓN DE
// NOTIFICACIÓN" (firmas) que el resto de las cartas del Comité. El título
// es el asunto capturado; motivo y resolución se imprimen tal cual se
// capturaron. Formato tomado de Aviso_Revision_Usuario_Comite_Los_Lopez_v2.docx.
@Service
public class AvisoComitePdfService {

    private static final String LOGO_CLASSPATH = "pdf/logo_comite.png";
    private static final float MARGEN_LR = 32f;
    private static final float MARGEN_TB = 14f;

    private static final String[] MESES = {
            "enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    };
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Font fontComite = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, new Color(0, 90, 160));
    private final Font fontTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
    private final Font fontSubtitulo = FontFactory.getFont(FontFactory.HELVETICA, 10, Font.BOLDITALIC);
    private Font fontNormal = FontFactory.getFont(FontFactory.HELVETICA, 9f);
    private Font fontBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9f);
    private Font fontItalicChico = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 7.8f);
    private final Font fontFolio = FontFactory.getFont(FontFactory.HELVETICA, 7.8f);
    private final Font fontArticuloTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9f);
    private final Font fontReglamentoTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
    private final Font fontReglamentoBody = FontFactory.getFont(FontFactory.HELVETICA, 8.3f);
    private final Font fontReglamentoBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.3f);
    // Para mes/año llenados en automático dentro del texto -- en rojo,
    // negrita y subrayado, igual que un campo llenado a mano.
    private Font fontDatoLlenado = FontFactory.getFont(FontFactory.HELVETICA, 9f, Font.BOLD | Font.UNDERLINE, Color.RED);

    // Tamaño base de los textos de la página 1 (se reduce solo si el aviso no
    // cabe en una hoja).
    private static final float BASE_NORMAL = 9f;
    private static final float BASE_ITALICO = 7.8f;
    private static final float BASE_LEADING = 10.5f;
    private float leadingTexto = BASE_LEADING;

    private void aplicarEscala(double escala) {
        fontNormal = FontFactory.getFont(FontFactory.HELVETICA, (float) (BASE_NORMAL * escala));
        fontBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, (float) (BASE_NORMAL * escala));
        fontItalicChico = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, (float) (BASE_ITALICO * escala));
        fontDatoLlenado = FontFactory.getFont(FontFactory.HELVETICA, (float) (BASE_NORMAL * escala), Font.BOLD | Font.UNDERLINE, Color.RED);
        leadingTexto = (float) (BASE_LEADING * escala);
    }

    // Prueba si la página del aviso cabe en UNA hoja con esa escala.
    private boolean cabeEnUnaPagina(CartaComiteDatos carta, byte[] logoBytes, double escala) throws IOException, DocumentException {
        aplicarEscala(escala);
        Document prueba = new Document(PageSize.LETTER, MARGEN_LR, MARGEN_LR, MARGEN_TB, MARGEN_TB);
        PdfWriter writer = PdfWriter.getInstance(prueba, new ByteArrayOutputStream());
        prueba.open();
        agregarPaginaAviso(prueba, carta, logoBytes);
        boolean cabe = writer.getPageNumber() <= 1;
        prueba.close();
        return cabe;
    }

    // synchronized: la escala de los textos es estado compartido del servicio.
    public synchronized byte[] generarLote(List<CartaComiteDatos> cartas) throws IOException, DocumentException {
        Document document = new Document(PageSize.LETTER, MARGEN_LR, MARGEN_LR, MARGEN_TB, MARGEN_TB);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        PdfWriter.getInstance(document, salida);
        document.open();

        byte[] logoBytes = leerLogo();

        boolean primera = true;
        for (CartaComiteDatos carta : cartas) {
            if (!primera) {
                document.newPage();
            }
            primera = false;
            // Ajusta el tamaño del texto hasta que el aviso quepa en una sola hoja.
            double escala = 1.0;
            while (escala > 0.55 && !cabeEnUnaPagina(carta, logoBytes, escala)) {
                escala -= 0.04;
            }
            aplicarEscala(escala);
            agregarPaginaAviso(document, carta, logoBytes);
            document.newPage();
            agregarPaginaReglamento(document);
        }

        document.close();
        return salida.toByteArray();
    }

    private byte[] leerLogo() throws IOException {
        try (InputStream in = new ClassPathResource(LOGO_CLASSPATH).getInputStream()) {
            return in.readAllBytes();
        }
    }

    private void agregarPaginaAviso(Document document, CartaComiteDatos carta, byte[] logoBytes) throws DocumentException, IOException {
        Paragraph folio = new Paragraph("Folio de notificación No. " + carta.folioNotificacion(), fontFolio);
        folio.setAlignment(Element.ALIGN_LEFT);
        folio.setSpacingAfter(2f);
        document.add(folio);

        if (logoBytes != null) {
            Image logo = Image.getInstance(logoBytes);
            logo.scaleToFit(34, 34);
            logo.setAlignment(Element.ALIGN_CENTER);
            document.add(logo);
        }

        Paragraph comite = new Paragraph("COMITÉ DE AGUA POTABLE \"LOS LÓPEZ\"", fontComite);
        comite.setAlignment(Element.ALIGN_CENTER);
        comite.setSpacingBefore(1f);
        comite.setSpacingAfter(3f);
        document.add(comite);

        Paragraph titulo = new Paragraph("AVISO DEL COMITÉ", fontTitulo);
        titulo.setAlignment(Element.ALIGN_CENTER);
        titulo.setSpacingAfter(1f);
        document.add(titulo);

        Paragraph subtitulo = new Paragraph("(" + nullToVacio(carta.asunto()) + ")", fontSubtitulo);
        subtitulo.setAlignment(Element.ALIGN_CENTER);
        subtitulo.setSpacingAfter(3f);
        document.add(subtitulo);

        Paragraph fecha = new Paragraph();
        fecha.add(new Chunk("León, Guanajuato, a ______ de ", fontNormal));
        fecha.add(new Chunk(mesActual(), fontDatoLlenado));
        fecha.add(new Chunk(" de 20", fontNormal));
        fecha.add(new Chunk(anioActualDosDigitos(), fontDatoLlenado));
        fecha.add(new Chunk(".", fontNormal));
        fecha.setAlignment(Element.ALIGN_CENTER);
        fecha.setSpacingAfter(3f);
        document.add(fecha);

        PdfPTable datos = new PdfPTable(2);
        datos.setWidthPercentage(100);
        datos.setWidths(new float[]{42f, 58f});
        agregarFilaDatos(datos, "Nombre del usuario titular", nullToVacio(carta.nombreUsuarioTitular()));
        agregarFilaDatos(datos, "No. Casa", carta.noCasa() != null && !carta.noCasa().isBlank() ? carta.noCasa() : "");
        agregarFilaDatos(datos, "Domicilio de la toma", nullToVacio(carta.domicilioToma()));
        PdfPCell etiquetaMotivo = new PdfPCell(new Phrase("Motivo del aviso", fontBold));
        etiquetaMotivo.setPadding(3f);
        etiquetaMotivo.setBackgroundColor(new Color(240, 240, 240));
        datos.addCell(etiquetaMotivo);
        PdfPCell valorMotivo = new PdfPCell();
        agregarTextoConFormato(valorMotivo, carta.motivo());
        valorMotivo.setPadding(3f);
        datos.addCell(valorMotivo);
        datos.setSpacingAfter(3f);
        document.add(datos);

        agregarParrafoChicoItalico(document, "El Comité realizó una revisión de la situación del usuario arriba señalado, conforme a los "
                + "artículos aplicables del Reglamento Interno relacionados con el pago del servicio y el padrón de usuarios (ver texto "
                + "completo al reverso). A continuación se hace constar la resolución del Comité al respecto:");

        PdfPTable resolucion = new PdfPTable(1);
        resolucion.setWidthPercentage(100);
        PdfPCell celdaResTitulo = new PdfPCell(new Phrase("RESOLUCIÓN DEL COMITÉ", fontBold));
        celdaResTitulo.setPadding(3f);
        celdaResTitulo.setHorizontalAlignment(Element.ALIGN_CENTER);
        celdaResTitulo.setBackgroundColor(new Color(240, 240, 240));
        resolucion.addCell(celdaResTitulo);
        PdfPCell celdaRes = new PdfPCell();
        agregarTextoConFormato(celdaRes, carta.resolucion());
        celdaRes.setPadding(5f);
        celdaRes.setMinimumHeight(110f);
        resolucion.addCell(celdaRes);
        resolucion.setSpacingAfter(3f);
        document.add(resolucion);

        if (carta.fechaLimite() != null) {
            Paragraph plazo = new Paragraph();
            plazo.add(new Chunk("Plazo para cumplir lo indicado: ", fontBold));
            plazo.add(new Chunk(carta.fechaLimite().format(FORMATO_FECHA), fontDatoLlenado));
            plazo.add(new Chunk(". De no cumplirse, el Comité podrá aplicar lo que corresponda conforme al Reglamento Interno, "
                    + "incluido el corte del servicio.", fontNormal));
            plazo.setSpacingAfter(3f);
            document.add(plazo);
        }

        PdfPTable razonTitulo = new PdfPTable(1);
        razonTitulo.setWidthPercentage(100);
        PdfPCell celdaTitulo = new PdfPCell(new Phrase("RAZÓN DE NOTIFICACIÓN (llenar en el momento de la entrega)", fontBold));
        celdaTitulo.setPadding(3f);
        celdaTitulo.setHorizontalAlignment(Element.ALIGN_CENTER);
        razonTitulo.addCell(celdaTitulo);
        razonTitulo.setSpacingAfter(3f);
        document.add(razonTitulo);

        Paragraph razon = new Paragraph();
        razon.add(new Chunk("El día ______ de ", fontNormal));
        razon.add(new Chunk(mesActual(), fontDatoLlenado));
        razon.add(new Chunk(" de 20", fontNormal));
        razon.add(new Chunk(anioActualDosDigitos(), fontDatoLlenado));
        razon.add(new Chunk(", siendo las ______ horas, me constituí en el domicilio arriba señalado y (marcar lo que corresponda):", fontNormal));
        razon.setSpacingAfter(3f);
        document.add(razon);

        agregarParrafoChico(document, "(   ) Entregué el documento a la persona titular de la toma, quien firmó de recibido.");
        agregarParrafoChico(document, "(   ) Entregué el documento a: ______________________________________, quien dijo ser "
                + "__________________ del titular y firmó de recibido.");
        agregarParrafoChico(document, "(   ) La persona que atendió se negó a recibir o a firmar; se fijó copia en lugar visible del domicilio, "
                + "ante los testigos que firman al calce, con constancia fotográfica.");
        agregarParrafoChico(document, "(   ) No se encontró a persona alguna; se fijó copia en lugar visible del domicilio, ante los testigos que "
                + "firman al calce, con constancia fotográfica.");

        PdfPTable firmas = new PdfPTable(2);
        firmas.setWidthPercentage(100);
        firmas.setSpacingBefore(4f);
        firmas.setKeepTogether(true);
        firmas.addCell(celdaFirma("Notificador(a) por el Comité", "Nombre, cargo y firma"));
        firmas.addCell(celdaFirma("Recibí original de la notificación", "Nombre y firma"));
        firmas.addCell(celdaFirma("Testigo 1", "Nombre y firma"));
        firmas.addCell(celdaFirma("Testigo 2", "Nombre y firma"));
        document.add(firmas);

        Paragraph piePagina = new Paragraph("Este documento se levanta en dos tantos: uno para el usuario y otro, firmado de recibido, "
                + "para el archivo del Comité.", fontItalicChico);
        piePagina.setSpacingBefore(3f);
        piePagina.setAlignment(Element.ALIGN_CENTER);
        document.add(piePagina);
    }

    private void agregarPaginaReglamento(Document document) throws DocumentException {
        Paragraph titulo = new Paragraph("ARTÍCULOS DEL REGLAMENTO RELACIONADOS CON ESTE AVISO", fontReglamentoTitulo);
        titulo.setAlignment(Element.ALIGN_CENTER);
        titulo.setSpacingAfter(4f);
        document.add(titulo);

        Paragraph subtitulo = new Paragraph("Reglamento Interno del Comité de Agua Potable \"Los López\", a la vista de cualquier usuario en el "
                + "domicilio del Comité.", fontItalicChico);
        subtitulo.setAlignment(Element.ALIGN_CENTER);
        subtitulo.setSpacingAfter(3f);
        document.add(subtitulo);

        agregarArticulo(document, "Pago por familia y periodicidad", "Art. 5. Pago por familia y obligatoriedad de pago.", "El pago del servicio se realiza por familia, incluyendo los casos de viudez o de madre o padre soltero(a); el comité evaluará y determinará, caso por caso, si un domicilio califica bajo esta condición. Cuando en un domicilio habite una sola persona, ésta se agrupa para efectos de pago con la familia con la que reside. Están obligados al pago todos los usuarios sin excepción, incluidos los negocios, locales comerciales y personas que vendan alimentos u otros productos en la calle; el comité podrá definir, en su caso, un nivel de cuota diferenciado para negocios según su consumo.");
        agregarArticulo(document, null, "Art. 11. Periodicidad de pago.", "El usuario podrá cubrir su cuota conforme a alguna de las siguientes periodicidades: pago anual, cuyo plazo vence al término de enero y febrero; pago semestral, cuyo plazo vence al término de enero y de julio; o pago mensual, cuyo plazo vence al término de los primeros dos lunes de cada mes. Vencido el plazo correspondiente sin haberse cubierto el pago, se considera atraso para los efectos del artículo de intereses moratorios.");
        agregarArticulo(document, "Responsabilidad del titular y reporte del padrón", "Art. 15. Responsable de toma en tomas compartidas.", "Cuando una toma es compartida por varias familias o personas y quienes habitan el domicilio se nieguen a cubrir el pago, la deuda se cargará al usuario responsable o dueño registrado de la toma.");
        agregarArticulo(document, null, "Art. 15 Bis. Aviso de cambio de habitantes.", "El usuario titular o dueño registrado de la toma es responsable del pago del servicio correspondiente a todas las personas que habiten el domicilio. Cuando alguna de estas personas deje de habitar el domicilio, el titular deberá avisar por escrito al comité para actualizar el padrón. De no darse dicho aviso, el cobro correspondiente continuará aplicándose hasta que el aviso sea presentado.");
        agregarArticulo(document, null, "Art. 15 Ter. Reporte del padrón de habitantes y locales.", "El usuario titular de la toma deberá reportar por escrito al comité las personas y, en su caso, los negocios o locales comerciales que habiten o hagan uso del domicilio, conforme al Artículo 5. El comité podrá solicitar esta información en cualquier momento. Si el usuario se niega a proporcionarla, o proporciona información falsa, el caso se expondrá ante la asamblea para que ésta determine la cuota que corresponda.");
        agregarArticulo(document, "Cortes, multas e intereses", "Art. 19. Corte por falta de pago.", "La lista de corte la integran todos los usuarios que, conforme a la periodicidad de pago señalada en el Artículo 11, hayan incumplido su pago dentro del plazo correspondiente.");
        agregarArticulo(document, null, "Art. 20. Multa de corte y reconexión.", "Se aplicará una multa de $500.00 (quinientos pesos) por concepto de corte y reconexión del servicio. La visita del comité a un domicilio que ya se encuentre en la lista de corte (Artículo 19) tiene un costo de $200.00 por aviso, hasta por dos avisos. Si después del segundo aviso el usuario no se pone al corriente, en la tercera visita procede el corte del servicio. Para la reconexión, el usuario debe ponerse al corriente en sus pagos; los costos materiales del corte y la reconexión corren por separado, a cargo del usuario.");
        agregarArticulo(document, null, "Art. 22. Intereses moratorios.", "El incumplimiento de convenios o adeudos, una vez vencido el plazo de pago conforme al Artículo 11 (periodicidad de pago), genera un interés desde el primer día de atraso. El interés aplicable es de $3.00 (tres pesos) por día de atraso.");
        agregarArticulo(document, null, "Art. 22 Bis. Prelación en la aplicación de pagos.", "Cuando un usuario realice un pago y este no cubra la totalidad de lo adeudado, el pago se aplicará conforme al siguiente orden: primero a los intereses moratorios (Artículo 22); en seguida a las multas pendientes; después a las cooperaciones extraordinarias de mantenimiento (Artículo 10); y, por último, a la aportación ordinaria de energía eléctrica (CFE).");
    }

    private void agregarArticulo(Document document, String seccion, String tituloArticulo, String texto) throws DocumentException {
        if (seccion != null) {
            Paragraph tituloSeccion = new Paragraph(seccion, fontArticuloTitulo);
            tituloSeccion.setSpacingBefore(2f);
            tituloSeccion.setSpacingAfter(0.5f);
            document.add(tituloSeccion);
        }
        Paragraph p = new Paragraph();
        p.add(new Chunk(tituloArticulo + " ", fontReglamentoBold));
        p.add(new Chunk(texto, fontReglamentoBody));
        p.setSpacingAfter(3f);
        document.add(p);
    }

    private PdfPCell celdaFirma(String linea1, String linea2) {
        Paragraph contenido = new Paragraph();
        contenido.add(new Chunk("____________________________\n", fontNormal));
        contenido.add(new Chunk(linea1 + "\n", fontNormal));
        contenido.add(new Chunk(linea2, fontItalicChico));
        contenido.setAlignment(Element.ALIGN_CENTER);
        PdfPCell celda = new PdfPCell();
        celda.addElement(contenido);
        celda.setBorder(0);
        celda.setPaddingTop(3f);
        return celda;
    }

    private void agregarFilaDatos(PdfPTable tabla, String etiqueta, String valor) {
        PdfPCell celdaEtiqueta = new PdfPCell(new Phrase(etiqueta, fontBold));
        celdaEtiqueta.setPadding(3f);
        celdaEtiqueta.setBackgroundColor(new Color(240, 240, 240));
        tabla.addCell(celdaEtiqueta);

        PdfPCell celdaValor = new PdfPCell(new Phrase(valor, fontNormal));
        celdaValor.setPadding(3f);
        tabla.addCell(celdaValor);
    }

    private void agregarParrafo(Document document, String texto) throws DocumentException {
        Paragraph p = new Paragraph(texto, fontNormal);
        p.setSpacingAfter(3f);
        document.add(p);
    }

    private void agregarParrafoChicoItalico(Document document, String texto) throws DocumentException {
        Paragraph p = new Paragraph(texto, fontItalicChico);
        p.setSpacingAfter(3f);
        document.add(p);
    }

    // Para los 4 renglones de "marcar lo que corresponda".
    private void agregarParrafoChico(Document document, String texto) throws DocumentException {
        Paragraph p = new Paragraph(texto, fontNormal);
        p.setSpacingAfter(1.2f);
        document.add(p);
    }

    // Respeta los saltos de línea del texto capturado y soporta **negritas**
    // (el texto entre dobles asteriscos sale en negrita).
    private void agregarTextoConFormato(PdfPCell celda, String texto) {
        String t = texto == null ? "" : texto.replace("\r\n", "\n").replace("\r", "\n");
        for (String linea : t.split("\n", -1)) {
            Paragraph p = new Paragraph();
            p.setLeading(leadingTexto);
            if (linea.isEmpty()) {
                p.add(new Chunk(" ", fontNormal));
            } else {
                String[] partes = linea.split("\\*\\*", -1);
                for (int i = 0; i < partes.length; i++) {
                    if (partes[i].isEmpty()) continue;
                    p.add(new Chunk(partes[i], i % 2 == 1 ? fontBold : fontNormal));
                }
            }
            celda.addElement(p);
        }
    }

    private String nullToVacio(String valor) {
        return valor != null ? valor : "";
    }

    private String mesActual() {
        return MESES[LocalDate.now().getMonthValue() - 1];
    }

    private String anioActualDosDigitos() {
        int anio = LocalDate.now().getYear();
        return String.valueOf(anio % 100);
    }
}
