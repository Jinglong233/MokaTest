package com.mokatest.platform.demos.config;

import com.mokatest.platform.demos.domain.ui.uiEnum.element.ElementLocatorType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ElementLocatorTypeHandlerTest {

    private final ElementLocatorTypeHandler handler = new ElementLocatorTypeHandler();

    @Test
    void writesLowercaseValuesForEnumAndUppercaseStrings() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);

        handler.setNonNullParameter(ps, 1, ElementLocatorType.PLACEHOLDER, null);
        handler.setNonNullParameter(ps, 2, "TEXT_CONTAINS", null);
        handler.setNonNullParameter(ps, 3, "CSS", null);
        handler.setNonNullParameter(ps, 4, "id", null);

        verify(ps).setString(1, "placeholder");
        verify(ps).setString(2, "text_contains");
        verify(ps).setString(3, "css");
        verify(ps).setString(4, "id");
        assertEquals("placeholder", ElementLocatorTypeHandler.toDbValue(ElementLocatorType.PLACEHOLDER));
        assertNull(ElementLocatorTypeHandler.toDbValue("  "));
    }

    @Test
    void readsLowercaseStringCompatibleWithCallers() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("locator_type")).thenReturn("placeholder");
        Object value = handler.getNullableResult(rs, "locator_type");
        assertInstanceOf(String.class, value);
        assertEquals("PLACEHOLDER", value.toString().toUpperCase());

        when(rs.getString("locator_type")).thenReturn(null);
        assertNull(handler.getNullableResult(rs, "locator_type"));
    }
}
