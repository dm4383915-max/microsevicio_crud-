package com.porcicola.api.service;

import com.porcicola.api.exception.ApiException;
import com.porcicola.api.meta.ColumnDef;
import com.porcicola.api.meta.TableDef;
import com.porcicola.api.meta.TableRegistry;
import com.porcicola.api.repository.CrudRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lógica de negocio y validaciones del CRUD de todas las tablas de la porcícola.
 */
@Service
public class CrudService {

    private static final Logger logger = LoggerFactory.getLogger(CrudService.class);

    private final TableRegistry registry;
    private final CrudRepository repository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public CrudService(TableRegistry registry, CrudRepository repository) {
        this.registry = registry;
        this.repository = repository;
    }

    // ─── Metadatos ─────────────────────────────────────────────────────────────

    public List<TableDef> metadata() {
        return registry.all();
    }

    public TableDef tabla(String slug) {
        TableDef t = registry.get(slug);
        if (t == null) {
            throw ApiException.notFound("El recurso '" + slug + "' no existe.");
        }
        return t;
    }

    // ─── READ ──────────────────────────────────────────────────────────────────

    public Map<String, Object> listar(String slug, int page, int size, String q) {
        TableDef t = tabla(slug);
        logger.info("Listando {} - página {}, tamaño {}, búsqueda '{}'", slug, page, size, q);

        List<Map<String, Object>> datos = repository.findAll(t, page, size, q);
        int total = repository.count(t, q);
        int totalPaginas = (int) Math.ceil((double) total / size);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("datos", datos);
        r.put("paginaActual", page);
        r.put("tamanoPagina", size);
        r.put("totalRegistros", total);
        r.put("totalPaginas", totalPaginas);
        r.put("esPrimera", page == 0);
        r.put("esUltima", page >= totalPaginas - 1);
        return r;
    }

    public Map<String, Object> consultar(String slug, int id) {
        TableDef t = tabla(slug);
        Map<String, Object> fila = repository.findById(t, id);
        if (fila == null) {
            throw ApiException.notFound("No se encontró el registro con id: " + id);
        }
        return fila;
    }

    public List<Map<String, Object>> opciones(String slug) {
        return repository.options(tabla(slug));
    }

    // ─── CREATE ────────────────────────────────────────────────────────────────

    public Map<String, Object> crear(String slug, Map<String, Object> body) {
        TableDef t = tabla(slug);
        Map<String, Object> values = construirValores(t, body, true);
        aplicarReglas(t, values, true);
        Map<String, Object> creado = repository.insert(t, values);
        logger.info("Registro creado en {} con id {}", slug, creado.get(t.pk()));
        return creado;
    }

    // ─── UPDATE ────────────────────────────────────────────────────────────────

    /** Actualiza solo los campos presentes en el JSON; los demás se conservan. */
    public Map<String, Object> actualizar(String slug, int id, Map<String, Object> body) {
        TableDef t = tabla(slug);
        Map<String, Object> values = construirValores(t, body, false);
        aplicarReglas(t, values, false);
        Map<String, Object> actualizado = repository.update(t, id, values);
        if (actualizado == null) {
            throw ApiException.notFound("No se encontró el registro con id: " + id + ". No se pudo actualizar.");
        }
        logger.info("Registro {} de {} actualizado", id, slug);
        return actualizado;
    }

    // ─── DELETE ────────────────────────────────────────────────────────────────

    public void eliminar(String slug, int id) {
        TableDef t = tabla(slug);
        if (repository.deleteById(t, id) == 0) {
            throw ApiException.notFound("No se encontró el registro con id: " + id + ". No se eliminó nada.");
        }
        logger.info("Registro {} de {} eliminado", id, slug);
    }

    // ─── Validación y conversión de tipos ──────────────────────────────────────

    private Map<String, Object> construirValores(TableDef t, Map<String, Object> body, boolean creando) {
        if (body == null) {
            throw ApiException.badRequest("El cuerpo de la petición no puede estar vacío.");
        }
        Map<String, Object> values = new LinkedHashMap<>();

        for (ColumnDef c : t.columns()) {
            if (c.readOnly() || !body.containsKey(c.name())) continue;

            Object v = convertir(c, body.get(c.name()));

            if (v == null && c.required()) {
                // Al editar un usuario, una contraseña vacía significa "no cambiarla"
                if (!creando && isPassword(t, c)) continue;
                throw ApiException.badRequest("El campo '" + c.name() + "' es obligatorio.");
            }
            values.put(c.name(), v);
        }

        if (creando) {
            for (ColumnDef c : t.columns()) {
                if (c.required() && !c.readOnly() && values.get(c.name()) == null) {
                    throw ApiException.badRequest("El campo '" + c.name() + "' es obligatorio.");
                }
            }
        }
        return values;
    }

