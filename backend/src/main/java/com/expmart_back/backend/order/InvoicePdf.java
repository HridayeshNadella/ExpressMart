package com.expmart_back.backend.order;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.expmart_back.backend.user.User;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

/** Draws the invoice of one order. */
final class InvoicePdf {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
		.withZone(ZoneId.systemDefault());

	private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 22);
	private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
	private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 11);
	private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.GRAY);

	private InvoicePdf() {
	}

	static byte[] create(Order order, User user) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Document pdf = new Document(PageSize.A4, 50, 50, 50, 50);
		PdfWriter.getInstance(pdf, out);
		pdf.addTitle("ExpressMart invoice " + order.getId());
		pdf.open();
		pdf.add(new Paragraph("EXPRESS MART", TITLE));
		pdf.add(new Paragraph("Invoice for order #" + order.getId(), BOLD));
		pdf.add(new Paragraph(DATE.format(order.getCreatedAt()), NORMAL));
		pdf.add(new Paragraph(" ", NORMAL));
		pdf.add(new Paragraph(user.getName(), NORMAL));
		pdf.add(new Paragraph(user.getEmail(), NORMAL));

		PdfPTable table = new PdfPTable(new float[] { 5, 1.2f, 1.5f, 1.8f, 1.8f });
		table.setWidthPercentage(100);
		table.setSpacingBefore(20);
		table.setHeaderRows(1);
		for (String heading : new String[] { "Product", "Size", "Quantity", "Price", "Total" }) {
			PdfPCell cell = cell(heading, BOLD, isNumber(heading));
			cell.setBackgroundColor(new Color(240, 240, 240));
			table.addCell(cell);
		}
		for (OrderItem item : order.getItems()) {
			table.addCell(cell(item.getProductName(), NORMAL, false));
			table.addCell(cell(item.getSize() == null ? "-" : item.getSize(), NORMAL, false));
			table.addCell(cell(String.valueOf(item.getQuantity()), NORMAL, true));
			table.addCell(cell(dollars(item.getUnitPrice()), NORMAL, true));
			table.addCell(cell(dollars(item.lineTotal()), NORMAL, true));
		}
		if (order.getPromoCode() != null) {
			sum(table, "Subtotal", dollars(order.getTotal().add(order.getDiscount())), NORMAL);
			sum(table, "Discount (" + order.getPromoCode() + ")", "-" + dollars(order.getDiscount()), NORMAL);
		}
		sum(table, "Shipping", "Free", NORMAL);
		sum(table, "Total", dollars(order.getTotal()), BOLD);
		pdf.add(table);

		Paragraph note = new Paragraph("Paid with demo money: " + dollars(order.getPaid())
				+ ". ExpressMart is a learning project: no real money was taken and nothing is sent.", SMALL);
		note.setSpacingBefore(20);
		pdf.add(note);
		pdf.close();
		return out.toByteArray();
	}

	private static boolean isNumber(String heading) {
		return !heading.equals("Product") && !heading.equals("Size");
	}

	private static void sum(PdfPTable table, String label, String amount, Font font) {
		PdfPCell name = cell(label, font, true);
		name.setColspan(4);
		table.addCell(name);
		table.addCell(cell(amount, font, true));
	}

	private static PdfPCell cell(String text, Font font, boolean right) {
		PdfPCell cell = new PdfPCell(new Phrase(text, font));
		cell.setHorizontalAlignment(right ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
		cell.setBorder(Rectangle.BOTTOM);
		cell.setBorderColor(Color.LIGHT_GRAY);
		cell.setPadding(7);
		return cell;
	}

	private static String dollars(BigDecimal amount) {
		return "$" + amount.setScale(2, RoundingMode.HALF_UP);
	}

}
