package com.mokatest.platform.demos.config;

import com.mokatest.platform.demos.util.JsonbEnvelopeUtils;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class DynamicJsonTypeHandler extends BaseTypeHandler<Object> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, Object parameter, JdbcType jdbcType) throws SQLException {
        // 写前统一归一化，避免历史 PG jsonb 信封被原样回存、每保存一次多包一层
        ps.setString(i, JsonbEnvelopeUtils.toCleanJson(parameter));
    }

    @Override
    public Object getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return fromJson(rs.getString(columnName));
    }

    @Override
    public Object getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return fromJson(rs.getString(columnIndex));
    }

    @Override
    public Object getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return fromJson(cs.getString(columnIndex));
    }

    private Object fromJson(String json) {
        // 返回 JsonNode：toString() 即合法 JSON，兼容既有 stepDetail.toString() 解析链路
        return JsonbEnvelopeUtils.fromDatabaseJson(json);
    }
}