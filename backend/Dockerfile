# Production image for the ClaimDesk API. Tests run in CI, not during the image build.

FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
# Dependencies first, so they're cached until pom.xml changes
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests && cp target/claimdesk-backend-*.jar app.jar
# Unpack into the layout the JVM's class data sharing (CDS) needs
RUN java -Djarmode=tools -jar app.jar extract --destination extracted

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --no-create-home claimdesk
COPY --from=build /app/extracted ./
# Training start: boot the app once (stopping right after startup) and archive every class it loaded, so real
# starts read one archive instead of thousands of class files. That matters on free hosting's 0.1 CPU. There's
# no database during the build, so this start is told not to connect to one.
RUN java -XX:ArchiveClassesAtExit=app.jsa -XX:TieredStopAtLevel=1 \
        -Dspring.context.exit=onRefresh \
        -Dspring.flyway.enabled=false \
        -Dspring.jpa.hibernate.ddl-auto=none \
        -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
        -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
        -Dapp.notifications.scheduler-enabled=false \
        -jar app.jar \
    && chown -R claimdesk app.jsa
USER claimdesk
# Tuned for small free-tier containers (512 MB, 0.1 CPU): the class archive, the quick JIT compiler only
# (far less CPU spent at startup), a capped heap, the low-overhead serial collector, smaller thread stacks,
# and a restart instead of limping on after running out of memory
ENV JAVA_TOOL_OPTIONS="-XX:SharedArchiveFile=app.jsa -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=48m -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
