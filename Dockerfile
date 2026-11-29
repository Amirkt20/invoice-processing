# Multi-stage build: the first stage has Maven and the full JDK and builds the jar,
# the final image only has a Java runtime and the jar (smaller, fewer things that can be attacked).
#
# The build stage runs on the platform of the build machine (our runner is an ARM Mac), the final
# stage targets whatever --platform asks for (linux/amd64 for Azure). The jar is platform independent,
# and the final stage has no RUN step, so no emulation is needed for a cross-platform build.

FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Dependencies first: this layer is reused as long as pom.xml does not change
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/invoice-processing.jar extract --layers --launcher --destination target/extracted \
 && mkdir -p target/extracted/snapshot-dependencies

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# Spring Boot layers: libraries change rarely, our own classes often, so they go last
COPY --from=build /build/target/extracted/dependencies/ ./
COPY --from=build /build/target/extracted/spring-boot-loader/ ./
COPY --from=build /build/target/extracted/snapshot-dependencies/ ./
COPY --from=build /build/target/extracted/application/ ./
# run as the unprivileged user "nobody" instead of root
USER 65534:65534
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s \
  CMD wget -qO- http://localhost:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
