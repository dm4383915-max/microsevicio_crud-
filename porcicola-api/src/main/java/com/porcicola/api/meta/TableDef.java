package com.porcicola.api.meta;

import java.util.List;

/**
 * Describe una tabla de la BD expuesta por la API.
 *
 * @param slug     nombre en la URL (/api/{slug}), p. ej. "historial-pesos"
 * @param table    nombre real de la tabla en PostgreSQL
 * @param label    nombre legible para la interfaz
 * @param pk       columna llave primaria (entera, autoincremental)
 * @param labelCol columna que se muestra en los listados desplegables (o null para usar el id)
 * @param columns  columnas de la tabla (incluye la llave primaria)
 */
public record TableDef(String slug, String table, String label, String pk, String labelCol,
                       List<ColumnDef> columns) {

    public ColumnDef column(String name) {
        for (ColumnDef c : columns) {
            if (c.name().equals(name)) return c;
        }
        return null;
    }

    public boolean has(String name) {
        return column(name) != null;
    }
}
