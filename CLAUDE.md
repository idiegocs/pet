# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Proyecto

Aplicación Spring Boot de gestión de mascotas (`com.dc.pet`). Java 25, Spring Boot 4.2, Maven (wrapper), Lombok, MySQL 8.4. Está en fase inicial: solo existe `PetApplication` y un test de arranque de contexto.

Entorno de desarrollo: Windows (PowerShell / Git Bash) e IntelliJ IDEA.

## Comandos

```bash
./mvnw compile                                   # compilar
./mvnw test                                      # todos los tests
./mvnw test -Dtest=PetApplicationTests           # una clase de test
./mvnw test -Dtest=PetApplicationTests#contextLoads   # un método
./mvnw spring-boot:run                           # arrancar la aplicación

docker compose up -d --wait                      # levantar MySQL (contenedor pet-mysql)
docker compose down -v                           # borrar MySQL y sus datos (vuelve a ejecutar db/init al levantarlo)
docker exec -it pet-mysql mysql -upet -ppet pet  # consola SQL
```

En PowerShell usar `.\mvnw.cmd` en lugar de `./mvnw`.

## Base de datos

- MySQL corre en Docker según `compose.yaml`: `localhost:3306`, base de datos `pet`, usuario `pet`/`pet` (root: `root`). Datos persistidos en el volumen `pet-mysql-data`.
- El esquema vive en `db/init/` (`01-schema.sql` tablas, `02-data.sql` datos de ejemplo), montado en `/docker-entrypoint-initdb.d`. **Solo se ejecuta con el volumen vacío**: para aplicar cambios de esquema sobre una base existente hay que ejecutarlos a mano o recrear con `docker compose down -v`.
- Modelo: `species` 1→N `breed` 1→N `pet`. `pet` guarda `species_id` y un `breed_id` opcional (NULL = mestizo). La FK compuesta `pet(breed_id, species_id) → breed(id, species_id)` impide asignar una raza de otra especie; cualquier mapeo JPA debe respetarla.
- La aplicación **aún no está conectada** a MySQL: el `pom.xml` solo trae `mysql-connector-j` (runtime), sin `spring-boot-starter-data-jpa`/`jdbc`, y `application.yaml` no define `spring.datasource`.

### Cargar SQL con acentos desde Windows

No canalizar ficheros SQL desde PowerShell hacia `docker exec -i ... mysql`: PowerShell recodifica el texto y los caracteres no ASCII quedan doblemente codificados (`é` → `Ã©`). Ejecutar el script dentro del contenedor (los ficheros ya están montados):

```bash
docker exec pet-mysql sh -c 'cat /docker-entrypoint-initdb.d/01-schema.sql | mysql --default-character-set=utf8mb4 -upet -ppet pet'
```

## Versión y Actuator

- La versión sale del `pom.xml` vía el goal `build-info` de `spring-boot-maven-plugin`, que genera `META-INF/build-info.properties` (con `time = ${maven.build.timestamp}`, porque el parent fija `project.build.outputTimestamp` a 1980). Spring crea con él el bean `BuildProperties`.
- `config/StartupVersionLogger` registra la versión en el log al arrancar (`ApplicationReadyEvent`); si el fichero no existe (p. ej. compilando solo con IntelliJ sin pasar por Maven) avisa con un warning en lugar de fallar.
- Actuator expone `/actuator/health` y `/actuator/info` (build, java, os) en el puerto 8080.

## Maven e IntelliJ

- El wrapper descarga Maven 3.10.2. Si IntelliJ usa el wrapper para importar el proyecto falla con `Guice/MissingImplementation ... ArtifactHandlerManager`; se resuelve configurando IntelliJ con *Maven home path = Bundled (Maven 3)*. Desde línea de comandos el wrapper funciona.
- Lombok se registra explícitamente como annotation processor en `maven-compiler-plugin` (compile y testCompile). Los warnings de `sun.misc.Unsafe` que emite Lombok con Java 25 son esperables.

## OpenSpec

El proyecto usa OpenSpec (`openspec/`, schema `spec-driven`). Los artefactos se escriben en español, manteniendo en inglés los encabezados estructurales y las palabras SHALL/MUST (ver `openspec/config.yaml`). Los cambios se planifican en `openspec/changes/<nombre>/` antes de implementarlos.
