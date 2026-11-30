package com.porcicola.api.controller;

import com.porcicola.api.exception.ApiException;
import com.porcicola.api.meta.TableDef;
import com.porcicola.api.service.CrudService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CRUD REST para todas las tablas de porcicola_db.
 *
 *   GET    /api/meta                    → descripción de las tablas y columnas
 *   GET    /api/{recurso}?page&size&q   → listado paginado (q = búsqueda opcional)
 *   GET    /api/{recurso}/opciones      → pares id/nombre para listas desplegables
 *   GET    /api/{recurso}/{id}          → consulta por id
 *   POST   /api/{recurso}               → crear
 *   PUT    /api/{recurso}/{id}          → actualizar (solo los campos enviados)
 *   DELETE /api/{recurso}/{id}          → eliminar
 *
 * Recursos: granja, lotes, animal, inventario, historial-pesos, estados-reproductivos,
 * tipos-evento, reproductividad, tratamientos, dietas, almacen, roles, usuarios, historial-permisos.
 */
@RestController
@RequestMapping("/api")
public class CrudController {

    private static final Logger logger = LoggerFactory.getLogger(CrudController.class);

    private final CrudService service;

    public CrudController(CrudService service) {
        this.service = service;
    }

    @GetMapping("/meta")
    public List<TableDef> meta() {
        return service.metadata();
    }

    @GetMapping("/{recurso}")
    public Map<String, Object> listar(
            @PathVariable String recurso,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String q) {

        logger.info("GET /api/{} page={} size={} q={}", recurso, page, size, q);
        if (page < 0) {
            throw ApiException.badRequest("El parámetro 'page' no puede ser negativo.");
        }
        if (size <= 0 || size > 100) {
            throw ApiException.badRequest("El parámetro 'size' debe estar entre 1 y 100.");
        }
        return service.listar(recurso, page, size, q);
    }

    @GetMapping("/{recurso}/opciones")
    public List<Map<String, Object>> opciones(@PathVariable String recurso) {
        return service.opciones(recurso);
    }

    @GetMapping("/{recurso}/{id}")
    public Map<String, Object> consultarPorId(@PathVariable String recurso, @PathVariable int id) {
        logger.info("GET /api/{}/{}", recurso, id);
        validarId(id);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mensaje", "Registro encontrado correctamente.");
        r.put("datos", service.consultar(recurso, id));
        return r;
    }

    @PostMapping("/{recurso}")
    public ResponseEntity<Map<String, Object>> crear(@PathVariable String recurso,
                                                     @RequestBody Map<String, Object> body) {
        logger.info("POST /api/{}", recurso);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mensaje", "Registro creado correctamente.");
        r.put("datos", service.crear(recurso, body));
        return ResponseEntity.status(HttpStatus.CREATED).body(r);
    }

    @PutMapping("/{recurso}/{id}")
    public Map<String, Object> actualizar(@PathVariable String recurso, @PathVariable int id,
                                          @RequestBody Map<String, Object> body) {
        logger.info("PUT /api/{}/{}", recurso, id);
        validarId(id);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mensaje", "Registro actualizado correctamente.");
        r.put("datos", service.actualizar(recurso, id, body));
        return r;
    }

    @DeleteMapping("/{recurso}/{id}")
    public Map<String, Object> eliminar(@PathVariable String recurso, @PathVariable int id) {
        logger.info("DELETE /api/{}/{}", recurso, id);
        validarId(id);
        service.eliminar(recurso, id);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mensaje", "Registro con id " + id + " eliminado correctamente.");
        r.put("id", id);
        r.put("eliminado", true);
        return r;
    }

    private void validarId(int id) {
        if (id <= 0) {
            throw ApiException.badRequest("El ID debe ser un número entero positivo.");
        }
    }
}
