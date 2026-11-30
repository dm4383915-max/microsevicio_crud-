package com.porcicola.api.meta;

import java.util.List;

/**
 * Describe una columna de una tabla de porcicola_db.
 * Es inmutable; los métodos req(), max(), in(), fk(), ro() y hid() devuelven una copia modificada.
 *
 * @param required  NOT NULL sin valor por defecto: obligatoria al crear
 * @param maxLength longitud máxima (varchar), o null
 * @param allowed   valores permitidos (CHECK de la BD), o null
 * @param ref       slug de la tabla a la que apunta (llave foránea), o null
 * @param readOnly  la maneja la BD/el servidor (timestamps, ids); se ignora si llega en el JSON
 * @param hidden    nunca se devuelve en las respuestas (contraseña, tokens)
 */
public record ColumnDef(String name, Type type, boolean required, Integer maxLength,
                        List<String> allowed, String ref, boolean readOnly, boolean hidden) {

    public enum Type { INT, DECIMAL, TEXT, DATE, TIMESTAMP, BOOL, JSON }

    public static ColumnDef of(String name, Type type) {
        return new ColumnDef(name, type, false, null, null, null, false, false);
    }

    public ColumnDef req()           { return new ColumnDef(name, type, true, maxLength, allowed, ref, readOnly, hidden); }
    public ColumnDef max(int m)      { return new ColumnDef(name, type, required, m, allowed, ref, readOnly, hidden); }
    public ColumnDef in(String... v) { return new ColumnDef(name, type, required, maxLength, List.of(v), ref, readOnly, hidden); }
    public ColumnDef fk(String slug) { return new ColumnDef(name, type, required, maxLength, allowed, slug, readOnly, hidden); }
    public ColumnDef ro()            { return new ColumnDef(name, type, required, maxLength, allowed, ref, true, hidden); }
    public ColumnDef hid()           { return new ColumnDef(name, type, required, maxLength, allowed, ref, readOnly, true); }
}
