package com.porcicola.api.repository;

import com.porcicola.api.meta.ColumnDef;
import com.porcicola.api.meta.ColumnDef.Type;
import com.porcicola.api.meta.TableDef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Acceso a datos genérico con JdbcTemplate (SQL directo, sin ORM).
 * Los nombres de tabla y columna salen siempre de TableRegistry, nunca del cliente;
 * los valores siempre van como parámetros (?).
 */
@Repository
public class CrudRepository {

    private static final Logger logger = LoggerFactory.getLogger(CrudRepository.class);

    private final JdbcTemplate jdbc;

    public CrudRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ─── Consultas ─────────────────────────────────────────────────────────────

    public List<Map<String, Object>> findAll(TableDef t, int page, int size, String q) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(t, q, args);
        args.add(size);
        args.add(page * size);
        String sql = "SELECT " + selectList(t) + " FROM " + from(t) + where
                + " ORDER BY " + id(t.pk()) + " LIMIT ? OFFSET ?";
        logger.debug("SQL: {} | args={}", sql, args);
        return jdbc.query(sql, mapper(t), args.toArray());
    }

    public int count(TableDef t, String q) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(t, q, args);
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM " + from(t) + where, Integer.class, args.toArray());
        return n != null ? n : 0;
    }

    public Map<String, Object> findById(TableDef t, int idValue) {
        String sql = "SELECT " + selectList(t) + " FROM " + from(t) + " WHERE " + id(t.pk()) + " = ?";
        List<Map<String, Object>> rows = jdbc.query(sql, mapper(t), idValue);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Pares { id, label } para llenar listas desplegables de llaves foráneas. */
    public List<Map<String, Object>> options(TableDef t) {
        String label = t.labelCol() != null
                ? "COALESCE(CAST(" + id(t.labelCol()) + " AS text), CAST(" + id(t.pk()) + " AS text))"
                : "CAST(" + id(t.pk()) + " AS text)";
        String sql = "SELECT " + id(t.pk()) + " AS id, " + label + " AS label FROM " + from(t)
                + " ORDER BY 2, 1 LIMIT 1000";
        return jdbc.query(sql, (rs, i) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getInt("id"));
            m.put("label", rs.getString("label"));
            return m;
        });
    }

    /** Devuelve el primer valor (texto) de una consulta, o null si no hay filas. */
    public String firstString(String sql, Object... args) {
        List<String> r = jdbc.queryForList(sql, String.class, args);
        return r.isEmpty() ? null : r.get(0);
    }

    // ─── Escritura ─────────────────────────────────────────────────────────────

    /** Inserta solo las columnas con valor (las demás usan el DEFAULT de la BD) y devuelve la fila creada. */
    public Map<String, Object> insert(TableDef t, Map<String, Object> values) {
        List<String> cols = new ArrayList<>();
        List<String> marks = new ArrayList<>();
        List<Object> args = new ArrayList<>();

        for (Map.Entry<String, Object> e : values.entrySet()) {
            if (e.getValue() == null) continue;
            ColumnDef c = columnOrFail(t, e.getKey());
            cols.add(id(c.name()));
            marks.add(placeholder(c));
            args.add(e.getValue());
        }

        String sql = cols.isEmpty()
                ? "INSERT INTO " + from(t) + " DEFAULT VALUES RETURNING " + selectList(t)
                : "INSERT INTO " + from(t) + " (" + String.join(", ", cols) + ") VALUES ("
                  + String.join(", ", marks) + ") RETURNING " + selectList(t);
        logger.debug("SQL: {} | args={}", sql, maskedArgs(t, args));
        return jdbc.query(sql, mapper(t), args.toArray()).get(0);
    }

    /** Actualiza las columnas indicadas. Devuelve la fila actualizada o null si el id no existe. */
    public Map<String, Object> update(TableDef t, int idValue, Map<String, Object> values) {
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();

        for (Map.Entry<String, Object> e : values.entrySet()) {
            ColumnDef c = columnOrFail(t, e.getKey());
            if (e.getValue() == null) {
                sets.add(id(c.name()) + " = NULL");
            } else {
                sets.add(id(c.name()) + " = " + placeholder(c));
                args.add(e.getValue());
            }
        }
        if (t.has("updated_at")) {
            sets.add(id("updated_at") + " = CURRENT_TIMESTAMP");
        }
        if (sets.isEmpty()) {
            return findById(t, idValue);
        }

        args.add(idValue);
        String sql = "UPDATE " + from(t) + " SET " + String.join(", ", sets)
                + " WHERE " + id(t.pk()) + " = ? RETURNING " + selectList(t);
        logger.debug("SQL: {} | args={}", sql, maskedArgs(t, args));
        List<Map<String, Object>> rows = jdbc.query(sql, mapper(t), args.toArray());
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int deleteById(TableDef t, int idValue) {
        String sql = "DELETE FROM " + from(t) + " WHERE " + id(t.pk()) + " = ?";
        logger.debug("SQL: {} | id={}", sql, idValue);
        return jdbc.update(sql, idValue);
    }

    // ─── Auxiliares ────────────────────────────────────────────────────────────

    private ColumnDef columnOrFail(TableDef t, String name) {
        ColumnDef c = t.column(name);
        if (c == null) {
            throw new IllegalArgumentException("Columna desconocida: " + t.table() + "." + name);
        }
        return c;
    }

    private String from(TableDef t) {
        return "public." + id(t.table());
    }

    /** Identificador entre comillas dobles (los nombres vienen del catálogo, no del cliente). */
    private String id(String name) {
        return "\"" + name + "\"";
    }

    private String placeholder(ColumnDef c) {
        return c.type() == Type.JSON ? "CAST(? AS json)" : "?";
    }

    /** Columnas visibles; las JSON se leen como texto. */
    private String selectList(TableDef t) {
        List<String> parts = new ArrayList<>();
        for (ColumnDef c : t.columns()) {
            if (c.hidden()) continue;
            parts.add(c.type() == Type.JSON
                    ? id(c.name()) + "::text AS " + id(c.name())
                    : id(c.name()));
        }
        return String.join(", ", parts);
    }

    /** Búsqueda: id exacto como texto o coincidencia parcial en cualquier columna de texto visible. */
    private String buildWhere(TableDef t, String q, List<Object> args) {
        if (q == null || q.isBlank()) return "";
        String like = "%" + q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        List<String> conds = new ArrayList<>();
        conds.add("CAST(" + id(t.pk()) + " AS text) ILIKE ?");
        args.add(like);
        for (ColumnDef c : t.columns()) {
            if (c.type() == Type.TEXT && !c.hidden()) {
                conds.add(id(c.name()) + " ILIKE ?");
                args.add(like);
            }
        }
        return " WHERE " + String.join(" OR ", conds);
    }

    private RowMapper<Map<String, Object>> mapper(TableDef t) {
        return (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            for (ColumnDef c : t.columns()) {
                if (c.hidden()) continue;
                row.put(c.name(), normalize(rs.getObject(c.name())));
            }
            return row;
        };
    }

    /** Fechas y marcas de tiempo como texto ISO; el resto de tipos se devuelve tal cual. */
    private Object normalize(Object v) {
        if (v instanceof Timestamp ts) return ts.toLocalDateTime().toString();
        if (v instanceof Date d) return d.toLocalDate().toString();
        if (v instanceof OffsetDateTime odt) return odt.toString();
        return v;
    }

    /** Para el log: no imprime valores de columnas ocultas (contraseñas). */
    private String maskedArgs(TableDef t, List<Object> args) {
        return t.table().equals("usuarios") ? "[valores omitidos]" : args.toString();
    }
}
