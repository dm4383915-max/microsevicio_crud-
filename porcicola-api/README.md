# API Porcícola

API REST (Spring Boot 4.2 · Java 21 · JdbcTemplate) sobre la base de datos PostgreSQL `porcicola_db`,
con CRUD completo para las 14 tablas y una interfaz web en `http://localhost:8081`.

## Ejecutar
1. Restaura tu base: `pg_restore -U postgres -d porcicola_db porcicola_db.sql` (créala antes con `createdb porcicola_db`).
2. Ajusta usuario/clave en `src/main/resources/application.properties` (o variables `DB_USER` y `DB_PASSWORD`).
3. `./mvnw spring-boot:run` (Windows: `.\mvnw.cmd spring-boot:run`)

## Endpoints
| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/meta` | Tablas y columnas |
| GET | `/api/{recurso}?page=0&size=10&q=texto` | Listado paginado + búsqueda |
| GET | `/api/{recurso}/opciones` | Pares id/nombre (listas desplegables) |
| GET | `/api/{recurso}/{id}` | Consultar por id |
| POST | `/api/{recurso}` | Crear |
| PUT | `/api/{recurso}/{id}` | Actualizar (solo los campos enviados) |
| DELETE | `/api/{recurso}/{id}` | Eliminar |

Recursos: `granja`, `lotes`, `animal`, `inventario`, `historial-pesos`, `estados-reproductivos`,
`tipos-evento`, `reproductividad`, `tratamientos`, `dietas`, `almacen`, `roles`, `usuarios`, `historial-permisos`.

Los campos del JSON usan los nombres de columna de la BD (snake_case), p. ej. `fecha_nacimiento`.
Las columnas `json` (`roles.permisos`, `historial_permisos.*`) se envían como texto JSON, objeto o arreglo y se devuelven como texto.

## Reglas especiales
- `usuarios.password`: se guarda con BCrypt y nunca se devuelve. Al editar, vacío = no cambiarla.
- `usuarios.rol_nombre`: se rellena solo a partir de `rol_id`.
- `dietas.animal_nombre`: si no se envía, se toma del animal (`animal_id`) del inventario.
- Errores: 400 datos inválidos · 404 no existe · 409 llave foránea/duplicado · 500 error interno.

## Ejemplo
```
POST /api/inventario
{ "nombre": "Lola", "raza": "Landrace", "sexo": "Hembra", "fecha_nacimiento": "2026-01-10", "peso": 85.5, "ubicacion": "Corral 3" }
```
