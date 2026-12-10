# Build stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY backend/pom.xml ./pom.xml
RUN mvn dependency:go-offline -B
COPY backend/src ./src
RUN mvn clean package -DskipTests \
    # Descomprime el jar: la JVM carga las clases más rápido que desde un jar anidado.
    && java -Djarmode=tools -jar target/*.jar extract --destination extracted \
    && mv extracted/*.jar extracted/app.jar

# Runtime stage
FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app
COPY --from=build /app/extracted/ ./

# Arranque más rápido en Render (CDS): se hace un arranque de prueba sin base de
# datos, la JVM guarda las clases ya cargadas en app.jsa y en cada arranque real
# las reutiliza en vez de volver a leerlas y verificarlas. Si este paso fallara,
# la app arranca igual sin el archivo.
RUN java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh -jar app.jar \
        --spring.profiles.active=prod \
        --spring.flyway.enabled=false \
        --spring.jpa.hibernate.ddl-auto=none \
        --spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
        --spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
        --spring.datasource.url=jdbc:postgresql://127.0.0.1:1/cds \
        --spring.datasource.username=cds --spring.datasource.password=cds \
        --jwt.secret=cds-training-only-not-a-real-secret-0000000000 \
        > /dev/null 2>&1 \
    || (echo "CDS training skipped" && rm -f app.jsa)

RUN chown -R appuser:appgroup /app

USER appuser

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1

# Memoria pensada para el plan gratis de Render (512 MB en total, 0.1 CPU).
# Antes el heap podía crecer hasta 512 MB por sí solo, y sumando metaspace e
# hilos el proceso pasaba el límite: Render lo mataba (OOM) y la app quedaba
# caída mientras reiniciaba. Ahora el heap usa como máximo el 60 % de la
# memoria del contenedor (unos 200 MB; la app usa ~60 MB vivos) y el resto
# queda para metaspace, código e hilos. Medido con carga: ~410 MB en total,
# frente a ~730 MB con la configuración anterior.
# SerialGC es el recolector que menos memoria y CPU gasta con un solo núcleo, y
# TieredStopAtLevel=1 evita que el compilador C2 se coma los 0.1 CPU del plan.
ENV DEFAULT_JAVA_OPTS="-XX:+UseSerialGC -XX:MaxRAMPercentage=40 -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=48m -XX:TieredStopAtLevel=1 -Xss512k -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["sh", "-c", "CDS=''; [ -f app.jsa ] && CDS='-XX:SharedArchiveFile=app.jsa'; exec java $CDS ${JAVA_OPTS:-$DEFAULT_JAVA_OPTS} -jar app.jar"]
