package cn.smartcourse.mapper;

import cn.smartcourse.exception.BusinessError;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** SQL statements are supplied by repositories/services. All request values are bound parameters. */
@Repository
public class Records {

    private final JdbcTemplate jdbc;

    public Records(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbc.query(
            sql,
            (rs, index) -> {
                Map<String, Object> result = new LinkedHashMap<>();
                var meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    String key = camel(meta.getColumnLabel(i));
                    Object value = rs.getObject(i);
                    if (value != null && (key.equals("id") || key.endsWith("Id"))) value = value.toString();
                    if (value instanceof Timestamp ts) value = ts
                        .toLocalDateTime()
                        .atOffset(ZoneOffset.ofHours(8));
                    if (value instanceof LocalDateTime dt) value = dt.atOffset(ZoneOffset.ofHours(8));
                    result.put(key, value);
                }
                return result;
            },
            args
        );
    }

    static String camel(String name) {
        StringBuilder result = new StringBuilder();
        boolean upper = false;
        for (char c : name.toCharArray()) {
            if (c == '_') upper = true;
            else {
                result.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return result.toString();
    }

    public Map<String, Object> one(String sql, Object... args) {
        var list = rows(sql, args);
        if (list.isEmpty()) throw BusinessError.missing();
        return list.get(0);
    }

    public long number(String sql, Object... args) {
        return Objects.requireNonNull(jdbc.queryForObject(sql, Long.class, args));
    }

    public int update(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    public long insert(String sql, Object... args) {
        var key = new GeneratedKeyHolder();
        jdbc.update(conn -> {
            var stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) stmt.setObject(i + 1, args[i]);
            return stmt;
        }, key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    public record Page(List<Map<String, Object>> items, long total, int page, int size) {}

    public Page page(String query, String order, int page, int size, Object... args) {
        if (page < 1 || size < 1 || size > 100) throw BusinessError.invalid("分页参数超出范围");
        long total = number("SELECT COUNT(*) FROM (" + query + ") matched", args);
        var params = new ArrayList<>(Arrays.asList(args));
        params.add(size);
        params.add((long) (page - 1) * size);
        return new Page(
            rows(query + " ORDER BY " + order + " LIMIT ? OFFSET ?", params.toArray()),
            total,
            page,
            size
        );
    }
}
