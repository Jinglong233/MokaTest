package com.mokatest.platform.demos.config;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;

/**
 * element.locator_type 列读写处理器。
 * 数据库检查约束 element_locator_type_check 要求小写值（如 'placeholder'），
 * 而 Java 侧传入的是 ElementLocatorType 枚举或大写字符串（如 PLACEHOLDER）。
 * 写入统一归一化为小写，读取返回小写字符串（调用方均按 toString().toUpperCase() 使用，不受影响）。
 */
public class ElementLocatorTypeHandler extends BaseTypeHandler<Object> {

    public static String toDbValue(Object parameter) {
        if (parameter == null) {
            return null;
        }
        String text = parameter.toString().trim();
        return text.isEmpty() ? null : text.toLowerCase(Locale.ROOT);
    }

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, Object parameter, JdbcType jdbcType)
            throws SQLException {
        String value = toDbValue(parameter);
        if (value == null) {
            ps.setNull(i, java.sql.Types.VARCHAR);
        } else {
            ps.setString(i, value);
        }
    }

    @Override
    public Object getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toDbValue(rs.getString(columnName));
    }

    @Override
    public Object getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toDbValue(rs.getString(columnIndex));
    }

    @Override
    public Object getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toDbValue(cs.getString(columnIndex));
    }
}
