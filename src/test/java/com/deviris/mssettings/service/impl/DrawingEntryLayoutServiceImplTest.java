package com.deviris.mssettings.service.impl;

import com.deviris.mssettings.entity.DrawingEntryLayout;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DrawingEntryLayoutServiceImplTest {

	private static DrawingEntryLayout row(Long tenant, String kind, String section, String field, String label, int seq, String enabled) {
		DrawingEntryLayout row = new DrawingEntryLayout();
		row.setTenantId(tenant);
		row.setDataModule("ERECTION");
		row.setUomKind(kind);
		row.setSection(section);
		row.setFieldName(field);
		row.setLabel(label);
		row.setSeqNo(seq);
		row.setEnabledFlag(enabled);
		return row;
	}

	@Test
	void uomKindRowReplacesAllRowAndHeaderComesFirst() {
		List<DrawingEntryLayout> rows = List.of(
				row(200L, "ALL", "ROW", "markWeight", "Mark Weight", 30, "Y"),
				row(200L, "ALL", "ROW", "markNo", "Mark No", 20, "Y"),
				row(200L, "METER", "ROW", "markWeight", "Mark Length", 30, "Y"),
				row(200L, "ALL", "HEADER", "buildingName", "Building Name", 10, "Y"));

		List<DrawingEntryLayout> meter = DrawingEntryLayoutServiceImpl.resolveRows(rows, "meter", 200L);

		assertThat(meter).extracting(DrawingEntryLayout::getLabel)
				.containsExactly("Building Name", "Mark No", "Mark Length");
	}

	@Test
	void otherKindRowsAreIgnoredAndAllRowsAreUsed() {
		List<DrawingEntryLayout> rows = List.of(
				row(200L, "ALL", "ROW", "markWeight", "Mark Weight", 30, "Y"),
				row(200L, "METER", "ROW", "markWeight", "Mark Length", 30, "Y"));

		assertThat(DrawingEntryLayoutServiceImpl.resolveRows(rows, "SQM", 200L))
				.extracting(DrawingEntryLayout::getLabel).containsExactly("Mark Weight");
		assertThat(DrawingEntryLayoutServiceImpl.resolveRows(rows, null, 200L))
				.extracting(DrawingEntryLayout::getLabel).containsExactly("Mark Weight");
	}

	@Test
	void disabledKindRowHidesTheField() {
		List<DrawingEntryLayout> rows = List.of(
				row(200L, "ALL", "ROW", "remarks", "Remarks", 60, "Y"),
				row(200L, "EACH", "ROW", "remarks", "Remarks", 60, "N"));

		assertThat(DrawingEntryLayoutServiceImpl.resolveRows(rows, "EACH", 200L)).isEmpty();
	}

	@Test
	void tenantRowBeatsSharedRow() {
		List<DrawingEntryLayout> rows = List.of(
				row(200L, "ALL", "ROW", "markNo", "Mark Number", 20, "Y"),
				row(null, "ALL", "ROW", "markNo", "Mark No", 20, "Y"));

		assertThat(DrawingEntryLayoutServiceImpl.resolveRows(rows, "ALL", 200L))
				.extracting(DrawingEntryLayout::getLabel).containsExactly("Mark Number");
	}
}
