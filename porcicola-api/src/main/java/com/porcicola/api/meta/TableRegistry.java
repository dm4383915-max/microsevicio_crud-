package com.porcicola.api.meta;

import com.porcicola.api.meta.ColumnDef.Type;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.porcicola.api.meta.ColumnDef.of;

/**
 * Catálogo de las tablas de porcicola_db que expone la API.
 * Solo las tablas y columnas declaradas aquí pueden consultarse o modificarse
 * (esto también protege contra inyección SQL: ningún nombre de tabla/columna viene del cliente).
 */
@Component
public class TableRegistry {

    private final Map<String, TableDef> bySlug = new LinkedHashMap<>();

    public TableRegistry() {
        // ───────────── Granja / lotes / animales ─────────────
        add("granja", "Granjas", "id_granja", "nombre", List.of(
                of("id_granja", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(100),
                of("ubicacion", Type.TEXT).req().max(150),
                of("telefono", Type.TEXT).max(20),
                of("fecha_registro", Type.DATE)));

        add("lotes", "Lotes", "id_lote", "nombre", List.of(
                of("id_lote", Type.INT).ro(),
                of("id_granja", Type.INT).req().fk("granja"),
                of("nombre", Type.TEXT).req().max(100),
                of("tipo", Type.TEXT).req().max(100),
                of("capacidad", Type.INT).req(),
                of("estado", Type.TEXT).max(20),
                of("fecha_ingreso", Type.DATE)));

        add("animal", "Animales (lotes)", "id_animal", "nombre", List.of(
                of("id_animal", Type.INT).ro(),
                of("id_lote", Type.INT).req().fk("lotes"),
                of("nombre", Type.TEXT).req().max(100),
                of("especie", Type.TEXT).max(50),
                of("raza", Type.TEXT).req().max(100),
                of("genero", Type.TEXT).req().max(1).in("M", "F"),
                of("fecha_nacimiento", Type.DATE).req(),
                of("peso_actual", Type.DECIMAL).req(),
                of("estado", Type.TEXT).req().max(20).in("Activo", "Vendido", "Muerto", "Sacrificado",
                        "Enfermo", "Reproductivo", "Gestante", "En crecimiento", "Productivo"),
                of("fecha_registro", Type.TIMESTAMP).ro()));

        // ───────────── Inventario de animales y su historia ─────────────
        add("inventario", "Inventario (animales)", "id", "nombre", List.of(
                of("id", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(100),
                of("raza", Type.TEXT).req().max(50),
                of("sexo", Type.TEXT).max(10).in("Macho", "Hembra"),
                of("fecha_nacimiento", Type.DATE).req(),
                of("peso", Type.DECIMAL).req(),
                of("estado", Type.TEXT).max(50),
                of("ubicacion", Type.TEXT).req().max(100),
                of("estado_reproductivo", Type.TEXT).max(30),
                of("estado_reproductivo_id", Type.INT).fk("estados-reproductivos"),
                of("padre", Type.INT).fk("inventario"),
                of("madre", Type.INT).fk("inventario"),
                of("fecha_ingreso", Type.DATE),
                of("observaciones", Type.TEXT),
                of("created_at", Type.TIMESTAMP).ro(),
                of("updated_at", Type.TIMESTAMP).ro()));

        add("historial-pesos", "Historial de pesos", "id", null, List.of(
                of("id", Type.INT).ro(),
                of("animal_id", Type.INT).req().fk("inventario"),
                of("peso", Type.DECIMAL).req(),
                of("fecha_registro", Type.DATE),
                of("created_at", Type.TIMESTAMP).ro(),
                of("updated_at", Type.TIMESTAMP).ro()));

        add("estados-reproductivos", "Estados reproductivos", "id", "nombre", List.of(
                of("id", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(50),
                of("descripcion", Type.TEXT),
                of("activo", Type.BOOL)));

        add("tipos-evento", "Tipos de evento", "id", "nombre", List.of(
                of("id", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(50)));

        add("reproductividad", "Reproductividad", "id", null, List.of(
                of("id", Type.INT).ro(),
                of("animal_id", Type.INT).fk("inventario"),
                of("tipo_evento_id", Type.INT).fk("tipos-evento"),
                of("fecha", Type.DATE).req(),
                of("descripcion", Type.TEXT),
                of("resultado", Type.TEXT).max(50),
                of("proximo_evento", Type.DATE),
                of("created_at", Type.TIMESTAMP).ro(),
                of("updated_at", Type.TIMESTAMP).ro()));

        // ───────────── Salud, alimentación y almacén ─────────────
        add("tratamientos", "Tratamientos", "id", null, List.of(
                of("id", Type.INT).ro(),
                of("animal_id", Type.INT).fk("inventario"),
                of("tipo", Type.TEXT).req().max(50),
                of("medicamento", Type.TEXT).req().max(100),
                of("dosis", Type.TEXT).max(50),
                of("veterinario", Type.TEXT).max(100),
                of("fecha_aplicacion", Type.DATE),
                of("proxima_fecha", Type.DATE),
                of("estado", Type.TEXT).max(20),
                of("updated_by", Type.INT).fk("usuarios"),
                of("created_at", Type.TIMESTAMP).ro(),
                of("updated_at", Type.TIMESTAMP).ro()));

        // animal_nombre es NOT NULL en la BD: si no se envía, se toma de inventario.nombre (ver CrudService)
        add("dietas", "Dietas", "id", null, List.of(
                of("id", Type.INT).ro(),
                of("animal_id", Type.INT).fk("inventario"),
                of("animal_nombre", Type.TEXT).max(100),
                of("alimento", Type.TEXT).req().max(100),
                of("cantidad_manana", Type.DECIMAL),
                of("cantidad_tarde", Type.DECIMAL),
                of("estado", Type.TEXT).max(20),
                of("created_at", Type.TIMESTAMP).ro(),
                of("updated_at", Type.TIMESTAMP).ro()));

        add("almacen", "Almacén", "id", "nombre", List.of(
                of("id", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(100),
                of("tipo", Type.TEXT).req().max(50),
                of("categoria", Type.TEXT).max(50),
                of("cantidad", Type.DECIMAL),
                of("unidad", Type.TEXT).max(20),
                of("precio_compra", Type.DECIMAL),
                of("precio_venta", Type.DECIMAL),
                of("stock_minimo", Type.DECIMAL),
                of("ubicacion", Type.TEXT).max(100),
                of("proveedor", Type.TEXT).max(100),
                of("fecha_vencimiento", Type.DATE),
                of("lote", Type.TEXT).max(50),
                of("estado", Type.TEXT).max(20),
                of("created_at", Type.TIMESTAMP).ro(),
                of("updated_at", Type.TIMESTAMP).ro()));

        // ───────────── Usuarios y permisos ─────────────
        add("roles", "Roles", "id", "nombre", List.of(
                of("id", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(50),
                of("estado", Type.TEXT).max(10),
                of("permisos", Type.JSON),
                of("updated_at", Type.TIMESTAMP).ro()));

        // password y reset_password_* nunca se devuelven. rol_nombre se llena solo a partir del rol.
        add("usuarios", "Usuarios", "id", "nombre", List.of(
                of("id", Type.INT).ro(),
                of("nombre", Type.TEXT).req().max(100),
                of("email", Type.TEXT).req().max(100),
                of("password", Type.TEXT).req().max(255).hid(),
                of("rol_id", Type.INT).fk("roles"),
                of("rol_nombre", Type.TEXT).ro(),
                of("telefono", Type.TEXT).max(20),
                of("cargo", Type.TEXT).max(100),
                of("estado", Type.TEXT).max(10),
                of("ultimo_acceso", Type.TIMESTAMP).ro(),
                of("created_at", Type.TIMESTAMP).ro(),
                of("reset_password_token", Type.TEXT).ro().hid(),
                of("reset_password_expires", Type.TIMESTAMP).ro().hid()));

        add("historial-permisos", "Historial de permisos", "id", null, List.of(
                of("id", Type.INT).ro(),
                of("rol_id", Type.INT).req().fk("roles"),
                of("usuario_id", Type.INT).req().fk("usuarios"),
                of("permisos_anterior", Type.JSON),
                of("permisos_nuevo", Type.JSON),
                of("fecha_modificacion", Type.TIMESTAMP).ro()));
    }

    private void add(String slug, String label, String pk, String labelCol, List<ColumnDef> cols) {
        String table = slug.replace('-', '_');
        bySlug.put(slug, new TableDef(slug, table, label, pk, labelCol, List.copyOf(cols)));
    }

    /** Devuelve la tabla o null si el slug no existe. */
    public TableDef get(String slug) {
        return bySlug.get(slug);
    }

    public List<TableDef> all() {
        return new ArrayList<>(bySlug.values());
    }
}