    private Object convertir(ColumnDef c, Object raw) {
        if (raw == null) return null;
        String campo = c.name();

        switch (c.type()) {
            case TEXT: {
                String s = raw.toString();
                if (s.isBlank()) return null;
                if (!campo.equals("password")) s = s.trim();
                if (c.maxLength() != null && s.length() > c.maxLength()) {
                    throw ApiException.badRequest("El campo '" + campo + "' admite máximo " + c.maxLength() + " caracteres.");
                }
                if (c.allowed() != null) {
                    for (String ok : c.allowed()) {
                        if (ok.equalsIgnoreCase(s)) return ok;
                    }
                    throw ApiException.badRequest("El campo '" + campo + "' debe ser uno de: " + String.join(", ", c.allowed()) + ".");
                }
                return s;
            }
            case INT: {
                if (raw instanceof Number n) {
                    long l = n.longValue();
                    if (l != n.doubleValue() || l > Integer.MAX_VALUE || l < Integer.MIN_VALUE) {
                        throw ApiException.badRequest("El campo '" + campo + "' debe ser un número entero.");
                    }
                    return (int) l;
                }
                String s = raw.toString().trim();
                if (s.isEmpty()) return null;
                try {
                    return Integer.parseInt(s);
                } catch (NumberFormatException e) {
                    throw ApiException.badRequest("El campo '" + campo + "' debe ser un número entero.");
                }
            }
            case DECIMAL: {
                String s = raw.toString().trim();
                if (s.isEmpty()) return null;
                try {
                    return new BigDecimal(s);
                } catch (NumberFormatException e) {
                    throw ApiException.badRequest("El campo '" + campo + "' debe ser un número.");
                }
            }
            case DATE: {
                String s = raw.toString().trim();
                if (s.isEmpty()) return null;
                try {
                    return Date.valueOf(LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s));
                } catch (DateTimeParseException e) {
                    throw ApiException.badRequest("El campo '" + campo + "' debe tener formato yyyy-MM-dd.");
                }
            }
            case BOOL: {
                if (raw instanceof Boolean b) return b;
                String s = raw.toString().trim().toLowerCase();
                if (s.isEmpty()) return null;
                if (s.equals("true")) return Boolean.TRUE;
                if (s.equals("false")) return Boolean.FALSE;
                throw ApiException.badRequest("El campo '" + campo + "' debe ser true o false.");
            }
            case JSON: {
                // Se acepta JSON como texto o como objeto/arreglo; la BD valida que sea JSON correcto.
                if (raw instanceof String s) {
                    return s.isBlank() ? null : s.trim();
                }
                return toJson(raw);
            }
            default:
                throw ApiException.badRequest("El campo '" + campo + "' no se puede modificar.");
        }
    }

    // ─── Reglas propias de cada tabla ──────────────────────────────────────────

    private void aplicarReglas(TableDef t, Map<String, Object> values, boolean creando) {
        switch (t.table()) {
            case "dietas" -> {
                // animal_nombre es NOT NULL: si no viene, se toma del animal del inventario
                Object animalId = values.get("animal_id");
                if (values.get("animal_nombre") == null && animalId != null) {
                    String nombre = repository.firstString("SELECT nombre FROM public.inventario WHERE id = ?", animalId);
                    if (nombre == null) {
                        throw ApiException.badRequest("No existe un animal en el inventario con id: " + animalId);
                    }
                    values.put("animal_nombre", nombre);
                }
                if (creando && values.get("animal_nombre") == null) {
                    throw ApiException.badRequest("Debe enviar 'animal_nombre' o un 'animal_id' válido.");
                }
            }
            case "usuarios" -> {
                // Contraseña siempre cifrada con BCrypt
                Object pass = values.get("password");
                if (pass != null) {
                    values.put("password", passwordEncoder.encode(pass.toString()));
                }
                // rol_nombre se mantiene sincronizado con el rol (igual que la función actualizar_rol_nombre)
                if (values.containsKey("rol_id")) {
                    Object rolId = values.get("rol_id");
                    values.put("rol_nombre", rolId == null ? null
                            : repository.firstString("SELECT nombre FROM public.roles WHERE id = ?", rolId));
                }
            }
            default -> { }
        }
    }

    // ─── JSON mínimo (para columnas json recibidas como objeto/arreglo) ────────

    private String toJson(Object o) {
        if (o == null) return "null";
        if (o instanceof Number || o instanceof Boolean) return o.toString();
        if (o instanceof Map<?, ?> m) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(quote(String.valueOf(e.getKey()))).append(':').append(toJson(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (o instanceof Collection<?> col) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object x : col) {
                if (!first) sb.append(',');
                first = false;
                sb.append(toJson(x));
            }
            return sb.append(']').toString();
        }
        return quote(o.toString());
    }

    private String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) sb.append(String.format("\\u%04x", (int) ch));
                    else sb.append(ch);
                }
            }
        }
        return sb.append('"').toString();
    }

    private boolean isPassword(TableDef t, ColumnDef c) {
        return t.table().equals("usuarios") && c.name().equals("password");
    }
}
